package midend.llvm.instr.phi;

import midend.llvm.instr.InstrType;
import midend.llvm.instr.Instruction;
import midend.llvm.type.IrType;
import midend.llvm.use.IrUse;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

public class PhiInstr extends Instruction {
    private final ArrayList<IrBasicBlock> prevBlockList;

    public PhiInstr(IrType irType, IrBasicBlock irBasicBlock, String name) {
        super(irType, InstrType.PHI, name);
        this.setParentBlock(irBasicBlock);

        if (irBasicBlock != null) {
            this.prevBlockList = new ArrayList<>(irBasicBlock.getPredecessors());
            for (int i = 0; i < this.prevBlockList.size(); i++) {
                this.addUseValue(null);
            }
        } else {
            this.prevBlockList = new ArrayList<>();
        }
    }

    public PhiInstr(IrType type, List<IrBasicBlock> blocks, List<IrValue> values, IrBasicBlock parent) {
        super(type, InstrType.PHI, "");
        this.setParentBlock(parent);
        this.prevBlockList = new ArrayList<>(blocks);
        for (IrValue value : values) {
            addUseValue(value);
        }
    }

    public void addIncoming(IrValue value, IrBasicBlock block) {
        this.prevBlockList.add(block);
        this.addUseValue(value);
    }

    public IrBasicBlock getIncomingBlock(int index) {
        return this.prevBlockList.get(index);
    }

    public List<IrBasicBlock> getPrevBlockList() {
        return this.prevBlockList;
    }

    public IrValue getValue(IrBasicBlock block) {
        int index = this.prevBlockList.indexOf(block);
        if (index == -1) {
            return null;
        }
        return this.getUseValue(index);
    }

    public void convertBlockToValue(IrValue irValue, IrBasicBlock beforeBlock) {
        int index = this.prevBlockList.indexOf(beforeBlock);
        this.irUseValueList.set(index, irValue);
        irValue.addUse(new IrUse(this, irValue));
    }

    public void removeBlock(IrBasicBlock irBasicBlock) {
        int index = this.prevBlockList.indexOf(irBasicBlock);
        if (index >= 0) {
            IrValue oldValue = this.getUseValue(index);
            this.irUseValueList.remove(index);
            this.prevBlockList.remove(index);
            if (oldValue != null) {
                oldValue.deleteUser(this);
            }
        }
    }

    public void replaceBlock(IrBasicBlock oldBlock, IrBasicBlock newBlock) {
        int index;
        if (this.prevBlockList.contains(newBlock)) {
            index = this.prevBlockList.indexOf(newBlock);
            this.prevBlockList.remove(index);
            this.irUseValueList.remove(index);
        }

        index = this.prevBlockList.indexOf(oldBlock);
        if (index >= 0) {
            this.prevBlockList.set(index, newBlock);
        }
    }

    @Override
    public boolean defValue() {
        return true;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        StringBuilder builder = new StringBuilder();

        String resultName = nameMap.getOrDefault(this, "%?");
        builder.append(resultName);
        builder.append(" = phi ");
        builder.append(this.type);

        StringJoiner joiner = new StringJoiner(", ");
        for (int i = 0; i < this.prevBlockList.size(); i++) {
            final StringBuilder blockBuilder = new StringBuilder();
            blockBuilder.append("[ ");
            IrValue value = this.getUseValue(i);
            String valueName = (value != null) ? nameMap.getOrDefault(value, value.getName()) : "undef";
            blockBuilder.append(valueName);
            blockBuilder.append(", %");
            blockBuilder.append(this.prevBlockList.get(i).getName());
            blockBuilder.append(" ]");
            joiner.add(blockBuilder);
        }
        builder.append(joiner);

        return builder.toString();
    }

    @Override
    public void toMips() {
        throw new RuntimeException("phi not delete!");
    }
}
