package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class GepInstr extends Instruction {
    private final IrType sourceElementType;

    public GepInstr(IrValue basePtr, List<IrValue> indices, String name) {
        super(calculateResultType(basePtr, indices), InstrType.GEP, name);
        this.sourceElementType = ((IrPointerType) basePtr.getType()).getTargetType();
        addUseValue(basePtr);
        for (IrValue index : indices) {
            addUseValue(index);
        }
    }

    private static IrType calculateResultType(IrValue basePtr, List<IrValue> indices) {
        IrType currentType = basePtr.getType();

        if (currentType instanceof IrPointerType) {
            currentType = ((IrPointerType) currentType).getTargetType();
        } else {
            throw new RuntimeException("GEP base must be a pointer");
        }
        for (int i = 1; i < indices.size(); i++) {
            if (currentType instanceof IrArrayType) {
                currentType = ((IrArrayType) currentType).getElementType();
            } else {
                throw new RuntimeException("Cannot index into non-array type");
            }
        }
        return new IrPointerType(currentType);
    }

    public IrValue getBasePointer() {
        return getUseValue(0);
    }

    public IrValue getOffset() {
        return getUseValue(getUseValueCount() - 1);
    }

    public List<IrValue> getIndices() {
        List<IrValue> indices = new ArrayList<>();
        for (int i = 1; i < getUseValueCount(); i++) {
            indices.add(getUseValue(i));
        }
        return indices;
    }

    @Override
    public String getGvnHash() {
        return getHashForValue(this.getBasePointer()) + " " + getHashForValue(this.getOffset());
    }

    @Override
    public boolean defValue() {
        return true;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        StringBuilder sb = new StringBuilder();
        String resultName = nameMap.getOrDefault(this, "%?");
        sb.append(resultName).append(" = getelementptr inbounds ");

        sb.append(sourceElementType.toString()).append(", ");

        IrValue basePtr = getBasePointer();
        String baseName = nameMap.getOrDefault(basePtr, basePtr.getName());
        sb.append(basePtr.getType().toString()).append(" ").append(baseName);

        List<IrValue> indices = getIndices();
        for (IrValue index : indices) {
            sb.append(", ");
            String indexName = nameMap.getOrDefault(index, index.getName());
            sb.append(index.getType().toString()).append(" ").append(indexName);
        }
        return sb.toString();
    }

    @Override
    public void toMips() {
        super.toMips();

        IrValue pValue = this.getBasePointer();
        IrValue offValue = this.getOffset();

        Register pointerReg = this.getRegisterOrK0(pValue);
        Register offsetReg = this.getRegisterOrK1(offValue);
        Register targetReg = this.getRegisterOrK1(this);

        this.loadValueToRegister(pValue, pointerReg);
        if (offValue instanceof IrConstantInt irConstantInt) {
            int offset = irConstantInt.getValue() << 2;
            if (offset >= -32768 && offset <= 32767) {
                new MipsAlu(MipsAlu.AluType.ADDIU, targetReg, pointerReg, offset);
            } else {
                this.loadValueToRegister(new IrConstantInt(IrBaseType.INT32, offset), Register.K1);
                new MipsAlu(MipsAlu.AluType.ADDU, targetReg, pointerReg, Register.K1);
            }
        } else {
            this.loadValueToRegister(offValue, offsetReg);
            new MipsAlu(MipsAlu.AluType.SLL, targetReg, offsetReg, 2);
            new MipsAlu(MipsAlu.AluType.ADDU, targetReg, pointerReg, targetReg);
        }
        this.saveResult(this, targetReg);
    }
}
