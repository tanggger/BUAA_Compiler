package midend.llvm.instr;

import backend.mips.Register;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.Map;

public class ExtendInstr extends Instruction {
    private final IrType fromType;

    public ExtendInstr(IrValue value, IrType toType, String name) {
        super(toType, InstrType.EXTEND, name);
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

        return resultName + " = zext " + fromType.toString() + " " +
                valueName + " to " + type.toString();
    }

    @Override
    public void toMips() {
        super.toMips();

        IrValue originValue = getValue();
        Register reg = getRegisterOrK0(this);
        loadValueToRegister(originValue, reg);
        saveResult(this, reg);
    }
}
