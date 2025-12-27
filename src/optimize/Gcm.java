package optimize;

import midend.llvm.instr.*;
import midend.llvm.instr.AluInstr.AluOp;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.use.IrUse;
import midend.llvm.use.IrUser;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.*;

public class Gcm extends Optimizer {
    private final Map<Instruction, IrBasicBlock> earlyBlockMap = new HashMap<>();
    private final Map<Instruction, IrBasicBlock> bestBlockMap = new HashMap<>();
    private final Set<Instruction> visited = new HashSet<>();

    @Override
    public void Optimize() {
        new LoopAnalysis().Optimize();

        for (IrFunction function : irModule.getFunctionList()) {
            if (function.isBuiltIn() || function.getBasicBlocks().isEmpty()) {
                continue;
            }
            runGcmOnFunction(function);
        }
    }

    private void runGcmOnFunction(IrFunction function) {
        earlyBlockMap.clear();
        bestBlockMap.clear();
        visited.clear();

        // 收集所有非 phi 指令
        List<Instruction> instructions = new ArrayList<>();
        for (IrBasicBlock block : function.getBasicBlocks()) {
            for (Instruction instr : block.getInstructions()) {
                if (!(instr instanceof PhiInstr)) {
                    instructions.add(instr);
                }
            }
        }

        // 计算最早可放置的位置
        visited.clear();
        IrBasicBlock entryBlock = function.getBasicBlocks().get(0);
        for (Instruction instr : instructions) {
            if (!visited.contains(instr)) {
                scheduleEarly(instr, entryBlock);
            }
        }

        // 计算最晚必须放置的位置
        visited.clear();
        for (Instruction instr : instructions) {
            if (!visited.contains(instr)) {
                scheduleLate(instr);
            }
        }

        // 将指令转移到最佳的位置
        for (Instruction instr : instructions) {
            if (isPinned(instr))
                continue;

            IrBasicBlock bestBlock = bestBlockMap.get(instr);
            if (bestBlock != null && bestBlock != instr.getParentBlock()) {
                instr.removeFromParent();
                bestBlock.addInstrBeforeJump(instr);
            }
        }
    }

    // 一条指令的最早位置受其操作数的约束，它必须放在所有操作数定义之后的支配树节点上
    private void scheduleEarly(Instruction instr, IrBasicBlock entryBlock) {
        if (visited.contains(instr))
            return;
        visited.add(instr);

        // 初始假设可以放在入口块
        earlyBlockMap.put(instr, entryBlock);

        // 如果是被 pin 住的块，不能进行移动
        if (isPinned(instr)) {
            earlyBlockMap.put(instr, instr.getParentBlock());
            return;
        }

        IrBasicBlock earlyBlock = earlyBlockMap.get(instr);

        for (IrValue op : instr.getUseValueList()) {
            if (op instanceof Instruction opInstr) {
                scheduleEarly(opInstr, entryBlock);
                IrBasicBlock opEarlyInfo = earlyBlockMap.get(opInstr);

                // 如果操作数的 early 位置支配当前 early 位置，更新为操作数位置
                if (isDominator(earlyBlock, opEarlyInfo)) {
                    earlyBlock = opEarlyInfo;
                }
            }
        }

        earlyBlockMap.put(instr, earlyBlock);
    }

    private void scheduleLate(Instruction instr) {
        if (visited.contains(instr))
            return;
        visited.add(instr);

        IrBasicBlock lca = null;

        // 如果指令不可移动，其最晚位置就是当前所在块
        if (isPinned(instr)) {
            lca = instr.getParentBlock();
        } else {
            for (IrUse use : instr.getUseList()) {
                IrUser user = use.getUser();
                if (user instanceof Instruction userInstr) {
                    scheduleLate(userInstr);

                    IrBasicBlock userBlock;
                    if (isPinned(userInstr)) {
                        // 位置固定，直接使用其当前所在块
                        userBlock = userInstr.getParentBlock();
                    } else {
                        // 位置可能已被 GCM 移动，使用 bestBlockMap 中计算出的最佳位置
                        userBlock = bestBlockMap.get(userInstr);
                    }

                    if (userInstr instanceof PhiInstr phi) {
                        for (int i = 0; i < phi.getUseValueList().size(); i++) {
                            if (phi.getUseValueList().get(i) == instr) {
                                IrBasicBlock phiPred = phi.getParentBlock().getPredecessors().get(i);
                                if (lca == null) {
                                    lca = phiPred;
                                } else {
                                    lca = findLCA(lca, phiPred);
                                }
                            }
                        }
                    } else {
                        if (userBlock != null) {
                            if (lca == null) {
                                lca = userBlock;
                            } else {
                                lca = findLCA(lca, userBlock);
                            }
                        }
                    }
                }
            }
        }

        if (lca == null) {
            lca = earlyBlockMap.get(instr);
        }

        IrBasicBlock best = lca;
        IrBasicBlock curr = lca;
        IrBasicBlock early = earlyBlockMap.get(instr);
        while (curr != null && isDominator(early, curr)) {
            if (curr.getLoopDepth() < best.getLoopDepth()) {
                best = curr;
            }
            if (curr == early)
                break;
            curr = curr.getDirectDominator();
        }

        bestBlockMap.put(instr, best);
    }

    private boolean isPinned(Instruction instr) {
        if (instr instanceof AluInstr alu) {
            AluOp op = alu.getAluOp();
            if (op == AluOp.SDIV || op == AluOp.SREM) {
                return true;
            }
        }
        return instr instanceof BranchInstr ||
                instr instanceof JumpInstr ||
                instr instanceof ReturnInstr ||
                instr instanceof StoreInstr ||
                instr instanceof LoadInstr ||
                instr instanceof CallInstr ||
                instr instanceof AllocateInstr ||
                instr instanceof GepInstr ||
                instr instanceof PhiInstr;
    }

    private IrBasicBlock findLCA(IrBasicBlock a, IrBasicBlock b) {
        if (isDominator(a, b))
            return a;
        if (isDominator(b, a))
            return b;

        while (a != null && !isDominator(a, b)) {
            a = a.getDirectDominator();
        }
        return a;
    }

    private boolean isDominator(IrBasicBlock root, IrBasicBlock node) {
        IrBasicBlock curr = node;
        while (curr != null) {
            if (curr == root)
                return true;
            curr = curr.getDirectDominator();
        }
        return false;
    }
}
