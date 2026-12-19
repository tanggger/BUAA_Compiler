package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.MipsBuilder;
import backend.mips.assembly.MipsCompare;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

import java.util.Map;

public class CompareInstr extends Instruction {
    public enum IcmpCond {
        EQ("eq"),
        NE("ne"),
        SGT("sgt"),
        SGE("sge"),
        SLT("slt"),
        SLE("sle");

        private final String condName;

        IcmpCond(String condName) {
            this.condName = condName;
        }

        @Override
        public String toString() {
            return condName;
        }
    }

    private final IcmpCond cond;

    public CompareInstr(IcmpCond cond, IrValue op1, IrValue op2, String name) {
        super(IrBaseType.INT1, InstrType.CMP, name);
        this.cond = cond;
        addUseValue(op1);
        addUseValue(op2);
    }

    public IcmpCond getCond() {
        return cond;
    }

    public IrValue getOp1() {
        return getUseValue(0);
    }

    public IrValue getOp2() {
        return getUseValue(1);
    }

    @Override
    public String getGvnHash() {
        String op1 = getHashForValue(getOp1());
        String op2 = getHashForValue(getOp2());
        if (canChangeOrder()) {
            if (op1.compareTo(op2) > 0) {
                return op2 + " " + this.getCond() + " " + op1;
            }
        }
        return op1 + " " + this.getCond() + " " + op2;
    }

    private boolean canChangeOrder() {
        return switch (this.cond) {
            case EQ, NE -> true;
            default -> false;
        };
    }

    @Override
    public boolean defValue() {
        return true;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        String resultName = nameMap.getOrDefault(this, "%?");
        IrValue op1 = getOp1();
        IrValue op2 = getOp2();

        String op1Name = nameMap.getOrDefault(op1, op1.getName());
        String op2Name = nameMap.getOrDefault(op2, op2.getName());

        return resultName + " = icmp " + cond.toString() + " " +
                op1.getType().toString() + " " + op1Name + ", " + op2Name;
    }

    @Override
    public void toMips() {
        super.toMips();
        if (MipsBuilder.isOptimized() && getUseList().size() == 1
                && getUseList().get(0).getUser() instanceof BranchInstr branch
                && branch.canFuse(this)) {
            return;
        }

        IrValue valueL = this.getOp1();
        IrValue valueR = this.getOp2();

        Register regL = this.getRegisterOrK0(valueL);
        Register regR = this.getRegisterOrK1(valueR);
        Register regResult = this.getRegisterOrK0(this);

        this.loadValueToRegister(valueL, regL);

        if (valueR instanceof IrConstantInt irConstantR) {
            this.generateMipsCompareInstr(regL, irConstantR, regResult);
        } else {
            this.loadValueToRegister(valueR, regR);
            this.generateMipsCompareInstr(regL, regR, regResult);
        }
        this.saveResult(this, regResult);
    }

    private void generateMipsCompareInstr(Register regL, Register regR, Register result) {
        switch (this.cond) {
            case EQ -> new MipsCompare(MipsCompare.CompareType.SEQ, result, regL, regR);
            case NE -> new MipsCompare(MipsCompare.CompareType.SNE, result, regL, regR);
            case SGT -> new MipsCompare(MipsCompare.CompareType.SGT, result, regL, regR);
            case SGE -> new MipsCompare(MipsCompare.CompareType.SGE, result, regL, regR);
            case SLT -> new MipsCompare(MipsCompare.CompareType.SLT, result, regL, regR);
            case SLE -> new MipsCompare(MipsCompare.CompareType.SLE, result, regL, regR);
            default -> throw new RuntimeException("Illegal Compare Operate" + getCond().toString());
        }
    }

    private void generateMipsCompareInstr(Register regL, IrConstantInt irConstantInt, Register result) {
        int immediate = irConstantInt.getValue();
        if (immediate < -32768 || immediate > 32767) {
            this.loadValueToRegister(irConstantInt, Register.K1);
            this.generateMipsCompareInstr(regL, Register.K1, result);
            return;
        }
        switch (this.cond) {
            case EQ -> new MipsCompare(MipsCompare.CompareType.SEQ, result, regL, immediate);
            case NE -> new MipsCompare(MipsCompare.CompareType.SNE, result, regL, immediate);
            case SGT -> new MipsCompare(MipsCompare.CompareType.SGT, result, regL, immediate);
            case SGE -> new MipsCompare(MipsCompare.CompareType.SGE, result, regL, immediate);
            case SLT -> new MipsCompare(MipsCompare.CompareType.SLTI, result, regL, immediate);
            case SLE -> new MipsCompare(MipsCompare.CompareType.SLE, result, regL, immediate);
            default -> throw new RuntimeException("Illegal Compare Operate" + getCond().toString());
        }
    }
}
