package midend.llvm.instr.phi;

import midend.llvm.instr.InstrType;
import midend.llvm.instr.Instruction;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.Map;

public class ParallelCopyInstr extends Instruction {
    private final ArrayList<IrValue> srcList;
    private final ArrayList<IrValue> dstList;

    public ParallelCopyInstr(IrBasicBlock irBasicBlock) {
        super(IrBaseType.VOID, InstrType.PCOPY, "parallel_copy");
        this.srcList = new ArrayList<>();
        this.dstList = new ArrayList<>();
        this.setParentBlock(irBasicBlock);
    }

    public void addCopy(IrValue src, IrValue dst) {
        srcList.add(src);
        dstList.add(dst);
    }

    public ArrayList<IrValue> getSrcList() {
        return srcList;
    }

    public ArrayList<IrValue> getDstList() {
        return dstList;
    }

    @Override
    public boolean defValue() {
        return false;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        return "parallel-copy-instr";
    }

    @Override
    public void toMips() {
        throw new RuntimeException("pcopy not delete!");
    }
}
