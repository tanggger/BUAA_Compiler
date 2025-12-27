package midend.llvm.constant;

import midend.llvm.type.IrArrayType;

import java.util.ArrayList;
import java.util.List;

public class IrConstantArray extends IrConstant {
    private final List<IrConstant> elements;

    public IrConstantArray(IrArrayType arrayType, List<IrConstant> elements) {
        super(arrayType, "");
        this.elements = new ArrayList<>(elements);

        if (elements.size() != arrayType.getLength()) {
            throw new IllegalArgumentException(
                    "Array constant size mismatch: expected " + arrayType.getLength() +
                            ", got " + elements.size()
            );
        }
    }

    public static IrConstantArray getZeroInitializer(IrArrayType arrayType) {
        List<IrConstant> zeros = new ArrayList<>();
        for (int i = 0; i < arrayType.getLength(); i++) {
            zeros.add(new IrConstantInt(arrayType.getElementType(), 0));
        }
        return new IrConstantArray(arrayType, zeros);
    }

    public List<IrConstant> getElements() {
        return elements;
    }

    @Override
    public boolean isZero() {
        for (IrConstant element : elements) {
            if (!element.isZero()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        if (isZero()) {
            return "zeroinitializer";
        }
        IrArrayType arrayType = (IrArrayType) type;
        StringBuilder sb = new StringBuilder();
        sb.append("[");

        for (int  i = 0; i < elements.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(arrayType.getElementType().toString());
            sb.append(" ");
            sb.append(elements.get(i).toString());
        }
        sb.append("]");
        return sb.toString();
    }
}
