package optimize;

import midend.llvm.instr.BranchInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.JumpInstr;
import midend.llvm.instr.ReturnInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.HashSet;
import java.util.Iterator;

public class RemoveUnReachCode extends Optimizer {
    @Override
    public void Optimize() {
        this.removeUnlessJump();        // 删除基本块结尾跳转指令之后的指令
        this.removeUselessBlock();      // 删除从入口点无法到达的基本块
    }

    // 主要是防止中间代码生成和前面的优化在终结指令之后还有其他的指令
    // 这些指令永远无法执行
    private void removeUnlessJump() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                boolean hasJump = false;
                Iterator<Instruction> iterator = irBasicBlock.getInstructions().iterator();
                while (iterator.hasNext()) {
                    Instruction instruction = iterator.next();

                    //如果已经遇到了跳转/返回指令
                    if (hasJump) {
                        instruction.removeAllValueUse();
                        iterator.remove();
                    }

                    if (instruction instanceof JumpInstr || instruction instanceof BranchInstr
                    || instruction instanceof ReturnInstr) {
                        hasJump = true;
                    }
                }
            }
        }
    }

    private void removeUselessBlock() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            if (!irFunction.isBuiltIn()) {
                IrBasicBlock entryBlock = irFunction.getBasicBlocks().get(0);
                HashSet<IrBasicBlock> visited = new HashSet<>();
                this.dfsBlock(entryBlock, visited);
                irFunction.getBasicBlocks().removeIf(block -> !visited.contains(block));
            }
        }
    }

    private void dfsBlock(IrBasicBlock block, HashSet<IrBasicBlock> visited) {
        if (visited.contains(block)) {
            return;
        }

        visited.add(block);
        Instruction instruction = block.getLastInstruction();
        if (instruction instanceof JumpInstr jumpInstr) {
            IrBasicBlock targetBlock = jumpInstr.getTarget();
            this.dfsBlock(targetBlock, visited);
        } else if (instruction instanceof BranchInstr branchInstr) {
            IrBasicBlock trueBlock =  branchInstr.getTrueBlock();
            IrBasicBlock falseBlock = branchInstr.getFalseBlock();
            this.dfsBlock(trueBlock, visited);
            this.dfsBlock(falseBlock, visited);
        }
    }
}
