package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsLsu;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.Map;

public class LoadInstr extends Instruction {
    public LoadInstr(IrValue ptr, String name) {
        super(getLoadType(ptr), InstrType.LOAD, name);
        addUseValue(ptr);
    }

    private static IrType getLoadType(IrValue ptr) {
        if (ptr.getType().isPointType()) {
            return ((IrPointerType) ptr.getType()).getTargetType();
        }
        throw new IllegalArgumentException("Load instruction requires pointer type");
    }

    public IrValue getPointer() {
        return getUseValue(0);
    }

    @Override
    public boolean defValue() {
        return true;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        IrValue ptr = getPointer();
        String resultName = nameMap.getOrDefault(this, "%?");
        String ptrName = nameMap.getOrDefault(ptr, ptr.getName());

        return resultName + " = load " + type.toString() +
                ", " + ptr.getType().toString() + " " + ptrName;
    }

    @Override
    public void toMips() {
        super.toMips();

        IrValue pointer = getPointer();
        Register pReg = this.getRegisterOrK0(pointer);
        Register targetReg = this.getRegisterOrK0(this);

        this.loadValueToRegister(pointer, pReg);
        new MipsLsu(MipsLsu.LsuType.LW, targetReg, pReg, 0);
        if (MipsBuilder.getValueToRegister(this) == null) {
            int offset = MipsBuilder.allocateStackForValue(this);
            new MipsLsu(MipsLsu.LsuType.SW, targetReg, Register.SP, offset);
        }
    }
}
