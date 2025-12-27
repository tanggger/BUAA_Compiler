package midend.llvm.value;

import backend.mips.assembly.data.MipsSpace;
import backend.mips.assembly.data.MipsSpaceOptimize;
import backend.mips.assembly.data.MipsWord;
import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantArray;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.Instruction;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;

import java.util.ArrayList;
import java.util.List;

public class IrGlobalValue extends IrValue {
    private IrConstant initValue;
    private boolean isConst;
    private boolean isInternal;
    private IrType elementType;

    public IrGlobalValue(IrType type, String name, IrConstant initValue, boolean isConst) {
        super(IrPointerType.get(type), name);
        this.elementType = type;
        this.initValue = initValue;
        this.isConst = isConst;
        this.isInternal = false;
    }

    public IrConstant getInitValue() {
        return initValue;
    }

    public void setInitValue(IrConstant initValue) {
        this.initValue = initValue;
    }

    public boolean isConst() {
        return isConst;
    }

    public IrType getValueType() {
        return ((IrPointerType) type).getTargetType();
    }

    public boolean isInternal() {
        return isInternal;
    }

    public void setInternal(boolean isInternal) {
        this.isInternal = isInternal;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(name).append(" = ");
        if (isInternal) {
            sb.append("internal ");
        } else {
            sb.append("dso_local ");
        }
        sb.append(isConst ? "constant " : "global ");
        sb.append(elementType.toString()).append(" ");
        if (initValue != null) {
            sb.append(initValue.toString());
        } else {
            sb.append("zeroinitializer");
        }
        return sb.toString();
    }

    public void toMips() {
        String label = name.substring(1);

        if (elementType instanceof IrArrayType) {
            generateArrayData(label);
        } else if (elementType instanceof IrBaseType) {
            generateWordData(label);
        }
    }

    private void generateArrayData(String label) {
        IrArrayType arrayType = (IrArrayType) elementType;
        int elementCount = arrayType.getLength();
        int totalBytes = elementCount * 4;

        if (initValue == null || isZeroInitializer()) {
            new MipsSpace(label, totalBytes);
            return;
        }

        if (initValue instanceof IrConstantArray arrayConst) {
            ArrayList<IrConstant> elements = new ArrayList<>(arrayConst.getElements());
            new MipsSpaceOptimize(label, elementCount, elements);
        }
    }

    private void generateWordData(String label) {
        int initVal = 0;
        if (initValue instanceof IrConstantInt) {
            initVal = ((IrConstantInt) initValue).getValue();
        }
        new MipsWord(label, initVal);
    }

    private boolean isZeroInitializer() {
        if (initValue == null) {
            return true;
        }
        if (initValue instanceof IrConstantInt) {
            return ((IrConstantInt) initValue).getValue() == 0;
        }
        if (initValue instanceof IrConstantArray) {
            List<IrConstant> elements = ((IrConstantArray) initValue).getElements();
            for (IrConstant element : elements) {
                if (((IrConstantInt) element).getValue() != 0) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

}
