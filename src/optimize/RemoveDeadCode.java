package optimize;

import midend.llvm.instr.*;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.*;

/**
 * 死代码消除 (Dead Code Elimination, DCE)
 * 这是一个综合性的清理 Pass，主要包括：
 * 1. 活跃性分析：基于“逆向标记-清除”算法，只保留对输出（Store, Return, IO）有贡献的指令。
 * 2. 函数清理：删除从未被调用且无副作用的函数。
 * 3. 块清理与合并：删除空块或合并单一入口-出口的基本块。
 * 4. 副作用分析：递归识别哪些函数具有不可消除的副作用。
 */
public class RemoveDeadCode extends Optimizer {
    private final HashMap<IrFunction, HashSet<IrFunction>> calleeMap;
    private final HashMap<IrFunction, HashSet<IrFunction>> callerMap;
    private final HashSet<IrFunction> sideEffectFunctions;

    public RemoveDeadCode() {
        this.calleeMap = new HashMap<>();
        this.callerMap = new HashMap<>();
        this.sideEffectFunctions = new HashSet<>();
    }

    @Override
    public void Optimize() {
        boolean finished = false;
        // 迭代进行优化，因为删除一些指令或块可能会暴露出更多的优化机会
        while (!finished) {
            this.buildFunctionCallMap(); // 构建函数调用图，识别副作用函数
            finished = this.removeUselessFunction(); // 删除从来没有被调用过的函数
            finished &= this.removeUselessBlock(); // 删除不可达的基本块
            finished &= this.removeUselessCode(); // 基于活跃性删除无用之令
            finished &= this.removeUselessPhi(); // 精简单输入的 Phi 指令
            finished &= this.mergeBlock(); // 合并只有一个前驱且只有一个后继的块
        }
    }

    /**
     * 分析并构建函数间的调用关系，并识别哪些函数具有外部可见的副作用。
     * 副作用包括：执行了 IO 操作（如 putint）、修改了全局或堆内存（Store）。
     */
    private void buildFunctionCallMap() {
        this.calleeMap.clear();
        this.callerMap.clear();
        for (IrFunction irFunction : irModule.getFunctionList()) {
            this.calleeMap.put(irFunction, new HashSet<>());
            this.callerMap.put(irFunction, new HashSet<>());
        }
        // 从 Main 函数开始递归分析
        this.dfsSideFunction(irModule.getMainFunction(), new HashSet<>());
    }

    /**
     * 深度优先搜索，递归判定函数的副作用。
     * 判定逻辑：
     * 1. 显式的 IO 指令 (putint, putstr 等) 是副作用。
     * 2. Store 指令改变内存状态，是副作用。
     * 3. 如果函数 A 调用了具有副作用的函数 B，则 A 也具有副作用。
     */
    private void dfsSideFunction(IrFunction visitFunction, HashSet<IrFunction> visited) {
        if (visited.contains(visitFunction)) {
            return;
        }
        visited.add(visitFunction);

        if (visitFunction.isBuiltIn()) {
            String funcName = visitFunction.getName();
            if (Set.of("getint", "putint", "putch", "putstr").contains(funcName)) {
                sideEffectFunctions.add(visitFunction);
            }
            return;
        }

        for (IrBasicBlock block : visitFunction.getBasicBlocks()) {
            for (Instruction instruction : block.getInstructions()) {
                if (instruction instanceof CallInstr callInstr) {
                    IrFunction callee = callInstr.getCalledFunction();
                    this.dfsSideFunction(callee, visited);

                    this.calleeMap.get(visitFunction).add(callee);
                    this.callerMap.get(callee).add(visitFunction);

                    if (this.sideEffectFunctions.contains(callee)) {
                        this.sideEffectFunctions.add(visitFunction);
                    }
                } else if (isIOInstruction(instruction) || instruction instanceof StoreInstr) {
                    this.sideEffectFunctions.add(visitFunction);
                }
            }
        }
    }

    /**
     * 删除那些除了 Main 以外，从未被其他函数调用过的函数。
     */
    private boolean removeUselessFunction() {
        boolean finished = true;

        Iterator<IrFunction> iterator = irModule.getFunctionList().iterator();
        while (iterator.hasNext()) {
            IrFunction irFunction = iterator.next();
            if (!irFunction.isMainFunction() && this.callerMap.get(irFunction).isEmpty()) {
                iterator.remove();
                finished = false;
            }
        }
        return finished;
    }

    /**
     * 移除图中孤立的、没有前驱的基本块（不包括入口块）。
     */
    private boolean removeUselessBlock() {
        boolean finished = true;
        for (IrFunction irFunction : irModule.getFunctionList()) {
            Iterator<IrBasicBlock> iterator = irFunction.getBasicBlocks().iterator();
            while (iterator.hasNext()) {
                IrBasicBlock visitBlock = iterator.next();

                // 如果该块不是入口且没有前驱，则不可达
                if (visitBlock.getPredecessors().isEmpty() && !visitBlock.isEntryBlock()) {
                    // 同步清理后继块的 Phi 指令依赖
                    for (IrBasicBlock successor : visitBlock.getSuccessors()) {
                        successor.getPredecessors().remove(visitBlock);
                        for (Instruction nextInstr : successor.getInstructions()) {
                            if (nextInstr instanceof PhiInstr phiInstr) {
                                phiInstr.removeBlock(visitBlock);
                            } else {
                                break;
                            }
                        }
                    }
                    // 断开该块内指令对他人的所有引用
                    for (Instruction instruction : visitBlock.getInstructions()) {
                        instruction.removeAllValueUse();
                    }
                    finished = false;
                    iterator.remove();
                }
            }
        }
        return finished;
    }

    /**
     * 活跃性驱动的代码消除。
     * 首先标记所有“关键指令”（必须保留），然后递归标记这些关键指令所依赖的指令。
     * 最后清除所有未被标记的指令。
     */
    private boolean removeUselessCode() {
        boolean finished = true;
        HashSet<Instruction> activeInstrSet = this.getActiveInstrSet(); // Mark 标记阶段

        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock block : irFunction.getBasicBlocks()) {
                Iterator<Instruction> iterator = block.getInstructions().iterator();
                while (iterator.hasNext()) {
                    Instruction instruction = iterator.next();
                    // Sweep 清除阶段：不在标记集里的指令就是死代码
                    if (!activeInstrSet.contains(instruction)) {
                        instruction.removeAllValueUse();
                        iterator.remove();
                        finished = false;
                    }
                }
            }
        }
        return finished;
    }

    /**
     * 构建活跃指令集。
     * 关键指令起点包括：Return, 有副作用的 Call, Store, 以及控制流指令 Jump/Branch。
     */
    private HashSet<Instruction> getActiveInstrSet() {
        HashSet<Instruction> activeInstrSet = new HashSet<>();
        Stack<Instruction> todoInstrStack = new Stack<>();

        // 1. 查找所有种子指令（种子：必然会被执行且有外部可见性的指令）
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock block : irFunction.getBasicBlocks()) {
                for (Instruction instruction : block.getInstructions()) {
                    if (this.isCriticalInstr(instruction)) {
                        todoInstrStack.push(instruction);
                    }
                }
            }
        }

        // 2. 递归追踪：如果一条指令是活跃的，那么它所有的操作数对应的定义指令也必须是活跃的
        while (!todoInstrStack.isEmpty()) {
            Instruction instruction = todoInstrStack.pop();
            activeInstrSet.add(instruction);

            // 找出谁提供了这条指令需要使用的 value
            for (IrValue useValue : instruction.getUseValueList()) {
                // 如果这个是一条指令而且没有被标记成关键指令，则入栈
                if (useValue instanceof Instruction useInstr) {
                    if (!activeInstrSet.contains(useInstr)) {
                        todoInstrStack.push(useInstr);
                    }
                    activeInstrSet.add(useInstr);
                }
            }
        }
        return activeInstrSet;
    }

    /**
     * 判断一条指令是否为“关键指令”。
     * 这里的控制流指令 (Jump/Branch) 也标记为关键，是为了保留程序的控制结构。
     */
    private boolean isCriticalInstr(Instruction instruction) {
        return instruction instanceof ReturnInstr ||
                (instruction instanceof CallInstr callInstr
                        && sideEffectFunctions.contains(callInstr.getCalledFunction()))
                ||
                instruction instanceof StoreInstr || isIOInstruction(instruction) ||
                instruction instanceof BranchInstr || instruction instanceof JumpInstr;
    }

    /**
     * 清理只有一个输入的 Phi 指令。
     * 如果一个 Phi 只有一个前驱输入，它其实就是一个简单的赋值/引用，可以直接替换掉。
     */
    private boolean removeUselessPhi() {
        boolean finished = true;
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                Iterator<Instruction> iterator = irBasicBlock.getInstructions().iterator();
                while (iterator.hasNext()) {
                    Instruction instr = iterator.next();
                    if (!(instr instanceof PhiInstr phiInstr)) {
                        continue;
                    }

                    ArrayList<IrValue> phiValueList = phiInstr.getUseValueList();
                    if (phiValueList.size() == 1) {
                        finished = false;
                        phiInstr.modifyAllUsersToNewValue(phiValueList.get(0));
                        phiInstr.removeAllValueUse();
                        iterator.remove();
                    }
                }
            }
        }

        return finished;
    }

    /**
     * 合并控制流。如果块 A 只能去块 B，且块 B 只有块 A 一个前驱，则将 A 与 B 合并为一个基本块。
     */
    private boolean mergeBlock() {
        boolean finished = true;
        for (IrFunction irFunction : irModule.getFunctionList()) {
            Iterator<IrBasicBlock> iterator = irFunction.getBasicBlocks().iterator();
            while (iterator.hasNext()) {
                IrBasicBlock block = iterator.next();
                if (this.canMergeBlock(block)) {
                    finished = false;
                    IrBasicBlock predecessor = block.getPredecessors().get(0);
                    predecessor.appendBlock(block); // 将子块内容追加到前驱块末尾
                    iterator.remove();
                }
            }
        }
        return finished;
    }

    // 如果块 A 只能去块 B，且块 B 只能由块 A 进入，则可以合并
    private boolean canMergeBlock(IrBasicBlock block) {
        List<IrBasicBlock> predecessors = block.getPredecessors();
        if (predecessors.size() == 1) {
            IrBasicBlock predecessor = predecessors.get(0);
            return predecessor.getSuccessors().size() == 1 && predecessor.getSuccessors().get(0) == block;
        }
        return false;
    }

    private boolean isIOInstruction(Instruction instruction) {
        if (!(instruction instanceof CallInstr callInstr)) {
            return false;
        }
        String funcName = callInstr.getCalledFunction().getName();
        return Set.of("getint", "putint", "putch", "putstr").contains(funcName);
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：死代码消除 (DCE) 实现原理与流程
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 采用类似垃圾回收的“逆向标记-清除（Mark-and-Sweep）”算法。其核心思想是：只有对程序
 * 外部输出（如内存修改、IO、返回值）有贡献的指令才是活跃的，其余指令皆可删除。
 *
 * 【具体实现流程】：
 * 1. 构建函数调用图与副作用分析：
 * 递归识别所有具有“副作用”的函数。副作用定义为：包含 IO 调用、修改了全局变量（Store）
 * 或调用了其他具有副作用的函数。
 *
 * 2. 标记阶段（Mark）：
 * - 将所有“必执行”指令设为种子（如 Store, Return, 有副作用的 Call, 控制流指令）。
 * - 利用工作表（Worklist/Stack）逆向追踪数据流：如果指令 A 是活跃的，
 * 则 A 所有的操作数（Operands）对应的定义指令也必须标记为活跃。
 *
 * 3. 清除阶段（Sweep）：
 * - 遍历所有基本块，删除所有未被标记为活跃的指令。
 *
 * 4. CFG 简化（清理与合并）：
 * - 合并只有一个前驱且该前驱只有一个后继的基本块。
 * - 删除仅包含一个输入的无效 Phi 指令。
 * - 重复迭代（While 循环）直至没有更多代码可消除。
 * -----------------------------------------------------------------------------
 * -------------
 */
