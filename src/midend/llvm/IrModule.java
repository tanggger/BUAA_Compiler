package midend.llvm;

import backend.mips.Register;
import backend.mips.assembly.MipsAnnotation;
import backend.mips.assembly.MipsJump;
import backend.mips.assembly.MipsLabel;
import backend.mips.assembly.MipsSyscall;
import backend.mips.assembly.fake.MarsLi;
import midend.llvm.constant.IrConstantString;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;

import java.util.ArrayList;
import java.util.List;

public class IrModule {
    private List<IrGlobalValue> globalValueList;
    private List<IrFunction> functionList;
    private List<IrConstantString> constantStringList;

    public IrModule() {
        globalValueList = new ArrayList<>();
        functionList = new ArrayList<>();
        constantStringList = new ArrayList<>();
    }

    public void addGlobalValue(IrGlobalValue globalValue) {
        globalValueList.add(globalValue);
    }

    public void addFunction(IrFunction function) {
        functionList.add(function);
    }

    public void addConstantString(IrConstantString constantString) {
        constantStringList.add(constantString);
    }

    public List<IrFunction> getFunctionList() {
        return functionList;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();

        sb.append("declare i32 @getint()\n");
        sb.append("declare void @putint(i32)\n");
        sb.append("declare void @putch(i32)\n");
        sb.append("declare void @putstr(i8*)\n");
        sb.append("\n");

        if (!constantStringList.isEmpty()) {
            for (IrConstantString constantString : constantStringList) {
                sb.append(constantString.toString()).append("\n");
            }
            sb.append("\n");
        }

        if (!globalValueList.isEmpty()) {
            for (IrGlobalValue globalValue : globalValueList) {
                sb.append(globalValue.toString()).append("\n");
            }
            sb.append("\n");
        }

        for (IrFunction function : functionList) {
            sb.append(function.toString());
            if (!function.isBuiltIn()) {
                sb.append("\n");
            }
        }

        return sb.toString();
    }

    public void toMips() {
        generateDataSegment();
        generateTextSegment();
    }

    public void generateDataSegment() {
        for (IrGlobalValue globalValue : globalValueList) {
            globalValue.toMips();
        }
        for (IrConstantString constantString : constantStringList) {
            constantString.toMips();
        }
    }

    public IrFunction getMainFunction() {
        for (IrFunction function : functionList) {
            if (function.getName().equals("main")) {
                return function;
            }
        }
        throw new RuntimeException("no main function");
    }

    private void generateTextSegment() {
        new MipsAnnotation("jump to main");
        new MipsJump(MipsJump.JumpType.JAL, "main");
        new MipsJump(MipsJump.JumpType.J, "end");

        for (IrFunction function : functionList) {
            function.toMips();
        }

        new MipsLabel("end");
        new MarsLi(Register.V0, 10);
        new MipsSyscall();
    }

}
