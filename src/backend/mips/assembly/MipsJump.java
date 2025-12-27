package backend.mips.assembly;

import backend.mips.Register;

public class MipsJump extends MipsAssembly {
    public enum JumpType {
        J, JAL, JR
    }

    private final JumpType jumpType;
    private final String targetLable;
    private final Register rd;

    public MipsJump(JumpType jumpType, String targetLable) {
        super(MipsType.JUMP);
        this.jumpType = jumpType;
        this.targetLable = targetLable;
        this.rd = null;
    }

    public MipsJump(JumpType jumpType, Register rd) {
        super(MipsType.JUMP);
        this.jumpType = jumpType;
        this.targetLable = null;
        this.rd = rd;
    }

    public JumpType getJumpType() {
        return jumpType;
    }

    public String getTargetLabel() {
        return targetLable;
    }

    @Override
    public String toString() {
        if (this.jumpType == JumpType.JR) {
            return jumpType.toString().toLowerCase() + " " + rd;
        } else {
            return jumpType.toString().toLowerCase() + " " + targetLable;
        }
    }
}
