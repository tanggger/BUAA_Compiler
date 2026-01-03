package optimize;

import midend.llvm.instr.BranchInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.JumpInstr;
import midend.llvm.instr.ReturnInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.HashSet;
import java.util.Iterator;

/**
 * 不可达代码消除 (Unreachable Code Elimination)
 * 该优化 pass 负责两项工作：
 * 1. 消除基本块内部在终结指令 (Terminator: jump, branch, ret) 之后的指令。
 * 2. 消除从函数入口块 (Entry Block) 开始通过控制流无法到达的基本块。
 */
public class RemoveUnReachCode extends Optimizer {
    @Override
    public void Optimize() {
        // 第一步：清理基本块内逻辑上的死代码（终结符后的指令）
        this.removeUnlessJump();
        // 第二步：清理控制流图 (CFG) 中孤立的、不可达的基本块
        this.removeUselessBlock();
    }

    /**
     * 删除基本块结尾跳转/返回指令之后的冗余指令。
     * 在生成的 IR 中，偶尔会因为前端逻辑或之前的优化 Pass
     * 导致在 br/jmp/ret 之后仍然产生了一些指令，这些指令永远不会被执行。
     */
    private void removeUnlessJump() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                boolean hasJump = false;
                Iterator<Instruction> iterator = irBasicBlock.getInstructions().iterator();
                while (iterator.hasNext()) {
                    Instruction instruction = iterator.next();

                    // 如果在此之前已经遇到了终结指令，则后续所有指令都是死代码
                    if (hasJump) {
                        // 解除引用，防止后续对这些死指令的依赖报错，并从块中移除
                        instruction.removeAllValueUse();
                        iterator.remove();
                    }

                    // 检查当前指令是否为终结指令
                    if (instruction instanceof JumpInstr || instruction instanceof BranchInstr
                            || instruction instanceof ReturnInstr) {
                        hasJump = true;
                    }
                }
            }
        }
    }

    /**
     * 删除从函数入口点无法到达的基本块。
     * 通过 DFS 遍历整个控制流图，标记所有可达块，未被标记的块即为“不可达”。
     */
    private void removeUselessBlock() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            // 内置函数通常没有基本块，跳过
            if (!irFunction.isBuiltIn() && !irFunction.getBasicBlocks().isEmpty()) {
                IrBasicBlock entryBlock = irFunction.getBasicBlocks().get(0);
                HashSet<IrBasicBlock> visited = new HashSet<>();

                // 从入口块开始进行深度优先搜索
                this.dfsBlock(entryBlock, visited);

                // 移除所有在 DFS 过程中未能访问到的基本块
                irFunction.getBasicBlocks().removeIf(block -> !visited.contains(block));
            }
        }
    }

    /**
     * 深度优先搜索标记基本块的可达性。
     * 
     * @param block   当前访问的块
     * @param visited 已标记为可达的块集合
     */
    private void dfsBlock(IrBasicBlock block, HashSet<IrBasicBlock> visited) {
        if (visited.contains(block)) {
            return;
        }

        visited.add(block);

        // 获取块的末尾指令，以此确定 CFG 的流向
        Instruction instruction = block.getLastInstruction();
        if (instruction instanceof JumpInstr jumpInstr) {
            // 跳转指令：只有一个明确的后继
            IrBasicBlock targetBlock = jumpInstr.getTarget();
            this.dfsBlock(targetBlock, visited);
        } else if (instruction instanceof BranchInstr branchInstr) {
            // 分支指令：有两个可能的后继（True/False）
            IrBasicBlock trueBlock = branchInstr.getTrueBlock();
            IrBasicBlock falseBlock = branchInstr.getFalseBlock();
            this.dfsBlock(trueBlock, visited);
            this.dfsBlock(falseBlock, visited);
        }
        // 如果是 ReturnInstr，则没有后继，DFS 递归在此终止
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：不可达代码消除 (UCE) 实现原理与流程
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 基于控制流分析（Control Flow Analysis），识别并删除在程序任何执行路径下都无法触达的代码。
 *
 * 【实现流程】：
 * 1. 块内静态扫描：
 * 利用 LLVM IR 终结符（Terminator）的特性。遍历基本块指令，一旦发现 Jump, Branch
 * 或 Return 指令，逻辑上该指令之后的所有指令均为不可执行的死代码，直接予以剔除。
 *
 * 2. 块间路径搜索（基于 DFS）：
 * 将函数视为一个有向图（CFG），以入口块（Entry Block）作为起点进行深度优先搜索。
 * - 凡是能顺着跳转路径访问到的基本块均标记为“可达”。
 * - 搜索结束后，遍历函数的所有块，将未被标记的孤立块从函数中物理删除。
 *
 * 3. 引用一致性维护：
 * 在删除任何指令时，必须执行 `removeAllValueUse()`。这可以确保该指令不再占用其操作数
 * （Operand）的 Use 列表，防止 SSA 环境下的 Use-Def 链条出现脏数据。
 * -----------------------------------------------------------------------------
 * -------------
 */
