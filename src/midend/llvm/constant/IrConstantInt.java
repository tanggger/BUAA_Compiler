package midend.llvm.constant;

import midend.llvm.type.IrType;

public class IrConstantInt extends IrConstant {
    private final int value;
    public IrConstantInt(IrType type, int value) {
        super(type, String.valueOf(value));
        this.value = value;
    }

    public int getValue() {
        return value;
    }

    @Override
    public boolean isZero() {
        return value == 0;
    }

    @Override
    public String toString() {
        return String.valueOf(value);
    }

    public String toStringWithType() {
        return type.toString() + " " + value;
    }
}
