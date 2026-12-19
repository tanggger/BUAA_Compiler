package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsJump;
import backend.mips.assembly.MipsLsu;
import backend.mips.assembly.MipsSyscall;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrParameter;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;

public class CallInstr extends Instruction {
    private final IrFunction calledFunction;

    public CallInstr(IrFunction calledFunction, List<IrValue> args, String name) {
        super(calledFunction.getReturnType(), InstrType.CALL, name);
        this.calledFunction = calledFunction;
        for (IrValue arg : args) {
            addUseValue(arg);
        }
    }

    public IrFunction getCalledFunction() {
        return calledFunction;
    }

    public List<IrValue> getArguments() {
        List<IrValue> arguments = new ArrayList<>();
        for (int i = 0; i < getUseValueCount(); i++) {
            arguments.add(getUseValue(i));
        }
        return arguments;
    }

    @Override
    public boolean defValue() {
        return !getCalledFunction().getReturnType().isVoidType();
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        StringBuilder sb = new StringBuilder();

        if (!type.isVoidType()) {
            String resultName = nameMap.getOrDefault(this, "%?");
            sb.append(resultName).append(" = ");
        }

        sb.append("call ").append(type.toString()).append(" ");

        sb.append("@").append(calledFunction.getName()).append("(");

        List<IrValue> arguments = getArguments();
        for (int i = 0; i < arguments.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            IrValue arg = arguments.get(i);
            if (arg instanceof IrConstantInt) {
                sb.append(arg.getType().toString()).append(" ").append(((IrConstantInt) arg).getValue());
            } else {
                String argName = nameMap.getOrDefault(arg, "%?");
                sb.append(arg.getType().toString()).append(" ").append(argName);
            }
        }
        sb.append(")");
        return sb.toString();
    }

    @Override
    public void toMips() {
        super.toMips();
        String funcName = calledFunction.getName();
        List<IrValue> arguments = this.getArguments();

        if (funcName.equals("putint") || funcName.equals("getint") ||
                funcName.equals("putch") || funcName.equals("putstr")) {

            if (arguments.size() > 0) {
                loadValueToRegister(arguments.get(0), Register.A0);
            }

            if (funcName.equals("putint")) {
                new MarsLi(Register.V0, 1);
                new MipsSyscall();
            } else if (funcName.equals("getint")) {
                new MarsLi(Register.V0, 5);
                new MipsSyscall();
                handleReturnValue();
            } else if (funcName.equals("putch")) {
                new MarsLi(Register.V0, 11);
                new MipsSyscall();
            } else if (funcName.equals("putstr")) {
                new MarsLi(Register.V0, 4);
                new MipsSyscall();
            }
        } else {
            int currentOffset = MipsBuilder.getCurrentStackOffset();
            List<Register> allocatedRegList = MipsBuilder.isOptimized()
                    ? getLiveRegisters(arguments) : MipsBuilder.getAllocatedRegister();
            saveCurrent(currentOffset, allocatedRegList);
            fillParams(arguments, currentOffset, allocatedRegList);
            currentOffset = currentOffset - 4 * allocatedRegList.size() - 8;
            new MipsAlu(MipsAlu.AluType.ADDIU, Register.SP, Register.SP, currentOffset);
            new MipsJump(MipsJump.JumpType.JAL, funcName);
            currentOffset = currentOffset + 4 * allocatedRegList.size() + 8;
            recoverCurrent(currentOffset, allocatedRegList);
            handleReturnValue();
        }
    }

    private List<Register> getLiveRegisters(List<IrValue> arguments) {
        Set<IrValue> live = new HashSet<>(parentBlock.getOutValueSet());
        List<Instruction> instructions = parentBlock.getInstructions();
        for (int i = instructions.size() - 1; i >= 0; i--) {
            Instruction instruction = instructions.get(i);
            if (instruction == this) break;
            if (instruction instanceof MoveInstr move) {
                live.remove(move.getDstValue());
                live.add(move.getSrcValue());
            } else {
                if (instruction.defValue()) live.remove(instruction);
                live.addAll(instruction.getUseValueList());
            }
        }
        live.remove(this);
        // 参数寄存器也可能在填充后续实参之前被覆盖。
        for (IrValue argument : arguments) {
            if (argument instanceof IrParameter) live.add(argument);
        }
        Set<Register> registers = new HashSet<>();
        for (IrValue value : live) {
            Register register = MipsBuilder.getValueToRegister(value);
            if (register != null) registers.add(register);
        }
        List<Register> result = new ArrayList<>(registers);
        result.sort(Enum::compareTo);
        return result;
    }

    private void saveCurrent(int currentOffset, List<Register> allocatedRegList) {
        int regNum = 0;
        for (Register reg : allocatedRegList) {
            regNum++;
            new MipsLsu(MipsLsu.LsuType.SW, reg, Register.SP, currentOffset - regNum * 4);
        }

        new MipsLsu(MipsLsu.LsuType.SW, Register.SP, Register.SP,
                currentOffset - regNum * 4 - 4);
        new MipsLsu(MipsLsu.LsuType.SW, Register.RA, Register.SP,
                currentOffset - regNum * 4 - 8);
    }

    private void recoverCurrent(int currentOffset, List<Register> allocatedRegList) {
        new MipsLsu(MipsLsu.LsuType.LW, Register.RA, Register.SP, 0);
        new MipsLsu(MipsLsu.LsuType.LW, Register.SP, Register.SP, 4);

        int regNum = 0;
        for (Register register : allocatedRegList) {
            regNum++;
            new MipsLsu(MipsLsu.LsuType.LW, register, Register.SP,
                    currentOffset - regNum * 4);
        }
    }

    private void fillParams(List<IrValue> paramList, int currentOffset,
            List<Register> allocatedRegisterList) {
        for (int i = 0; i < paramList.size(); i++) {
            IrValue param = paramList.get(i);
            if (i < 3) {
                Register paramRegister = Register.get(Register.A0.ordinal() + i + 1);
                if (param instanceof IrParameter) {
                    Register paraRegister = MipsBuilder.getValueToRegister(param);
                    if (allocatedRegisterList.contains(paraRegister)) {
                        new MipsLsu(MipsLsu.LsuType.LW, paramRegister, Register.SP,
                                currentOffset - 4 * allocatedRegisterList.indexOf(paraRegister) - 4);
                    } else {
                        this.loadValueToRegister(param, paramRegister);
                    }
                } else {
                    this.loadValueToRegister(param, paramRegister);
                }
            } else {
                Register tempRegister = Register.K0;
                if (param instanceof IrParameter) {
                    Register paraRegister = MipsBuilder.getValueToRegister(param);
                    if (allocatedRegisterList.contains(paraRegister)) {
                        new MipsLsu(MipsLsu.LsuType.LW, tempRegister, Register.SP,
                                currentOffset - 4 * allocatedRegisterList.indexOf(paraRegister) - 4);
                    } else {
                        this.loadValueToRegister(param, tempRegister);
                    }
                } else {
                    this.loadValueToRegister(param, tempRegister);
                }
                new MipsLsu(MipsLsu.LsuType.SW, tempRegister, Register.SP,
                        currentOffset - 4 * allocatedRegisterList.size() - 8 - 4 * i - 4);
            }
        }
    }

    private void handleReturnValue() {
        saveResult(this, Register.V0);
    }
}
