package optimize;

import backend.mips.Register;
import midend.llvm.constant.IrConstant;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.MoveInstr;
import midend.llvm.instr.phi.ParallelCopyInstr;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;

/**
 * Phi 指令消除 (Phi Elimination / SSA Deconstruction)
 * 核心目的：将 SSA 形式中的逻辑指令 Phi 转换为目标机器可执行的物理移动指令 (Move)。
 * 核心挑战：处理“并行赋值”语义，避免数据覆盖（Lost Copy）和交换冲突（Swap Problem）。
 */
public class RemovePhi extends Optimizer {
    @Override
    public void Optimize() {
        // 第一步：将 Phi 指令聚合转换为中介性质的并行复制指令 ParallelCopy
        this.convertPhiToParallelCopy();
        // 第二步：将 ParallelCopy 序列化为有序的 Move 指令序列
        this.convertParallelCopyToMove();
    }

    /**
     * 第一阶段：Phi -> ParallelCopy
     * 逻辑：对于每一个基本块，将其开头的所有 Phi 指令按来源块归类，
     * 在来源块的末尾（或中间块）插入一条 ParallelCopy 指令。
     */
    private void convertPhiToParallelCopy() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            ArrayList<IrBasicBlock> blockList = new ArrayList<>(irFunction.getBasicBlocks());
            for (IrBasicBlock irBasicBlock : blockList) {
                if (!(irBasicBlock.getFirstInstruction() instanceof PhiInstr)) {
                    continue;
                }
                ArrayList<IrBasicBlock> predecessors = new ArrayList<>(irBasicBlock.getPredecessors());
                ArrayList<ParallelCopyInstr> copyList = new ArrayList<>();

                // 为每个前驱块准备一个并行复制容器
                for (IrBasicBlock beforeBlock : predecessors) {
                    // 如果是临界边（Critical Edge），即前驱有多个后继且当前块有多个前驱，则需要拆分边
                    ParallelCopyInstr copyInstr = beforeBlock.getSuccessors().size() == 1
                            ? this.insertCopyDirect(beforeBlock)
                            : this.insertCopyToMiddle(beforeBlock, irBasicBlock);
                    copyList.add(copyInstr);
                }

                Iterator<Instruction> iterator = irBasicBlock.getInstructions().iterator();
                while (iterator.hasNext()) {
                    Instruction instr = iterator.next();
                    if (instr instanceof PhiInstr phiInstr) {
                        for (int i = 0; i < predecessors.size(); i++) {
                            IrBasicBlock predBlock = predecessors.get(i);
                            IrValue useValue = phiInstr.getValue(predBlock);

                            if (useValue != null) {
                                // 将 Phi 的映射关系填入对应前驱块的并行复制指令中
                                copyList.get(i).addCopy(useValue, phiInstr);
                            } else {
                                System.err.println("Warning: Phi missing value for block " + predBlock.getName());
                            }
                        }
                        iterator.remove(); // 物理移除 Phi 指令
                    }
                }
            }
        }
    }

    /**
     * 在简单的基本块末尾直接插入并行复制。
     */
    private ParallelCopyInstr insertCopyDirect(IrBasicBlock beforeBlock) {
        ParallelCopyInstr copyInstr = new ParallelCopyInstr(beforeBlock);
        beforeBlock.addInstrBeforeJump(copyInstr);
        return copyInstr;
    }

    /**
     * 拆分临界边，插入中间块。
     * 防止内联后的并行复制逻辑污染其他路径。
     */
    private ParallelCopyInstr insertCopyToMiddle(IrBasicBlock beforeBlock, IrBasicBlock nextBlock) {
        IrBasicBlock middleBlock = IrBasicBlock.addMiddleBlock(beforeBlock, nextBlock);
        ParallelCopyInstr copyInstr = new ParallelCopyInstr(middleBlock);
        middleBlock.addInstrBeforeJump(copyInstr);
        return copyInstr;
    }

    /**
     * 第二阶段：ParallelCopy -> Move 序列
     * 核心挑战在于：ParallelCopy 具有“瞬间完成”的并行语义。
     * 例如 {a <- b, b <- a}，如果直接转成两个 Move，a 的原值会丢失。
     */
    private void convertParallelCopyToMove() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                if (irBasicBlock.haveParallelCopyInstr()) {
                    ParallelCopyInstr copyInstr = irBasicBlock.getAndRemoveParallelCopyInstr();
                    this.convertCopyToMove(copyInstr, irBasicBlock);
                }
            }
        }
    }

    /**
     * 序列化并行复制。
     * 策略：通过引入临时变量（Temporary）来打破循环依赖和资源冲突。
     */
    private void convertCopyToMove(ParallelCopyInstr copyInstr, IrBasicBlock irBasicBlock) {
        ArrayList<MoveInstr> moveList = this.convertCopy(copyInstr, irBasicBlock);
        // 1. 处理数据流循环依赖：例如 {a=b, b=a}，产生一个临时变量备份其中之一
        ArrayList<MoveInstr> circleList = this.checkCircleConflict(copyInstr, irBasicBlock, moveList);

        // 2. 处理寄存器分配后的物理寄存器冲突
        ArrayList<MoveInstr> registerList = this.checkRegisterConflict(moveList, irBasicBlock);

        // 将所有 Move 指令插入到跳转之前（按照：备份指令 -> 主体复制的顺序）
        circleList.addAll(registerList);
        moveList.addAll(0, circleList);
        moveList.forEach(irBasicBlock::addInstrBeforeJump);
    }

    /**
     * 将简单的 ParallelCopy 元素初步转为 Move 列表。
     */
    private ArrayList<MoveInstr> convertCopy(ParallelCopyInstr copyInstr,
            IrBasicBlock irBasicBlock) {
        ArrayList<IrValue> srcList = copyInstr.getSrcList();
        ArrayList<IrValue> dstList = copyInstr.getDstList();

        ArrayList<MoveInstr> moveList = new ArrayList<>();
        for (int i = 0; i < dstList.size(); i++) {
            moveList.add(new MoveInstr(srcList.get(i), dstList.get(i), irBasicBlock));
        }

        return moveList;
    }

    /**
     * 循环冲突检查：
     * 如果 dstValue 在后续的复制中会被作为 srcValue 使用，说明存在依赖环。
     * 此时需要先将 dstValue 备份到一个临时位置，防止被覆盖。
     */
    private ArrayList<MoveInstr> checkCircleConflict(
            ParallelCopyInstr copyInstr, IrBasicBlock irBasicBlock, ArrayList<MoveInstr> moveList) {
        ArrayList<IrValue> dstList = copyInstr.getDstList();

        ArrayList<MoveInstr> fixList = new ArrayList<>();
        HashSet<IrValue> valueRecord = new HashSet<>();
        int originalSize = moveList.size();

        for (int i = 0; i < originalSize; i++) {
            IrValue dstValue = dstList.get(i);

            if (!(dstValue instanceof IrConstant) && !valueRecord.contains(dstValue)) {
                if (this.haveCircleConflict(copyInstr, i)) {
                    IrValue middleValue = new IrValue(dstValue.getType(),
                            dstValue.getName() + "_tmp");
                    MoveInstr backupMove = new MoveInstr(dstValue, middleValue, irBasicBlock);

                    for (MoveInstr moveInstr : moveList) {
                        if (moveInstr.getSrcValue().equals(dstValue)) {
                            moveInstr.setSrcValue(middleValue);
                        }
                    }
                    fixList.add(backupMove);
                }
                valueRecord.add(dstValue);
            }
        }
        return fixList;
    }

    /**
     * 判定是否存在后向依赖。
     */
    private boolean haveCircleConflict(ParallelCopyInstr copyInstr, int index) {
        ArrayList<IrValue> srcList = copyInstr.getSrcList();
        ArrayList<IrValue> dstList = copyInstr.getDstList();
        IrValue dstValue = dstList.get(index);
        for (int i = index + 1; i < srcList.size(); i++) {
            if (srcList.get(i).equals(dstValue)) {
                return true; // 我的目的操作数，是别人待会儿要用的源操作数 -> 冲突
            }
        }
        return false;
    }

    /**
     * 寄存器级冲突检查（处理已分配物理寄存器的情况）。
     */
    private ArrayList<MoveInstr> checkRegisterConflict(ArrayList<MoveInstr> moveList,
            IrBasicBlock irBasicBlock) {
        ArrayList<MoveInstr> fixList = new ArrayList<>();
        HashSet<IrValue> valueRecord = new HashSet<>();
        for (int i = moveList.size() - 1; i >= 0; i--) {
            IrValue srcValue = moveList.get(i).getSrcValue();
            if (!(srcValue instanceof IrConstant) && !valueRecord.contains(srcValue)) {
                if (this.haveRegisterConflict(moveList, i, irBasicBlock)) {
                    IrValue middleValue = new IrValue(srcValue.getType(),
                            srcValue.getName() + "_tmp");
                    for (MoveInstr moveInstr : moveList) {
                        if (moveInstr.getSrcValue() == srcValue) {
                            moveInstr.setSrcValue(middleValue);
                        }
                    }
                    MoveInstr moveInstr = new MoveInstr(srcValue, middleValue, irBasicBlock);
                    fixList.add(moveInstr);
                }
                valueRecord.add(srcValue);
            }
        }
        return fixList;
    }

    /**
     * 判定是否存在寄存器覆盖风险。
     */
    private boolean haveRegisterConflict(ArrayList<MoveInstr> moveList, int index,
            IrBasicBlock irBasicBlock) {
        HashMap<IrValue, Register> registerMap = irBasicBlock.getParentFunction().getValueRegisterMap();
        IrValue srcValue = moveList.get(index).getSrcValue();
        Register srcRegister = registerMap.get(srcValue);

        if (srcRegister != null) {
            for (int i = 0; i < index; i++) {
                IrValue dstValue = moveList.get(i).getDstValue();
                Register dstRegister = registerMap.get(dstValue);
                if (dstRegister != null && dstRegister.equals(srcRegister)) {
                    return true;
                }
            }
        }
        return false;
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：Phi 指令消除 (Remove Phi / SSA Deconstruction) 实现原理
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * SSA 形式中的 Phi 指令是一种硬件无法直接实现的“伪指令”。SSA 销毁过程的核心是将 Phi
 * 的数据传递抽象为并行的 Move。必须小心处理“并行性”，确保所有赋值在这一块执行结束时，
 * 就好像是一次性完成的一样，而不是顺序完成（顺序会导致变量被中途覆盖）。
 *
 * 【实现流程】：
 * 1. 拆分临界边 (Critical Edge Splitting)：
 * - 既然要在边上进行 Move，如果一条边既对应前驱的多个出口，又对应后继的多个入口，
 * 直接插 Move 会影响其他控制流路径。解决方法是插入一个“中间块 (Middle Block)”。
 *
 * 2. 构造并行复制 (Parallel Copy)：
 * - 扫描基本块开头的 Phi，按照前驱块将赋值对 [src, dst] 分组。
 * - 在前驱块（或新生成的中间块）末尾插入 `ParallelCopy` 占位符。
 *
 * 3. 并行序列化 (Serialization)：
 * - 这是本模块最难点。将 ParallelCopy 转化为顺序 Move 列表。
 * - 数据冲突处理：如果遇到 `a = b; b = a;` 这样的交换。
 * - 识别环依赖：如果当前的 dst 在之后的 Move 中被作为 src 使用，则说明有环。
 * - 解决方案：引入一个临时变量（Temporary），先将冲突的变量备份，再进行后续操作。
 *
 * 4. 寄存器同步：
 * - 如果此时已经完成了寄存器分配，还需确保生成的 Move 指令不会因物理寄存器覆盖而失效。
 * -----------------------------------------------------------------------------
 * -------------
 */
