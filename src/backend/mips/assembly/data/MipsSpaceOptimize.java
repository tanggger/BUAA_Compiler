package backend.mips.assembly.data;

import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.type.IrBaseType;

import java.util.ArrayList;
import java.util.StringJoiner;

public class MipsSpaceOptimize extends MipsDataAssembly {
    private final String name;
    private final int size;
    private final ArrayList<IrConstant> valueList;

    public MipsSpaceOptimize(String name, int size, ArrayList<IrConstant> valueList) {
        this.name = name;
        this.size = size;
        this.valueList = valueList;
        for (int count = this.valueList.size(); count < this.size; count++) {
            this.valueList.add(new IrConstantInt(IrBaseType.INT32, 0));
        }
    }

    private int getNotZeroIndex() {
        int index = -1;
        for (int i = 0; i < this.valueList.size(); i++) {
            if (((IrConstantInt) valueList.get(i)).getValue() != 0) {
                index = i;
            }
        }
        return index;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(this.name).append(":");

        int index = this.getNotZeroIndex();
        if (index >= 0) {
            sb.append("\t.word ");
            StringJoiner joiner = new StringJoiner(", ");
            for (int i = 0; i <= index; i++) {
                joiner.add(this.valueList.get(i).getName());
            }
            sb.append(joiner);
            sb.append("\n\t");
        }
        sb.append("\t.space ");
        sb.append(4 * (this.size - index - 1));

        return sb.toString();
    }
}
