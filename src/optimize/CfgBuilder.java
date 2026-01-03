package optimize;

import midend.llvm.instr.BranchInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.JumpInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.HashSet;
import java.util.List;

/**
 * 控制流图构建与支配关系分析 (CFG Builder & Dominance Analysis)
 * 核心目的：为后续优化（如 SSA 构造、GCM 等）建立基本的基础設施。
 * 包含：
 * 1. 构建控制流图 (CFG) 的边关系。
 * 2. 计算基本块之间的支配关系 (Dominance)。
 * 3. 构造支配树 (Dominator Tree) 及其直接支配者 (IDom)。
 * 4. 计算支配边界 (Dominance Frontier)，这是 SSA 中插入 Phi 函数的依据。
 */
public class CfgBuilder extends Optimizer {
    @Override
    public void Optimize() {
        this.initFunction(); // 清空旧数据
        this.buildCfg(); // 构建基础前驱后继控制流
        this.buildDominateRelationShip(); // 求解支配性
        this.buildDirectDominator(); // 求解直接支配者
        this.buildDominateFrontier(); // 求解支配边界
    }

    /**
     * 重置函数内所有基本块的 CFG 相关信息（前驱、后继、支配者等）。
     */
    private void initFunction() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                irBasicBlock.clearCfg();
            }
        }
    }

    /**
     * 第一阶段：构建控制流图 (CFG)。
     * 通过遍历每一个基本块末尾的跳转指令（Jump 或 Branch），建立块与块之间的双向链接。
     */
    private void buildCfg() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock visitBlock : irFunction.getBasicBlocks()) {
                for (Instruction instruction : visitBlock.getInstructions()) {
                    // 如果是无条件跳转，目标块只有一个
                    if (instruction instanceof JumpInstr jumpInstr) {
                        IrBasicBlock targetBlock = jumpInstr.getTarget();
                        visitBlock.addSuccessor(targetBlock);
                        targetBlock.addPredecessor(visitBlock);
                    }
                    // 如果是有条件跳转，有两个可能的目标块
                    else if (instruction instanceof BranchInstr branchInstr) {
                        IrBasicBlock trueBlock = branchInstr.getTrueBlock();
                        IrBasicBlock falseBlock = branchInstr.getFalseBlock();
                        visitBlock.addSuccessor(falseBlock);
                        visitBlock.addSuccessor(trueBlock);
                        trueBlock.addPredecessor(visitBlock);
                        falseBlock.addPredecessor(visitBlock);
                    }
                }
            }
        }
    }

    /**
     * 第二阶段：计算支配性 (Dominance Relationship)。
     * 判定标准：如果从入口点到块 B 的所有路径都必须经过块 A，则称 A 支配 B。
     * 本实现采用“节点删除法”：如果删除块 A 后，从 Entry 开始无法到达块 B，说明 A 支配 B。
     */
    private void buildDominateRelationShip() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            List<IrBasicBlock> blockList = irFunction.getBasicBlocks();
            for (IrBasicBlock deleteBlock : blockList) {
                HashSet<IrBasicBlock> visited = new HashSet<>();
                // 尝试通过 DFS 寻找路径，但禁止经过被“虚拟删除”的 deleteBlock
                this.searchDfs(blockList.get(0), deleteBlock, visited);

                for (IrBasicBlock visitBlock : blockList) {
                    // 如果在不经过 deleteBlock 的情况下无法到达 visitBlock
                    // 说明 deleteBlock 是通往 visitBlock 的必经之路
                    if (!visited.contains(visitBlock)) {
                        visitBlock.addDominator(deleteBlock);
                    }
                }
            }
        }
    }

    /**
     * 用于支配性计算的深度优先搜索。
     */
    private void searchDfs(IrBasicBlock visitBlock, IrBasicBlock deleteBlock, HashSet<IrBasicBlock> visited) {
        if (visitBlock == deleteBlock) {
            return;
        }
        visited.add(visitBlock);
        for (IrBasicBlock successor : visitBlock.getSuccessors()) {
            if (!visited.contains(successor) && successor != deleteBlock) {
                this.searchDfs(successor, deleteBlock, visited);
            }
        }
    }

    /**
     * 第三阶段：计算直接支配者 (IDom)。
     * 定义：在所有支配 B 的节点中（不包括 B 自身），离 B “最近”的那个节点。
     */
    private void buildDirectDominator() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock visitBlock : irFunction.getBasicBlocks()) {
                // 遍历所有支配 visitBlock 的块 (dominator)
                for (IrBasicBlock dominator : visitBlock.getDominators()) {
                    // 找出 visitBlock 的支配者集合 与 该 dominator 支配者集合的交集
                    HashSet<IrBasicBlock> sharedDominators = new HashSet<>(visitBlock.getDominators());
                    sharedDominators.retainAll(dominator.getDominators());

                    // 求差集：visitBlock 有而 dominator 没有的支配者
                    HashSet<IrBasicBlock> diffDominators = new HashSet<>(visitBlock.getDominators());
                    diffDominators.removeAll(sharedDominators);

                    // 如果支配者集合的差集只剩下 visitBlock 自己
                    // 说明在该 dominator 和 visitBlock 之间没有其他中间的支配者
                    // 故该 dominator 为 visitBlock 的 IDom
                    if (diffDominators.size() == 1 && diffDominators.contains(visitBlock)) {
                        visitBlock.addDirectDominatorRelationship(dominator);
                        break;
                    }
                }
            }
        }
    }

    /**
     * 第四阶段：计算支配边界 (Dominance Frontier)。
     * 原理：支配边界是支配权“消失”的地方。
     * 如果 A 支配了 B 的某一个前驱，但不严格支配 B 自身，那么 B 就在 A 的支配边界里。
     * 这是 SSA 中放置 Phi 指令的直接物理依据。
     */
    private void buildDominateFrontier() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock visitBlock : irFunction.getBasicBlocks()) {
                List<IrBasicBlock> successors = visitBlock.getSuccessors();
                for (IrBasicBlock successor : successors) {
                    IrBasicBlock currentBlock = visitBlock;
                    // 沿支配树向上回溯：
                    // 如果 successor 的前驱是 visitBlock，但 currentBlock 不严格支配 successor
                    // 那么 successor 就是 currentBlock 支配权的边界节点 (Frontier)
                    while (!successor.getDominators().contains(currentBlock) || currentBlock == successor) {
                        currentBlock.addDominateFrontier(successor);
                        currentBlock = currentBlock.getDirectDominator();
                        if (currentBlock == null) {
                            break;
                        }
                    }
                }
            }
        }
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：支配关系分析 (Dominance Analysis) 实现原理
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 支配关系是所有全局优化的基础。通过解析基本块的跳转关系，不仅能还原程序的控制流，
 * 还能通过支配性（Dominance）推导出指令执行的先后约束。
 *
 * 【实现步骤】：
 * 1. 节点删除法计算支配性 (Dominance)：
 * - 若节点 A 支配节点 B，则所有流向 B 的路径必须经过 A。
 * - 算法：从入口节点（Entry）出发做 DFS 遍历，若人为禁止经过 A，则所有变得无法访问的
 * 节点都被 A 支配。
 *
 * 2. 构造支配树 (Dominator Tree)：
 * - 每一个节点（除 Entry 外）都有且仅有一个“直接支配者 (IDom)”。
 * - IDom 是除了节点自身以外离它最近的支配者。
 * - 性质：IDom(B) = A 意味着 A 支配 B，且任何其他支配 B 的节点同时也支配 A。
 *
 * 3. 求解支配边界 (Dominance Frontier)：
 * - 物理含义：某节点 A 的支配权刚好能够触及、但不能完全覆盖的地方。
 * - 判定条件：A 支配节点 B 的前驱，但 A 不严格支配 B。
 * - 应用：由于 SSA 形式要求每个变量只有唯一赋值，当多个定义流向同一个支配边界时，
 * 就必须在该位置插入 Phi 函数来合并值。
 *
 * 【常见考点】：
 * - “什么是支配边界？”：支配权消失的首个位置，用于确定 Phi 函数的最佳插入点。
 * - “如何计算 IDom？”：在支配者集合中，排除掉那些还支配着其他支配者的块，剩下的那个
 * 最里层的就是直接支配者。
 * -----------------------------------------------------------------------------
 * -------------
 */
