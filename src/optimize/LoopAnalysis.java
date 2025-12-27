package optimize;

import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.HashSet;
import java.util.Stack;

public class LoopAnalysis extends Optimizer {
    @Override
    public void Optimize() {
        for (IrFunction function : irModule.getFunctionList()) {
            if (function.isBuiltIn())
                continue;
            analyzeLoopDepth(function);
        }
    }

    private void analyzeLoopDepth(IrFunction function) {
        // 将所有的块的深度置成 0
        for (IrBasicBlock block : function.getBasicBlocks()) {
            block.setLoopDepth(0);
        }

        for (IrBasicBlock u : function.getBasicBlocks()) {
            for (IrBasicBlock v : u.getSuccessors()) {
                // 如果 v 支配 u，则发现一个以 v 为头，u 为尾的自然循环
                if (isDominator(v, u)) {
                    markLoop(u, v);
                }
            }
        }
    }

    // 如果 root 是 node 的支配者
    // 那么从 node 沿着 DirectDominator 一直往回走，必然能遇到 root
    private boolean isDominator(IrBasicBlock root, IrBasicBlock node) {
        IrBasicBlock curr = node;
        while (curr != null && curr != root) {
            curr = curr.getDirectDominator();
        }
        return curr == root;
    }

    private void markLoop(IrBasicBlock tail, IrBasicBlock header) {
        HashSet<IrBasicBlock> loopBody = new HashSet<>();
        Stack<IrBasicBlock> workList = new Stack<>();

        loopBody.add(header);
        if (!tail.equals(header)) {
            loopBody.add(tail);
            workList.push(tail);
        }

        while (!workList.isEmpty()) {
            IrBasicBlock curr = workList.pop();
            for (IrBasicBlock pred : curr.getPredecessors()) {
                if (!loopBody.contains(pred)) {
                    loopBody.add(pred);
                    workList.push(pred);
                }
            }
        }

        for (IrBasicBlock block : loopBody) {
            block.setLoopDepth(block.getLoopDepth() + 1);
        }
    }
}
