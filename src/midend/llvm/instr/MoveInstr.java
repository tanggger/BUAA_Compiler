package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.Map;

public class MoveInstr extends Instruction {
    public MoveInstr(IrValue srcValue, IrValue dstValue, IrBasicBlock irBasicBlock) {
        super(IrBaseType.VOID, InstrType.MOVE, "move");
        this.addUseValue(srcValue);
        this.addUseValue(dstValue);
        this.setParentBlock(irBasicBlock);
    }

    public IrValue getSrcValue() {
        return this.irUseValueList.get(0);
    }

    public IrValue getDstValue() {
        return this.irUseValueList.get(1);
    }

    public void setSrcValue(IrValue srcValue) {
        this.getSrcValue().deleteUser(this);
        this.irUseValueList.set(0, srcValue);
    }

    @Override
    public boolean defValue() {
        return false;
    }

    @Override
    public String getGvnHash() {
        return this.getSrcValue().getName();
    }

    @Override
    public String toString() {
        return "move " + this.getDstValue().getName() + ", " + this.getSrcValue().getName();
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        return toString();
    }

    @Override
    public void toMips() {
        super.toMips();

        IrValue srcValue = this.getSrcValue();
        IrValue dstValue = this.getDstValue();
        Register srcRegister = MipsBuilder.getValueToRegister(srcValue);
        Register dstRegister = MipsBuilder.getValueToRegister(dstValue);

        if (srcRegister != null && srcRegister.equals(dstRegister)) {
            return;
        }
        dstRegister = this.getRegisterOrK0(dstValue);
        this.loadValueToRegister(srcValue, dstRegister);
        this.saveResult(dstValue, dstRegister);
    }
}
