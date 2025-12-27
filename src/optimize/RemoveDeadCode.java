package optimize;

import midend.llvm.instr.*;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.*;

public class RemoveDeadCode extends Optimizer {
    private final HashMap<IrFunction, HashSet<IrFunction>> calleeMap;
    private final HashMap<IrFunction, HashSet<IrFunction>> callerMap;
    private final HashSet<IrFunction> sideEffectFunctions;

    public RemoveDeadCode() {
        this.calleeMap = new HashMap<>();
        this.callerMap = new HashMap<>();
        this.sideEffectFunctions = new HashSet<>();
    }

    @Override
    public void Optimize() {
        boolean finished = false;
        while (!finished) {
            this.buildFunctionCallMap();                    // 构建函数调用图，识别副作用函数
            finished = this.removeUselessFunction();        // 删除从来没有被调用过的函数
            finished &= this.removeUselessBlock();          // 删除不可达的基本块
            finished &= this.removeUselessCode();           // 基于活跃性删除无用之令
            finished &= this.removeUselessPhi();            // 精简单输入的 Phi 指令
            finished &= this.mergeBlock();                  // 合并只有一个前驱且只有一个后继的块
        }
    }

    private void buildFunctionCallMap() {
        this.calleeMap.clear();
        this.callerMap.clear();
        for (IrFunction irFunction : irModule.getFunctionList()) {
            this.calleeMap.put(irFunction, new HashSet<>());
            this.callerMap.put(irFunction, new HashSet<>());
        }
        this.dfsSideFunction(irModule.getMainFunction(), new HashSet<>());
    }

    // 如果函数调用了 IO 函数 (putint 等)，则标记为 sideEffectFunctions
    // 如果函数里有 Store 指令 (修改内存)，则标记为 sideEffectFunctions
    // 如果函数 A 调用了 函数 B，且 B 有副作用，则 A 也有副作用
    private void dfsSideFunction(IrFunction visitFunction, HashSet<IrFunction> visited) {
        if (visited.contains(visitFunction)) {
            return;
        }
        visited.add(visitFunction);

        if (visitFunction.isBuiltIn()) {
            String funcName = visitFunction.getName();
            if (Set.of("getint", "putint", "putch", "putstr").contains(funcName)) {
                sideEffectFunctions.add(visitFunction);
            }
            return;
        }

        for (IrBasicBlock block : visitFunction.getBasicBlocks()) {
            for (Instruction instruction : block.getInstructions()) {
                if (instruction instanceof CallInstr callInstr) {
                    IrFunction callee = callInstr.getCalledFunction();
                    this.dfsSideFunction(callee, visited);

                    this.calleeMap.get(visitFunction).add(callee);
                    this.callerMap.get(callee).add(visitFunction);

                    if (this.sideEffectFunctions.contains(callee)) {
                        this.sideEffectFunctions.add(visitFunction);
                    }
                } else if (isIOInstruction(instruction) || instruction instanceof StoreInstr) {
                    this.sideEffectFunctions.add(visitFunction);
                }
            }
        }
    }

    private boolean removeUselessFunction() {
        boolean finished = true;

        Iterator<IrFunction> iterator = irModule.getFunctionList().iterator();
        while (iterator.hasNext()) {
            IrFunction irFunction = iterator.next();
            if (!irFunction.isMainFunction() && this.callerMap.get(irFunction).isEmpty()) {
                iterator.remove();
                finished = false;
            }
        }
        return finished;
    }

    private boolean removeUselessBlock() {
        boolean finished = true;
        for (IrFunction irFunction : irModule.getFunctionList()) {
            Iterator<IrBasicBlock> iterator = irFunction.getBasicBlocks().iterator();
            while (iterator.hasNext()) {
                IrBasicBlock visitBlock = iterator.next();

                // 如果这个块不是 Entry 块，而且这个基本块没有前驱块，则这个是不可达的基本块
                if (visitBlock.getPredecessors().isEmpty() && !visitBlock.isEntryBlock()) {
                    for (IrBasicBlock successor : visitBlock.getSuccessors()) {
                        successor.getPredecessors().remove(visitBlock);
                        for (Instruction nextInstr : successor.getInstructions()) {
                            if (nextInstr instanceof PhiInstr phiInstr) {
                                phiInstr.removeBlock(visitBlock);
                            } else {
                                break;
                            }
                        }
                    }
                    for (Instruction instruction : visitBlock.getInstructions()) {
                        instruction.removeAllValueUse();
                    }
                    finished = false;
                    iterator.remove();
                }
            }
        }
        return finished;
    }


    private boolean removeUselessCode() {
        boolean finished = true;
        HashSet<Instruction> activeInstrSet = this.getActiveInstrSet();

        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock block : irFunction.getBasicBlocks()) {
                Iterator<Instruction> iterator = block.getInstructions().iterator();
                while (iterator.hasNext()) {
                    Instruction instruction = iterator.next();
                    if (!activeInstrSet.contains(instruction)) {
                        instruction.removeAllValueUse();
                        iterator.remove();
                        finished = false;
                    }
                }
            }
        }
        return finished;
    }

    // 关键指令：程序的“出口”或者“副作用”
    private HashSet<Instruction> getActiveInstrSet() {
        HashSet<Instruction> activeInstrSet = new HashSet<>();
        Stack<Instruction> todoInstrStack = new Stack<>();
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock block : irFunction.getBasicBlocks()) {
                for (Instruction instruction : block.getInstructions()) {
                    if (this.isCriticalInstr(instruction)) {
                        todoInstrStack.push(instruction);
                    }
                }
            }
        }
        while (!todoInstrStack.isEmpty()) {
            Instruction instruction = todoInstrStack.pop();
            activeInstrSet.add(instruction);

            // 找出谁提供了这条指令需要使用的 value
            for (IrValue useValue : instruction.getUseValueList()) {
                // 如果这个是一条指令而且没有被标记成关键指令，则入栈
                if (useValue instanceof Instruction useInstr) {
                    if (!activeInstrSet.contains(useInstr)) {
                        todoInstrStack.push(useInstr);
                    }
                    activeInstrSet.add(useInstr);
                }
            }
        }
        return activeInstrSet;
    }

    private boolean isCriticalInstr(Instruction instruction) {
        return instruction instanceof ReturnInstr ||
                (instruction instanceof CallInstr callInstr
                        && sideEffectFunctions.contains(callInstr.getCalledFunction()))
                ||
                instruction instanceof StoreInstr || isIOInstruction(instruction) ||
                instruction instanceof BranchInstr || instruction instanceof JumpInstr;
    }

    private boolean removeUselessPhi() {
        boolean finished = true;
        for (IrFunction irFunction : irModule.getFunctionList()) {
            for (IrBasicBlock irBasicBlock : irFunction.getBasicBlocks()) {
                Iterator<Instruction> iterator = irBasicBlock.getInstructions().iterator();
                while (iterator.hasNext()) {
                    Instruction instr = iterator.next();
                    if (!(instr instanceof PhiInstr phiInstr)) {
                        continue;
                    }

                    ArrayList<IrValue> phiValueList = phiInstr.getUseValueList();
                    if (phiValueList.size() == 1) {
                        finished = false;
                        phiInstr.modifyAllUsersToNewValue(phiValueList.get(0));
                        phiInstr.removeAllValueUse();
                        iterator.remove();
                    }
                }
            }
        }

        return finished;
    }


    private boolean mergeBlock() {
        boolean finished = true;
        for (IrFunction irFunction : irModule.getFunctionList()) {
            Iterator<IrBasicBlock> iterator = irFunction.getBasicBlocks().iterator();
            while (iterator.hasNext()) {
                IrBasicBlock block = iterator.next();
                if (this.canMergeBlock(block)) {
                    finished = false;
                    IrBasicBlock predecessor = block.getPredecessors().get(0);
                    predecessor.appendBlock(block);
                    iterator.remove();
                }
            }
        }
        return finished;
    }

    // 如果块 A 只能去块 B，且块 B 只能由块 A 进入，则可以合并
    private boolean canMergeBlock(IrBasicBlock block) {
        List<IrBasicBlock> predecessors = block.getPredecessors();
        if (predecessors.size() == 1) {
            IrBasicBlock predecessor = predecessors.get(0);
            return predecessor.getSuccessors().size() == 1 && predecessor.getSuccessors().get(0) == block;
        }
        return false;
    }

    private boolean isIOInstruction(Instruction instruction) {
        if (!(instruction instanceof CallInstr callInstr)) {
            return false;
        }
        String funcName = callInstr.getCalledFunction().getName();
        return Set.of("getint", "putint", "putch", "putstr").contains(funcName);
    }
}
