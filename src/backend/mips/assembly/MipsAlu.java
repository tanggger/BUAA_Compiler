package backend.mips.assembly;

import backend.mips.MipsBuilder;
import backend.mips.Register;

public class MipsAlu extends MipsAssembly {
    @SuppressWarnings("SpellCheckingInspection")
    public enum AluType {
        ADD, SUB, ADDU, SUBU, AND, OR, NOR, XOR, SLT, SLTU,

        SLLV, SRAV, SRLV,

        ADDI, ADDIU, ANDI, ORI, XORI, SLTI, SLTIU,

        SLL, SRA, SRL
    }

    private final AluType aluType;
    private final Register rd;
    private final Register rs;
    private final Register rt;
    private final Integer immediate;

    public MipsAlu(AluType aluType, Register rd, Register rs, Register rt) {
        super(MipsType.ALU);
        this.aluType = aluType;
        this.rd = rd;
        this.rs = rs;
        this.rt = rt;
        this.immediate = null;
    }

    public MipsAlu(AluType aluType, Register rd, Register rs, int number) {
        super(MipsType.ALU);
        this.aluType = aluType;
        this.rd = rd;
        this.rs = rs;
        this.rt = null;
        this.immediate = number;
    }

    @Override
    public String toString() {
        return this.immediate == null ? aluType.toString().toLowerCase() + " " + rd + " " + rs + " " + rt
                : aluType.toString().toLowerCase() + " " + rd + " " + rs + " " + immediate;
    }

}
