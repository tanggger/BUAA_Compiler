package midend.symbol;

import midend.llvm.value.IrValue;

public abstract class Symbol {
    private final String symbolName;
    private final SymbolType symbolType;
    private final int lineNumber;
    private int scopeId;
    private int depth;
    private boolean isBuiltIn = false;
    private IrValue irValue;

    public Symbol(String symbolName, SymbolType symbolType, int lineNumber) {
        this.symbolName = symbolName;
        this.symbolType = symbolType;
        this.lineNumber = lineNumber;
        this.scopeId = 0;
        this.depth = 0;
    }

    public void setIrValue(IrValue irValue) {
        this.irValue = irValue;
    }

    public IrValue getIrValue() {
        return irValue;
    }

    public String getSymbolName() { return this.symbolName; }

    public SymbolType getSymbolType() { return this.symbolType; }

    public int getLineNumber() { return this.lineNumber; }

    public int getDepth() { return this.depth; }

    public void setDepth(int depth) { this.depth = depth; }

    public int getScopeId() { return this.scopeId; }

    public void setScopeId(int scopeId) { this.scopeId = scopeId; }

    public boolean isConst() {
        return symbolType == SymbolType.CONST || symbolType == SymbolType.CONST_ARRAY;
    }

    public boolean isArray() {
        return symbolType == SymbolType.ARRAY || symbolType == SymbolType.CONST_ARRAY;
    }

    public boolean isStatic() {
        return symbolType == SymbolType.STATIC_ARRAY || symbolType == SymbolType.STATIC_VAR;
    }

    public boolean isFunction() {
        return symbolType == SymbolType.INT_FUNC || symbolType == SymbolType.VOID_FUNC;
    }

    public boolean isBuiltIn() {
        return isBuiltIn;
    }

    public void setBuiltIn() {
        this.isBuiltIn = true;
    }
}
