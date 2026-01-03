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

    /**
     * 对应文法：LVal → Ident { '[' Exp ']' }
     * 作用：解析左值，返回该变量或数组元素的地址指针 (Pointer)
     */
    public IrValue visitLVal(LVal lVal) {
        Symbol symbol = lVal.getSymbol();
        // 符号查找逻辑：优先局部，后全局
        if (symbol == null) {
            String varName = lVal.getIdent().getTokenContent();
            symbol = SymbolTable.getSymbolGlobal(varName, lVal);
        }

        ValueSymbol valueSymbol = (ValueSymbol) symbol;
        IrValue basePtr = valueSymbol.getIrValue();

        // 区分“标量/整个数组”与“下标访问”
        if (!lVal.hasIndex()) {
            return handleScalarOrWholeArray(basePtr, valueSymbol);
        } else {
            return handleArrayElementAccess(basePtr, lVal, valueSymbol);
        }
    }

    /**
     * 处理不带下标的情况：
     * 1. 如果是普通变量，直接返回其 alloca 的指针。
     * 2. 如果是数组名且作为参数传递，返回数组首地址指针。
     */
    private IrValue handleScalarOrWholeArray(IrValue basePtr, ValueSymbol symbol) {
        if (!symbol.isArray()) {
            return basePtr;
        } else {
            // 参数数组 (i32*) 不需要额外偏移，局部数组 ([N x i32]*) 需要 GEP 0, 0 获取首地址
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

    /**
     * 处理带下标的数组访问：区分局部数组和参数指针
     */
    private IrValue handleArrayElementAccess(IrValue basePtr, LVal lVal, ValueSymbol symbol) {
        IrBasicBlock currentBlock = coordinator.getCurrentBlock();
        Exp index = lVal.getExp();
        IrValue indexValue = coordinator.getExpVisitor().visitExp(index);

        if (isLocalArray(basePtr)) {
            // 局部数组分配的是 [N x i32]*，访问元素需要 GEP 0, index
            return handleLocalArrayAccess(basePtr, indexValue, currentBlock, symbol);
        } else {
            // 函数参数传递的是 i32*，访问元素直接 GEP index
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
