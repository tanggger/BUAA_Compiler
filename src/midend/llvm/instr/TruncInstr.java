package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.Map;

public class TruncInstr extends Instruction {
    private final IrType fromType;

    public TruncInstr(IrValue value, IrType toType, String name) {
        super(toType, InstrType.TRUNC, name);
        this.fromType = value.getType();
        addUseValue(value);
    }

    public IrValue getValue() {
        return getUseValue(0);
    }

    public IrType getFromType() {
        return fromType;
    }

    public IrType getToType() {
        return type;
    }

    @Override
    public boolean defValue() {
        return true;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        String resultName = nameMap.getOrDefault(this, "%?");
        IrValue value = getValue();
        String valueName = nameMap.getOrDefault(value, value.getName());

        return resultName + " = trunc " + fromType.toString() + " " +
                valueName + " to " + type.toString();
    }

    @Override
    public void toMips() {
        super.toMips();

        IrValue originValue = getValue();
        Register valueReg = getRegisterOrK0(originValue);
        loadValueToRegister(originValue, valueReg);

        if (type.isInt1Type()) {
            new MipsAlu(MipsAlu.AluType.ANDI, valueReg, valueReg, 0x1);
        } else {
            new MipsAlu(MipsAlu.AluType.ANDI, valueReg, valueReg, 0xff);
        }
        saveResult(this, valueReg);
    }
}
