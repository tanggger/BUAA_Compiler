package midend.llvm.type;

public class IrArrayType extends IrType {
    private final int length;
    private final IrType elementType;

    public IrArrayType(int length, IrType elementType) {
        this.length = length;
        this.elementType = elementType;
    }

    public int getLength() {
        return length;
    }

    public IrType getElementType() {
        return elementType;
    }

    @Override
    public int getSize() {
        return length * elementType.getSize();
    }

    @Override
    public boolean isArrayType() {
        return true;
    }

    @Override
    public String toString() {
        return "[" + length + " x " + elementType.toString() + "]";
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof IrArrayType other)) return false;
        return length == other.length && elementType.equals(other.elementType);
    }

    @Override
    public int hashCode() {
        return length * 31 + elementType.hashCode();
    }
}
