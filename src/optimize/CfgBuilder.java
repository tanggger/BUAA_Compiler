package optimize;

import midend.llvm.instr.BranchInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.JumpInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.HashSet;
import java.util.List;

// 对于两个节点 d 和 n
// 如果从 Entry 到 n 的每一条路径都必须经过 d
// 那么我们称 d 支配 n

public class CfgBuilder extends Optimizer {
    @Override
    public void Optimize() {
        this.initFunction();                    // 清空旧数据
        this.buildCfg();                        // 构建基础前驱后继控制流
        this.buildDominateRelationShip();       // 求解支配性
        this.buildDirectDominator();            // 求解直接支配者
        this.buildDominateFrontier();           // 求解支配边界
    }

    private void initFunction() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                irBasicBlock.clearCfg();
            }
        }
    }

    // 通过遍历每一个基本块末尾的跳转指令，建立块与块之间的双向链接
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


    // 如果从入口点到块 B 的所有路径都必须经过块 A，则称 A 支配 B
    // “节点删除法”：如果删除块 A 后，块 B 变得不可达，说明 A 支配 B
    private void buildDominateRelationShip() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            List<IrBasicBlock> blockList = irFunction.getBasicBlocks();
            for (IrBasicBlock deleteBlock : blockList) {
                HashSet<IrBasicBlock> visited = new HashSet<>();
                // 尝试通过 DFS 寻找路径，但禁止经过被“删除”的 deleteBlock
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

    // 在所有支配 B 的节点中（不包括 B 自身），离 B 最近的那个节点称为直接支配者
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

                    // 如果差集只剩下 visitBlock 自己，说明这个 dominator 就是离它最近的那个
                    if (diffDominators.size() == 1 && diffDominators.contains(visitBlock)) {
                        visitBlock.addDirectDominatorRelationship(dominator);
                        break;
                    }
                }
            }
        }
    }

    // 支配边界是支配权“消失”的地方。如果 A 支配了 B 的某一个前驱，但不支配 B 自身，那么 B 就在 A 的支配边界里
    // 放置 SSA Phi 的直接依据
    private void buildDominateFrontier() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock visitBlock : irFunction.getBasicBlocks()) {
                List<IrBasicBlock> successors = visitBlock.getSuccessors();
                for (IrBasicBlock successor : successors) {
                    IrBasicBlock currentBlock = visitBlock;
                    // 沿支配树向上回溯
                    // 如果 successor 的前驱是 visitBlock，但 currentBlock 不支配 successor
                    // 那么 successor 就是 currentBlock 支配权的边界节点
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
