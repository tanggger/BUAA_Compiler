package backend.mips;

import backend.mips.assembly.MipsAssembly;
import backend.mips.assembly.MipsLsu;
import backend.mips.assembly.data.MipsDataAssembly;
import backend.mips.assembly.fake.MarsLa;
import backend.mips.assembly.fake.MarsLi;
import backend.mips.assembly.fake.MarsMove;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.constant.IrConstantString;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrParameter;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

public class MipsBuilder {
    private static MipsModule mipsModule;
    private static IrFunction currentFunction;
    private static HashMap<IrValue, Register> valueToRegisterMap;
    private static HashMap<IrValue, Integer> valueToStackMap;
    private static int currentStackOffset;
    private static boolean optimized;

    public static void setMipsModule(MipsModule module) {
        setMipsModule(module, false);
    }

    public static void setMipsModule(MipsModule module, boolean optimize) {
        mipsModule = module;
        optimized = optimize;
    }

    public static boolean isOptimized() {
        return optimized;
    }

    public static void addAssembly(MipsAssembly mipsAssembly) {
        if (mipsAssembly instanceof MipsDataAssembly) {
            mipsModule.addDataSegment(mipsAssembly);
        } else {
            mipsModule.addTextSegment(mipsAssembly);
        }
    }

    public static void setCurrentFunction(IrFunction function) {
        currentFunction = function;

        currentStackOffset = 0;
        valueToStackMap = new HashMap<>();
        valueToRegisterMap = function.getValueRegisterMap();
    }

    public static Register getValueToRegister(IrValue value) {
        return valueToRegisterMap.get(value);
    }

    public static void allocateRegisterForParam(IrParameter parameter, Register register) {
        valueToRegisterMap.put(parameter, register);
    }

    public static ArrayList<Register> getAllocatedRegister() {
        return new ArrayList<>(new HashSet<>(valueToRegisterMap.values()));
    }

    public static Integer getCurrentStackOffset() {
        return currentStackOffset;
    }

    public static Integer getStackOffset(IrValue value) {
        return valueToStackMap.get(value);
    }

    public static int allocateStack(int bytes) {
        currentStackOffset -= bytes;
        return currentStackOffset;
    }

    public static Integer allocateStackForValue(IrValue value) {
        Integer offset = valueToStackMap.get(value);
        if (offset == null) {
            offset = allocateStack(4);
            valueToStackMap.put(value, offset);
        }
        return offset;
    }

    public static void loadValueToRegister(IrValue value, Register targetReg) {
        if (value instanceof IrConstantInt constInt) {
            int immediate = constInt.getValue();
            new MarsLi(targetReg, immediate);
            return;
        }

        if (value instanceof IrGlobalValue globalValue) {
            String label = globalValue.getName().replace("@", "");
            new MarsLa(targetReg, label);
            return;
        }

        if (value instanceof IrConstantString constStr) {
            String label = constStr.getName().replace(".", "_").replace("@", "");
            new MarsLa(targetReg, label);
            return;
        }

        Register srcReg = valueToRegisterMap.get(value);
        if (srcReg != null) {
            if (!srcReg.equals(targetReg)) {
                new MarsMove(targetReg, srcReg);
            }
            return;
        }

        Integer offset = allocateStackForValue(value);
        new MipsLsu(MipsLsu.LsuType.LW, targetReg, Register.SP, offset);
    }
}
