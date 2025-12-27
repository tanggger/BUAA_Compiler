package backend.mips;

import backend.mips.assembly.MipsAssembly;

import java.util.ArrayList;

public class MipsModule {
    private final ArrayList<MipsAssembly> dataSegment;
    private final ArrayList<MipsAssembly> textSegment;

    public  MipsModule() {
        this.dataSegment = new ArrayList<>();
        this.textSegment = new ArrayList<>();
    }

    public void addDataSegment(MipsAssembly assembly) {
        this.dataSegment.add(assembly);
    }

    public void addTextSegment(MipsAssembly assembly) {
        this.textSegment.add(assembly);
    }

    public ArrayList<MipsAssembly> getDataSegment() {
        return dataSegment;
    }

    public ArrayList<MipsAssembly> getTextSegment() {
        return textSegment;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();

        if (!dataSegment.isEmpty()) {
            sb.append(".data:\n");
            for (MipsAssembly assembly : dataSegment) {
                sb.append("\t").append(assembly).append("\n");
            }
            sb.append("\n");
        }

        sb.append(".text:\n");
        for (MipsAssembly assembly : textSegment) {
            if (!assembly.toString().endsWith(":")) {
                sb.append("\t").append(assembly).append("\n");
            } else {
                sb.append(assembly).append("\n");
            }
        }

        return sb.toString();
    }
}
