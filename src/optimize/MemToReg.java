package optimize;

import midend.llvm.instr.AllocateInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;

import java.util.ArrayList;

/**
 * 内存操作转寄存器 (MemToReg / SSA Construction)
 * 核心目的：将原本在栈上分配 (alloca) 的局部变量提升为 SSA 虚拟寄存器。
 * 作用：这是从非 SSA 到 SSA 形式转换的核心入口，能够消除冗余的 load/store，使后续各种数据流优化成为可能。
 */
public class MemToReg extends Optimizer {
    @Override
    public void Optimize() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            if (!irFunction.isBuiltIn()) {
                IrBasicBlock entryBlock = irFunction.getBasicBlocks().get(0);
                for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                    // 拷贝一份指令列表，防止在循环中修改列表导致 ConcurrentModificationException
                    ArrayList<Instruction> instrList = new ArrayList<>(irBasicBlock.getInstructions());
                    for (Instruction instr : instrList) {
                        // 这条指令是否是一个可以提升为寄存器的变量定义
                        // 在 SysY 中，通常指非数组的局部变量
                        if (this.isValueAllocate(instr)) {
                            // 创建一个 InsertPhi 对象来处理这个特定的 alloca 指令
                            // 实际的 Phi 插入和变量重命名逻辑封装在 InsertPhi 类中
                            InsertPhi insertPhi = new InsertPhi((AllocateInstr) instr, entryBlock);
                            insertPhi.addPhi();
                        }
                    }
                }
            }
        }
    }

    /**
     * 判断 alloca 指令所分配的空间是否可以提升为寄存器。
     * 只有“标量”类型的局部变量（非数组）才能直接提升。
     */
    private boolean isValueAllocate(Instruction instr) {
        if (instr instanceof AllocateInstr allocateInstr) {
            IrType targetType = ((IrPointerType) allocateInstr.getType()).getTargetType();
            return !(targetType instanceof IrArrayType);
        }
        return false;
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：MemToReg & SSA 构造实现原理与流程
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * MemToReg 是进入 SSA 形式的通行证。它将对内存地址的访问（load/store）转换为对
 * 虚拟寄存器的直接操作。通过计算支配边界（Dominance Frontier），在必要的位置插入
 * Phi 指令，解决控制流汇合时的值一致性问题。
 *
 * 【核心流程（三阶段 SSA 构造）】：
 * 1. 变量分析 (Analysis Phase)：
 * - 找到所有的 `alloca` 指令，并收集它们在哪些块中被定义 (Store) 和被引用 (Load)。
 *
 * 2. Phi 指令插入 (Phi Insertion)：
 * - 使用“支配边界算法 (Dominance Frontier Algorithm)”。
 * - 对于变量 v，如果它在块 B 中被定义，那么在 B 的所有支配边界节点及其后继节点的
 * 支配边界节点上，都需要插入 Phi 指令，迭代直到不再增加。
 *
 * 3. 变量重命名 (Renaming Phase)：
 * - 核心是一个基于支配树的 DFS 遍历。
 * - 进入块时：
 * - 处理 Phi：将 Phi 指令赋值给变量当前最新的名字。
 * - 处理 Store：更新变量当前最新的名字（压栈）。
 * - 处理 Load：将 Load 的结果替换为变量当前最新的名字。
 * - 填充后继 Phi：为当前块所有后继节点的 Phi 指令填充来自本块的分量。
 * - 递归子树：访问支配树中的子节点。
 * - 回溯：弹出当前块内产生的重命名信息，恢复现场。
 *
 * 【注意事项】：
 * - 为什么要 MemToReg？提升后的代码不含 load/store 局部变量操作，极大简化了 GVN、DCE
 * 等优化的复杂度。
 * - 数组为什么不能提升？因为数组索引是动态的，属于存储器别名分析 (Alias Analysis)
 * 范畴，SSA 通常只处理确定的标量。
 * -----------------------------------------------------------------------------
 * -------------
 */
