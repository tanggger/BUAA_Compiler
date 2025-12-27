package optimize;

import midend.llvm.instr.Instruction;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.use.IrUse;
import midend.llvm.value.*;

import java.util.HashSet;
import java.util.List;

public class ActiveAnalysis extends Optimizer {
    @Override
    public void Optimize() {
        this.clearActiveInfo();
        this.analysisDefAndUse();       // 计算每一个基本块的 def 和 use 集合
        this.analysisInAndOut();        // 迭代出每一个基本块的 in 和 out 集合
    }

    private void clearActiveInfo() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock block : irFunction.getBasicBlocks()) {
                block.clearActiveInfo();
            }
        }
    }

    private void analysisDefAndUse() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock block : irFunction.getBasicBlocks()) {
                HashSet<IrValue> defSet = block.getDefValueSet();
                HashSet<IrValue> useSet = block.getUseValueSet();

                // Phi 会引用来自不同前驱块的值，这些值必须被视为在入口处是“活跃”
                for (Instruction instr : block.getInstructions()) {
                    if (instr instanceof PhiInstr phiInstr) {
                        for (IrValue useValue : phiInstr.getUseValueList()) {
                            if (this.isUseValue(useValue)) {
                                useSet.add(useValue);
                            }
                        }
                    }
                }

                for (Instruction instruction : block.getInstructions()) {
                    // 如果指令引用了一个值，且该值还没在这个块里被定义过
                    // 则这个值就是先 use 再 def 的，加入 use集合里面
                    for (IrValue useValue : instruction.getUseValueList()) {
                        if (!defSet.contains(useValue) && this.isUseValue(useValue)) {
                            useSet.add(useValue);
                        }
                    }
                    // 只要指令本身产生了一个值（有定义），就把它加入 Def 集合
                    if (!useSet.contains(instruction) || instruction.defValue()) {
                        defSet.add(instruction);
                    }
                }
            }
        }
    }

    private boolean isUseValue(IrValue useValue) {
        return useValue instanceof Instruction ||       // 中间变量
                useValue instanceof IrParameter ||      // 函数参数
                useValue instanceof IrGlobalValue;      // 全局变量
        // 常量不需要追踪，因为他们不需要寄存器存储，可以随时用立即数生成
    }

    private void analysisInAndOut() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            List<IrBasicBlock> blocks = irFunction.getBasicBlocks();
            boolean haveChange = true;

            while (haveChange) {
                haveChange = false;

                for (int i = blocks.size() - 1; i >= 0; i--) {
                    IrBasicBlock block = blocks.get(i);

                    // 计算 out
                    HashSet<IrValue> newOutValueSet = new HashSet<>();
                    for (IrBasicBlock nextBlock : block.getSuccessors()) {
                        newOutValueSet.addAll(nextBlock.getInValueSet());
                    }

                    // 计算 in
                    HashSet<IrValue> newInValueSet = new HashSet<>();
                    newInValueSet.addAll(newOutValueSet);
                    // 减去 def
                    newInValueSet.removeAll(block.getDefValueSet());
                    // 加上 use
                    newInValueSet.addAll(block.getUseValueSet());

                    HashSet<IrValue> oldInValueSet = block.getInValueSet();
                    HashSet<IrValue> oldOutValueSet = block.getOutValueSet();

                    // 检查是否发生变化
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
