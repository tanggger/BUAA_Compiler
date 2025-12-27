package midend.llvm.instr;

public enum InstrType {
    ALLOCATE,
    STORE,
    LOAD,
    GEP,

    ALU,

    CMP,

    EXTEND,
    TRUNC,
    MOVE,

    BRANCH,
    JUMP,
    RETURN,

    CALL,

    PHI,
    PCOPY,
}
