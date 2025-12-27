package midend.llvm.value;

import backend.mips.assembly.MipsLabel;
import midend.IrBuilder;
import midend.llvm.instr.BranchInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.JumpInstr;
import midend.llvm.instr.phi.ParallelCopyInstr;
import midend.llvm.instr.phi.PhiInstr;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public class IrBasicBlock extends IrValue {
    private List<Instruction> instructions;
    private IrFunction parentFunction;

    private List<IrBasicBlock> predecessors;
    private List<IrBasicBlock> successors;

    private final HashSet<IrBasicBlock> dominators;
    private IrBasicBlock directDominator;
    private final HashSet<IrBasicBlock> directDominateBlocks;
    private final HashSet<IrBasicBlock> dominateFrontiers;

    private HashSet<IrValue> inValueSet;
    private HashSet<IrValue> outValueSet;
    private HashSet<IrValue> defValueSet;
    private HashSet<IrValue> useValueSet;

    public IrBasicBlock(String name, IrFunction parentFunction) {
        super(null, name);
        this.parentFunction = parentFunction;
        this.instructions = new ArrayList<>();
        this.predecessors = new ArrayList<>();
        this.successors = new ArrayList<>();
        this.dominators = new HashSet<>();
        this.dominateFrontiers = new HashSet<>();
        this.directDominator = null;
        this.directDominateBlocks = new HashSet<>();
        this.inValueSet = new HashSet<>();
        this.outValueSet = new HashSet<>();
        this.defValueSet = new HashSet<>();
        this.useValueSet = new HashSet<>();
    }

    public IrFunction getParentFunction() {
        return parentFunction;
    }

    public List<Instruction> getInstructions() {
        return instructions;
    }

    public void addInstruction(Instruction instruction) {
        instructions.add(instruction);
        instruction.setParentBlock(this);
    }

    public void insertInstruction(int index, Instruction instruction) {
        instructions.add(index, instruction);
        instruction.setParentBlock(this);
    }

    public void removeInstruction(Instruction instruction) {
        instructions.remove(instruction);
        instruction.setParentBlock(null);
    }

    public void addInstrBeforeJump(Instruction instr) {
        Instruction lastInstr = this.getLastInstruction();
        if (lastInstr instanceof JumpInstr || lastInstr instanceof BranchInstr) {
            this.instructions.add(this.instructions.size() - 1, instr);
        } else {
            this.instructions.add(instr);
        }
        instr.setParentBlock(this);
    }

    public Instruction getLastInstruction() {
        if (instructions.isEmpty()) {
            return null;
        }
        return instructions.get(instructions.size() - 1);
    }

    public Instruction getFirstInstruction() {
        if (instructions.isEmpty()) {
            return null;
        }
        return instructions.get(0);
    }

    public void appendBlock(IrBasicBlock nextBlock) {
        Instruction jumpInstr = this.getLastInstruction();
        jumpInstr.removeAllValueUse();
        this.instructions.remove(jumpInstr);
        nextBlock.instructions.forEach(this::addInstruction);
        this.replaceSuccessor(nextBlock);
        for (IrBasicBlock nextNextBlock : nextBlock.successors) {
            nextNextBlock.replacePredecessor(nextBlock);
            for (Instruction instr : nextNextBlock.getInstructions()) {
                if (instr instanceof PhiInstr phiInstr) {
                    phiInstr.replaceBlock(nextBlock, this);
                }
            }
        }
    }

    public void replaceSuccessor(IrBasicBlock irBasicBlock) {
        this.successors.remove(irBasicBlock);
        this.successors.addAll(irBasicBlock.successors);
    }

    public void replacePredecessor(IrBasicBlock irBasicBlock) {
        this.predecessors.remove(irBasicBlock);
        this.predecessors.addAll(irBasicBlock.predecessors);
    }

    public boolean isTerminated() {
        Instruction last = getLastInstruction();
        if (last == null) {
            return false;
        }
        return last.isTerminator();
    }

    public boolean isEntryBlock() {
        return parentFunction.getEntryBlock().equals(this);
    }

    public void addPredecessor(IrBasicBlock predecessor) {
        if (!predecessors.contains(predecessor)) {
            predecessors.add(predecessor);
        }
    }

    public void addSuccessor(IrBasicBlock successor) {
        if (!successors.contains(successor)) {
            successors.add(successor);
        }
    }

    public List<IrBasicBlock> getPredecessors() {
        return predecessors;
    }

    public List<IrBasicBlock> getSuccessors() {
        return successors;
    }

    public void clearActiveInfo() {
        this.inValueSet.clear();
        this.outValueSet.clear();
        this.defValueSet.clear();
        this.useValueSet.clear();
    }

    public void clearCfg() {
        this.predecessors.clear();
        this.successors.clear();
        this.dominators.clear();
        this.dominateFrontiers.clear();
        this.directDominator = null;
        this.directDominateBlocks.clear();
    }

    public HashSet<IrBasicBlock> getDominators() {
        return dominators;
    }

    public HashSet<IrBasicBlock> getDirectDominateBlocks() {
        return directDominateBlocks;
    }

    public IrBasicBlock getDirectDominator() {
        return directDominator;
    }

    public HashSet<IrBasicBlock> getDominateFrontiers() {
        return dominateFrontiers;
    }

    public void addDominator(IrBasicBlock dominator) {
        this.dominators.add(dominator);
    }

    public void addDirectDominatorRelationship(IrBasicBlock directDominator) {
        this.directDominator = directDominator;
        directDominator.directDominateBlocks.add(this);
    }

    public void addDominateFrontier(IrBasicBlock frontierBlock) {
        this.dominateFrontiers.add(frontierBlock);
    }

    public HashSet<IrValue> getInValueSet() {
        return inValueSet;
    }

    public HashSet<IrValue> getOutValueSet() {
        return outValueSet;
    }

    public HashSet<IrValue> getDefValueSet() {
        return defValueSet;
    }

    public HashSet<IrValue> getUseValueSet() {
        return useValueSet;
    }

    public void setInValueSet(HashSet<IrValue> inValueSet) {
        this.inValueSet = inValueSet;
    }

    public void setOutValueSet(HashSet<IrValue> outValueSet) {
        this.outValueSet = outValueSet;
    }

    @Override
    public String toString() {
        return name + ":";
    }

    public void toMips() {
        new MipsLabel(name);
        for (Instruction instruction : instructions) {
            instruction.toMips();
        }
    }

    public boolean haveParallelCopyInstr() {
        return this.instructions.size() > 1 &&
                this.instructions.get(this.instructions.size() - 2) instanceof ParallelCopyInstr;
    }

    public ParallelCopyInstr getAndRemoveParallelCopyInstr() {
        ParallelCopyInstr copyInstr = (ParallelCopyInstr) this.instructions.get(this.instructions.size() - 2);
        this.instructions.remove(this.instructions.size() - 2);
        return copyInstr;
    }

    public static IrBasicBlock addMiddleBlock(IrBasicBlock beforeBlock, IrBasicBlock nextBlock) {
        IrBasicBlock middleBlock = new IrBasicBlock("", beforeBlock.getParentFunction());
        beforeBlock.getParentFunction().addBasicBlock(middleBlock, nextBlock);

        if (beforeBlock.getLastInstruction() instanceof JumpInstr jumpInstr) {
            jumpInstr.setTarget(middleBlock);
        } else if (beforeBlock.getLastInstruction() instanceof BranchInstr branchInstr) {
            if (branchInstr.getTrueBlock() == nextBlock) {
                branchInstr.setTrueBlock(middleBlock);
            } else if (branchInstr.getFalseBlock() == nextBlock) {
                branchInstr.setFalseBlock(middleBlock);
            }
        }

        middleBlock.addInstruction(new JumpInstr(nextBlock, middleBlock, null));

        beforeBlock.successors.set(beforeBlock.successors.indexOf(nextBlock), middleBlock);
        nextBlock.predecessors.set(nextBlock.predecessors.indexOf(beforeBlock), middleBlock);
        middleBlock.predecessors.add(beforeBlock);
        middleBlock.successors.add(nextBlock);

        return middleBlock;
    }

    // --- Loop Info ---
    private int loopDepth = 0;

    public int getLoopDepth() {
        return loopDepth;
    }

    public void setLoopDepth(int loopDepth) {
        this.loopDepth = loopDepth;
    }
}
