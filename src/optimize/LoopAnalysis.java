package optimize;

import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.HashSet;
import java.util.Stack;

/**
 * 循环分析 (Loop Analysis)
 * 核心目的：识别程序控制流图 (CFG) 中的自然循环 (Natural Loops)，并计算每个基本块的循环嵌套深度。
 * 循环深度信息是后续优化（如寄存器分配权重计算、GCM/LICM 等）的关键依据。
 */
public class LoopAnalysis extends Optimizer {
    @Override
    public void Optimize() {
        for (IrFunction function : irModule.getFunctionList()) {
            if (function.isBuiltIn())
                continue;
            analyzeLoopDepth(function);
        }
    }

    /**
     * 计算并设置函数中每个基本块的循环深度。
     * 算法基础：识别回边 (Back-edge)。若存在一条边 u -> v，且 v 支配 u，则该边为回边。
     */
    private void analyzeLoopDepth(IrFunction function) {
        // 1. 初始化分配：将所有的块的深度置成 0
        for (IrBasicBlock block : function.getBasicBlocks()) {
            block.setLoopDepth(0);
        }

        // 2. 遍历所有边 (u -> v)，寻找回边
        for (IrBasicBlock u : function.getBasicBlocks()) {
            for (IrBasicBlock v : u.getSuccessors()) {
                // 如果 v 支配 u，则发现一个以 v 为回边目标（头），u 为回边起点（尾）的自然循环
                if (isDominator(v, u)) {
                    markLoop(u, v);
                }
            }
        }
    }

    /**
     * 判定 root 是否支配 node。
     * 算法原理：在支配树中，如果 root 支配 node，则从 node 沿着直接支配者 (IDom) 链条向上搜寻必然能遇到 root。
     */
    private boolean isDominator(IrBasicBlock root, IrBasicBlock node) {
        IrBasicBlock curr = node;
        while (curr != null && curr != root) {
            curr = curr.getDirectDominator();
        }
        return curr == root;
    }

    /**
     * 识别自然循环的成员并增加它们的循环深度。
     * 算法步骤：从回边起点 (tail) 开始逆向遍历前驱，直到触达回边目标 (header)。
     */
    private void markLoop(IrBasicBlock tail, IrBasicBlock header) {
        HashSet<IrBasicBlock> loopBody = new HashSet<>();
        Stack<IrBasicBlock> workList = new Stack<>();

        loopBody.add(header);
        if (!tail.equals(header)) {
            loopBody.add(tail);
            workList.push(tail);
        }

        // 逆向遍历：寻找所有能不经过 header 而到达 tail 的块
        while (!workList.isEmpty()) {
            IrBasicBlock curr = workList.pop();
            for (IrBasicBlock pred : curr.getPredecessors()) {
                if (!loopBody.contains(pred)) {
                    loopBody.add(pred);
                    workList.push(pred);
                }
            }
        }

        // 累加深度：循环体内的所有块深度加 1
        for (IrBasicBlock block : loopBody) {
            block.setLoopDepth(block.getLoopDepth() + 1);
        }
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：循环分析与循环深度 (Loop Analysis) 实现原理
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 本优化基于“自然循环（Natural Loop）”的定义。自然循环具有唯一的入口（Header），并包含
 * 至少一条回边（Back-edge）。通过识别回边，可以精确地锁定循环的边界。
 *
 * 【实现流程】：
 * 1. 识别回边：
 * - 回边定义：一条从节点 u 指向节点 v 的边，如果 v 支配 u（即所有到达 u 的路径必经过 v），
 * 则此边 u -> v 为回边，v 为循环头（Header）。
 *
 * 2. 构造循环体：
 * - 给定回边 u -> v，循环体由 v 以及所有能够不经过 v 而到达 u 的节点组成。
 * - 实现手段：从尾节点 u 开始执行逆向 DFS/BFS（利用前驱关系 Predecessors），
 * 直到回到头节点 v 为止，中间访问过的所有节点即构成该自然循环的成员。
 *
 * 3. 计算循环深度 (Loop Depth)：
 * - 初始化所有块深度为 0。
 * - 每当识别出一个自然循环，将其循环体内所有基本块的 `loopDepth` 属性加 1。
 * - 结果：嵌套循环中的块会被多次累加，从而反映其实际的嵌套层次。
 *
 * 【应用场景】：
 * 1. 寄存器分配：在计算变量权重时，通常乘以 `10 ^ loopDepth`，确保循环内的变量优先占用寄存器。
 * 2. 代码运动 (GCM/LICM)：利用循环深度信息，将指令从深度较大的块移动到深度较小的块。
 * -----------------------------------------------------------------------------
 * -------------
 */
