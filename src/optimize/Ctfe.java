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
 * 核心目的：在编译期间通过模拟解释执行，计算出参数为常量的函数调用结果，并用常量替换该调用。
 * 特色功能：
 * 1. 真·IR 解释器：支持算术、比较、分支跳转、Phi 等核心 IR 指令的模拟。
 * 2. 内存模拟：支持局部变量 (alloca) 的写 (store) 与 读 (load)。
 * 3. 递归与记忆化：支持递归调用，并使用记忆化搜索 (Memoization) 大幅提升类似斐波那契数列的计算速度。
 * 4. 全局常量支持：支持从只读全局常量/数组中读取数据。
 */
public class Ctfe extends Optimizer {
    // 标记哪些函数被判定为“纯净可计算”的
    private final Set<IrFunction> evaluableFunctions = new HashSet<>();
    // 记忆化哈希表：Map<函数, Map<参数列表, 返回值>>
    private final Map<IrFunction, Map<List<Integer>, Integer>> memoMap = new HashMap<>();
    private int recursionDepth = 0;
    private final int MAX_DEPTH = 1000; // 最大递归深度限制，防止编译器因死循环或过深递归崩溃

    @Override
    public void Optimize() {
        // 第一阶段：识别所有不含副作用、可被安全执行的函数
        findEvaluableFunctions();

        boolean changed = true;
        while (changed) {
            changed = false;
            for (IrFunction function : irModule.getFunctionList()) {
                for (IrBasicBlock block : function.getBasicBlocks()) {
                    // 复制一份指令列表，避免遍历时修改导致的 ConcurrentModificationException
                    List<Instruction> instructions = new ArrayList<>(block.getInstructions());
                    for (Instruction instr : instructions) {
                        if (instr instanceof CallInstr call) {
                            IrFunction callee = call.getCalledFunction();
                            // 如果该函数可执行，且所有实参都是常量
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
                                    // 进入解释执行引擎
                                    Integer result = evaluate(callee, argValues);
                                    if (result != null) {
                                        // 用计算出的常量结果替换该函数调用，并标记代码已改变（可能触发连锁折叠）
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
     * 识别所有“纯净”函数（不涉及外部副作用，仅操作局部变量或读取全局常量）
     */
    private void findEvaluableFunctions() {
        evaluableFunctions.clear();
        // 1. 初步筛选：不包含 IO、不包含对外部非只读内存的修改
        for (IrFunction f : irModule.getFunctionList()) {
            if (!f.isBuiltIn() && checkIsEvaluable(f)) {
                evaluableFunctions.add(f);
            }
        }

        // 2. 闭包传播：如果 A 调用了 B，且 B 被剔除，则 A 也要被剔除。迭代直到达到固定点。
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
     * 检查函数内部指令是否安全可模拟。
     * SysY 约束下，只要不写全局变量、不写指针参数指向的内存、不调外部函数，即可视为安全。
     */
    private boolean checkIsEvaluable(IrFunction f) {
        if (f.getBasicBlocks().isEmpty())
            return false;
        for (IrBasicBlock bb : f.getBasicBlocks()) {
            for (Instruction i : bb.getInstructions()) {
                if (i instanceof CallInstr) {
                    continue; // 调用关系延迟到 findEvaluableFunctions 整体迭代处理
                }
                // Store 必须是针对本地 alloca 的空间进行修改
                if (i instanceof StoreInstr store) {
                    if (!isPointerOriginatingFromLocal(store.getPointer())) {
                        return false;
                    }
                }
                // Load 只要是指向本地空间或全局只读常量就是安全的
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
     * 核心模拟执行器 (IR Interpreter)：解释执行 IR 基本块和指令流。
     * 本质上是在编译期实现了一个微型的“虚拟机”。
     */
    private Integer evaluate(IrFunction f, List<Integer> currentArgs) {
        if (recursionDepth++ > MAX_DEPTH) {
            recursionDepth--;
            return null;
        }

        // 1. 记忆化检查：避免计算已经算过的调用
        memoMap.putIfAbsent(f, new HashMap<>());
        if (memoMap.get(f).containsKey(currentArgs)) {
            recursionDepth--;
            return memoMap.get(f).get(currentArgs);
        }

        // 2. 初始化寄存器映射 (valueMap) 和栈空间 (stackFrame)
        Map<IrValue, Object> valueMap = new HashMap<>();
        Map<AllocateInstr, int[]> stackFrame = new HashMap<>();

        // 绑定形参到实参值
        for (int i = 0; i < f.getParameters().size(); i++) {
            valueMap.put(f.getParameters().get(i), currentArgs.get(i));
        }

        IrBasicBlock currentBB = f.getBasicBlocks().get(0);
        IrBasicBlock prevBB = null;

        // 3. 执行控制流循环
        while (true) {
            // 同一基本块的 Phi 必须同时读取前驱块的值，再一起写入结果。
            Map<IrValue, Object> phiValues = new HashMap<>();
            for (Instruction instr : currentBB.getInstructions()) {
                if (!(instr instanceof PhiInstr phi)) {
                    break;
                }
                IrValue incoming = phi.getValue(prevBB);
                phiValues.put(phi, valueMap.containsKey(incoming) ? valueMap.get(incoming) : getInt(incoming, valueMap));
            }
            valueMap.putAll(phiValues);

            for (Instruction instr : currentBB.getInstructions()) {
                if (instr instanceof PhiInstr) {
                    continue;
                } else if (instr instanceof AluInstr alu) {
                    // 模拟算术运算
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
                    // 模拟比较运算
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
                } else if (instr instanceof AllocateInstr alloca) {
                    // 模拟栈空间分配
                    int size = 1;
                    if (alloca.getAllocatedType() instanceof IrArrayType at)
                        size = at.getLength();
                    stackFrame.put(alloca, new int[size]);
                    valueMap.put(alloca, new Pointer(alloca, 0));
                } else if (instr instanceof GepInstr gep) {
                    // 模拟指针偏移计算 (Simplified)
                    Pointer base = getPointer(gep.getBasePointer(), valueMap);
                    int totalOffset = 0;
                    if (gep.getIndices().size() > 1) {
                        totalOffset = getInt(gep.getIndices().get(gep.getIndices().size() - 1), valueMap);
                    } else {
                        totalOffset = getInt(gep.getIndices().get(0), valueMap);
                    }
                    valueMap.put(gep, new Pointer(base.base, base.offset + totalOffset));
                } else if (instr instanceof StoreInstr store) {
                    // 模拟全局/局部写入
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
                    // 模拟读取（优先查找本地栈，找不到查找全局常量）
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
                    // 模拟条件分支，更新当前基本块并跳出指令循环
                    int cond = getInt(br.getCondition(), valueMap);
                    prevBB = currentBB;
                    currentBB = (cond != 0) ? br.getTrueBlock() : br.getFalseBlock();
                    break;
                } else if (instr instanceof JumpInstr jmp) {
                    // 模拟无条件跳转
                    prevBB = currentBB;
                    currentBB = jmp.getTarget();
                    break;
                } else if (instr instanceof ReturnInstr ret) {
                    // 返回计算结果并记录到记忆表
                    Integer returnVal = ret.hasReturnValue() ? getInt(ret.getReturnValue(), valueMap) : 0;
                    memoMap.get(f).put(currentArgs, returnVal);
                    recursionDepth--;
                    return returnVal;
                } else if (instr instanceof CallInstr call) {
                    // 模拟递归函数调用
                    List<Integer> callArgs = new ArrayList<>();
                    for (IrValue arg : call.getArguments())
                        callArgs.add(getInt(arg, valueMap));
                    Integer res = evaluate(call.getCalledFunction(), callArgs);
                    if (res == null) {
                        recursionDepth--;
                        return null;
                    }
                    valueMap.put(call, res);
                } else if (instr instanceof ExtendInstr || instr instanceof TruncInstr) {
                    valueMap.put(instr, getInt(instr.getUseValue(0), valueMap));
                } else {
                    // 遇到无法处理的复杂指令（如副作用 I/O 等），终止模拟
                    recursionDepth--;
                    return null;
                }
            }
        }
    }

    /**
     * 辅助工具：获取变量或常量的整型数值
     */
    private int getInt(IrValue value, Map<IrValue, Object> valueMap) {
        if (value instanceof IrConstantInt ci)
            return ci.getValue();
        Object o = valueMap.get(value);
        return (o instanceof Integer) ? (Integer) o : 0;
    }

    /**
     * 辅助工具：获取变量或常量的模拟指针地址
     */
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

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：编译期函数执行 (CTFE) 实现原理
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * CTFE 通过在编译器内部实现一个“解释执行引擎”，在编译阶段计算出那些输入参数确定的函数调用结果。
 * 这相当于将程序的执行负担从运行期提前到了编译期，由于结果直接变成常量，能极大触发后续的
 * 常量折叠 (GVN) 和死代码消除 (DCE)。
 *
 * 【核心流程】：
 * 1. 纯净性分析 (Impure Analysis)：
 * - 寻找不含外部副作用（如不写外部指针、不写全局变量、不调 I/O 函数）的函数。
 * - 只有这类函数在输入一致时，输出才具有确定性，可以被安全模拟。
 *
 * 2. IR 解释执行 (Simulation Engine)：
 * - 建立环境变量映射 (ValueMap)，记录每个虚拟寄存器的实时值。
 * - 维护模拟栈帧 (Stack frame)，处理 `alloca` 分配的内存读写。
 * - 支持 Phi 节点运算：需要记录“上一个到访的基本块”来确定 Phi 的取值。
 *
 * 3. 性能增强策略：
 * - 记忆化搜索 (Memoization)：利用 HashMap 存储 `(函数, 参数列表) -> 返回值` 的映射。
 * 对于斐波那契这类存在大量重复调用的递归函数，提速极其巨大。
 * - 递归深度限制：设置阈值（如 1000），防止在处理死循环代码时导致编译器死锁。
 *
 * 【应用场景】：
 * - 题目中存在复杂的计算密集型函数，且参数在编译期已知（如 Fibonacci, Factorial）。
 * - 结合全局常量数组读取，可以预处理出数组相关的复杂逻辑。
 * -----------------------------------------------------------------------------
 * -------------
 */
