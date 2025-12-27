package optimize;

import backend.mips.Register;
import midend.llvm.constant.IrConstant;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.MoveInstr;
import midend.llvm.instr.phi.ParallelCopyInstr;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;

public class RemovePhi extends Optimizer {
    @Override
    public void Optimize() {
        this.convertPhiToParallelCopy();
        this.convertParallelCopyToMove();
    }

    private void convertPhiToParallelCopy() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            ArrayList<IrBasicBlock> blockList = new ArrayList<>(irFunction.getBasicBlocks());
            for (IrBasicBlock irBasicBlock : blockList) {
                if (!(irBasicBlock.getFirstInstruction() instanceof PhiInstr)) {
                    continue;
                }
                ArrayList<IrBasicBlock> predecessors = new ArrayList<>(irBasicBlock.getPredecessors());
                ArrayList<ParallelCopyInstr> copyList = new ArrayList<>();

                for (IrBasicBlock beforeBlock : predecessors) {
                    ParallelCopyInstr copyInstr = beforeBlock.getSuccessors().size() == 1
                            ? this.insertCopyDirect(beforeBlock)
                            : this.insertCopyToMiddle(beforeBlock, irBasicBlock);
                    copyList.add(copyInstr);
                }

                Iterator<Instruction> iterator = irBasicBlock.getInstructions().iterator();
                while (iterator.hasNext()) {
                    Instruction instr = iterator.next();
                    if (instr instanceof PhiInstr phiInstr) {
                        for (int i = 0; i < predecessors.size(); i++) {
                            IrBasicBlock predBlock = predecessors.get(i);
                            IrValue useValue = phiInstr.getValue(predBlock);

                            if (useValue != null) {
                                copyList.get(i).addCopy(useValue, phiInstr);
                            } else {
                                System.err.println("Warning: Phi missing value for block " + predBlock.getName());
                            }
                        }
                        iterator.remove();
                    }
                }
            }
        }
    }

    private ParallelCopyInstr insertCopyDirect(IrBasicBlock beforeBlock) {
        ParallelCopyInstr copyInstr = new ParallelCopyInstr(beforeBlock);
        beforeBlock.addInstrBeforeJump(copyInstr);
        return copyInstr;
    }

    private ParallelCopyInstr insertCopyToMiddle(IrBasicBlock beforeBlock, IrBasicBlock nextBlock) {
        IrBasicBlock middleBlock = IrBasicBlock.addMiddleBlock(beforeBlock, nextBlock);
        ParallelCopyInstr copyInstr = new ParallelCopyInstr(middleBlock);
        middleBlock.addInstrBeforeJump(copyInstr);
        return copyInstr;
    }

    private void convertParallelCopyToMove() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                if (irBasicBlock.haveParallelCopyInstr()) {
                    ParallelCopyInstr copyInstr = irBasicBlock.getAndRemoveParallelCopyInstr();
                    this.convertCopyToMove(copyInstr, irBasicBlock);
                }
            }
        }
    }

    private void convertCopyToMove(ParallelCopyInstr copyInstr, IrBasicBlock irBasicBlock) {
        ArrayList<MoveInstr> moveList = this.convertCopy(copyInstr, irBasicBlock);
        ArrayList<MoveInstr> circleList = this.checkCircleConflict(copyInstr, irBasicBlock, moveList);

        ArrayList<MoveInstr> registerList = this.checkRegisterConflict(moveList, irBasicBlock);

        circleList.addAll(registerList);
        moveList.addAll(0, circleList);
        moveList.forEach(irBasicBlock::addInstrBeforeJump);
    }

    private ArrayList<MoveInstr> convertCopy(ParallelCopyInstr copyInstr,
            IrBasicBlock irBasicBlock) {
        ArrayList<IrValue> srcList = copyInstr.getSrcList();
        ArrayList<IrValue> dstList = copyInstr.getDstList();

        ArrayList<MoveInstr> moveList = new ArrayList<>();
        for (int i = 0; i < dstList.size(); i++) {
            moveList.add(new MoveInstr(srcList.get(i), dstList.get(i), irBasicBlock));
        }

        return moveList;
    }

    private ArrayList<MoveInstr> checkCircleConflict(
            ParallelCopyInstr copyInstr, IrBasicBlock irBasicBlock, ArrayList<MoveInstr> moveList) {
        ArrayList<IrValue> dstList = copyInstr.getDstList();

        ArrayList<MoveInstr> fixList = new ArrayList<>();
        HashSet<IrValue> valueRecord = new HashSet<>();
        int originalSize = moveList.size();

        for (int i = 0; i < originalSize; i++) {
            IrValue dstValue = dstList.get(i);

            if (!(dstValue instanceof IrConstant) && !valueRecord.contains(dstValue)) {
                if (this.haveCircleConflict(copyInstr, i)) {
                    IrValue middleValue = new IrValue(dstValue.getType(),
                            dstValue.getName() + "_tmp");
                    MoveInstr backupMove = new MoveInstr(dstValue, middleValue, irBasicBlock);

                    for (MoveInstr moveInstr : moveList) {
                        if (moveInstr.getSrcValue().equals(dstValue)) {
                            moveInstr.setSrcValue(middleValue);
                        }
                    }
                    fixList.add(backupMove);
                }
                valueRecord.add(dstValue);
            }
        }
        return fixList;
    }

    private boolean haveCircleConflict(ParallelCopyInstr copyInstr, int index) {
        ArrayList<IrValue> srcList = copyInstr.getSrcList();
        ArrayList<IrValue> dstList = copyInstr.getDstList();
        IrValue dstValue = dstList.get(index);
        for (int i = index + 1; i < srcList.size(); i++) {
            if (srcList.get(i).equals(dstValue)) {
                return true;
            }
        }
        return false;
    }

    private ArrayList<MoveInstr> checkRegisterConflict(ArrayList<MoveInstr> moveList,
            IrBasicBlock irBasicBlock) {
        ArrayList<MoveInstr> fixList = new ArrayList<>();
        HashSet<IrValue> valueRecord = new HashSet<>();
        for (int i = moveList.size() - 1; i >= 0; i--) {
            IrValue srcValue = moveList.get(i).getSrcValue();
            if (!(srcValue instanceof IrConstant) && !valueRecord.contains(srcValue)) {
                if (this.haveRegisterConflict(moveList, i, irBasicBlock)) {
                    IrValue middleValue = new IrValue(srcValue.getType(),
                            srcValue.getName() + "_tmp");
                    for (MoveInstr moveInstr : moveList) {
                        if (moveInstr.getSrcValue() == srcValue) {
                            moveInstr.setSrcValue(middleValue);
                        }
                    }
                    MoveInstr moveInstr = new MoveInstr(srcValue, middleValue, irBasicBlock);
                    fixList.add(moveInstr);
                }
                valueRecord.add(srcValue);
            }
        }
        return fixList;
    }

    private boolean haveRegisterConflict(ArrayList<MoveInstr> moveList, int index,
            IrBasicBlock irBasicBlock) {
        HashMap<IrValue, Register> registerMap = irBasicBlock.getParentFunction().getValueRegisterMap();
        IrValue srcValue = moveList.get(index).getSrcValue();
        Register srcRegister = registerMap.get(srcValue);

        if (srcRegister != null) {
            for (int i = 0; i < index; i++) {
                IrValue dstValue = moveList.get(i).getDstValue();
                Register dstRegister = registerMap.get(dstValue);
                if (dstRegister != null && dstRegister.equals(srcRegister)) {
                    return true;
                }
            }
        }
        return false;
    }
}
