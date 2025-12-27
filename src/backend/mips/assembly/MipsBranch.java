package backend.mips.assembly;

import backend.mips.Register;

public class MipsBranch extends MipsAssembly {
    @SuppressWarnings("SpellCheckingInspection")
    public enum BranchType {
        BEQ, BNE, BGTZ, BLEZ, BGEZ, BLTZ
    }

    private final BranchType branchType;
    private final Register rs;
    private final Register rt;
    private final String label;

    public MipsBranch(BranchType branchType, Register rs, Register rt, String label) {
        super(MipsType.BRANCH);
        this.branchType = branchType;
        this.rs = rs;
        this.rt = rt;
        this.label = label;
    }

    public MipsBranch(BranchType branchType, Register rs, String label) {
        super(MipsType.BRANCH);
        this.branchType = branchType;
        this.rs = rs;
        this.rt = null;
        this.label = label;
    }

    @Override
    public String toString() {
        return switch (this.branchType) {
            case BEQ, BNE ->
                branchType.toString().toLowerCase() + " " + rs + " " + rt + " " + label;
            default ->
                branchType.toString().toLowerCase() + " " + rs + " " + label;
        };
    }
}
