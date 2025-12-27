package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsBranch;
import backend.mips.assembly.MipsJump;
import midend.llvm.type.IrBaseType;
import midend.llvm.use.IrUse;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.Map;

public class BranchInstr extends Instruction {
    public BranchInstr(IrValue cond, IrBasicBlock trueBlock, IrBasicBlock falseBlock, String name) {
        super(IrBaseType.VOID, InstrType.BRANCH, name);
        addUseValue(cond);
        addUseValue(trueBlock);
        addUseValue(falseBlock);
    }

    public IrValue getCondition() {
        return getUseValue(0);
    }

    public IrBasicBlock getTrueBlock() {
        return (IrBasicBlock) getUseValue(1);
    }

    public IrBasicBlock getFalseBlock() {
        return (IrBasicBlock) getUseValue(2);
    }

    public void setTrueBlock(IrBasicBlock trueBlock) {
        this.getTrueBlock().deleteUser(this);
        this.irUseValueList.set(1, trueBlock);
        trueBlock.addUse(new IrUse(this, trueBlock));
    }

    public void setFalseBlock(IrBasicBlock falseBlock) {
        this.getFalseBlock().deleteUser(this);
        this.irUseValueList.set(2, falseBlock);
        falseBlock.addUse(new IrUse(this, falseBlock));
    }

    @Override
    public boolean defValue() {
        return false;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        IrValue cond = getCondition();
        String condName = nameMap.getOrDefault(cond, cond.getName());

        String trueLabel = nameMap.getOrDefault(getTrueBlock(), "?");
        String falseLabel = nameMap.getOrDefault(getFalseBlock(), "?");

        return "br i1 " + condName + ", label %" + trueLabel +
                ", label %" + falseLabel;
    }

    @Override
    public void toMips() {
        super.toMips();

        IrValue cond = this.getCondition();
        Register condRegister = this.getRegisterOrK0(cond);
        this.loadValueToRegister(cond, condRegister);

        new MipsBranch(MipsBranch.BranchType.BNE, condRegister, Register.ZERO, this.getTrueBlock().getName());
        new MipsJump(MipsJump.JumpType.J, this.getFalseBlock().getName());
    }
}


