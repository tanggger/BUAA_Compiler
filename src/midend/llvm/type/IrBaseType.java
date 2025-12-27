package midend.llvm.type;

public class IrBaseType extends IrType {
    public static final IrBaseType VOID = new IrBaseType("void", 0);
    public static final IrBaseType INT1 = new IrBaseType("i1", 1);
    public static final IrBaseType INT8 = new IrBaseType("i8", 1);
    public static final IrBaseType INT32 = new IrBaseType("i32", 4);


    private final String name;
    private final int size;

    private IrBaseType(String name, int size) {
        this.name = name;
        this.size = size;
    }

    @Override
    public int getSize() {
        return size;
    }

    @Override
    public boolean isVoidType() {
        return this == VOID;
    }

    @Override
    public boolean isInt32Type() {
        return this == INT32;
    }

    @Override
    public boolean isInt8Type() {
        return this == INT8;
    }

    @Override
    public boolean isInt1Type() {
        return this == INT1;
    }

    public boolean isIntegerType() {
        return this == INT1 || this == INT8 || this == INT32;
    }

    @Override
    public String toString() {
        return name;
    }
}
