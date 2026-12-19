package optimize;

import midend.llvm.instr.Instruction;
import midend.llvm.instr.MoveInstr;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.*;

import java.util.HashSet;
import java.util.List;

/**
 * 活跃变量分析 (Liveness Analysis)
 * 核心目的：确定在程序的每个点上，哪些变量的值在未来可能会被使用。
 * 作用：为死代码消除 (DCE) 提供依据，同时也是寄存器分配 (Register Allocation) 中计算冲突图的基础。
 */
public class ActiveAnalysis extends Optimizer {
    @Override
    public void Optimize() {
        this.clearActiveInfo();
        this.analysisDefAndUse(); // 步骤1：计算每一个基本块的局部 def 和 use 集合
        this.analysisInAndOut(); // 步骤2：数据流迭代，求解每一个基本块的 in 和 out 集合
    }

    /**
     * 清除上一次分析留下的活跃信息记录。
     */
    private void clearActiveInfo() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock block : irFunction.getBasicBlocks()) {
                block.clearActiveInfo();
            }
        }
    }

    /**
     * 计算基本块的局部信息：useB (块内先引用后定义的变量) 和 defB (块内定义的变量)。
     */
    private void analysisDefAndUse() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock block : irFunction.getBasicBlocks()) {
                HashSet<IrValue> defSet = block.getDefValueSet();
                HashSet<IrValue> useSet = block.getUseValueSet();

                // 1. 特殊处理 Phi 指令：
                // Phi 会引用来自不同前驱块的值，这些值在块入口处必须被视为“活跃”。
                for (Instruction instr : block.getInstructions()) {
                    if (instr instanceof PhiInstr phiInstr) {
                        for (IrValue useValue : phiInstr.getUseValueList()) {
                            if (this.isUseValue(useValue)) {
                                useSet.add(useValue);
                            }
                        }
                    }
                }

                // 2. 遍历所有指令，更新 def 和 use 集合
                for (Instruction instruction : block.getInstructions()) {
                    if (instruction instanceof MoveInstr move) {
                        if (!defSet.contains(move.getSrcValue())) {
                            useSet.add(move.getSrcValue());
                        }
                        defSet.add(move.getDstValue());
                        continue;
                    }
                    // 如果指令引用了一个值，且该值还没在这个块里被定义过 (NotIn defSet)
                    // 则这个值就是“先引用后定义”的，属于该块的输入依赖，加入 useSet
                    for (IrValue useValue : instruction.getUseValueList()) {
                        if (!defSet.contains(useValue) && this.isUseValue(useValue)) {
                            useSet.add(useValue);
                        }
                    }
                    // 如果指令本身产生了一个值（有定义），则将其加入当前块的定义集合 defSet
                    if (!useSet.contains(instruction) || instruction.defValue()) {
                        defSet.add(instruction);
                    }
                }
            }
        }
    }

    /**
     * 判定该 IrValue 是否需要进行活跃性追踪。
     * 通常只需要追踪：指令生成的中间变量、函数参数、全局变量。
     * 常量 (IrConstant) 不需要追踪，因为它们可以在任何地方随时生成立即数。
     */
    private boolean isUseValue(IrValue useValue) {
        return useValue instanceof Instruction || // 中间变量
                useValue instanceof IrParameter || // 函数参数
                useValue instanceof IrGlobalValue; // 全局变量
    }

    /**
     * 数据流迭代求解过程 (Solving Data-flow Equations)。
     * 采用“后向分析 (Backward Analysis)”策略：
     * Out[B] = Union(In[S]) for S in Successors(B)
     * In[B] = useB U (Out[B] - defB)
     */
    private void analysisInAndOut() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            List<IrBasicBlock> blocks = irFunction.getBasicBlocks();
            boolean haveChange = true;

            // 迭代直到所有块的 In 和 Out 集合都不再发生变化（达到固定点）
            while (haveChange) {
                haveChange = false;

                // 为了加快收敛速度，后向分析通常采用逆序（从出口向入口）遍历基本块
                for (int i = blocks.size() - 1; i >= 0; i--) {
                    IrBasicBlock block = blocks.get(i);

                    // 计算 Out 集合：当前块所有后继块的 In 集合之并集
                    HashSet<IrValue> newOutValueSet = new HashSet<>();
                    for (IrBasicBlock nextBlock : block.getSuccessors()) {
                        newOutValueSet.addAll(nextBlock.getInValueSet());
                    }

                    // 计算 In 集合：本块的 useB 并上 (Out 减去本块的 defB)
                    HashSet<IrValue> newInValueSet = new HashSet<>();
                    newInValueSet.addAll(newOutValueSet);
                    newInValueSet.removeAll(block.getDefValueSet());
                    newInValueSet.addAll(block.getUseValueSet());

                    HashSet<IrValue> oldInValueSet = block.getInValueSet();
                    HashSet<IrValue> oldOutValueSet = block.getOutValueSet();

                    // 检查状态是否发生变化，若变化则需要继续迭代
                    if (!newInValueSet.equals(oldInValueSet) || !newOutValueSet.equals(oldOutValueSet)) {
                        haveChange = true;
                        block.setInValueSet(newInValueSet);
                        block.setOutValueSet(newOutValueSet);
                    }
                }
            }
        }
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：活跃变量分析 (Active / Liveness Analysis) 实现原理
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 活跃变量分析是一种典型的“后向数据流分析（Backward Data-flow Analysis）”。
 * 一个变量在程序某点是“活跃的”，当且仅当存在一条从该点出发的路径，能够在该路径上引用该变量
 * 且中间没有被重新定义。
 *
 * 【数据流方程】：
 * 1. IN[B] = useB ∪ (OUT[B] - defB)
 * - 块 B 的输入活跃变量 = 块内先引用后定义的变量 ∪ (块 B 输出的活跃变量里没被块 B 杀掉的部分)。
 * 2. OUT[B] = ∪{ IN[S] | S 是 B 的后继节点 }
 * - 块 B 的输出活跃变量 = 所有后继块所期望的输入活跃变量的并集。
 *
 * 【实现流程】：
 * 1. 预处理 (Local Analysis)：
 * - 计算每个基本块的 `useB`（在此块中被引用但在被引用前未被定义的变量）
 * 和 `defB`（在该块中被定义的变量集合）。
 *
 * 2. 迭代求解 (Fixed-point Iteration)：
 * - 初始化所有 IN 和 OUT 为空集。
 * - 不断套用上述两个方程更新所有块的 IN 和 OUT，直到它们不再发生变化。
 * - 策略优化：采用逆后序遍历 (Reverse Post-Order) 可以加速方程收敛。
 *
 * 【应用场景】：
 * 1. 死代码消除 (DCE)：如果一个指令产生的变量在它的 OUT 集合里不活跃，且该指令没有副作用，
 * 则该指令是死代码，可以删除。
 * 2. 寄存器分配：两个同时活跃的变量不能分配给同一个物理寄存器（冲突图建立的基础）。
 * -----------------------------------------------------------------------------
 * -------------
 */
