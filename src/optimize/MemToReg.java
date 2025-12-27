package optimize;

import midend.llvm.instr.AllocateInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.ArrayList;

public class MemToReg extends Optimizer {
    @Override
    public void Optimize() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            if (!irFunction.isBuiltIn()) {
                IrBasicBlock entryBlock = irFunction.getBasicBlocks().get(0);
                for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                    // 拷贝一份指令列表，防止在循环中修改列表导致 ConcurrentModificationException
                    ArrayList<Instruction> instrList = new ArrayList<>(irBasicBlock.getInstructions());
                    for (Instruction instr : instrList) {
                        // 这条指令是否是一个可以提升为寄存器的变量定义
                        if (this.isValueAllocate(instr)) {
                            // 创建一个 InsertPhi 对象来处理这个特定的 alloca 指令
                            InsertPhi insertPhi =
                                    new InsertPhi((AllocateInstr) instr, entryBlock);
                            insertPhi.addPhi();
                        }
                    }
                }
            }
        }
    }

    private boolean isValueAllocate(Instruction instr) {
        if (instr instanceof AllocateInstr allocateInstr) {
            IrType targetType = ((IrPointerType) allocateInstr.getType()).getTargetType();
            return !(targetType instanceof IrArrayType);
        }
        return false;
    }
}
