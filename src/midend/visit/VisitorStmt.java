package midend.visit;

import frontend.ast.exp.Exp;
import frontend.ast.exp.LVal;
import frontend.ast.stmt.ForStmt;
import frontend.ast.stmt.Stmt;
import midend.IrBuilder;
import midend.llvm.IrModule;
import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.CompareInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrLoop;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.List;

public class VisitorStmt {
    private final Visitor coordinator;
    private final IrBuilder builder;

    public VisitorStmt(Visitor coordinator) {
        this.coordinator = coordinator;
        this.builder = coordinator.getBuilder();
    }

    public void visitStmt(Stmt stmt) {
        Stmt.StmtType type = stmt.getType();
        switch (type) {
            case ASSIGN -> visitAssignStmt(stmt);
            case EXP_STMT -> visitExpStmt(stmt);
            case BLOCK -> coordinator.getBlockVisitor().visitBlock(stmt.getBlock());
            case IF -> visitIfStmt(stmt);
            case FOR -> visitForStmt(stmt);
            case BREAK -> visitBreakStmt(stmt);
            case CONTINUE -> visitContinueStmt(stmt);
            case RETURN -> visitReturnStmt(stmt);
            case PRINTF -> visitPrintfStmt(stmt);
        }
    }

    private void visitAssignStmt(Stmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        IrValue rValue = coordinator.getExpVisitor().visitExp(stmt.getAssignExp());
        IrValue lPtr = coordinator.getLvalVisitor().visitLVal(stmt.getlVal());
        builder.createStore(currentBlock, rValue, lPtr);
    }

    private void visitExpStmt(Stmt stmt) {
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        if (stmt.getExp() != null) {
            coordinator.getExpVisitor().visitExp(stmt.getExp());
        }
    }

    private void visitReturnStmt(Stmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        if (stmt.getExp() != null) {
            IrValue returnValue = coordinator.getExpVisitor().visitExp(stmt.getExp());
            builder.createRet(currentBlock, returnValue);
        } else {
            builder.createRetVoid(currentBlock);
        }
    }

    private void visitPrintfStmt(Stmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        String formatString = stmt.getFormatString().getTokenContent();
        formatString = formatString.substring(1, formatString.length() - 1);
        List<Exp> args = stmt.getPrintfExps();

        List<IrValue> evaluatedArgs = new ArrayList<>();
        for (Exp arg : args) {
            IrValue argValue = coordinator.getExpVisitor().visitExp(arg);
            evaluatedArgs.add(argValue);
        }

        int argsIndex = 0;
        StringBuilder currentString = new StringBuilder();
        for (int i = 0; i < formatString.length(); i++) {
            char ch = formatString.charAt(i);
            if (ch == '%' && i + 1 < formatString.length() && formatString.charAt(i + 1) == 'd') {
                if (!currentString.isEmpty()) {
                    outputString(currentString.toString(), currentBlock);
                    currentString = new StringBuilder();
                }
                if (argsIndex < evaluatedArgs.size()) {
                    outputInteger(evaluatedArgs.get(argsIndex), currentBlock);
                    argsIndex++;
                }
                i++;
            } else if (ch == '\\' && i + 1 < formatString.length()) {
                char nextCh = formatString.charAt(i + 1);
                if (nextCh == 'n') {
                    currentString.append('\n');
                    i++;
                } else if (nextCh == 't') {
                    currentString.append('\t');
                    i++;
                } else if (nextCh == '\\') {
                    currentString.append('\\');
                    i++;
                } else if (nextCh == '"') {
                    currentString.append('"');
                    i++;
                } else {
                    currentString.append(ch);
                }
            } else {
                currentString.append(ch);
            }
        }
        if (!currentString.isEmpty()) {
            outputString(currentString.toString(), currentBlock);
        }
    }

    public void outputString(String str, IrBasicBlock currentBlock) {
        String globalName = coordinator.allocateGlobalStringName();
        IrConstantString globalStr = builder.createConstantString(
                coordinator.getModule(),
                globalName,
                str);
        List<IrValue> indices = List.of(
                builder.createConstantInt32(0),
                builder.createConstantInt32(0));
        IrValue strPtr = builder.createGep(currentBlock, globalStr, indices, "");
        IrFunction putstrFunc = lookupBuiltinFunction("putstr");
        builder.createCall(currentBlock, putstrFunc, List.of(strPtr), "");
    }

    private void outputInteger(IrValue value, IrBasicBlock block) {
        IrFunction putintFunc = lookupBuiltinFunction("putint");
        builder.createCall(block, putintFunc, List.of(value), "");
    }

    private IrFunction lookupBuiltinFunction(String name) {
        IrModule module = coordinator.getModule();
        for (IrFunction func : module.getFunctionList()) {
            if (func.getName().equals(name)) {
                return func;
            }
        }
        throw new RuntimeException("Builtin function not found: " + name);
    }

    private void visitIfStmt(Stmt stmt) {
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        IrFunction currentFunc = coordinator.getCurrentFunction();

        IrValue condValue = coordinator.getExpVisitor().visitExp(stmt.getCond().getLOrExp());
        condValue = convertToI1(condValue);

        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        IrBasicBlock thenBlock = builder.createBasicBlock(currentFunc);
        IrBasicBlock elseBlock = null;
        IrBasicBlock followBlock = builder.createBasicBlock(currentFunc);

        if (stmt.getElseStmt() != null) {
            elseBlock = builder.createBasicBlock(currentFunc);
            builder.createBranch(currentBlock, condValue, thenBlock, elseBlock);
        } else {
            builder.createBranch(currentBlock, condValue, thenBlock, followBlock);
        }

        coordinator.setCurrentBlock(thenBlock);
        visitStmt(stmt.getThenStmt());
        if (!coordinator.isCurrentBlockTerminated()) {
            builder.createJump(coordinator.getCurrentBlock(), followBlock);
        }

        if (stmt.getElseStmt() != null) {
            coordinator.setCurrentBlock(elseBlock);
            visitStmt(stmt.getElseStmt());
            if (!coordinator.isCurrentBlockTerminated()) {
                builder.createJump(coordinator.getCurrentBlock(), followBlock);
            }
        }
        coordinator.setCurrentBlock(followBlock);
    }

    private void visitForStmt(Stmt stmt) {
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }

        IrFunction currentFunc = coordinator.getCurrentFunction();
        if (stmt.getForStmt1() != null) {
            visitForStmt(stmt.getForStmt1());
        }

        IrBasicBlock condBlock = builder.createBasicBlock(currentFunc);
        IrBasicBlock bodyBlock = builder.createBasicBlock(currentFunc);
        IrBasicBlock stepBlock = builder.createBasicBlock(currentFunc);
        IrBasicBlock followBlock = builder.createBasicBlock(currentFunc);

        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        builder.createJump(currentBlock, condBlock);
        coordinator.setCurrentBlock(condBlock);

        if (stmt.getCond() != null) {
            IrValue condValue = coordinator.getExpVisitor().visitExp(stmt.getCond().getLOrExp());
            condValue = convertToI1(condValue);
            builder.createBranch(coordinator.getCurrentBlock(), condValue, bodyBlock, followBlock);
        } else {
            builder.createJump(condBlock, bodyBlock);
        }

        IrLoop loop = new IrLoop(stepBlock, followBlock);
        coordinator.pushLoop(loop);

        coordinator.setCurrentBlock(bodyBlock);
        visitStmt(stmt.getLoopBody());

        if (!coordinator.isCurrentBlockTerminated()) {
            builder.createJump(coordinator.getCurrentBlock(), stepBlock);
        }

        coordinator.setCurrentBlock(stepBlock);
        if (stmt.getForStmt2() != null) {
            visitForStmt(stmt.getForStmt2());
        }

        builder.createJump(stepBlock, condBlock);
        coordinator.popLoop();
        coordinator.setCurrentBlock(followBlock);
    }

    private void visitForStmt(ForStmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        List<LVal> lVals = stmt.getlVals();
        List<Exp> exps = stmt.getExps();

        for (int i = 0; i < lVals.size(); i++) {
            LVal lVal = lVals.get(i);
            Exp exp = exps.get(i);

            IrValue rhsValue = coordinator.getExpVisitor().visitExp(exp);
            IrValue lhsPtr = coordinator.getLvalVisitor().visitLVal(lVal);
            builder.createStore(currentBlock, rhsValue, lhsPtr);
        }
    }

    private void visitBreakStmt(Stmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }

        IrLoop currentLoop = coordinator.peekLoop();
        IrBasicBlock followBlock = currentLoop.getFollowBlock();

        builder.createJump(currentBlock, followBlock);
    }

    private void visitContinueStmt(Stmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }

        IrLoop currentLoop = coordinator.peekLoop();
        IrBasicBlock stepBlock = currentLoop.getStepBlock();

        builder.createJump(currentBlock, stepBlock);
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
