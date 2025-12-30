package optimize;

import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantArray;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrGlobalValue;
import midend.llvm.value.IrValue;
import midend.llvm.type.IrArrayType;

import java.util.*;

/**
 * 编译期函数解释执行 (Compile-Time Function Execution, CTFE)
 * 增强版功能支持：
 * 1. 全局常量标量与数组的读取
 * 2. 局部栈内存分配 (alloca)
 * 3. 局部内存的写 (store) 与 读 (load) 模拟
 * 4. 复杂的控制流、循环以及带记忆化搜索的递归处理
 */
public class Ctfe extends Optimizer {
    private final Set<IrFunction> evaluableFunctions = new HashSet<>();
    private final Map<IrFunction, Map<List<Integer>, Integer>> memoMap = new HashMap<>();
    private int recursionDepth = 0;
    private final int MAX_DEPTH = 1000; // 最大递归深度限制，防止编译器死循环

    @Override
    public void Optimize() {
        findEvaluableFunctions();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (IrFunction function : irModule.getFunctionList()) {
                for (IrBasicBlock block : function.getBasicBlocks()) {
                    // 复制一份指令列表，避免遍历时修改导致的并发修改异常
                    List<Instruction> instructions = new ArrayList<>(block.getInstructions());
                    for (Instruction instr : instructions) {
                        if (instr instanceof CallInstr call) {
                            IrFunction callee = call.getCalledFunction();
                            // 如果该函数被标记为可执行，且参数全为常量
                            if (evaluableFunctions.contains(callee)) {
                                List<IrValue> args = call.getArguments();
                                boolean allConst = true;
                                List<Integer> argValues = new ArrayList<>();
                                for (IrValue arg : args) {
                                    if (arg instanceof IrConstantInt constInt) {
                                        argValues.add(constInt.getValue());
                                    } else {
                                        allConst = false;
                                        break;
                                    }
                                }

                                if (allConst) {
                                    recursionDepth = 0;
                                    Integer result = evaluate(callee, argValues);
                                    if (result != null) {
                                        // 用计算出的常量结果替换该函数调用
                                        call.modifyAllUsersToNewValue(new IrConstantInt(call.getType(), result));
                                        instr.removeFromParent();
                                        changed = true;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 识别所有不涉及副作用、可以在编译期安全执行的函数
     */
    private void findEvaluableFunctions() {
        evaluableFunctions.clear();
        for (IrFunction f : irModule.getFunctionList()) {
            if (!f.isBuiltIn() && checkIsEvaluable(f)) {
                evaluableFunctions.add(f);
            }
        }

        // 迭代处理循环调用：如果一个函数调用了非可执行函数，它自己也要被剔除
        boolean changed = true;
        while (changed) {
            changed = false;
            Iterator<IrFunction> it = evaluableFunctions.iterator();
            while (it.hasNext()) {
                IrFunction f = it.next();
                boolean callsImpure = false;
                for (IrBasicBlock bb : f.getBasicBlocks()) {
                    for (Instruction i : bb.getInstructions()) {
                        if (i instanceof CallInstr call) {
                            if (!evaluableFunctions.contains(call.getCalledFunction())) {
                                callsImpure = true;
                                break;
                            }
                        }
                    }
                    if (callsImpure)
                        break;
                }
                if (callsImpure) {
                    it.remove();
                    changed = true;
                }
            }
        }
    }

    /**
     * 初步判定一个函数是否具备可执行性质（局部分析）
     */
    private boolean checkIsEvaluable(IrFunction f) {
        if (f.getBasicBlocks().isEmpty())
            return false;
        for (IrBasicBlock bb : f.getBasicBlocks()) {
            for (Instruction i : bb.getInstructions()) {
                // 暂时略过 Call，在 findEvaluableFunctions 的迭代步中处理
                if (i instanceof CallInstr call) {
                    continue;
                }
                // 检查 Store 的目标是否安全：目前只允许 Store 到当前函数局部 alloca 出来的内存中
                if (i instanceof StoreInstr store) {
                    if (!isPointerOriginatingFromLocal(store.getPointer())) {
                        return false;
                    }
                }
                // 加载 (Load) 操作是安全的，前提是指针指向局部变量或常量全局变量
                if (i instanceof LoadInstr load) {
                    if (!isPointerSafeToRead(load.getPointer())) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * 判断指针是否来源于当前函数的本地分配 (alloca)
     */
    private boolean isPointerOriginatingFromLocal(IrValue ptr) {
        if (ptr instanceof AllocateInstr)
            return true;
        if (ptr instanceof GepInstr gep)
            return isPointerOriginatingFromLocal(gep.getBasePointer());
        return false;
    }

    /**
     * 判断指针是否是只读且安全的（来自本地或全局常量）
     */
    private boolean isPointerSafeToRead(IrValue ptr) {
        if (isPointerOriginatingFromLocal(ptr))
            return true;
        if (ptr instanceof IrGlobalValue gv)
            return gv.isConst();
        if (ptr instanceof GepInstr gep)
            return isPointerSafeToRead(gep.getBasePointer());
        return false;
    }

    /**
     * 核心模拟执行器：解释执行 IR 指令流
     */
    private Integer evaluate(IrFunction f, List<Integer> currentArgs) {
        if (recursionDepth++ > MAX_DEPTH) {
            recursionDepth--;
            return null;
        }

        // 记忆化搜索：避免重复计算相同的函数调用
        memoMap.putIfAbsent(f, new HashMap<>());
        if (memoMap.get(f).containsKey(currentArgs)) {
            recursionDepth--;
            return memoMap.get(f).get(currentArgs);
        }

        Map<IrValue, Object> valueMap = new HashMap<>(); // 存储指令结果（Integer 或 Pointer）
        Map<AllocateInstr, int[]> stackFrame = new HashMap<>(); // 模拟本地内存堆栈

        // 绑定函数参数
        for (int i = 0; i < f.getParameters().size(); i++) {
            valueMap.put(f.getParameters().get(i), currentArgs.get(i));
        }

        IrBasicBlock currentBB = f.getBasicBlocks().get(0);
        IrBasicBlock prevBB = null;

        while (true) {
            for (Instruction instr : currentBB.getInstructions()) {
                if (instr instanceof AluInstr alu) {
                    int v1 = getInt(alu.getOp1(), valueMap);
                    int v2 = getInt(alu.getOp2(), valueMap);
                    int res;
                    try {
                        res = switch (alu.getAluOp()) {
                            case ADD -> v1 + v2;
                            case SUB -> v1 - v2;
                            case MUL -> v1 * v2;
                            case SDIV -> (v2 == 0) ? 0 : v1 / v2;
                            case SREM -> (v2 == 0) ? 0 : v1 % v2;
                            case AND -> v1 & v2;
                            case OR -> v1 | v2;
                        };
                    } catch (ArithmeticException e) {
                        recursionDepth--;
                        return null;
                    }
                    valueMap.put(alu, res);
                } else if (instr instanceof CompareInstr cmp) {
                    int v1 = getInt(cmp.getOp1(), valueMap);
                    int v2 = getInt(cmp.getOp2(), valueMap);
                    boolean res = switch (cmp.getCond()) {
                        case EQ -> (v1 == v2);
                        case NE -> (v1 != v2);
                        case SGT -> (v1 > v2);
                        case SGE -> (v1 >= v2);
                        case SLT -> (v1 < v2);
                        case SLE -> (v1 <= v2);
                    };
                    valueMap.put(cmp, res ? 1 : 0);
                } else if (instr instanceof PhiInstr phi) {
                    IrValue phiVal = phi.getValue(prevBB);
                    valueMap.put(phi, valueMap.containsKey(phiVal) ? valueMap.get(phiVal) : getInt(phiVal, valueMap));
                } else if (instr instanceof AllocateInstr alloca) {
                    // 分配本地模拟空间
                    int size = 1;
                    if (alloca.getAllocatedType() instanceof IrArrayType at)
                        size = at.getLength();
                    stackFrame.put(alloca, new int[size]);
                    valueMap.put(alloca, new Pointer(alloca, 0));
                } else if (instr instanceof GepInstr gep) {
                    // 模拟指针偏移计算
                    Pointer base = getPointer(gep.getBasePointer(), valueMap);
                    int totalOffset = 0;
                    // 简化处理 SysY 的索引计算
                    if (gep.getIndices().size() > 1) {
                        totalOffset = getInt(gep.getIndices().get(gep.getIndices().size() - 1), valueMap);
                    } else {
                        totalOffset = getInt(gep.getIndices().get(0), valueMap);
                    }
                    valueMap.put(gep, new Pointer(base.base, base.offset + totalOffset));
                } else if (instr instanceof StoreInstr store) {
                    // 写本地内存模拟
                    Pointer ptr = getPointer(store.getPointer(), valueMap);
                    int val = getInt(store.getValue(), valueMap);
                    if (ptr.base instanceof AllocateInstr alloca) {
                        int[] mem = stackFrame.get(alloca);
                        if (ptr.offset >= 0 && ptr.offset < mem.length)
                            mem[ptr.offset] = val;
                    } else {
                        recursionDepth--;
                        return null;
                    }
                } else if (instr instanceof LoadInstr load) {
                    // 读内存模拟：支持本地变量和全局常量
                    Pointer ptr = getPointer(load.getPointer(), valueMap);
                    Integer val = null;
                    if (ptr.base instanceof AllocateInstr alloca) {
                        int[] mem = stackFrame.get(alloca);
                        if (ptr.offset >= 0 && ptr.offset < mem.length)
                            val = mem[ptr.offset];
                    } else if (ptr.base instanceof IrGlobalValue gv && gv.isConst()) {
                        val = readGlobal(gv, ptr.offset);
                    }
                    if (val == null) {
                        recursionDepth--;
                        return null;
                    }
                    valueMap.put(load, val);
                } else if (instr instanceof BranchInstr br) {
                    int cond = getInt(br.getCondition(), valueMap);
                    prevBB = currentBB;
                    currentBB = (cond != 0) ? br.getTrueBlock() : br.getFalseBlock();
                    break;
                } else if (instr instanceof JumpInstr jmp) {
                    prevBB = currentBB;
                    currentBB = jmp.getTarget();
                    break;
                } else if (instr instanceof ReturnInstr ret) {
                    Integer returnVal = ret.hasReturnValue() ? getInt(ret.getReturnValue(), valueMap) : 0;
                    memoMap.get(f).put(currentArgs, returnVal);
                    recursionDepth--;
                    return returnVal;
                } else if (instr instanceof CallInstr call) {
                    // 递归模拟执行
                    List<Integer> callArgs = new ArrayList<>();
                    for (IrValue arg : call.getArguments())
                        callArgs.add(getInt(arg, valueMap));
                    Integer res = evaluate(call.getCalledFunction(), callArgs);
                    if (res == null) {
                        recursionDepth--;
                        return null;
                    }
                    valueMap.put(call, res);
                } else if (instr instanceof ExtendInstr ext || instr instanceof TruncInstr) {
                    valueMap.put(instr, getInt(instr.getUseValue(0), valueMap));
                } else {
                    // 遇到无法模拟的指令，放弃优化
                    recursionDepth--;
                    return null;
                }
            }
        }
    }

    private int getInt(IrValue value, Map<IrValue, Object> valueMap) {
        if (value instanceof IrConstantInt ci)
            return ci.getValue();
        Object o = valueMap.get(value);
        return (o instanceof Integer) ? (Integer) o : 0;
    }

    private Pointer getPointer(IrValue value, Map<IrValue, Object> valueMap) {
        if (value instanceof IrGlobalValue gv)
            return new Pointer(gv, 0);
        if (value instanceof AllocateInstr alloca)
            return new Pointer(alloca, 0);
        Object o = valueMap.get(value);
        if (o instanceof Pointer)
            return (Pointer) o;
        return new Pointer(null, 0);
    }

    /**
     * 读取全局常量标量或数组的值
     */
    private Integer readGlobal(IrGlobalValue gv, int offset) {
        IrConstant init = gv.getInitValue();
        if (init instanceof IrConstantInt ci)
            return ci.getValue();
        if (init instanceof IrConstantArray ca) {
            if (offset >= 0 && offset < ca.getElements().size()) {
                IrConstant el = ca.getElements().get(offset);
                if (el instanceof IrConstantInt ci)
                    return ci.getValue();
            }
        }
        return null;
    }

    /**
     * 内部模拟地址类，记录基地址和偏移量
     */
    private static class Pointer {
        IrValue base; // 指向本地分配 (AllocateInstr) 或全局变量 (IrGlobalValue)
        int offset;

        Pointer(IrValue base, int offset) {
            this.base = base;
            this.offset = offset;
        }
    }
}
