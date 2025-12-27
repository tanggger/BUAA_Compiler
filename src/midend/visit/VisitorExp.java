package midend.visit;

import frontend.ast.exp.*;
import midend.IrBuilder;
import midend.llvm.instr.AluInstr;
import midend.llvm.instr.CompareInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import midend.symbol.Symbol;
import midend.symbol.SymbolTable;
import midend.symbol.ValueSymbol;

import java.util.ArrayList;
import java.util.List;

public class VisitorExp {
    private final Visitor coordinator;
    private final IrBuilder builder;

    public VisitorExp(Visitor coordinator) {
        this.coordinator = coordinator;
        this.builder = coordinator.getBuilder();
    }

    public IrValue visitExp(Exp exp) {
        if (exp instanceof AddExp) {
            return visitAddExp((AddExp) exp);
        } else if (exp instanceof MulExp) {
            return visitMulExp((MulExp) exp);
        } else if (exp instanceof UnaryExp) {
            return visitUnaryExp((UnaryExp) exp);
        } else if (exp instanceof PrimaryExp) {
            return visitPrimaryExp((PrimaryExp) exp);
        } else if (exp instanceof LVal) {
            return visitLValAsRValue((LVal) exp);
        } else if (exp instanceof LOrExp) {
            return visitLOrExp((LOrExp) exp);
        } else if (exp instanceof LAndExp) {
            return visitLAndExp((LAndExp) exp);
        } else if (exp instanceof EqExp) {
            return visitEqExp((EqExp) exp);
        } else if (exp instanceof RelExp) {
            return visitRelExp((RelExp) exp);
        } else if (exp instanceof ConstExp) {
            return visitConstExp((ConstExp) exp);
        }
        throw new RuntimeException("Unknown Exp type: " + exp.getClass().getSimpleName());
    }

    private IrValue visitConstExp(ConstExp exp) {
        return visitExp(exp.getAddExp());
    }

    private IrValue visitAddExp(AddExp addExp) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        IrValue left = visitExp(addExp.getLeft());
        if (addExp.getOp() == null) {
            return left;
        }
        IrValue right = visitExp(addExp.getRight());
        if (left.getType().isInt1Type()) {
            left = builder.createZext(currentBlock, left, IrBaseType.INT32, "");
        }
        if (right.getType().isInt1Type()) {
            right = builder.createZext(currentBlock, right, IrBaseType.INT32, "");
        }

        String op = addExp.getOp().getTokenContent();
        AluInstr.AluOp aluOp = switch (op) {
            case "+" -> AluInstr.AluOp.ADD;
            case "-" -> AluInstr.AluOp.SUB;
            default -> throw new RuntimeException("Unknown AddExp operator: " + op);
        };

        return builder.createAlu(currentBlock, aluOp, left, right, "");
    }

    private IrValue visitMulExp(MulExp mulExp) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        IrValue left = visitExp(mulExp.getLeft());
        if (mulExp.getOp() == null) {
            return left;
        }
        IrValue right = visitExp(mulExp.getRight());
        if (left.getType().isInt1Type()) {
            left = builder.createZext(currentBlock, left, IrBaseType.INT32, "");
        }
        if (right.getType().isInt1Type()) {
            right = builder.createZext(currentBlock, right, IrBaseType.INT32, "");
        }

        String op = mulExp.getOp().getTokenContent();
        AluInstr.AluOp aluOp = switch (op) {
            case "*" -> AluInstr.AluOp.MUL;
            case "/" -> AluInstr.AluOp.SDIV;
            case "%" -> AluInstr.AluOp.SREM;
            default -> throw new RuntimeException("Unknown MulExp operator: " + op);
        };

        return builder.createAlu(currentBlock, aluOp, left, right, "");
    }

    private IrValue visitUnaryExp(UnaryExp unaryExp) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        UnaryExp.Type type = unaryExp.getType();

        if (type == UnaryExp.Type.FUNC_CALL) {
            return visitFunctionCall(unaryExp);
        } else if (type == UnaryExp.Type.UNARY_OP) {
            IrValue operand = visitUnaryExp(unaryExp.getUnaryExp());
            String op = unaryExp.getOp().getOp().getTokenContent();

            switch (op) {
                case "+":
                    return operand;
                case "-":
                    IrValue zero = builder.createConstantInt32(0);
                    return builder.createAlu(currentBlock, AluInstr.AluOp.SUB, zero, operand, "");
                case "!":
                    if (operand.getType().isInt1Type()) {
                        operand = builder.createZext(currentBlock, operand, IrBaseType.INT32, "");
                    }
                    IrValue zeroForCmp = builder.createConstantInt32(0);
                    IrValue cmpResult = builder.createCompare(currentBlock, CompareInstr.IcmpCond.EQ, operand,
                            zeroForCmp, "");
                    return builder.createZext(currentBlock, cmpResult, IrBaseType.INT32, "");
                default:
                    throw new RuntimeException("Unknown UnaryExp operator: " + op);
            }
        } else {
            return visitPrimaryExp(unaryExp.getPrimaryExp());
        }
    }

    private IrValue visitPrimaryExp(PrimaryExp primaryExp) {
        PrimaryExp.Type type = primaryExp.getType();
        if (type == PrimaryExp.Type.Exp) {
            return visitExp(primaryExp.getExp());
        } else if (type == PrimaryExp.Type.LVAL) {
            return visitLValAsRValue(primaryExp.getLval());
        } else {
            int value = primaryExp.getNumber().getValue();
            return builder.createConstantInt32(value);
        }
    }

    private IrValue visitRelExp(RelExp relExp) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        IrValue left = visitExp(relExp.getLeft());
        if (relExp.getOp() == null) {
            return left;
        }
        IrValue right = visitExp(relExp.getRight());
        if (left.getType().isInt1Type()) {
            left = builder.createZext(currentBlock, left, IrBaseType.INT32, "");
        }
        if (right.getType().isInt1Type()) {
            right = builder.createZext(currentBlock, right, IrBaseType.INT32, "");
        }

        String op = relExp.getOp().getTokenContent();
        CompareInstr.IcmpCond compareOp = switch (op) {
            case "<" -> CompareInstr.IcmpCond.SLT;
            case ">" -> CompareInstr.IcmpCond.SGT;
            case "<=" -> CompareInstr.IcmpCond.SLE;
            case ">=" -> CompareInstr.IcmpCond.SGE;
            default -> throw new RuntimeException("Unknown RelExp operator: " + op);
        };

        return builder.createCompare(currentBlock, compareOp, left, right, "");
    }

    private IrValue visitEqExp(EqExp eqExp) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        IrValue left = visitExp(eqExp.getLeft());
        if (eqExp.getOp() == null) {
            return left;
        }
        IrValue right = visitExp(eqExp.getRight());
        if (left.getType().isInt1Type()) {
            left = builder.createZext(currentBlock, left, IrBaseType.INT32, "");
        }
        if (right.getType().isInt1Type()) {
            right = builder.createZext(currentBlock, right, IrBaseType.INT32, "");
        }

        String op = eqExp.getOp().getTokenContent();
        CompareInstr.IcmpCond compareOp = switch (op) {
            case "==" -> CompareInstr.IcmpCond.EQ;
            case "!=" -> CompareInstr.IcmpCond.NE;
            default -> throw new RuntimeException("Unknown EqExp operator: " + op);
        };

        return builder.createCompare(currentBlock, compareOp, left, right, "");
    }

    private IrValue visitLAndExp(LAndExp lAndExp) {
        IrValue left = visitExp(lAndExp.getLeft());

        if (lAndExp.getOp() == null) {
            return left;
        }

        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        IrFunction currentFunction = coordinator.getCurrentFunction();

        left = convertToI1(left);

        IrValue resultVar = builder.createAlloca(currentBlock, IrBaseType.INT1, "");

        IrBasicBlock rightBlock = builder.createBasicBlock(currentFunction);
        IrBasicBlock falseBlock = builder.createBasicBlock(currentFunction);
        IrBasicBlock followBlock = builder.createBasicBlock(currentFunction);

        builder.createBranch(currentBlock, left, rightBlock, falseBlock);

        coordinator.setCurrentBlock(falseBlock);
        IrValue falseValue = builder.createConstantInt1(0);
        builder.createStore(falseBlock, falseValue, resultVar);
        builder.createJump(falseBlock, followBlock);

        coordinator.setCurrentBlock(rightBlock);
        IrValue right = visitExp(lAndExp.getRight());
        right = convertToI1(right);
        IrBasicBlock currentRightBlock = coordinator.getCurrentBlock();
        builder.createStore(currentRightBlock, right, resultVar);
        builder.createJump(currentRightBlock, followBlock);

        coordinator.setCurrentBlock(followBlock);
        return builder.createLoad(followBlock, resultVar, "");
    }

    private IrValue visitLOrExp(LOrExp lOrExp) {
        IrValue left = visitExp(lOrExp.getLeft());

        if (lOrExp.getOp() == null) {
            return left;
        }

        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        IrFunction currentFunction = coordinator.getCurrentFunction();

        left = convertToI1(left);

        IrValue resultVar = builder.createAlloca(currentBlock, IrBaseType.INT1, "");

        IrBasicBlock rightBlock = builder.createBasicBlock(currentFunction);
        IrBasicBlock trueBlock = builder.createBasicBlock(currentFunction);
        IrBasicBlock followBlock = builder.createBasicBlock(currentFunction);

        builder.createBranch(currentBlock, left, trueBlock, rightBlock);

        coordinator.setCurrentBlock(trueBlock);
        IrValue trueValue = builder.createConstantInt1(1);
        builder.createStore(trueBlock, trueValue, resultVar);
        builder.createJump(trueBlock, followBlock);

        coordinator.setCurrentBlock(rightBlock);
        IrValue right = visitExp(lOrExp.getRight());
        right = convertToI1(right);
        IrBasicBlock currentRightBlock = coordinator.getCurrentBlock();
        builder.createStore(currentRightBlock, right, resultVar);
        builder.createJump(currentRightBlock, followBlock);

        coordinator.setCurrentBlock(followBlock);
        return builder.createLoad(followBlock, resultVar, "");
    }

    private IrValue visitLValAsRValue(LVal lVal) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        Symbol symbol = lVal.getSymbol();
        if (symbol == null) {
            String varName = lVal.getIdent().getTokenContent();
            symbol = SymbolTable.getSymbolGlobal(varName, lVal);
        }
        ValueSymbol valueSymbol = (ValueSymbol) symbol;

        IrValue ptr = coordinator.getLvalVisitor().visitLVal(lVal);
        if (!lVal.hasIndex() && valueSymbol.isArray()) {
            return ptr;
        }
        return builder.createLoad(currentBlock, ptr, lVal.getIdent().getTokenContent());
    }

    private IrValue visitFunctionCall(UnaryExp unaryExp) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        String funcName = unaryExp.getIdent().getTokenContent();
        IrFunction function = lookupFunction(funcName);

        List<IrValue> args = new ArrayList<>();
        if (unaryExp.getFuncRParams() != null) {
            for (Exp argExp : unaryExp.getFuncRParams().getParams()) {
                IrValue argValue = visitExp(argExp);
                args.add(argValue);
            }
        }
        return builder.createCall(currentBlock, function, args, "");
    }

    private IrFunction lookupFunction(String funcName) {
        for (IrFunction func : coordinator.getModule().getFunctionList()) {
            if (func.getName().equals(funcName)) {
                return func;
            }
        }
        throw new RuntimeException("Function not found: " + funcName);
    }

    private IrValue convertToI1(IrValue value) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (value.getType().isInt1Type()) {
            return value;
        }
        IrValue zero = builder.createConstantInt32(0);
        return builder.createCompare(
                currentBlock,
                CompareInstr.IcmpCond.NE,
                value,
                zero,
                "");
    }
}
