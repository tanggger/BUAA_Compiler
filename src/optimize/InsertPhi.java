package optimize;

import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.AllocateInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.LoadInstr;
import midend.llvm.instr.StoreInstr;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.use.IrUse;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Stack;

/**
 * Phi 插入与变量重命名 (Insert Phi & Variable Renaming)
 * 该类是 MemToReg 优化的核心执行器。
 * 核心任务：
 * 1. 放置 Phi 指令：在变量定义的支配边界 (Dominance Frontier) 插入 Phi。
 * 2. 变量重命名：利用支配树遍历和栈结构，将内存操作 (Load/Store) 替换为对 SSA 虚拟寄存器的引用。
 */
public class InsertPhi {
    private final AllocateInstr allocateInstr; // 需要提升的 alloca 指令
    private final IrBasicBlock entryBlock; // 函数入口块
    private final HashSet<Instruction> defineInstrs;
    private final HashSet<Instruction> useInstrs;
    private final ArrayList<IrBasicBlock> defineBlocks; // 包含该变量写操作 (Store) 的基本块
    private final ArrayList<IrBasicBlock> useBlocks; // 包含该变量读操作 (Load) 的基本块
    private Stack<IrValue> valueStack; // 重命名时维护的 SSA 版本栈

    public InsertPhi(AllocateInstr allocateInstr, IrBasicBlock entryBlock) {
        this.allocateInstr = allocateInstr;
        this.entryBlock = entryBlock;
        this.defineInstrs = new HashSet<>();
        this.useInstrs = new HashSet<>();
        this.defineBlocks = new ArrayList<>();
        this.useBlocks = new ArrayList<>();
        this.valueStack = new Stack<>();
    }

    /**
     * 执行提升分配转换流程。
     */
    public void addPhi() {
        this.buildDefineUseRelationship(); // 第一阶段：分析引用位置
        this.insertPhiToBlock(); // 第二阶段：在支配边界插入 Phi
        this.convertLoadStore(this.entryBlock); // 第三阶段：DFS 支配树进行变量重命名
    }

    /**
     * 识别所有操作该 alloca 地址的 Load 和 Store 指令，并记录它们所在的块。
     */
    private void buildDefineUseRelationship() {
        for (IrUse irUse : this.allocateInstr.getUseList()) {
            Instruction userInstruction = (Instruction) irUse.getUser();
            if (userInstruction instanceof LoadInstr) {
                this.addUseInstr(userInstruction);
            } else if (userInstruction instanceof StoreInstr) {
                this.addDefineInstr(userInstruction);
            }
        }
    }

    private void addUseInstr(Instruction userInstruction) {
        this.useInstrs.add(userInstruction);
        if (!this.useBlocks.contains(userInstruction.getParentBlock())) {
            this.useBlocks.add(userInstruction.getParentBlock());
        }
    }

    private void addDefineInstr(Instruction userInstruction) {
        this.defineInstrs.add(userInstruction);
        if (!this.defineBlocks.contains(userInstruction.getParentBlock())) {
            this.defineBlocks.add(userInstruction.getParentBlock());
        }
    }

    /**
     * 使用支配边界 (Dominance Frontier) 算法确定 Phi 的位置。
     * 当一个块 A 重新定义了变量，该定义的影响范围直到 A 的支配边界为止。
     * 在支配边界处，控制流可能来自其他定义点，因此必须插入 Phi。
     */
    private void insertPhiToBlock() {
        HashSet<IrBasicBlock> addedPhiBlocks = new HashSet<>();
        Stack<IrBasicBlock> defineBlockStack = new Stack<>();

        for (IrBasicBlock block : this.defineBlocks) {
            defineBlockStack.push(block);
        }

        while (!defineBlockStack.isEmpty()) {
            IrBasicBlock defineBlock = defineBlockStack.pop();
            // 在所有支配边界块插入 Phi
            for (IrBasicBlock frontierBlock : defineBlock.getDominateFrontiers()) {
                if (!addedPhiBlocks.contains(frontierBlock)) {
                    this.insertPhiInstr(frontierBlock);
                    addedPhiBlocks.add(frontierBlock);

                    // 关键：Phi 指令本身也是一种定义，可能会产生连锁驱动，
                    // 导致在更外层的支配边界也需要插入 Phi，因此将其入栈迭代。
                    if (!this.defineBlocks.contains(frontierBlock)) {
                        defineBlockStack.push(frontierBlock);
                    }
                }
            }
        }
    }

    /**
     * 在目标块的首部插入一条 Phi 指令。
     */
    private void insertPhiInstr(IrBasicBlock block) {
        PhiInstr phiInstr = new PhiInstr(this.allocateInstr.getAllocatedType(), block, "");
        block.insertInstruction(0, phiInstr);
        this.useInstrs.add(phiInstr);
        this.defineInstrs.add(phiInstr);
    }

    /**
     * 递归遍历支配树执行重命名。
     * 该过程会：
     * 1. 消除 Store/Load，将其值存入版本栈。
     * 2. 填充后继块中 Phi 指令的数据来源。
     */
    private void convertLoadStore(IrBasicBlock renameBlock) {
        // 保存进入当前块之前的栈状态，以便回溯
        final Stack<IrValue> stackCopy = (Stack<IrValue>) this.valueStack.clone();

        this.removeBlockLoadStore(renameBlock);
        this.convertPhiValue(renameBlock);

        // 按照支配树 DFS 向下递归
        for (IrBasicBlock dominateBlock : renameBlock.getDirectDominateBlocks()) {
            this.convertLoadStore(dominateBlock);
        }

        // 回溯：恢复栈状态，清理当前基本块内产生的新定义
        this.valueStack = stackCopy;
    }

    /**
     * 块内处理：
     * Store -> Push 到栈 (新定义版本)
     * Load -> 取栈顶 (引用最新版本) 并替换 Load 指令
     * Phi -> Push 到栈 (也是一种定义)
     */
    private void removeBlockLoadStore(IrBasicBlock visitBlock) {
        Iterator<Instruction> iterator = visitBlock.getInstructions().iterator();
        while (iterator.hasNext()) {
            Instruction instruction = iterator.next();

            if (instruction instanceof StoreInstr storeInstr && this.defineInstrs.contains(storeInstr)) {
                // 写操作：产生一个新版本，入栈
                this.valueStack.push(storeInstr.getValue());
                iterator.remove();
            } else if (!(instruction instanceof PhiInstr) && this.useInstrs.contains(instruction)) {
                // 读操作：直接替换为当前最新版本的值，并删除 Load
                instruction.modifyAllUsersToNewValue(this.peekValueStack());
                iterator.remove();
            } else if (instruction instanceof PhiInstr && this.defineInstrs.contains(instruction)) {
                // Phi 本身：产生新版本，入栈
                this.valueStack.push(instruction);
            } else if (instruction == this.allocateInstr) {
                // 所有的 alloca 最终都会被删除，不再需要内存存储
                iterator.remove();
            }
        }
    }

    /**
     * 为该基本块的所有 CFG 后继块中的 Phi 指令提供“从本路径过来”的值。
     */
    private void convertPhiValue(IrBasicBlock visitBlock) {
        for (IrBasicBlock nextBlock : visitBlock.getSuccessors()) {
            Instruction firstInstr = nextBlock.getFirstInstruction();
            if (firstInstr instanceof PhiInstr phiInstr && this.useInstrs.contains(firstInstr)) {
                // 告诉后继块的 Phi：如果从我的这个块过去，你应该用这个值
                phiInstr.convertBlockToValue(this.peekValueStack(), visitBlock);
            }
        }
    }

    /**
     * 获取栈顶。如果栈为空（通常是使用了未初始化变量），默认填充 0 以维持代码完整。
     */
    private IrValue peekValueStack() {
        return this.valueStack.isEmpty() ? new IrConstantInt(IrBaseType.INT32, 0) : this.valueStack.peek();
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：MemToReg 的 Phi 插入与变量重命名原理
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心流程】：
 * SSA 构造的核心分为两步：放置 Phi 指令 和 变量重命名。
 *
 * 1. 放置 Phi 指令 (Placement)：
 * - 依据：变量定义点的支配边界 (Dominance Frontier)。
 * - 逻辑：如果基本块 X 重新赋值了变量 $V$，则必须在 $DF(X)$ 里的所有块中插入 Phi。
 * - 迭代：由于 Phi 本身也是定义，需要用一个 Stack/Queue 进行迭代直到不再产生新的 Phi 点。
 *
 * 2. 变量重命名 (Renaming)：
 * - 目标：用虚拟寄存器直连完全替换对内存的 Load/Store。
 * - 策略：在支配树 (Dominator Tree) 上执行深度优先遍历 (DFS)。
 * - 栈维护：
 * - 遇到 Store(ptr, value)：表示产生了变量版本，$Push(value)$ 到栈中。
 * - 遇到 Load(ptr)：表示引用变量版本，替换为 $Stack.Peek()$。
 * - 处理后继：遍历当前块的控制流后继块，填充其 Phi 指令中对应于当前路径的分支。
 * - 回溯：离开当前支配子树时，Pop 掉当前块新增的定义，恢复到父节点的栈状态。
 *
 * 【重难点解析】：
 * - “为什么在 DF 插入 Phi？”：因为 DF 是支配权消失的地方，意味着此处可能存在不经由
 * 当前定义的其他路径汇合，版本不再可靠。
 * - “为什么用栈？”：支配关系保证了后代节点能看到最近的支配者版本，栈结构能完美契合
 * 这种“最近定义覆盖”的逻辑，且支持回溯。
 * -----------------------------------------------------------------------------
 * -------------
 */
