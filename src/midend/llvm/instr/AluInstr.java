package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.MipsBuilder;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsMdu;
import midend.llvm.value.IrValue;
import midend.llvm.constant.IrConstantInt;
import util.Setting;

import java.util.Map;

public class AluInstr extends Instruction {
    public enum AluOp {
        ADD("add"),
        SUB("sub"),
        AND("and"),
        OR("or"),
        MUL("mul"),
        SDIV("sdiv"),
        SREM("srem");

        private final String opName;

        AluOp(String opName) {
            this.opName = opName;
        }

        public boolean canChangeOrder() {
            return switch (this) {
                case ADD, AND, OR, MUL -> true;
                default -> false;
            };
        }

        @Override
        public String toString() {
            return opName;
        }
    }

    private final AluOp aluOp;

    public AluInstr(AluOp aluOp, IrValue op1, IrValue op2, String name) {
        super(op1.getType(), InstrType.ALU, name);
        this.aluOp = aluOp;
        addUseValue(op1);
        addUseValue(op2);
    }

    public AluOp getAluOp() {
        return aluOp;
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

        if (this.aluOp.canChangeOrder()) {
            if (op1.compareTo(op2) > 0) {
                return op2 + " " + this.aluOp + " " + op1;
            }
        }
        return op1 + " " + this.aluOp + " " + op2;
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

        return resultName + " = " + aluOp.toString() + " " +
                type.toString() + " " + op1Name + ", " + op2Name;
    }

    @Override
    public void toMips() {
        super.toMips();

        IrValue op1 = getOp1();
        IrValue op2 = getOp2();

        Register regL = this.getRegisterOrK0(op1);
        Register regR = this.getRegisterOrK1(op2);
        Register regResult = this.getRegisterOrK0(this);

        if (MipsBuilder.isOptimized() && emitImmediate(op1, op2, regResult)) {
            return;
        }

        if (Setting.FINE_TUNING && aluOp == AluOp.MUL) {
            int power = -1;
            IrValue targetOp = null;
            if (op2 instanceof IrConstantInt constInt) {
                int val = constInt.getValue();
                if (val > 0 && (val & (val - 1)) == 0) {
                    power = Integer.numberOfTrailingZeros(val);
                    targetOp = op1;
                }
            } else if (op1 instanceof IrConstantInt constInt) {
                int val = constInt.getValue();
                if (val > 0 && (val & (val - 1)) == 0) {
                    power = Integer.numberOfTrailingZeros(val);
                    targetOp = op2;
                }
            }

            if (power != -1) {
                Register regTarget = this.getRegisterOrK0(targetOp);
                this.loadValueToRegister(targetOp, regTarget);
                new MipsAlu(MipsAlu.AluType.SLL, regResult, regTarget, power);
                this.saveResult(this, regResult);
                return;
            }
        }

        if (Setting.FINE_TUNING && aluOp == AluOp.SDIV) {
            if (op2 instanceof IrConstantInt constInt) {
                int val = constInt.getValue();
                long magnitude = Math.abs((long) val);
                if (val == 1) {
                    this.loadValueToRegister(op1, regResult);
                    this.saveResult(this, regResult);
                    return;
                } else if (val == -1) {
                    this.loadValueToRegister(op1, regL);
                    new MipsAlu(MipsAlu.AluType.SUBU, regResult, Register.ZERO, regL);
                    this.saveResult(this, regResult);
                    return;
                } else if (magnitude > 0 && (magnitude & (magnitude - 1)) == 0) {
                    int power = Long.numberOfTrailingZeros(magnitude);
                    Register regTemp = Register.V1; // 使用 $v1 避开栈模式下的 $k0 冲突
                    this.loadValueToRegister(op1, regL);

                    // 原有冲突逻辑已注释
                    // new MipsAlu(MipsAlu.AluType.SRA, Register.K0, regL, 31);
                    // new MipsAlu(MipsAlu.AluType.SRL, Register.K0, Register.K0, 32 - power);
                    // new MipsAlu(MipsAlu.AluType.ADDU, Register.K0, regL, Register.K0);
                    // new MipsAlu(MipsAlu.AluType.SRA, regResult, Register.K0, power);

                    // 修正后的逻辑：使用 regTemp 存放符号修正量
                    new MipsAlu(MipsAlu.AluType.SRA, regTemp, regL, 31);
                    new MipsAlu(MipsAlu.AluType.SRL, regTemp, regTemp, 32 - power);
                    new MipsAlu(MipsAlu.AluType.ADDU, regTemp, regL, regTemp);
                    new MipsAlu(MipsAlu.AluType.SRA, regResult, regTemp, power);
                    if (val < 0) {
                        new MipsAlu(MipsAlu.AluType.SUBU, regResult, Register.ZERO, regResult);
                    }

                    this.saveResult(this, regResult);
                    return;
                } else if (val != 0) {
                    optimizeConstDiv(regL, regResult, op1, val);
                    return;
                }
            }
        }

        if (Setting.FINE_TUNING && aluOp == AluOp.SREM) {
            if (op2 instanceof IrConstantInt constInt) {
                int val = constInt.getValue();
                if (val == 1 || val == -1) {
                    new backend.mips.assembly.fake.MarsLi(regResult, 0);
                    this.saveResult(this, regResult);
                    return;
                } else {
                    optimizeConstRem(regL, regResult, op1, val);
                    return;
                }
            }
        }

        loadValueToRegister(op1, regL);
        loadValueToRegister(op2, regR);

        switch (aluOp) {
            case ADD:
                new MipsAlu(MipsAlu.AluType.ADDU, regResult, regL, regR);
                break;
            case SUB:
                new MipsAlu(MipsAlu.AluType.SUBU, regResult, regL, regR);
                break;
            case MUL:
                new MipsMdu(MipsMdu.MduType.MULT, regL, regR);
                new MipsMdu(MipsMdu.MduType.MFLO, regResult);
                break;
            case SDIV:
                new MipsMdu(MipsMdu.MduType.DIV, regL, regR);
                new MipsMdu(MipsMdu.MduType.MFLO, regResult);
                break;
            case SREM:
                new MipsMdu(MipsMdu.MduType.DIV, regL, regR);
                new MipsMdu(MipsMdu.MduType.MFHI, regResult);
                break;
            case AND:
                new MipsAlu(MipsAlu.AluType.AND, regResult, regL, regR);
                break;
            case OR:
                new MipsAlu(MipsAlu.AluType.OR, regResult, regL, regR);
                break;
            default:
                throw new RuntimeException("Unknown Alu Operation: " + aluOp.toString());
        }
        saveResult(this, regResult);
    }

    private boolean emitImmediate(IrValue left, IrValue right, Register result) {
        if (aluOp.canChangeOrder() && left instanceof IrConstantInt) {
            IrValue temporary = left;
            left = right;
            right = temporary;
        }
        if (!(right instanceof IrConstantInt constant)) {
            return false;
        }
        long immediate = constant.getValue();
        MipsAlu.AluType operation;
        switch (aluOp) {
            case ADD, SUB -> {
                if (aluOp == AluOp.SUB) immediate = -immediate;
                if (immediate < Short.MIN_VALUE || immediate > Short.MAX_VALUE) return false;
                operation = MipsAlu.AluType.ADDIU;
            }
            case AND, OR -> {
                if (immediate < 0 || immediate > 65535) return false;
                operation = aluOp == AluOp.AND ? MipsAlu.AluType.ANDI : MipsAlu.AluType.ORI;
            }
            default -> { return false; }
        }
        Register source = getRegisterOrK0(left);
        loadValueToRegister(left, source);
        new MipsAlu(operation, result, source, (int) immediate);
        saveResult(this, result);
        return true;
    }

    private void optimizeConstDiv(Register regL, Register regResult, IrValue op1, int val) {
        int d = val;
        int absD = Math.abs(d);
        optimize.MagicNumber magic = new optimize.MagicNumber(absD);

        this.loadValueToRegister(op1, regL);
        new backend.mips.assembly.fake.MarsLi(Register.K1, (int) magic.m);
        new MipsMdu(MipsMdu.MduType.MULT, regL, Register.K1);
        new MipsMdu(MipsMdu.MduType.MFHI, Register.K1);

        if (magic.a == 1) {
            new MipsAlu(MipsAlu.AluType.ADDU, Register.K1, Register.K1, regL);
        }
        if (magic.s > 0) {
            new MipsAlu(MipsAlu.AluType.SRA, Register.K1, Register.K1, magic.s);
        }
        new MipsAlu(MipsAlu.AluType.SRA, Register.K0, regL, 31);
        new MipsAlu(MipsAlu.AluType.SUBU, Register.K1, Register.K1, Register.K0);

        if (d < 0) {
            new MipsAlu(MipsAlu.AluType.SUBU, regResult, Register.ZERO, Register.K1);
        } else {
            new backend.mips.assembly.fake.MarsMove(regResult, Register.K1);
        }
        this.saveResult(this, regResult);
    }

    private void optimizeConstRem(Register regL, Register regResult, IrValue op1, int val) {
        int d = val;
        long magnitude = Math.abs((long) d);
        Register regQ = Register.K1;
        Register regTemp = Register.V1; // 使用 $v1 作为辅助临时寄存器，防止踩坏 regL ($k0)

        if (magnitude > 0 && (magnitude & (magnitude - 1)) == 0) {
            int power = Long.numberOfTrailingZeros(magnitude);
            this.loadValueToRegister(op1, regL);
            // new MipsAlu(MipsAlu.AluType.SRA, Register.K0, regL, 31);
            // new MipsAlu(MipsAlu.AluType.SRL, Register.K0, Register.K0, 32 - power);
            // new MipsAlu(MipsAlu.AluType.ADDU, Register.K0, regL, Register.K0);
            // new MipsAlu(MipsAlu.AluType.SRA, regQ, Register.K0, power);
            new MipsAlu(MipsAlu.AluType.SRA, regTemp, regL, 31);
            new MipsAlu(MipsAlu.AluType.SRL, regTemp, regTemp, 32 - power);
            new MipsAlu(MipsAlu.AluType.ADDU, regTemp, regL, regTemp);
            new MipsAlu(MipsAlu.AluType.SRA, regQ, regTemp, power);

            new MipsAlu(MipsAlu.AluType.SLL, regQ, regQ, power);
            new MipsAlu(MipsAlu.AluType.SUBU, regResult, regL, regQ);
        } else {
            optimizeConstDiv(regL, regQ, op1, d);
            this.loadValueToRegister(op1, regL);
            // new backend.mips.assembly.fake.MarsLi(Register.K0, d);
            // new MipsMdu(MipsMdu.MduType.MULT, regQ, Register.K0);
            // new MipsMdu(MipsMdu.MduType.MFLO, Register.K0);
            // new MipsAlu(MipsAlu.AluType.SUBU, regResult, regL, Register.K0);
            new backend.mips.assembly.fake.MarsLi(regTemp, d);
            new MipsMdu(MipsMdu.MduType.MULT, regQ, regTemp);
            new MipsMdu(MipsMdu.MduType.MFLO, regTemp);
            new MipsAlu(MipsAlu.AluType.SUBU, regResult, regL, regTemp);
        }
        this.saveResult(this, regResult);
    }
}
