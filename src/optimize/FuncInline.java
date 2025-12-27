package optimize;

import midend.llvm.constant.IrConstant;
import midend.llvm.instr.*;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrValue;

import java.util.*;

public class FuncInline extends Optimizer {
    @Override
    public void Optimize() {
        boolean changed = true;
        int pass = 0;
        while (changed && pass < 5) {
            changed = false;
            pass++;
            List<CallInstr> callInstrs = new ArrayList<>();
            for (IrFunction function : irModule.getFunctionList()) {
                if (function.isBuiltIn())
                    continue;
                for (IrBasicBlock block : function.getBasicBlocks()) {
                    for (Instruction instr : block.getInstructions()) {
                        if (instr instanceof CallInstr call) {
                            callInstrs.add(call);
                        }
                    }
                }
            }

            for (CallInstr call : callInstrs) {
                IrFunction callee = call.getCalledFunction();
                if (callee != null && canInline(callee)) {
                    inlineFunction(call);
                    changed = true;
                }
            }
        }
    }

    private boolean canInline(IrFunction function) {
        if (function.isBuiltIn())
            return false;

        int instrCount = 0;
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            instrCount += bb.getInstructions().size();
            for (Instruction i : bb.getInstructions()) {
                if (i instanceof CallInstr c && c.getCalledFunction() == function) {
                    return false;
                }
            }
        }
        return instrCount < 500;
    }

    private void inlineFunction(CallInstr call) {
        IrFunction callee = call.getCalledFunction();
        IrBasicBlock callBlock = call.getParentBlock();
        IrFunction caller = callBlock.getParentFunction();

        IrBasicBlock splitBlock = new IrBasicBlock(caller.getName() + "_inline_split", caller);
        caller.getBasicBlocks().add(caller.getBasicBlocks().indexOf(callBlock) + 1, splitBlock);

        List<Instruction> toMove = new ArrayList<>();
        boolean afterCall = false;
        for (Instruction instr : callBlock.getInstructions()) {
            if (instr == call) {
                afterCall = true;
                continue;
            }
            if (afterCall) {
                toMove.add(instr);
            }
        }

        for (Instruction instr : toMove) {
            instr.removeFromParent();
            splitBlock.addInstruction(instr);
        }

        List<IrBasicBlock> successors = new ArrayList<>(callBlock.getSuccessors());
        for (IrBasicBlock succ : successors) {
            callBlock.getSuccessors().remove(succ);
            succ.getPredecessors().remove(callBlock);

            splitBlock.addSuccessor(succ);
            succ.addPredecessor(splitBlock);

            for (Instruction instr : succ.getInstructions()) {
                if (instr instanceof PhiInstr phi) {
                    phi.replaceBlock(callBlock, splitBlock);
                }
            }
        }

        Map<IrValue, IrValue> valueMap = new HashMap<>();
        Map<IrBasicBlock, IrBasicBlock> blockMap = new HashMap<>();

        for (int i = 0; i < callee.getParameters().size(); i++) {
            if (i < call.getArguments().size()) {
                valueMap.put(callee.getParameters().get(i), call.getArguments().get(i));
            }
        }

        List<IrBasicBlock> newBlocks = new ArrayList<>();
        for (IrBasicBlock oldBB : callee.getBasicBlocks()) {
            IrBasicBlock newBB = new IrBasicBlock(oldBB.getName() + "_inl", caller);
            newBlocks.add(newBB);
            blockMap.put(oldBB, newBB);
        }
        caller.getBasicBlocks().addAll(caller.getBasicBlocks().indexOf(splitBlock), newBlocks);

        for (IrBasicBlock oldBB : callee.getBasicBlocks()) {
            IrBasicBlock newBB = blockMap.get(oldBB);
            for (Instruction oldInstr : oldBB.getInstructions()) {
                Instruction newInstr = cloneInstruction(oldInstr, valueMap, blockMap);
                newBB.addInstruction(newInstr);
                valueMap.put(oldInstr, newInstr);
            }
        }

        for (IrBasicBlock newBB : newBlocks) {
            for (Instruction instr : newBB.getInstructions()) {
                if (instr instanceof PhiInstr phi) {
                    Instruction origin = (Instruction) findOriginal(instr, valueMap);
                    if (origin instanceof PhiInstr originPhi) {
                        for (int i = 0; i < originPhi.getUseValueCount(); i++) {
                            IrValue oldVal = originPhi.getUseValue(i);
                            IrBasicBlock oldBlk = originPhi.getParentBlock().getPredecessors().get(i);

                            IrValue newVal = mapValue(oldVal, valueMap);
                            IrBasicBlock newBlk = blockMap.get(oldBlk);
                            phi.addIncoming(newVal, newBlk);
                        }
                    }
                }
            }
        }

        IrBasicBlock calleeEntry = blockMap.get(callee.getEntryBlock());
        callBlock.addInstruction(new JumpInstr(calleeEntry, callBlock, null));
        callBlock.addSuccessor(calleeEntry);
        calleeEntry.addPredecessor(callBlock);

        List<IrValue> returnValues = new ArrayList<>();
        List<IrBasicBlock> returnBlocks = new ArrayList<>();

        for (IrBasicBlock newBB : newBlocks) {
            if (newBB.getLastInstruction() instanceof ReturnInstr ret) {
                if (ret.hasReturnValue()) {
                    returnValues.add(ret.getReturnValue());
                }
                returnBlocks.add(newBB);
                ret.removeFromParent();
                newBB.addInstruction(new JumpInstr(splitBlock, newBB, null));
                newBB.addSuccessor(splitBlock);
                splitBlock.addPredecessor(newBB);
            }
        }

        if (!returnValues.isEmpty()) {
            IrValue finalRet;
            if (returnValues.size() == 1) {
                finalRet = returnValues.get(0);
            } else {
                PhiInstr retPhi = new PhiInstr(call.getType(), null, "");
                splitBlock.insertInstruction(0, retPhi);
                for (int i = 0; i < returnValues.size(); ++i) {
                    retPhi.addIncoming(returnValues.get(i), returnBlocks.get(i));
                }
                finalRet = retPhi;
            }
            call.modifyAllUsersToNewValue(finalRet);
        }

        call.removeFromParent();
    }

    private Instruction cloneInstruction(Instruction old, Map<IrValue, IrValue> valMap,
            Map<IrBasicBlock, IrBasicBlock> blkMap) {
        if (old instanceof AluInstr alu) {
            return new AluInstr(alu.getAluOp(), mapValue(alu.getOp1(), valMap), mapValue(alu.getOp2(), valMap), "");
        } else if (old instanceof BranchInstr br) {
            return new BranchInstr(mapValue(br.getCondition(), valMap), blkMap.get(br.getTrueBlock()),
                    blkMap.get(br.getFalseBlock()), "");
        } else if (old instanceof JumpInstr jmp) {
            return new JumpInstr(blkMap.get(jmp.getTarget()), null, "");
        } else if (old instanceof LoadInstr ld) {
            return new LoadInstr(mapValue(ld.getPointer(), valMap), "");
        } else if (old instanceof StoreInstr st) {
            return new StoreInstr(mapValue(st.getValue(), valMap), mapValue(st.getPointer(), valMap), "");
        } else if (old instanceof GepInstr gep) {
            List<IrValue> newIndices = new ArrayList<>();
            for (IrValue idx : gep.getIndices()) {
                newIndices.add(mapValue(idx, valMap));
            }
            return new GepInstr(mapValue(gep.getBasePointer(), valMap), newIndices, "");
        } else if (old instanceof CallInstr cl) {
            List<IrValue> newArgs = new ArrayList<>();
            for (IrValue arg : cl.getArguments()) {
                newArgs.add(mapValue(arg, valMap));
            }
            return new CallInstr(cl.getCalledFunction(), newArgs, "");
        } else if (old instanceof ReturnInstr rt) {
            if (rt.hasReturnValue()) {
                return new ReturnInstr(mapValue(rt.getReturnValue(), valMap));
            } else {
                return new ReturnInstr();
            }
        } else if (old instanceof CompareInstr icmp) {
            return new CompareInstr(icmp.getCond(), mapValue(icmp.getOp1(), valMap), mapValue(icmp.getOp2(), valMap),
                    "");
        } else if (old instanceof PhiInstr) {
            return new PhiInstr(old.getType(), null, "");
        } else if (old instanceof AllocateInstr alloca) {
            return new AllocateInstr(alloca.getAllocatedType(), "");
        } else if (old instanceof ExtendInstr zext) {
            return new ExtendInstr(mapValue(zext.getUseValue(0), valMap), zext.getToType(), "");
        } else if (old instanceof TruncInstr trunc) {
            return new TruncInstr(mapValue(trunc.getUseValue(0), valMap), trunc.getType(), "");
        }

        throw new RuntimeException("Unsupported inline instr: " + old.getClass().getSimpleName());
    }

    private IrValue mapValue(IrValue old, Map<IrValue, IrValue> map) {
        if (old instanceof IrConstant || old instanceof IrGlobalValue || old instanceof IrFunction) {
            return old;
        }
        if (map.containsKey(old)) {
            return map.get(old);
        }
        return old;
    }

    private IrValue findOriginal(Instruction newInst, Map<IrValue, IrValue> map) {
        for (Map.Entry<IrValue, IrValue> entry : map.entrySet()) {
            if (entry.getValue() == newInst) {
                return entry.getKey();
            }
        }
        return null;
    }
}
