package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.MipsBuilder;
import backend.mips.assembly.MipsBranch;
import backend.mips.assembly.MipsJump;
import midend.llvm.constant.IrConstantInt;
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
        if (MipsBuilder.isOptimized()) {
            emitOptimizedBranch(cond);
            return;
        }
        Register condRegister = this.getRegisterOrK0(cond);
        this.loadValueToRegister(cond, condRegister);

        new MipsBranch(MipsBranch.BranchType.BNE, condRegister, Register.ZERO, this.getTrueBlock().getName());
        new MipsJump(MipsJump.JumpType.J, this.getFalseBlock().getName());
    }

    boolean canFuse(CompareInstr compare) {
        if (getCondition() != compare || compare.getParentBlock() != parentBlock
                || compare.getUseList().size() != 1 || compare.getUseList().get(0).getUser() != this) {
            return false;
        }
        var instructions = parentBlock.getInstructions();
        int index = instructions.indexOf(this);
        if (index < 1 || instructions.get(index - 1) != compare) return false;
        return compare.getCond() == CompareInstr.IcmpCond.EQ || compare.getCond() == CompareInstr.IcmpCond.NE
                || compare.getOp2() instanceof IrConstantInt constant && constant.getValue() == 0;
    }

    private void emitOptimizedBranch(IrValue condition) {
        var blocks = parentBlock.getParentFunction().getBasicBlocks();
        int index = blocks.indexOf(parentBlock);
        IrBasicBlock next = index + 1 < blocks.size() ? blocks.get(index + 1) : null;
        boolean branchOnTrue = next != getTrueBlock();
        IrBasicBlock target = branchOnTrue ? getTrueBlock() : getFalseBlock();
        IrBasicBlock other = branchOnTrue ? getFalseBlock() : getTrueBlock();

        if (condition instanceof CompareInstr compare && canFuse(compare)) {
            Register left = loadBranchOperand(compare.getOp1(), Register.K0);
            Register right = loadBranchOperand(compare.getOp2(), Register.K1);
            MipsBranch.BranchType type = switch (compare.getCond()) {
                case EQ -> branchOnTrue ? MipsBranch.BranchType.BEQ : MipsBranch.BranchType.BNE;
                case NE -> branchOnTrue ? MipsBranch.BranchType.BNE : MipsBranch.BranchType.BEQ;
                case SGT -> branchOnTrue ? MipsBranch.BranchType.BGTZ : MipsBranch.BranchType.BLEZ;
                case SGE -> branchOnTrue ? MipsBranch.BranchType.BGEZ : MipsBranch.BranchType.BLTZ;
                case SLT -> branchOnTrue ? MipsBranch.BranchType.BLTZ : MipsBranch.BranchType.BGEZ;
                case SLE -> branchOnTrue ? MipsBranch.BranchType.BLEZ : MipsBranch.BranchType.BGTZ;
            };
            if (type == MipsBranch.BranchType.BEQ || type == MipsBranch.BranchType.BNE) {
                new MipsBranch(type, left, right, target.getName());
            } else {
                new MipsBranch(type, left, target.getName());
            }
        } else {
            Register register = getRegisterOrK0(condition);
            loadValueToRegister(condition, register);
            new MipsBranch(branchOnTrue ? MipsBranch.BranchType.BNE : MipsBranch.BranchType.BEQ,
                    register, Register.ZERO, target.getName());
        }
        if (other != next) new MipsJump(MipsJump.JumpType.J, other.getName());
    }

    private Register loadBranchOperand(IrValue value, Register temporary) {
        if (value instanceof IrConstantInt constant && constant.getValue() == 0) return Register.ZERO;
        Register register = getRegisterForValue(value);
        if (register == null) register = temporary;
        loadValueToRegister(value, register);
        return register;
    }
}


