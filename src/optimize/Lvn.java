package optimize;

import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;

/**
 * 值编号优化 (Value Numbering)
 * 核心目的：识别并消除冗余计算（公共子表达式消除）以及进行常量折叠。
 * 本实现涵盖了：
 * 1. 局部值编号 (LVN)：在单个基本块内。
 * 2. 全局值编号 (GVN)：通过支配树遍历扩展到整个函数。
 * 3. 常量折叠 (Constant Folding)：计算操作数均为常量的指令。
 * 4. 代数恒等式简化 (Algebraic Identity)：利用 x+0=x, x*1=x 等特性。
 */
public class Lvn extends Optimizer {
    // 存储已知表达式 Hash 到对应结果指令的映射
    private final HashMap<String, Instruction> gvnHashMap;

    public Lvn() {
        this.gvnHashMap = new HashMap<>();
    }

    @Override
    public void Optimize() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            if (irFunction.isBuiltIn() || irFunction.getBasicBlocks().isEmpty()) {
                continue;
            }

            this.gvnHashMap.clear();
            // 从入口块开始，按照支配树深度优先遍历进行全局值编号
            this.gvnVisit(irFunction.getBasicBlocks().get(0));
        }
    }

    /**
     * 基于支配树的 GVN 遍历。
     * 核心逻辑：
     * 1. 计算当前块的常量折叠和公共子表达式。
     * 2. 递归处理支配树下的子节点。
     * 3. 退出当前块时，清理该块新增的记录，确保存储的表达式在当前路径上始终有效。
     */
    private void gvnVisit(IrBasicBlock block) {
        // 第一阶段：常量折叠 (Constant Folding)
        this.foldValue(block);

        // 第二阶段：公共子表达式删除 (Common Subexpression Elimination)
        HashSet<Instruction> gvnAddInstrSet = new HashSet<>();
        this.foldInstr(block, gvnAddInstrSet);
        forwardLocalLoads(block);

        // 第三阶段：递归处理所有被当前块直接支配的块（支配树 DFS）
        for (IrBasicBlock dominateBlock : block.getDirectDominateBlocks()) {
            this.gvnVisit(dominateBlock);
        }

        // 进入的这个块要不是 Entry 块，要不就是一个分支上的块
        // 离开该支配分枝时，清理掉当前块记录的哈希
        // 保证哈希映射只在当前路径及其后代中有效
        for (Instruction addedInstr : gvnAddInstrSet) {
            this.gvnHashMap.remove(addedInstr.getGvnHash());
        }
    }

    private void forwardLocalLoads(IrBasicBlock block) {
        HashMap<IrValue, IrValue> available = new HashMap<>();
        Iterator<Instruction> iterator = block.getInstructions().iterator();
        while (iterator.hasNext()) {
            Instruction instruction = iterator.next();
            if (instruction instanceof StoreInstr store) {
                // 未做别名分析，任何写入都可能改变此前读取的地址。
                available.clear();
                available.put(store.getPointer(), store.getValue());
            } else if (instruction instanceof CallInstr) {
                available.clear();
            } else if (instruction instanceof LoadInstr load) {
                IrValue previous = available.get(load.getPointer());
                if (previous != null) {
                    load.modifyAllUsersToNewValue(previous);
                    load.removeAllValueUse();
                    iterator.remove();
                    load.setParentBlock(null);
                } else {
                    available.put(load.getPointer(), load);
                }
            }
        }
    }

    private boolean canGvnInstr(Instruction instr) {
        return instr instanceof AluInstr || instr instanceof CompareInstr || instr instanceof GepInstr;
    }

    /**
     * 扫描块内指令，执行常量折叠和简单的恒等式替换。
     */
    // 两个操作数都是常量：foldAluTwoConstant
    // 特殊的代数恒等式：foldAluElseConstant
    private void foldValue(IrBasicBlock block) {
        Iterator<Instruction> iterator = block.getInstructions().iterator();
        while (iterator.hasNext()) {
            Instruction instr = iterator.next();
            boolean folded = instr instanceof AluInstr aluInstr ? this.foldAluInstr(aluInstr)
                    : instr instanceof CompareInstr compareInstr ? this.foldCompare(compareInstr)
                            : instr instanceof ExtendInstr extendInstr ? this.foldExtend(extendInstr)
                                    : instr instanceof TruncInstr truncInstr ? this.foldTrunc(truncInstr) : false;
            // 如果成功折叠（指令被替换为常量或更简单的操作数），则从块中移除该指令
            if (folded) {
                iterator.remove();
            }
        }
    }

    /**
     * 执行值编号 (Value Numbering) 逻辑。
     */
    private void foldInstr(IrBasicBlock block, HashSet<Instruction> addedInstr) {
        Iterator<Instruction> iterator = block.getInstructions().iterator();
        while (iterator.hasNext()) {
            Instruction instr = iterator.next();
            if (this.canGvnInstr(instr)) {
                // 获取指令的 hash (例如 "add_v1_v2")
                String hash = instr.getGvnHash();
                // 如果之前计算过完全一致的表达式，则直接使用旧的结果（消除公共子表达式）
                if (this.gvnHashMap.containsKey(hash)) {
                    instr.modifyAllUsersToNewValue(this.gvnHashMap.get(hash));
                    iterator.remove();
                } else {
                    // 记录新表达式
                    this.gvnHashMap.put(hash, instr);
                    addedInstr.add(instr);
                }
            } else if (instr instanceof MoveInstr moveInstr) {
                // 处理值拷贝：%2 = move %1 直接将 %2 的用户指向 %1
                // 如果 %2 = move %1，那么后续所有用到 %2 的地方都可以直接换成 %1
                IrValue dstValue = moveInstr.getDstValue();
                IrValue srcValue = moveInstr.getSrcValue();
                dstValue.modifyAllUsersToNewValue(srcValue);
            }
        }
    }

    /**
     * 尝试对算术指令进行折叠。
     */
    private boolean foldAluInstr(AluInstr aluInstr) {
        IrValue valueL = aluInstr.getOp1();
        IrValue valueR = aluInstr.getOp2();
        if (valueL instanceof IrConstantInt && valueR instanceof IrConstantInt) {
            return this.foldAluTwoConstant(valueL, valueR, aluInstr);
        } else {
            return this.foldAluElseConstant(valueL, valueR, aluInstr);
        }
    }

    /**
     * 处理双常量计算（真正意义上的常量折叠）。
     */
    private boolean foldAluTwoConstant(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        int numL = Integer.parseInt(valueL.toString());
        int numR = Integer.parseInt(valueR.toString());

        int num = switch (aluInstr.getAluOp()) {
            case ADD -> numL + numR;
            case SUB -> numL - numR;
            case MUL -> numL * numR;
            case SDIV -> numL / numR;
            case SREM -> numL % numR;
            case AND -> numL & numR;
            case OR -> numL | numR;
        };
        IrConstant result = new IrConstantInt(IrBaseType.INT32, num);
        aluInstr.modifyAllUsersToNewValue(result);
        return true;
    }

    /**
     * 处理包含非常量的算术简化（代数恒等式）。
     */
    private boolean foldAluElseConstant(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        return switch (aluInstr.getAluOp()) {
            case ADD -> this.foldElseAdd(valueL, valueR, aluInstr);
            case SUB -> this.foldElseSub(valueL, valueR, aluInstr);
            case MUL -> this.foldElseMul(valueL, valueR, aluInstr);
            case SDIV -> this.foldElseDiv(valueL, valueR, aluInstr);
            case SREM -> this.foldElseRem(valueL, valueR, aluInstr);
            case AND -> this.foldElseAnd(valueL, valueR, aluInstr);
            case OR -> this.foldElseOr(valueL, valueR, aluInstr);
        };
    }

    private boolean foldElseAdd(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        if (valueL instanceof IrConstantInt && Integer.parseInt(valueL.toString()) == 0) {
            aluInstr.modifyAllUsersToNewValue(valueR);
            return true;
        } else if (valueR instanceof IrConstantInt && Integer.parseInt(valueR.toString()) == 0) {
            aluInstr.modifyAllUsersToNewValue(valueL);
            return true;
        }
        return false;
    }

    private boolean foldElseSub(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        if (valueR instanceof IrConstant && Integer.parseInt(valueR.toString()) == 0) {
            aluInstr.modifyAllUsersToNewValue(valueL);
            return true;
        } else if (valueR == valueL) {
            aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
            return true;
        }
        return false;
    }

    private boolean foldElseMul(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        if (valueL instanceof IrConstantInt) {
            int constant = Integer.parseInt(valueL.toString());
            if (constant == 0) {
                aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
                return true;
            } else if (constant == 1) {
                aluInstr.modifyAllUsersToNewValue(valueR);
                return true;
            }
        } else if (valueR instanceof IrConstantInt) {
            int constant = Integer.parseInt(valueR.toString());
            if (constant == 0) {
                aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
                return true;
            } else if (constant == 1) {
                aluInstr.modifyAllUsersToNewValue(valueL);
                return true;
            }
        }
        return false;
    }

    private boolean foldElseDiv(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        if (valueR instanceof IrConstantInt) {
            if (Integer.parseInt(valueR.toString()) == 1) {
                aluInstr.modifyAllUsersToNewValue(valueL);
                return true;
            }
        } else if (valueL == valueR) {
            aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 1));
            return true;
        }
        return false;
    }

    private boolean foldElseAnd(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        if (valueR instanceof IrConstant) {
            int val = Integer.parseInt(valueR.toString());
            if (val == 0) {
                aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
                return true;
            } else if (val == 1) {
                aluInstr.modifyAllUsersToNewValue(valueL);
                return true;
            }
        } else if (valueL instanceof IrConstant) {
            int val = Integer.parseInt(valueL.toString());
            if (val == 0) {
                aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
                return true;
            } else if (val == 1) {
                aluInstr.modifyAllUsersToNewValue(valueR);
                return true;
            }
        }
        return false;
    }

    private boolean foldElseOr(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        if (valueR instanceof IrConstant) {
            int val = Integer.parseInt(valueR.toString());
            if (val == 1) {
                aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 1));
                return true;
            } else if (val == 0) {
                aluInstr.modifyAllUsersToNewValue(valueL);
                return true;
            }
        } else if (valueL instanceof IrConstant) {
            int val = Integer.parseInt(valueL.toString());
            if (val == 0) {
                aluInstr.modifyAllUsersToNewValue(valueR);
                return true;
            } else if (val == 1) {
                aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 1));
                return true;
            }
        }
        return false;
    }

    private boolean foldElseRem(IrValue valueL, IrValue valueR, AluInstr aluInstr) {
        if (valueR instanceof IrConstant) {
            if (Integer.parseInt(valueR.toString()) == 1) {
                aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
                return true;
            }
        } else if (valueL == valueR) {
            aluInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
            return true;
        }
        return false;
    }

    private boolean foldCompare(CompareInstr compareInstr) {
        IrValue valueL = compareInstr.getOp1();
        IrValue valueR = compareInstr.getOp2();

        if (valueL instanceof IrConstantInt && valueR instanceof IrConstantInt) {
            return this.foldCompareTwoConstant(valueL, valueR, compareInstr);
        }
        return false;
    }

    private boolean foldCompareTwoConstant(IrValue valueL, IrValue valueR,
            CompareInstr compareInstr) {
        int numL = Integer.parseInt(valueL.toString());
        int numR = Integer.parseInt(valueR.toString());
        int num = switch (compareInstr.getCond()) {
            case EQ -> numL == numR;
            case NE -> numL != numR;
            case SGT -> numL > numR;
            case SGE -> numL >= numR;
            case SLT -> numL < numR;
            case SLE -> numL <= numR;
        } ? 1 : 0;
        IrConstant resultConstant = new IrConstantInt(IrBaseType.INT32, num);
        compareInstr.modifyAllUsersToNewValue(resultConstant);
        return true;
    }

    private boolean foldCompareElseConstant(IrValue valueL, IrValue valueR,
            CompareInstr compareInstr) {
        return switch (compareInstr.getCond()) {
            case EQ -> this.foldElseEq(valueL, valueR, compareInstr);
            case NE -> this.foldElseNe(valueL, valueR, compareInstr);
            case SGT -> this.foldElseSgt(valueL, valueR, compareInstr);
            case SGE -> this.foldElseSge(valueL, valueR, compareInstr);
            case SLT -> this.foldElseSlt(valueL, valueR, compareInstr);
            case SLE -> this.foldElseSle(valueL, valueR, compareInstr);
        };
    }

    private boolean foldElseEq(IrValue valueL, IrValue valueR, CompareInstr compareInstr) {
        if (valueR == valueL) {
            compareInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 1));
            return true;
        }
        return false;
    }

    private boolean foldElseNe(IrValue valueL, IrValue valueR, CompareInstr compareInstr) {
        if (valueR == valueL) {
            compareInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
            return true;
        }
        return false;
    }

    private boolean foldElseSgt(IrValue valueL, IrValue valueR, CompareInstr compareInstr) {
        if (valueR == valueL) {
            compareInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
            return true;
        }
        return false;
    }

    private boolean foldElseSge(IrValue valueL, IrValue valueR, CompareInstr compareInstr) {
        if (valueR == valueL) {
            compareInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 1));
            return true;
        }
        return false;
    }

    private boolean foldElseSlt(IrValue valueL, IrValue valueR, CompareInstr compareInstr) {
        if (valueR == valueL) {
            compareInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 0));
            return true;
        }
        return false;
    }

    private boolean foldElseSle(IrValue valueL, IrValue valueR, CompareInstr compareInstr) {
        if (valueR == valueL) {
            compareInstr.modifyAllUsersToNewValue(new IrConstantInt(IrBaseType.INT32, 1));
            return true;
        }
        return false;
    }

    private boolean foldExtend(ExtendInstr extendInstr) {
        IrType target = extendInstr.getToType();
        IrType origin = extendInstr.getFromType();
        IrValue originValue = extendInstr.getValue();

        if (target == origin) {
            extendInstr.modifyAllUsersToNewValue(originValue);
            return true;
        }
        return false;
    }

    private boolean foldTrunc(TruncInstr truncInstr) {
        IrType target = truncInstr.getToType();
        IrType origin = truncInstr.getFromType();
        IrValue originValue = truncInstr.getValue();

        if (target == origin) {
            truncInstr.modifyAllUsersToNewValue(originValue);
            return true;
        }
        return false;
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：值编号 (LVN/GVN) 与常量折叠实现原理
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 通过给每一个不同的表达式分配一个唯一的“编号”（或 Hash），识别冗余计算。
 * 如果发现两个表达式的特征表现完全一致（操作符相同且操作数编号相同），则认为
 * 它们计算的是同一个值。
 *
 * 【实现流程】：
 * 1. 支配树遍历 (GVN 核心)：
 * - 算法不只是在块内运行，而是沿着支配树深度优先向下走。
 * - 这样可以保证当计算指令所在的块支配后续块时，后续块可以直接复用该编号的结果。
 *
 * 2. 表达式 Hash 化：
 * - 对 `AluInstr` 等计算指令，利用操作符和操作数的 ID 构造 Hash。
 * - 在当前作用域内维护一个 `HashMap<String, Instruction>`。
 * - 匹配成功：执行 `modifyAllUsersToNewValue` 并从指令流中删除当前指令。
 * - 匹配失败：记录新 Hash。
 *
 * 3. 常量折叠 (Constant Folding)：
 * - 预先执行一步扫描，如果操作数全是 `IrConstantInt`，直接计算结果并替换。
 *
 * 4. 代数恒等式 (Algebraic Identity)：
 * - 处理特殊模式：x+0, x*1, x-x, x*0 等，手动应用数学简化规则。
 *
 * 5. 作用域维护：
 * - 离开一个分支块回溯到支配树上一层时，必须清理该块新增加的 Hash 映射，以保证
 * 分支 A 里的结果不会错误地被不相关的独立分支 B 引用。
 * -----------------------------------------------------------------------------
 * -------------
 */
