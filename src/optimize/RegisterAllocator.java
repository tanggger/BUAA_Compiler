package optimize;

import backend.mips.Register;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.*;

/**
 * 全局寄存器分配器 (Global Register Allocator)
 * 采用基于支配树遍历的启发式分配策略。
 * 核心逻辑：结合循环深度的静态权重分析 + 支配树递归分配 + 寄存器抢占机制。
 */
public class RegisterAllocator {
    private final IrFunction irFunction;
    private final ArrayList<Register> registerSet; // 可用的物理寄存器池
    private final HashMap<Register, IrValue> registerValueMap; // 物理寄存器 -> 当前保存的 IrValue
    private final HashMap<IrValue, Register> valueRegisterMap; // IrValue -> 被分配的物理寄存器
    private final HashMap<IrValue, Integer> weightMap; // 变量权重表（用于溢出判定）

    public RegisterAllocator(IrFunction irFunction) {
        this.irFunction = irFunction;
        this.registerSet = Register.getUsableRegisters();
        this.registerValueMap = new HashMap<>();
        this.valueRegisterMap = irFunction.getValueRegisterMap();
        this.weightMap = new HashMap<>();
        calculateWeights(); // 初始化全局权重
    }

    /**
     * 计算每个变量的权重：频率 * 10^循环深度
     * 原理：确保循环体内部的高频变量优先获得寄存器，循环每深一层，权重增加一个数量级。
     */
    private void calculateWeights() {
        for (IrBasicBlock block : irFunction.getBasicBlocks()) {
            int multiplier = (int) Math.pow(10, block.getLoopDepth());
            for (Instruction instr : block.getInstructions()) {
                // 定义点的贡献
                if (instr.defValue()) {
                    weightMap.put(instr, weightMap.getOrDefault(instr, 0) + multiplier);
                }
                // 使用点的贡献
                for (IrValue use : instr.getUseValueList()) {
                    weightMap.put(use, weightMap.getOrDefault(use, 0) + multiplier);
                }
            }
        }
    }

    /**
     * 递归分配入口（顺着支配树向下遍历）
     * 流程：记录最后一次使用 -> 分配当前块 -> 递归支配子块 -> 回溯状态
     */
    public void allocate(IrBasicBlock entryBlock) {
        HashMap<IrValue, Instruction> lastUseMap = new HashMap<>(); // 记录每一个变量在本个基本块最后一次被使用的时候
        HashSet<IrValue> defineSet = new HashSet<>(); // 本块产生的新的变量
        HashSet<IrValue> neverUseAfterSet = new HashSet<>(); // 在本块之后不再使用的变量（标记回收）

        // 找出哪些指令是变量最后一次使用的时机
        recordLastUse(entryBlock, lastUseMap);

        // 给本块指令分发寄存器
        allocateOneBlock(entryBlock, lastUseMap, defineSet, neverUseAfterSet);

        // 顺着支配树到下一级的基本块
        for (IrBasicBlock childBlock : entryBlock.getDirectDominateBlocks()) {
            allocateChildBlock(childBlock);
        }

        // 离开此块时回收定义的寄存器，并回滚状态
        freeDefineValueRegister(defineSet);
        reCoverRegisterValueMap(defineSet, neverUseAfterSet);
    }

    /**
     * 记录变量在块内的最后一次使用位置，用于局部寄存器释放。
     */
    private void recordLastUse(IrBasicBlock irBasicBlock, HashMap<IrValue, Instruction> lastUseMap) {
        for (Instruction instruction : irBasicBlock.getInstructions()) {
            for (IrValue useValue : instruction.getUseValueList()) {
                lastUseMap.put(useValue, instruction);
            }
        }
    }

    /**
     * 按顺序处理块内每一条指令。
     */
    private void allocateOneBlock(IrBasicBlock irBasicBlock, HashMap<IrValue, Instruction> lastUseMap,
            HashSet<IrValue> defineSet, HashSet<IrValue> neverUseAfterSet) {
        for (Instruction instruction : irBasicBlock.getInstructions()) {
            allocateInstruction(instruction, defineSet);
            checkAndFreeRegister(instruction, lastUseMap, neverUseAfterSet);
        }
    }

    /**
     * 活跃区间检查：如果一个变量在当前指令用完且不再流出到后继块，则立即释放其余寄存器。
     */
    private void checkAndFreeRegister(Instruction instruction, HashMap<IrValue, Instruction> lastUseMap,
            HashSet<IrValue> neverUseAfterSet) {
        if (instruction instanceof PhiInstr) {
            return;
        }
        ArrayList<IrValue> usedValueList = instruction.getUseValueList();
        for (IrValue usedValue : usedValueList) {
            // 如果这个变量被分配了寄存器 且 当前指令是它在本块的最后一次出场
            // 且该变量不在 out 集合里面
            if (valueRegisterMap.containsKey(usedValue) && lastUseMap.get(usedValue) == instruction &&
                    !instruction.isBlockOutValue(usedValue)) {
                registerValueMap.remove(valueRegisterMap.get(usedValue));
                neverUseAfterSet.add(usedValue);
            }
        }
    }

    /**
     * 核心分配逻辑：
     * 1. 优先找空位。
     * 2. 若无空位，则比较权重，踢出最咸鱼（权重最低）的一个变量到内存。
     */
    private void allocateInstruction(Instruction instruction, HashSet<IrValue> defineSet) {
        // 如果是不产生值的指令，直接跳过
        if (!instruction.defValue()) {
            return;
        }
        defineSet.add(instruction);

        // 优先分配空闲寄存器
        for (Register register : registerSet) {
            if (!registerValueMap.containsKey(register)) {
                this.registerValueMap.put(register, instruction);
                this.valueRegisterMap.put(instruction, register);
                return;
            }
        }

        // 如果满了，寻找当前寄存器池中权重最低的变量实施“置换”
        Register minWeightReg = null;
        int minWeight = weightMap.getOrDefault(instruction, 0); // 只有比当前指令更“咸鱼”的值才会被踢掉

        for (Register reg : registerSet) {
            IrValue valInReg = registerValueMap.get(reg);
            int weight = weightMap.getOrDefault(valInReg, 0);
            if (weight < minWeight) {
                minWeight = weight;
                minWeightReg = reg;
            }
        }

        // 执行抢占
        if (minWeightReg != null) {
            IrValue kickedValue = registerValueMap.get(minWeightReg);
            this.valueRegisterMap.remove(kickedValue); // 被踢的值将溢出到内存

            this.registerValueMap.put(minWeightReg, instruction);
            this.valueRegisterMap.put(instruction, minWeightReg);
        }
    }

    /**
     * 处理支配子块：
     * 若父块传下的寄存器值在子块入口不活跃，暂存该映射并释放寄存器，提升子块利用率。
     */
    private void allocateChildBlock(IrBasicBlock visitBlock) {
        HashMap<Register, IrValue> bufferMap = new HashMap<>();
        Set<Register> registerSet = new HashSet<>(registerValueMap.keySet());

        // 清理：如果父块传下来的寄存器里的值在 visitBlock 入口处并不活跃
        // 那说明在子树的分支里这个寄存器是空闲的，暂时从 registerValueMap 踢出去，增加子块的可用空间
        for (Register register : registerSet) {
            IrValue registerValue = registerValueMap.get(register);
            if (!visitBlock.getInValueSet().contains(registerValue)) {
                bufferMap.put(register, registerValue);
                this.registerValueMap.remove(register);
            }
        }
        this.allocate(visitBlock);

        // 恢复：从子块回来时，要把状态同步回父块的样子
        for (Register register : bufferMap.keySet()) {
            this.registerValueMap.put(register, bufferMap.get(register));
        }
    }

    /**
     * 回溯：离开该基本块对应的支配分枝时，物理回收该块内定义的所有寄存器，维持递归一致性。
     */
    private void freeDefineValueRegister(HashSet<IrValue> defineSet) {
        for (IrValue value : defineSet) {
            if (this.valueRegisterMap.containsKey(value) && defineSet.contains(value)) {
                this.registerValueMap.remove(this.valueRegisterMap.get(value));
            }
        }
    }

    /**
     * 回溯：恢复在该块内因为生命周期结束而被暂时从 Map 剔除的映射关系，供支配树的其他分支使用。
     */
    private void reCoverRegisterValueMap(HashSet<IrValue> defineSet,
            HashSet<IrValue> neverUseAfterSet) {
        for (IrValue value : neverUseAfterSet) {
            if (this.valueRegisterMap.containsKey(value) && !defineSet.contains(value)) {
                this.registerValueMap.put(this.valueRegisterMap.get(value), value);
            }
        }
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：寄存器分配 (Register Allocation) 实现原理与流程
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 本分配器采用的是基于“支配树遍历”的全局寄存器分配策略。它结合了局部生存期分析与
 * 启发式权重方案，在不构建复杂冲突图的前提下，实现了较优的寄存器分配效果。
 *
 * 【实现流程】：
 * 1. 静态权重分析（Heuristic Weighting）：
 * - 维护一个权重表。变量权重 = 出现频率 * (10 ^ 循环深度)。
 * - 目的：确保循环体内部的高频变量优先获得寄存器，减少高开销的访存指令。
 *
 * 2. 支配树递归分配（Dominance Tree Traversal）：
 * - 顺着支配树向下传递寄存器状态。由于支配节点定义的值在子块中通常是活跃的，
 * 这种分配顺序能够最大化寄存器的跨块复用。
 *
 * 3. 活跃区间与局部回收（Liveness-based Recovery）：
 * - 在基本块内部，通过记录变量的最后一次使用（Last Use）及时释放寄存器。
 * - 在切换支配树分支时，利用活跃性分析结果清理非 Live-In 的变量，为支路腾出空间。
 *
 * 4. 冲突抢占机制（Spilling/Preemption）：
 * - 当物理寄存器满且有新变量定义时，比较权重。
 * - 若池中存在更低权重的变量，则强行“踢出”（溢出到内存），供当前变量使用。
 *
 * 5. 递归回溯与状态恢复：
 * - 在支配树回溯（离开子树）时，利用 defineSet 和 neverUseAfterSet 撤销当前块的影响，
 * 将 Map 恢复到父节点的原始状态，确保分配逻辑的正确性。
 * -----------------------------------------------------------------------------
 * -------------
 */
