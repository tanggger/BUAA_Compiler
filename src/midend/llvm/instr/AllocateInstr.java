package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsLsu;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.Map;

public class AllocateInstr extends Instruction {
    private final IrType allocatedType;

    public AllocateInstr(IrType allocatedType, String name) {
        super(IrPointerType.get(allocatedType), InstrType.ALLOCATE, name);
        this.allocatedType = allocatedType;
    }

    @Override
    public boolean defValue() {
        return true;
    }

    public IrType getAllocatedType() {
        return allocatedType;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        String resultName = nameMap.getOrDefault(this, "%?");
        return resultName + " = alloca " + allocatedType.toString();
    }

    @Override
    public void toMips() {
        super.toMips();

        if (this.allocatedType instanceof IrArrayType irArrayType) {
            MipsBuilder.allocateStack(4 * irArrayType.getLength());
        } else {
            MipsBuilder.allocateStack(4);
        }

        int pointerOffset = MipsBuilder.getCurrentStackOffset();
        Register register = MipsBuilder.getValueToRegister(this);
        if (register != null) {
            new MipsAlu(MipsAlu.AluType.ADDI, register, Register.SP, pointerOffset);
        } else {
            new MipsAlu(MipsAlu.AluType.ADDI, Register.K0, Register.SP, pointerOffset);
            int valueOffset = MipsBuilder.allocateStackForValue(this);
            new MipsLsu(MipsLsu.LsuType.SW, Register.K0, Register.SP, valueOffset);
        }
    }
}
