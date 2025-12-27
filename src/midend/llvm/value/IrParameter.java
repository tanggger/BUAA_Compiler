package midend.llvm.value;

import midend.llvm.type.IrFunctionType;
import midend.llvm.type.IrType;

public class IrParameter extends IrValue {
    private IrFunction parentFunction;
    private int index;

    public IrParameter(IrType type, String name, int index) {
        super(type, name);
        this.parentFunction = null;
        this.index = index;
    }

    public IrFunction getParentFunction() {
        return parentFunction;
    }

    public void setParentFunction(IrFunction parentFunction) {
        this.parentFunction = parentFunction;
        if (parentFunction != null) {
            this.index = parentFunction.getParameters().indexOf(this);
        }
    }

    public int getIndex() {
        return index;
    }

    public boolean isArrayParam() {
        return type.isPointType();
    }

    @Override
    public String toString() {
        return type.toString() + " " + name;
    }
}
