package optimize;

import midend.llvm.constant.IrConstant;
import midend.llvm.instr.*;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrValue;

import java.util.*;

/**
 * 函数内联优化 (Function Inlining)
 * 核心目的：通过将函数调用替换为函数体本身，减少函数调用的开销（如压栈、跳转等），
 * 并暴露出更多的块间优化机会。
 */
public class FuncInline extends Optimizer {
    @Override
    public void Optimize() {
        boolean changed = true;
        int pass = 0;
        // 迭代进行内联，直到没有变化或达到最大迭代次数（处理嵌套调用）
        while (changed && pass < 5) {
            changed = false;
            pass++;
            List<CallInstr> callInstrs = new ArrayList<>();
            // 扫描所有函数中的所有调用指令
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
                // 启发式策略：判断该函数是否满足内联条件
                if (callee != null && canInline(callee)) {
                    inlineFunction(call);
                    changed = true;
                }
            }
        }
    }

    /**
     * 判断函数是否适合内联。
     * 策略：
     * 1. 非内置函数。
     * 2. 函数大小不超过阈值（500 条指令）。
     * 3. 简单处理，目前不处理直接递归函数，防止内联爆炸。
     */
    private boolean canInline(IrFunction function) {
        if (function.isBuiltIn())
            return false;

        int instrCount = 0;
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            instrCount += bb.getInstructions().size();
            for (Instruction i : bb.getInstructions()) {
                // 检查是否有直接递归调用
                if (i instanceof CallInstr c && c.getCalledFunction() == function) {
                    return false;
                }
            }
        }
        return instrCount < 500;
    }

    /**
     * 执行函数内联的具体过程：
     * 1. 将 Call 所在的基本块在 Call 指令处“切开”。
     * 2. 将被调函数的所有参数映射为调用时的实参。
     * 3. 深度复制被调函数的所有基本块记录映射关系。
     * 4. 处理返回值（如果有多个 Return，则需要建立新的 Phi 指令）。
     * 5. 重建控制流连线。
     */
    private void inlineFunction(CallInstr call) {
        IrFunction callee = call.getCalledFunction();
        IrBasicBlock callBlock = call.getParentBlock();
        IrFunction caller = callBlock.getParentFunction();

        // 步骤 1：分割调用块，创建 splitBlock 用于承接内联后的控制流回落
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

        // 步骤 2：同步 CFG 信息，将原块的所有后继转移到新的 splitBlock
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

        Map<IrValue, IrValue> valueMap = new HashMap<>(); // 旧 Value 到新复制 Value 的映射
        Map<IrBasicBlock, IrBasicBlock> blockMap = new HashMap<>(); // 旧 BB 到新 BB 的映射

        // 步骤 3：绑定形参到实参
        for (int i = 0; i < callee.getParameters().size(); i++) {
            if (i < call.getArguments().size()) {
                valueMap.put(callee.getParameters().get(i), call.getArguments().get(i));
            }
        }

        // 步骤 4：克隆被调函数的全部基本块
        List<IrBasicBlock> newBlocks = new ArrayList<>();
        for (IrBasicBlock oldBB : callee.getBasicBlocks()) {
            IrBasicBlock newBB = new IrBasicBlock(oldBB.getName() + "_inl", caller);
            newBlocks.add(newBB);
            blockMap.put(oldBB, newBB);
        }
        caller.getBasicBlocks().addAll(caller.getBasicBlocks().indexOf(splitBlock), newBlocks);

        // 步骤 5：克隆指令逻辑
        // 5.1 首先将被调函数中的所有 alloca 提取并克隆到调用者的入口块
        for (IrBasicBlock oldBB : callee.getBasicBlocks()) {
            for (Instruction oldInstr : oldBB.getInstructions()) {
                if (oldInstr instanceof AllocateInstr alloca) {
                    AllocateInstr newAlloca = new AllocateInstr(alloca.getAllocatedType(), alloca.getName() + "_inl");
                    caller.getEntryBlock().insertInstruction(0, newAlloca);
                    valueMap.put(alloca, newAlloca);
                }
            }
        }

        // 5.2 克隆其余非 alloca 指令
        for (IrBasicBlock oldBB : callee.getBasicBlocks()) {
            IrBasicBlock newBB = blockMap.get(oldBB);
            for (Instruction oldInstr : oldBB.getInstructions()) {
                if (oldInstr instanceof AllocateInstr) {
                    continue; // 已经在上面处理过了
                }
                Instruction newInstr = cloneInstruction(oldInstr, valueMap, blockMap);
                newBB.addInstruction(newInstr);
                valueMap.put(oldInstr, newInstr);
            }
        }

        // 步骤 6：修正复制后的 Phi 指令中的前驱块与值引用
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

        // 步骤 7：将调用块连接到内联函数的入口块
        IrBasicBlock calleeEntry = blockMap.get(callee.getEntryBlock());
        callBlock.addInstruction(new JumpInstr(calleeEntry, callBlock, null));
        callBlock.addSuccessor(calleeEntry);
        calleeEntry.addPredecessor(callBlock);

        // 步骤 8：处理 Return 指令，将其转换为跳转到 splitBlock 的逻辑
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

        // 如果原调用有返回值且被调函数有多个返回出口，使用新 Phi 指令汇总结果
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

        call.eraseFromParent();
    }

    /**
     * 根据旧指令深拷贝生成新指令，并应用 ValueMap 映射。
     */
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

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：函数内联 (Function Inlining) 实现原理与流程
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 将被调用的函数体直接插入到调用者的位置，消除 call/ret 的物理开销，并能够跨越
 * 函数边界进行进一步的优化（如常量传播、死代码消除）。
 *
 * 【实现流程】：
 * 1. 扫描与决策：
 * - 维护一个迭代过程（多次 Pass），因为内联一个函数可能暴露出更多的递归或嵌套调用。
 * - 启发式条件（Heuristics）：控制代码膨胀，仅内联指令数在阈值之内的、非直接递归的函数。
 *
 * 2. 块环境分割：
 * - 在原本的调用位置（CallInstr）将基本块一分为二。后半段存入新的 `splitBlock`，
 * 被调用的函数体将“平铺”在两个半段之间。
 *
 * 3. 映射与克隆：
 * - 建立形参到实参的 `ValueMap`。
 * - 深度克隆被调函数的所有基本块（Basic Blocks）和指令（Instructions）。
 * - 在克隆过程中，利用 `ValueMap` 将被调函数内部对局部变量的引用替换为克隆后的新 Value。
 *
 * 4. 控制流缝合：
 * - 将原调用块的末尾接上一条跳转（Jump）到被调函数复制后的入口块。
 * - 将被调函数内部所有的 `Return` 指令替换为跳转到 `splitBlock`。
 *
 * 5. 返回值汇总：
 * - 如果内联的函数有返回值，并且存在多个退出点（多个 Return），则需要在 `splitBlock`
 * 的开头插入一条新的 `Phi` 指令，收集来自所有退出点的值。
 * -----------------------------------------------------------------------------
 * -------------
 */
