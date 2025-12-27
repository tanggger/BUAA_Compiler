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

public class Lvn extends Optimizer {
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
            this.gvnVisit(irFunction.getBasicBlocks().get(0));
        }
    }

    private void gvnVisit(IrBasicBlock block) {
        // 常量折叠
        this.foldValue(block);

        // 公共子表达式删除
        HashSet<Instruction> gvnAddInstrSet = new HashSet<>();
        this.foldInstr(block, gvnAddInstrSet);

        // 递归处理所有被当前块直接支配的块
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

    private boolean canGvnInstr(Instruction instr) {
        return instr instanceof AluInstr || instr instanceof CompareInstr || instr instanceof GepInstr;
    }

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
            if (folded) {
                iterator.remove();
            }
        }
    }

    private void foldInstr(IrBasicBlock block, HashSet<Instruction> addedInstr) {
        Iterator<Instruction> iterator = block.getInstructions().iterator();
        while (iterator.hasNext()) {
            Instruction instr = iterator.next();
            if (this.canGvnInstr(instr)) {
                // 获取指令的 hash
                String hash = instr.getGvnHash();
                // 如果之前有一模一样的指令，把所有用到当前指令的地方都指向之前那条指令的结果
                if (this.gvnHashMap.containsKey(hash)) {
                    instr.modifyAllUsersToNewValue(this.gvnHashMap.get(hash));
                    iterator.remove();
                } else {
                    this.gvnHashMap.put(hash, instr);
                    addedInstr.add(instr);
                }
            } else if (instr instanceof MoveInstr moveInstr) {
                // 如果 %2 = move %1，那么后续所有用到 %2 的地方都可以直接换成 %1
                IrValue dstValue = moveInstr.getDstValue();
                IrValue srcValue = moveInstr.getSrcValue();
                dstValue.modifyAllUsersToNewValue(srcValue);
            }
        }
    }

    private boolean foldAluInstr(AluInstr aluInstr) {
        IrValue valueL = aluInstr.getOp1();
        IrValue valueR = aluInstr.getOp2();
        if (valueL instanceof IrConstantInt && valueR instanceof IrConstantInt) {
            return this.foldAluTwoConstant(valueL, valueR, aluInstr);
        } else {
            return this.foldAluElseConstant(valueL, valueR, aluInstr);
        }
    }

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
