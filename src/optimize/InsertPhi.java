package optimize;

import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.AllocateInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.LoadInstr;
import midend.llvm.instr.StoreInstr;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.use.IrUse;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Stack;

public class InsertPhi {
    private final AllocateInstr allocateInstr;
    private final IrBasicBlock entryBlock;
    private final HashSet<Instruction> defineInstrs;
    private final HashSet<Instruction> useInstrs;
    private final ArrayList<IrBasicBlock> defineBlocks;         // 哪些基本块包含对该变量的 define 操作
    private final ArrayList<IrBasicBlock> useBlocks;            // 哪些基本块包含对该变量的 use 操作
    private Stack<IrValue> valueStack;

    public InsertPhi(AllocateInstr allocateInstr, IrBasicBlock entryBlock) {
        this.allocateInstr = allocateInstr;
        this.entryBlock = entryBlock;
        this.defineInstrs = new HashSet<>();
        this.useInstrs = new HashSet<>();
        this.defineBlocks = new ArrayList<>();
        this.useBlocks = new ArrayList<>();
        this.valueStack = new Stack<>();
    }

    public void addPhi() {
        this.buildDefineUseRelationship();
        this.insertPhiToBlock();
        this.convertLoadStore(this.entryBlock);
    }

    // 找出所有操作过这个内存地址的 load 指令和 store 指令
    private void buildDefineUseRelationship() {
        for (IrUse irUse : this.allocateInstr.getUseList()) {
            Instruction userInstruction = (Instruction) irUse.getUser();
            if (userInstruction instanceof LoadInstr) {
                this.addUseInstr(userInstruction);
            } else if (userInstruction instanceof StoreInstr) {
                this.addDefineInstr(userInstruction);
            }
        }
    }

    private void addUseInstr(Instruction userInstruction) {
        this.useInstrs.add(userInstruction);
        if (!this.useBlocks.contains(userInstruction.getParentBlock())) {
            this.useBlocks.add(userInstruction.getParentBlock());
        }
    }

    private void addDefineInstr(Instruction userInstruction) {
        this.defineInstrs.add(userInstruction);
        if (!this.defineBlocks.contains(userInstruction.getParentBlock())) {
            this.defineBlocks.add(userInstruction.getParentBlock());
        }
    }

    private void insertPhiToBlock() {
        HashSet<IrBasicBlock> addedPhiBlocks = new HashSet<>();

        Stack<IrBasicBlock> defineBlockStack = new Stack<>();
        for (IrBasicBlock block : this.defineBlocks) {
            defineBlockStack.push(block);
        }

        while (!defineBlockStack.isEmpty()) {
            IrBasicBlock defineBlock = defineBlockStack.pop();
            for (IrBasicBlock frontierBlock : defineBlock.getDominateFrontiers()) {
                if (!addedPhiBlocks.contains(frontierBlock)) {
                    // 在支配边界插入 Phi，因为这里由于控制流汇合，变量版本变得不确定
                    this.insertPhiInstr(frontierBlock);
                    addedPhiBlocks.add(frontierBlock);

                    // 如果这个边界块原本不是赋值块，现在它因为有了 Phi 成了赋值块
                    // 将它入栈，开启下一轮迭代
                    if (!this.defineBlocks.contains(frontierBlock)) {
                        defineBlockStack.push(frontierBlock);
                    }
                }
            }
        }
    }

    private void insertPhiInstr(IrBasicBlock block) {
        PhiInstr phiInstr = new PhiInstr(this.allocateInstr.getAllocatedType(), block, "");
        block.insertInstruction(0, phiInstr);
        this.useInstrs.add(phiInstr);
        this.defineInstrs.add(phiInstr);
    }

    private void convertLoadStore(IrBasicBlock renameBlock) {
        final Stack<IrValue> stackCopy = (Stack<IrValue>) this.valueStack.clone();
        this.removeBlockLoadStore(renameBlock);
        this.convertPhiValue(renameBlock);
        for (IrBasicBlock dominateBlock : renameBlock.getDirectDominateBlocks()) {
            this.convertLoadStore(dominateBlock);
        }
        this.valueStack = stackCopy;
    }

    private void removeBlockLoadStore(IrBasicBlock visitBlock) {
        Iterator<Instruction> iterator = visitBlock.getInstructions().iterator();
        while (iterator.hasNext()) {
            Instruction instruction = iterator.next();

            if (instruction instanceof StoreInstr storeInstr && this.defineInstrs.contains(storeInstr)) {
                this.valueStack.push(storeInstr.getValue());
                iterator.remove();
            } else if (!(instruction instanceof PhiInstr) && this.useInstrs.contains(instruction)) {
                instruction.modifyAllUsersToNewValue(this.peekValueStack());
                iterator.remove();
            } else if (instruction instanceof PhiInstr && this.defineInstrs.contains(instruction)) {
                this.valueStack.push(instruction);
            } else if (instruction == this.allocateInstr) {
                iterator.remove();
            }
        }
    }

    private void convertPhiValue(IrBasicBlock visitBlock) {
        for (IrBasicBlock nextBlock : visitBlock.getSuccessors()) {
            Instruction firstInstr = nextBlock.getFirstInstruction();
            if (firstInstr instanceof PhiInstr phiInstr && this.useInstrs.contains(firstInstr)) {
                phiInstr.convertBlockToValue(this.peekValueStack(), visitBlock);
            }
        }
    }

    private IrValue peekValueStack() {
        return this.valueStack.isEmpty() ? new IrConstantInt(IrBaseType.INT32, 0) : this.valueStack.peek();
    }
}
