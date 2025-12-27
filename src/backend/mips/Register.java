package backend.mips;

import java.util.ArrayList;

public enum Register {
    ZERO("$zero"),

    V0("$v0"),
    V1("$v1"),

    A0("$a0"),
    A1("$a1"),
    A2("$a2"),
    A3("$a3"),

    T0("$t0"),
    T1("$t1"),
    T2("$t2"),
    T3("$t3"),
    T4("$t4"),
    T5("$t5"),
    T6("$t6"),
    T7("$t7"),

    S0("$s0"),
    S1("$s1"),
    S2("$s2"),
    S3("$s3"),
    S4("$s4"),
    S5("$s5"),
    S6("$s6"),
    S7("$s7"),

    T8("$t8"),
    T9("$t9"),

    K0("$k0"),
    K1("$k1"),

    GP("$gp"),
    SP("$sp"),
    FP("$fp"),
    RA("$ra");

    private final String registerName;

    Register(String registerName) {
        this.registerName = registerName;
    }

    public static Register get(int index) {
        return values()[index];
    }

    public static ArrayList<Register> getUsableRegisters() {
        ArrayList<Register> registers = new ArrayList<>();

        registers.add(T0);
        registers.add(T1);
        registers.add(T2);
        registers.add(T3);
        registers.add(T4);
        registers.add(T5);
        registers.add(T6);
        registers.add(T7);
        registers.add(T8);
        registers.add(T9);

        registers.add(S0);
        registers.add(S1);
        registers.add(S2);
        registers.add(S3);
        registers.add(S4);
        registers.add(S5);
        registers.add(S6);
        registers.add(S7);

        return registers;
    }

    @Override
    public String toString() {
        return this.registerName;
    }
}
