package midend.symbol;

import java.util.ArrayList;
import java.util.List;

public class FuncSymbol extends Symbol {
    private final List<ValueSymbol> params;

    public FuncSymbol(String name, SymbolType type, int lineNumber) {
        super(name, type, lineNumber);
        this.params = new ArrayList<>();
    }

    public FuncSymbol(String name, SymbolType type, int lineNumber, List<ValueSymbol> params) {
        super(name, type, lineNumber);
        this.params = params;
    }

    public List<ValueSymbol> getParams() {
        return params;
    }

    public ValueSymbol getParam(int index) {
        if (index > 0 && index < this.params.size()) {
            return this.params.get(index);
        }
        return null;
    }

    public int getParamCount() {
        return this.params.size();
    }

    public boolean isVoidFunc() {
        return getSymbolType() == SymbolType.VOID_FUNC;
    }

    public boolean isIntFunc() {
        return getSymbolType() == SymbolType.INT_FUNC;
    }

    public void addParam(ValueSymbol param) {
        this.params.add(param);
    }
}
