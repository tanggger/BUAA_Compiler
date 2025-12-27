package midend.llvm.instr;

import backend.mips.assembly.MipsJump;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.Map;

public class JumpInstr extends Instruction {
    public JumpInstr(IrBasicBlock target, String name) {
        super(IrBaseType.VOID, InstrType.JUMP, name);
        addUseValue(target);
    }

    public JumpInstr(IrBasicBlock targetBlock, IrBasicBlock createBlock, String name) {
        super(IrBaseType.VOID, InstrType.JUMP, name);
        this.addUseValue(targetBlock);
        this.setParentBlock(createBlock);
    }

    public IrBasicBlock getTarget() {
        return (IrBasicBlock) getUseValue(0);
    }

    public void setTarget(IrBasicBlock target) {
        this.getTarget().deleteUser(this);
        this.irUseValueList.clear();
        this.addUseValue(target);
    }

    @Override
    public boolean defValue() {
        return false;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        String targetLabel = nameMap.getOrDefault(getTarget(), "?");
        return "br label %" + targetLabel;
    }

    @Override
    public void toMips() {
        super.toMips();

        new MipsJump(MipsJump.JumpType.J, this.getTarget().getName());
    }
}
