package midend.visit;

import frontend.ast.Node;
import frontend.ast.decl.*;
import frontend.ast.exp.ConstExp;
import frontend.ast.exp.Exp;
import frontend.ast.stmt.Block;
import frontend.ast.stmt.BlockItem;
import frontend.ast.stmt.Stmt;
import midend.IrBuilder;
import midend.llvm.instr.AllocateInstr;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;
import midend.symbol.SymbolTable;
import midend.symbol.ValueSymbol;

import java.util.List;

public class VisitorBlock {
    private final Visitor coordinator;
    private final IrBuilder builder;

    public VisitorBlock(Visitor coordinator) {
        this.coordinator = coordinator;
        this.builder = coordinator.getBuilder();
    }

    /**
     * 对应文法：Block -> '{' { BlockItem } '}'
     * 作用：处理语句块，创建新的作用域，并遍历其中的所有项
     */
    public void visitBlock(Block block) {
        // 进入新的符号表作用域
        SymbolTable.gotoNextSonTable();
        List<BlockItem> blockItems = block.getBlockItems();
        for (BlockItem blockItem : blockItems) {
            Node item = blockItem.getItem();
            // 对应文法：BlockItem -> Decl | Stmt
            if (item instanceof ConstDecl) {
                visitConstDecl((ConstDecl) item);
            } else if (item instanceof VarDecl) {
                if (((VarDecl) item).isStatic()) {
                    coordinator.getDeclVisitor().visitLocalStaticVarDecl((VarDecl) item);
                } else {
                    visitVarDecl((VarDecl) item);
                }
            } else if (item instanceof Stmt) {
                coordinator.getStmtVisitor().visitStmt((Stmt) item);
            }
        }
        // 退出当前作用域，返回上一级符号表
        SymbolTable.gotoFatherTable();
    }

    private void visitConstDecl(ConstDecl decl) {
        List<ConstDef> constDefs = decl.getConstDefs();
        for (ConstDef constDef : constDefs) {
            visitConstDef(constDef);
        }
    }

    /**
     * 对应文法：ConstDef -> Ident { '[' ConstExp ']' } '=' ConstInitVal
     * 作用：局部常量定义，在基本块中生成 alloca 指令并在栈上初始化
     */
    private void visitConstDef(ConstDef constDef) {
        ValueSymbol symbol = constDef.getSymbol();
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        if (symbol.isArray()) {
            // 处理一维数组常量定义
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);
            // 生成 alloca 指令为数组分配空间
            AllocateInstr allocaPtr = builder.createAlloca(currentBlock, arrayType, symbol.getSymbolName());
            symbol.setIrValue(allocaPtr);
            // 对应文法：ConstInitVal -> '{' [ ConstInitVal { ',' ConstInitVal } ] '}'
            initializeLocalArray(allocaPtr, symbol.getConstInitVal(), arraySize);
        } else {
            // 处理单值常量定义
            AllocateInstr allocaPtr = builder.createAlloca(currentBlock, IrBaseType.INT32, symbol.getSymbolName());
            symbol.setIrValue(allocaPtr);
            // 对应文法：ConstInitVal -> ConstExp
            IrValue initValue = coordinator.getExpVisitor().visitExp(
                    symbol.getConstInitVal().getSingleValue());
            // 生成 store 指令将初始值写入分配的空间
            builder.createStore(currentBlock, initValue, allocaPtr);
        }
    }

    private void visitVarDecl(VarDecl varDecl) {
        List<VarDef> varDefs = varDecl.getVarDefs();
        for (VarDef varDef : varDefs) {
            visitVarDef(varDef);
        }
    }

    /**
     * 对应文法：VarDef -> Ident { '[' ConstExp ']' } | Ident { '[' ConstExp ']' } '='
     * InitVal
     * 作用：局部变量定义，生成 alloca 指令，如果有初始值则进行 store
     */
    private void visitVarDef(VarDef varDef) {
        ValueSymbol symbol = varDef.getSymbol();
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        if (symbol.isArray()) {
            // 数组变量定义
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);
            AllocateInstr allocaPtr = builder.createAlloca(currentBlock, arrayType, symbol.getSymbolName());
            symbol.setIrValue(allocaPtr);
            if (symbol.hasInitVal()) {
                // 对应文法：InitVal -> '{' [ InitVal { ',' InitVal } ] '}'
                initializeLocalArray(allocaPtr, symbol.getInitVal(), arraySize);
            }
        } else {
            // 单值变量定义
            AllocateInstr allocaPtr = builder.createAlloca(currentBlock, IrBaseType.INT32, symbol.getSymbolName());
            symbol.setIrValue(allocaPtr);
            if (symbol.hasInitVal()) {
                // 对应文法：InitVal -> Exp
                IrValue initValue = coordinator.getExpVisitor().visitExp(
                        symbol.getInitVal().getSingleValue());
                builder.createStore(currentBlock, initValue, allocaPtr);
            }
        }
    }

    /**
     * 作用：通过遍历初始值列表，生成 GEP 指令和 Store 指令来逐个初始化局部数组元素
     */
    private void initializeLocalArray(IrValue arrayPtr, ConstInitVal constInitVal, int arraySize) {
        List<ConstExp> elements = constInitVal.getValues();
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        for (int i = 0; i < arraySize; i++) {
            IrValue elemValue;
            if (i < elements.size()) {
                ConstExp element = elements.get(i);
                elemValue = coordinator.getExpVisitor().visitExp(element.getAddExp());
            } else {
                elemValue = builder.createConstantInt32(0);
            }

            // 生成 GEP 指令：获取数组第 i 个元素的指针
            List<IrValue> indices = List.of(
                    builder.createConstantInt32(0),
                    builder.createConstantInt32(i));
            IrValue elemPtr = builder.createGep(currentBlock, arrayPtr, indices, "");
            // 将初始值存入对应的内存地址
            builder.createStore(currentBlock, elemValue, elemPtr);
        }
    }

    private void initializeLocalArray(IrValue arrayPtr, InitVal initVal, int arraySize) {
        List<Exp> elements = initVal.getValues();
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        for (int i = 0; i < arraySize; i++) {
            IrValue elemValue;

            if (i < elements.size()) {
                Exp elem = elements.get(i);
                elemValue = coordinator.getExpVisitor().visitExp(elem);
            } else {
                elemValue = builder.createConstantInt32(0);
            }

            // 生成 GEP 指令计算偏移
            List<IrValue> indices = List.of(
                    builder.createConstantInt32(0),
                    builder.createConstantInt32(i));
            IrValue elemPtr = builder.createGep(currentBlock, arrayPtr, indices, "");

            builder.createStore(currentBlock, elemValue, elemPtr);
        }
    }
}
