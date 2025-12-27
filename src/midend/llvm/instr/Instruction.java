package midend.llvm.instr;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsAnnotation;
import backend.mips.assembly.MipsLsu;
import backend.mips.assembly.fake.MarsMove;
import midend.llvm.type.IrType;
import midend.llvm.use.IrUser;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.HashMap;
import java.util.Map;

public abstract class Instruction extends IrUser {
    protected IrBasicBlock parentBlock;
    private final InstrType instrType;
    private Map<IrValue, String> nameMap = new HashMap<>();

    public Instruction(IrType type, InstrType instrType, String name) {
        super(type, name);
        this.parentBlock = null;
        this.instrType = instrType;
    }

    public InstrType getInstrType() {
        return instrType;
    }

    public IrBasicBlock getParentBlock() {
        return parentBlock;
    }

    public void setParentBlock(IrBasicBlock parentBlock) {
        this.parentBlock = parentBlock;
    }

    public void setNameMap(Map<IrValue, String> nameMap) {
        this.nameMap = nameMap;
    }

    public boolean isTerminator() {
        return instrType == InstrType.BRANCH ||
                instrType == InstrType.JUMP ||
                instrType == InstrType.RETURN;
    }

    public void removeFromParent() {
        if (parentBlock != null) {
            parentBlock.removeInstruction(this);
            parentBlock = null;
        }
    }

    public abstract boolean defValue();

    public boolean isBlockOutValue(IrValue useValue) {
        return this.parentBlock.getOutValueSet().contains(useValue);
    }

    public void eraseFromParent() {
        removeAllValueUse();
        removeFromParent();
    }

    public String getGvnHash() {
        return null;
    }

    protected String getHashForValue(IrValue value) {
        if (value instanceof midend.llvm.constant.IrConstantInt constant) {
            return "const:" + constant.getValue();
        }
        return "val:" + System.identityHashCode(value);
    }

    public abstract String toIrString(Map<IrValue, String> nameMap);

    @Override
    public String toString() {
        return toIrString(nameMap);
    }

    @Override
    public void toMips() {
        new MipsAnnotation(this.toString());
    };

    protected void loadValueToRegister(IrValue value, Register targetReg) {
        MipsBuilder.loadValueToRegister(value, targetReg);
    }

    protected Register getRegisterForValue(IrValue value) {
        return MipsBuilder.getValueToRegister(value);
    }

    protected Register getRegisterOrK0(IrValue value) {
        Register register = MipsBuilder.getValueToRegister(value);
        return register != null ? register : Register.K0;
    }

    protected Register getRegisterOrK1(IrValue value) {
        Register register = MipsBuilder.getValueToRegister(value);
        return register != null ? register : Register.K1;
    }

    protected void saveResult(IrValue value, Register srcReg) {
        Register register = MipsBuilder.getValueToRegister(value);
        if (register == null) {
            int offset = MipsBuilder.allocateStackForValue(value);
            new MipsLsu(MipsLsu.LsuType.SW, srcReg, Register.SP, offset);
        } else {
            new MarsMove(register, srcReg);
        }
    }

}
