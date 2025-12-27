package midend.llvm.type;

import java.util.HashMap;
import java.util.Map;

public class IrPointerType extends IrType {
    private static final Map<IrType, IrPointerType> cache = new HashMap<>();

    private final IrType targetType;

    public IrPointerType(IrType targetType) {
        this.targetType = targetType;
    }

    public static IrPointerType get(IrType targetType) {
        return cache.computeIfAbsent(targetType, IrPointerType::new);
    }

    public IrType getTargetType() {
        return targetType;
    }

    @Override
    public int getSize() {
        return 4;
    }

    @Override
    public boolean isPointType() {
        return true;
    }

    public IrType dereference() {
        return targetType;
    }

    @Override
    public String toString() {
        return targetType.toString() + "*";
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof IrPointerType other)) {
            return false;
        }
        return targetType.equals(other.targetType);
    }

    @Override
    public int hashCode() {
        return targetType.hashCode() * 31 + 1;
    }
}
