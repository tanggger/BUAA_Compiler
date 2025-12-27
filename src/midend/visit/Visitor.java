package midend.visit;

import frontend.ast.CompUnit;
import midend.IrBuilder;
import midend.llvm.IrModule;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrLoop;
import java.util.Stack;

public class Visitor {
    private final IrBuilder builder;
    private final CompUnit rootNode;

    private IrModule module;
    private IrFunction currentFunction;
    private IrBasicBlock currentBlock;
    private final Stack<IrLoop> loopStack;
    private int globalStringCounter;

    private final VisitorDecl declVisitor;
    private final VisitorFuncDef funcDefVisitor;
    private final VisitorBlock blockVisitor;
    private final VisitorStmt stmtVisitor;
    private final VisitorExp expVisitor;
    private final VisitorLVal lvalVisitor;

    public Visitor(CompUnit rootNode) {
        this.builder = new IrBuilder();
        this.rootNode = rootNode;
        this.module = null;
        this.currentFunction = null;
        this.currentBlock = null;
        this.loopStack = new Stack<>();
        this.globalStringCounter = 0;
        this.funcDefVisitor = new VisitorFuncDef(this);
        this.blockVisitor = new VisitorBlock(this);
        this.stmtVisitor = new VisitorStmt(this);
        this.expVisitor = new VisitorExp(this);
        this.lvalVisitor = new VisitorLVal(this);
        this.declVisitor = new VisitorDecl(this);
    }

    public IrModule generate() {
        this.module = builder.createIrModule();
        registerBuiltInFunctions();
        declVisitor.visitCompUnit(rootNode);
        return this.module;
    }

    private void registerBuiltInFunctions() {
        // declare i32 @getint()
        IrFunction getint = builder.createBuiltinFunction(module, "getint", IrBaseType.INT32);

        // declare void @putint(i32)
        IrFunction putint = builder.createBuiltinFunction(module, "putint", IrBaseType.VOID);
        builder.createParameter(putint, "val", IrBaseType.INT32, 0);

        // declare void @putch(i32)
        IrFunction putch = builder.createBuiltinFunction(module, "putch", IrBaseType.VOID);
        builder.createParameter(putch, "ch", IrBaseType.INT32, 0);

        // declare void @putstr(i8*)
        IrFunction putstr = builder.createBuiltinFunction(module, "putstr", IrBaseType.VOID);
        IrType i8Ptr = IrPointerType.get(IrBaseType.INT8);
        builder.createParameter(putstr, "str", i8Ptr, 0);
    }

    public IrBuilder getBuilder() {
        return builder;
    }

    public IrModule getModule() {
        return module;
    }

    public void setCurrentFunction(IrFunction currentFunction) {
        this.currentFunction = currentFunction;
    }

    public IrFunction getCurrentFunction() {
        return currentFunction;
    }

    public boolean isInFunction() {
        return currentFunction != null;
    }

    public IrBasicBlock getCurrentBlock() {
        return currentBlock;
    }

    public void setCurrentBlock(IrBasicBlock currentBlock) {
        this.currentBlock = currentBlock;
    }

    public boolean isCurrentBlockTerminated() {
        return currentBlock != null && currentBlock.isTerminated();
    }

    public void pushLoop(IrLoop loop) {
        loopStack.push(loop);
    }

    public void popLoop() {
        if (!loopStack.isEmpty()) {
            loopStack.pop();
        }
    }

    public IrLoop peekLoop() {
        return loopStack.isEmpty() ? null : loopStack.peek();
    }

    public boolean isInLoop() {
        return !loopStack.isEmpty();
    }

    public String allocateGlobalStringName() {
        return ".str." + (globalStringCounter++);
    }

    public VisitorDecl getDeclVisitor() {
        return declVisitor;
    }

    public VisitorFuncDef getFuncDefVisitor() {
        return funcDefVisitor;
    }

    public VisitorBlock getBlockVisitor() {
        return blockVisitor;
    }

    public VisitorStmt getStmtVisitor() {
        return stmtVisitor;
    }

    public VisitorExp getExpVisitor() {
        return expVisitor;
    }

    public VisitorLVal getLvalVisitor() {
        return lvalVisitor;
    }
}
