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

/**
 * 全局代码运动 (Global Code Motion, GCM)
 * 核心目的：在不改变程序语义的前提下，将指令移动到执行频率更低的块中。
 * 特别地，通过将循环不变代码外提 (LICM)，可以显著提升效率。
 * 
 * 核心算法参考：Cliff Click 的经典论文 "Global Code Motion, Global Value Numbering"。
 */
public class Gcm extends Optimizer {
    // 记录每条指令最早和最晚能放置的基本块
    private final Map<Instruction, IrBasicBlock> earlyBlockMap = new HashMap<>();
    private final Map<Instruction, IrBasicBlock> bestBlockMap = new HashMap<>();
    private final Set<Instruction> visited = new HashSet<>();

    @Override
    public void Optimize() {
        // GCM 依赖于循环分析提供的循环深度信息来进行最优块选择
        new LoopAnalysis().Optimize();

        for (IrFunction function : irModule.getFunctionList()) {
            if (function.isBuiltIn() || function.getBasicBlocks().isEmpty()) {
                continue;
            }
            runGcmOnFunction(function);
        }
    }

    /**
     * 对单个函数执行 GCM 优化。
     * 流程：ScheduleEarly -> ScheduleLate -> 指令重排。
     */
    private void runGcmOnFunction(IrFunction function) {
        earlyBlockMap.clear();
        bestBlockMap.clear();
        visited.clear();

        // 收集所有非 phi 指令（Phi 指令位置固定）
        List<Instruction> instructions = new ArrayList<>();
        for (IrBasicBlock block : function.getBasicBlocks()) {
            for (Instruction instr : block.getInstructions()) {
                if (!(instr instanceof PhiInstr)) {
                    instructions.add(instr);
                }
            }
        }

        // 第一步：Schedule Early（计算最早可放置位置）
        // 指令不能早于其任何一个操作数的定义点。
        visited.clear();
        IrBasicBlock entryBlock = function.getBasicBlocks().get(0);
        for (Instruction instr : instructions) {
            if (!visited.contains(instr)) {
                scheduleEarly(instr, entryBlock);
            }
        }

        // 第二步：Schedule Late（计算最晚可放置位置并选择最优块）
        // 指令不能晚于其任何一个使用点的 LCA。
        // 在最早和最晚位置之间，选择循环深度最小的块。
        visited.clear();
        for (Instruction instr : instructions) {
            if (!visited.contains(instr)) {
                scheduleLate(instr);
            }
        }

        // 第三步：拓扑排序并重组基本块
        // 1. 记录初始全局顺序，用于平局决胜（保持相对顺序，增加稳定性）
        Map<Instruction, Integer> originalIndexMap = new HashMap<>();
        for (int i = 0; i < instructions.size(); i++) {
            originalIndexMap.put(instructions.get(i), i);
        }

        // 2. 将指令按最终归宿块进行分组
        Map<IrBasicBlock, List<Instruction>> blockToInstrs = new HashMap<>();
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            blockToInstrs.put(bb, new ArrayList<>());
            for (Instruction instr : bb.getInstructions()) {
                if (instr instanceof PhiInstr) {
                    // Phi 指令不移动，逻辑上保持不动
                }
            }
        }

        for (Instruction instr : instructions) {
            // 被 Pin 住的指令（如内存访问、控制流）保持原位置，其余使用计算出的最佳位置
            IrBasicBlock targetBlk = isPinned(instr) ? instr.getParentBlock() : bestBlockMap.get(instr);
            if (targetBlk != null) {
                blockToInstrs.get(targetBlk).add(instr);
            }
        }

        // 3. 对每个块内的指令进行拓扑排序并重新写回，确保定义的变量先于使用
        for (IrBasicBlock bb : function.getBasicBlocks()) {
            List<Instruction> blockList = blockToInstrs.get(bb);
            if (blockList.isEmpty()) {
                continue;
            }

            // 提取原本位置固定的 Phi 指令和最后的 Terminator 指令
            List<Instruction> phiList = new ArrayList<>();
            Instruction terminator = null;
            for (Instruction instr : bb.getInstructions()) {
                if (instr instanceof PhiInstr)
                    phiList.add(instr);
                if (instr.isTerminator())
                    terminator = instr;
            }

            // 拓扑排序逻辑：解决指令间的依赖关系
            List<Instruction> sorted = topoSort(blockList, originalIndexMap);

            // 清空并重新填充基本块的指令列表
            bb.getInstructions().clear();
            for (Instruction phi : phiList)
                bb.addInstruction(phi);
            for (Instruction instr : sorted) {
                if (!instr.isTerminator()) {
                    bb.addInstruction(instr);
                }
            }
            if (terminator != null)
                bb.addInstruction(terminator);
        }
    }

    /**
     * 块内拓扑排序。
     * 保证指令在基本块内的顺序满足数据依赖，同时参考原始顺序以保持稳定性。
     */
    private List<Instruction> topoSort(List<Instruction> blockList, Map<Instruction, Integer> indexMap) {
        Set<Instruction> inBlockSet = new HashSet<>(blockList);
        Map<Instruction, Integer> inDegree = new HashMap<>();
        for (Instruction instr : blockList) {
            inDegree.put(instr, 0);
        }

        for (Instruction instr : blockList) {
            for (IrValue use : instr.getUseValueList()) {
                if (use instanceof Instruction useInstr && inBlockSet.contains(useInstr)) {
                    inDegree.put(instr, inDegree.get(instr) + 1);
                }
            }
        }

        // PriorityQueue 保证在无依赖时，按原始顺序（Index）排列，防止指令顺序剧烈扰动
        PriorityQueue<Instruction> queue = new PriorityQueue<>(Comparator.comparingInt(indexMap::get));
        for (Instruction instr : blockList) {
            if (inDegree.get(instr) == 0) {
                queue.add(instr);
            }
        }

        List<Instruction> result = new ArrayList<>();
        while (!queue.isEmpty()) {
            Instruction u = queue.poll();
            result.add(u);

            for (IrUse useObj : u.getUseList()) {
                if (useObj.getUser() instanceof Instruction v && inBlockSet.contains(v)) {
                    inDegree.put(v, inDegree.get(v) - 1);
                    if (inDegree.get(v) == 0) {
                        queue.add(v);
                    }
                }
            }
        }
        return result;
    }

    /**
     * 计算指令的最早可放置块（Schedule Early）。
     * 指令的最早位置受其操作数的约束，它必须放在所有操作数定义之后的支配树节点上。
     */
    private void scheduleEarly(Instruction instr, IrBasicBlock entryBlock) {
        if (visited.contains(instr))
            return;
        visited.add(instr);

        // 初始假设可以放在入口块
        earlyBlockMap.put(instr, entryBlock);

        // 如果是被 pin 住的指令，不能移动
        if (isPinned(instr)) {
            earlyBlockMap.put(instr, instr.getParentBlock());
            return;
        }

        IrBasicBlock earlyBlock = earlyBlockMap.get(instr);

        for (IrValue op : instr.getUseValueList()) {
            if (op instanceof Instruction opInstr) {
                scheduleEarly(opInstr, entryBlock);
                IrBasicBlock opEarlyInfo = earlyBlockMap.get(opInstr);

                // 如果操作数的 early 位置支配当前 early 位置，更新为更靠后的操作数位置
                // 这样能保证指令不先于它的依赖项执行
                if (isDominator(earlyBlock, opEarlyInfo)) {
                    earlyBlock = opEarlyInfo;
                }
            }
        }

        earlyBlockMap.put(instr, earlyBlock);
    }

    /**
     * 计算指令的最晚可放置块（Schedule Late）。
     * 指令的最晚位置不能晚于其任何一个使用点，即所有使用点块的最近共同祖先 (LCA)。
     * 在最早和最晚位置之间，寻找循环深度（Loop Depth）最小的块来放置，实现 LICM。
     */
    private void scheduleLate(Instruction instr) {
        if (visited.contains(instr))
            return;
        visited.add(instr);

        IrBasicBlock lca = null;

        // 如果指令不可移动，其最晚位置就是当前所在块
        if (isPinned(instr)) {
            lca = instr.getParentBlock();
        } else {
            // 指令的最晚位置决定于各个使用点
            for (IrUse use : instr.getUseList()) {
                IrUser user = use.getUser();
                if (user instanceof Instruction userInstr) {
                    scheduleLate(userInstr);

                    IrBasicBlock userBlock;
                    if (isPinned(userInstr)) {
                        userBlock = userInstr.getParentBlock();
                    } else {
                        // 使用已移动后的位置信息
                        userBlock = bestBlockMap.get(userInstr);
                    }

                    // 特殊处理 Phi 指令：其前驱块即为使用点位置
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

        // 如果没有使用点（通过死代码消除后可能存在），默认放在最早位置
        if (lca == null) {
            lca = earlyBlockMap.get(instr);
        }

        // 寻找最优块的核心：在 [early, late] 的路径上，找循环深度最浅的块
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

    /**
     * 定义哪些指令被“钉死”(Pinned)在当前块，不可参与移动。
     * 包括：分支跳转、返回、带副作用的 Call、内存读写（保证顺序）、除法取模（防止异常位置移动）、Phi。
     */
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

    /**
     * 计算控制流图中两个块的最近共同祖先 (LCA)。
     */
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

    /**
     * 判定 root 是否支配 node。
     */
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

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：全局代码运动 (GCM) 实现原理与流程
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 通过控制流无关的依赖分析，将指令从高频执行路径（如循环内部）移动到低频路径，
 * 实现 LICM（循环不变代码外提）效果。
 *
 * 【实现流程】：
 * 1. Pinned 指令识别：
 * - 确定不可移动的“锚点”（如跳转、内存操作、产生异常可能的除法等）。
 *
 * 2. Schedule Early（计算上限）：
 * - 对所有普通指令进行深度优先遍历，确定其最早能放置的基本块。
 * - 约束：指令必须在它所有的操作数（Operands）全部定义完成后执行。
 *
 * 3. Schedule Late（寻找最优）：
 * - 确定指令最晚必须在哪里执行（取决于其所有使用点的 LCA）。
 * - 在“最早”和“最晚”基本块构成的支配层级路径上，遍历所有可能的放置块。
 * - 策略：选择【循环深度最小】的那个块作为最终归宿。
 *
 * 4. 拓扑重排（Topo-Sort）：
 * - 根据计算出的归宿块，将指令重新分配到块内。
 * - 使用拓扑排序算法重新排列块内指令，确保满足数据依赖。
 * - 结合原始索引排序，保证在没有依赖冲突时维持代码的稳定性。
 * -----------------------------------------------------------------------------
 * -------------
 */
