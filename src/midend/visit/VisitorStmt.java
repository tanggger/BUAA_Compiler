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

    /**
     * 对应文法：Stmt -> 每种具体的语句候选项
     * 作用：语句访问总分发中心
     */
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

    /**
     * 对应文法：Stmt -> LVal '=' Exp ';'
     * 作用：处理赋值语句，计算 RHS 的值并存入 LHS 的地址
     */
    private void visitAssignStmt(Stmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        // 健壮性检查：若块已终止则跳过
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        IrValue rValue = coordinator.getExpVisitor().visitExp(stmt.getAssignExp());
        // 获取左值指针
        IrValue lPtr = coordinator.getLvalVisitor().visitLVal(stmt.getlVal());
        // 生成 store 指令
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

    /**
     * 对应文法：Stmt -> 'return' [Exp] ';'
     * 作用：生成函数返回指令，并结束当前基本块
     */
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

    /**
     * 对应文法：Stmt -> 'printf' '(' StringConst { ',' Exp } ')' ';'
     * 作用：解析格式字符串，并交错调用 putstr 和 putint 运行时库
     */
    private void visitPrintfStmt(Stmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        String formatString = stmt.getFormatString().getTokenContent();
        // 去掉引号
        formatString = formatString.substring(1, formatString.length() - 1);
        List<Exp> args = stmt.getPrintfExps();

        // 预先计算所有表达式参数的值
        List<IrValue> evaluatedArgs = new ArrayList<>();
        for (Exp arg : args) {
            IrValue argValue = coordinator.getExpVisitor().visitExp(arg);
            evaluatedArgs.add(argValue);
        }

        int argsIndex = 0;
        StringBuilder currentString = new StringBuilder();
        // 遍历并分段输出字符串和整数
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
                i++; // 跳过 'd'
            } else if (ch == '\\' && i + 1 < formatString.length()) {
                // 处理转义字符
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
        // 输出剩余的字符串末尾
        if (!currentString.isEmpty()) {
            outputString(currentString.toString(), currentBlock);
        }
    }

    /**
     * 辅助方法：生成全局字符串常量，并调用 @putstr
     */
    public void outputString(String str, IrBasicBlock currentBlock) {
        String globalName = coordinator.allocateGlobalStringName();
        // 创建全局 i8 数组常量
        IrConstantString globalStr = builder.createConstantString(
                coordinator.getModule(),
                globalName,
                str);
        // 通过 GEP 0, 0 获取首地址指针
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

    /**
     * 对应文法：Stmt -> 'if' '(' Cond ')' Stmt [ 'else' Stmt ]
     * 作用：实现条件分支。生成 Br 指令并维护相关的基本块（Then, Else, Follow）
     */
    private void visitIfStmt(Stmt stmt) {
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }
        IrFunction currentFunc = coordinator.getCurrentFunction();

        // 对应推导式：Cond -> LOrExp
        IrValue condValue = coordinator.getExpVisitor().visitExp(stmt.getCond().getLOrExp());
        condValue = convertToI1(condValue);

        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        // 创建各个分支对应的基本块
        IrBasicBlock thenBlock = builder.createBasicBlock(currentFunc);
        IrBasicBlock elseBlock = null;
        IrBasicBlock followBlock = builder.createBasicBlock(currentFunc);

        if (stmt.getElseStmt() != null) {
            elseBlock = builder.createBasicBlock(currentFunc);
            // br cond, thenBlock, elseBlock
            builder.createBranch(currentBlock, condValue, thenBlock, elseBlock);
        } else {
            // br cond, thenBlock, followBlock
            builder.createBranch(currentBlock, condValue, thenBlock, followBlock);
        }

        // 处理 Then 分支
        coordinator.setCurrentBlock(thenBlock);
        visitStmt(stmt.getThenStmt());
        if (!coordinator.isCurrentBlockTerminated()) {
            builder.createJump(coordinator.getCurrentBlock(), followBlock);
        }

        // 处理 Else 分支
        if (stmt.getElseStmt() != null) {
            coordinator.setCurrentBlock(elseBlock);
            visitStmt(stmt.getElseStmt());
            if (!coordinator.isCurrentBlockTerminated()) {
                builder.createJump(coordinator.getCurrentBlock(), followBlock);
            }
        }
        // 汇合：设置当前基本块为 followBlock
        coordinator.setCurrentBlock(followBlock);
    }

    /**
     * 对应文法：Stmt -> 'for' '(' [ForStmt] ';' [Cond] ';' [ForStmt] ')' Stmt
     * 作用：实现循环控制流。维护循环栈，生成 Cond, Body, Step, Follow 四个基本块
     */
    private void visitForStmt(Stmt stmt) {
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }

        IrFunction currentFunc = coordinator.getCurrentFunction();
        // 1. 初始化部分 (ForStmt1)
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

        // 2. 循环条件检查 (Cond)
        if (stmt.getForCond() != null) {
            IrValue condValue = coordinator.getExpVisitor().visitExp(stmt.getForCond().getLOrExp());
            condValue = convertToI1(condValue);
            builder.createBranch(coordinator.getCurrentBlock(), condValue, bodyBlock, followBlock);
        } else {
            // 无条件则直接进入 Body
            builder.createJump(condBlock, bodyBlock);
        }

        // 记录循环信息（为了处理内部的 break/continue）
        IrLoop loop = new IrLoop(stepBlock, followBlock);
        coordinator.pushLoop(loop);

        // 3. 循环体 (LoopBody)
        coordinator.setCurrentBlock(bodyBlock);
        visitStmt(stmt.getLoopBody());

        if (!coordinator.isCurrentBlockTerminated()) {
            builder.createJump(coordinator.getCurrentBlock(), stepBlock);
        }

        // 4. 步进部分 (ForStmt2)
        coordinator.setCurrentBlock(stepBlock);
        if (stmt.getForStmt2() != null) {
            visitForStmt(stmt.getForStmt2());
        }

        builder.createJump(stepBlock, condBlock);
        coordinator.popLoop();
        // 5. 设置后续块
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

    /**
     * 对应文法：Stmt -> 'break' ';'
     * 作用：直接跳转至当前最内层循环的 followBlock
     */
    private void visitBreakStmt(Stmt stmt) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        if (coordinator.isCurrentBlockTerminated()) {
            return;
        }

        IrLoop currentLoop = coordinator.peekLoop();
        IrBasicBlock followBlock = currentLoop.getFollowBlock();

        builder.createJump(currentBlock, followBlock);
    }

    /**
     * 对应文法：Stmt -> 'continue' ';'
     * 作用：直接跳转至当前最内层循环的 stepBlock
     */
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
