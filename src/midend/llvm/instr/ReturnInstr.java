package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsJump;
import backend.mips.assembly.MipsLsu;
import backend.mips.assembly.fake.MarsMove;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

import java.util.Map;

public class ReturnInstr extends Instruction {
    private final boolean hasReturnValue;

    public ReturnInstr() {
        super(IrBaseType.VOID, InstrType.RETURN, null);
        this.hasReturnValue = false;
    }

    public ReturnInstr(IrValue returnValue) {
        super(IrBaseType.VOID, InstrType.RETURN, null);
        this.hasReturnValue = true;
        addUseValue(returnValue);
    }

    public boolean hasReturnValue() {
        return hasReturnValue;
    }

    public IrValue getReturnValue() {
        return getUseValue(0);
    }

    @Override
    public boolean defValue() {
        return false;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        if (!hasReturnValue) {
            return "ret void";
        }

        IrValue retVal = getReturnValue();
        String retName = nameMap.getOrDefault(retVal, retVal.getName());
        return "ret " + retVal.getType().toString() + " " + retName;
    }

    @Override
    public void toMips() {
        super.toMips();

        if (hasReturnValue) {
            IrValue returnValue = getReturnValue();
            Register returnReg = MipsBuilder.getValueToRegister(returnValue);
            if (returnReg != null) {
                new MarsMove(Register.V0, returnReg);
            } else {
                loadValueToRegister(returnValue, Register.V0);
            }
        }

        new MipsJump(MipsJump.JumpType.JR, Register.RA);
    }
}
