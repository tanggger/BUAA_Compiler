package midend.visit;

import frontend.ast.exp.Exp;
import frontend.ast.exp.LVal;
import midend.IrBuilder;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrValue;
import midend.symbol.Symbol;
import midend.symbol.SymbolTable;
import midend.symbol.ValueSymbol;

import java.util.List;

public class VisitorLVal {
    private final Visitor coordinator;
    private final IrBuilder builder;

    public VisitorLVal(Visitor coordinator) {
        this.coordinator = coordinator;
        this.builder = coordinator.getBuilder();
    }

    public IrValue visitLVal(LVal lVal) {
        Symbol symbol = lVal.getSymbol();
        if (symbol == null) {
            String varName = lVal.getIdent().getTokenContent();
            symbol = SymbolTable.getSymbolGlobal(varName, lVal);
        }

        ValueSymbol valueSymbol = (ValueSymbol) symbol;
        IrValue basePtr = valueSymbol.getIrValue();

        if (!lVal.hasIndex()) {
            return handleScalarOrWholeArray(basePtr, valueSymbol);
        } else {
            return handleArrayElementAccess(basePtr, lVal, valueSymbol);
        }
    }

    private IrValue handleScalarOrWholeArray(IrValue basePtr, ValueSymbol symbol) {
        if (!symbol.isArray()) {
            return basePtr;
        } else {
            if (!isLocalArray(basePtr)) {
                return basePtr;
            }
            IrBasicBlock currentBlock = coordinator.getCurrentBlock();

            List<IrValue> indices = List.of(
                    builder.createConstantInt32(0),
                    builder.createConstantInt32(0));
            return builder.createGep(currentBlock, basePtr, indices, symbol.getSymbolName());
        }
    }

    private IrValue handleArrayElementAccess(IrValue basePtr, LVal lVal, ValueSymbol symbol) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        Exp index = lVal.getExp();
        IrValue indexValue = coordinator.getExpVisitor().visitExp(index);

        if (isLocalArray(basePtr)) {
            return handleLocalArrayAccess(basePtr, indexValue, currentBlock, symbol);
        } else {
            return handleParameterArrayAccess(basePtr, indexValue, currentBlock, symbol);
        }
    }

    private IrValue handleLocalArrayAccess(IrValue basePtr, IrValue indexValue, IrBasicBlock block,
            ValueSymbol symbol) {
        List<IrValue> indices = List.of(
                builder.createConstantInt32(0),
                indexValue);
        return builder.createGep(block, basePtr, indices, symbol.getSymbolName());
    }

    private IrValue handleParameterArrayAccess(IrValue basePtr, IrValue indexValue, IrBasicBlock block,
            ValueSymbol symbol) {
        List<IrValue> indices = List.of(indexValue);
        return builder.createGep(block, basePtr, indices, symbol.getSymbolName());
    }

    private boolean isLocalArray(IrValue basePtr) {
        IrType type = basePtr.getType();
        IrPointerType pointerType = (IrPointerType) type;
        IrType pointeeType = pointerType.getTargetType();

        return pointeeType instanceof IrArrayType;
    }
}
