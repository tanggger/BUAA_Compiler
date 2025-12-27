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

    public void visitBlock(Block block) {
        SymbolTable.gotoNextSonTable();
        List<BlockItem> blockItems = block.getBlockItems();
        for (BlockItem blockItem : blockItems) {
            Node item = blockItem.getItem();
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
        SymbolTable.gotoFatherTable();
    }

    private void visitConstDecl(ConstDecl decl) {
        List<ConstDef> constDefs = decl.getConstDefs();
        for (ConstDef constDef : constDefs) {
            visitConstDef(constDef);
        }
    }

    private void visitConstDef(ConstDef constDef) {
        ValueSymbol symbol = constDef.getSymbol();
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        if (symbol.isArray()) {
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);
            AllocateInstr allocaPtr = builder.createAlloca(currentBlock, arrayType, symbol.getSymbolName());
            symbol.setIrValue(allocaPtr);
            initializeLocalArray(allocaPtr, symbol.getConstInitVal(), arraySize);
        } else {
            AllocateInstr allocaPtr = builder.createAlloca(currentBlock, IrBaseType.INT32, symbol.getSymbolName());
            symbol.setIrValue(allocaPtr);
            IrValue initValue = coordinator.getExpVisitor().visitExp(
                    symbol.getConstInitVal().getSingleValue());
            builder.createStore(currentBlock, initValue, allocaPtr);
        }
    }

    private void visitVarDecl(VarDecl varDecl) {
        List<VarDef> varDefs = varDecl.getVarDefs();
        for (VarDef varDef : varDefs) {
            visitVarDef(varDef);
        }
    }

    private void visitVarDef(VarDef varDef) {
        ValueSymbol symbol = varDef.getSymbol();
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        if (symbol.isArray()) {
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);
            AllocateInstr allocaPtr = builder.createAlloca(currentBlock, arrayType, symbol.getSymbolName());
            symbol.setIrValue(allocaPtr);
            if (symbol.hasInitVal()) {
                initializeLocalArray(allocaPtr, symbol.getInitVal(), arraySize);
            }
        } else {
            AllocateInstr allocaPtr = builder.createAlloca(currentBlock, IrBaseType.INT32, symbol.getSymbolName());
            symbol.setIrValue(allocaPtr);
            if (symbol.hasInitVal()) {
                IrValue initValue = coordinator.getExpVisitor().visitExp(
                        symbol.getInitVal().getSingleValue());
                builder.createStore(currentBlock, initValue, allocaPtr);
            }
        }
    }

    private void initializeLocalArray(IrValue arrayPtr, ConstInitVal constInitVal, int arraySize) {
        List<ConstExp> elements = constInitVal.getValues();
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        for (int i = 0; i < elements.size() && i < arraySize; i++) {
            ConstExp element = elements.get(i);
            IrValue elemValue = coordinator.getExpVisitor().visitExp(element.getAddExp());
            List<IrValue> indices = List.of(
                    builder.createConstantInt32(0),
                    builder.createConstantInt32(i));
            IrValue elemPtr = builder.createGep(currentBlock, arrayPtr, indices, "");
            builder.createStore(currentBlock, elemValue, elemPtr);
        }
    }

    private void initializeLocalArray(IrValue arrayPtr, InitVal initVal, int arraySize) {
        List<Exp> elements = initVal.getValues();
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();

        for (int i = 0; i < elements.size() && i < arraySize; i++) {
            Exp elem = elements.get(i);
            IrValue elemValue = coordinator.getExpVisitor().visitExp(elem);

            List<IrValue> indices = List.of(
                    builder.createConstantInt32(0),
                    builder.createConstantInt32(i));
            IrValue elemPtr = builder.createGep(currentBlock, arrayPtr, indices, "");

            builder.createStore(currentBlock, elemValue, elemPtr);
        }
    }
}
