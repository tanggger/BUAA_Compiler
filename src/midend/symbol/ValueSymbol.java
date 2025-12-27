package midend.symbol;

import frontend.ast.decl.ConstInitVal;
import frontend.ast.decl.InitVal;

public class ValueSymbol extends Symbol {
    private final boolean isArray;
    private int arraySize;

    private ConstInitVal constInitVal;
    private InitVal initVal;

    // int a
    public static ValueSymbol createVar(String name, int lineNumber) {
        return new ValueSymbol(name, SymbolType.VAR, lineNumber, false, 0);
    }

    // const int a = 10
    public static ValueSymbol createConst(String name, int lineNumber) {
        return new ValueSymbol(name, SymbolType.CONST, lineNumber, false, 0);
    }

    // int arr[10]
    public static ValueSymbol createArray(String name, int lineNumber, int size) {
        return new ValueSymbol(name, SymbolType.ARRAY, lineNumber, true, size);
    }

    // const int arr[10] = {...}
    public static ValueSymbol createConstArray(String name, int lineNumber, int size) {
        return new ValueSymbol(name, SymbolType.CONST_ARRAY, lineNumber, true, size);
    }

    // static int a
    public static ValueSymbol createStaticVar(String name, int lineNumber) {
        return new ValueSymbol(name, SymbolType.STATIC_VAR, lineNumber, false, 0);
    }

    //static int arr[10]
    public static ValueSymbol createStaticArray(String name, int lineNumber, int size) {
        return new ValueSymbol(name, SymbolType.STATIC_ARRAY, lineNumber, true, size);
    }

    // int x
    public static ValueSymbol createParam(String name, int lineNumber) {
        return new ValueSymbol(name, SymbolType.VAR, lineNumber, false, 0);
    }

    // int arr[]
    public static ValueSymbol createArrayParam(String name, int lineNumber) {
        // 参数数组第一维省略，用-1表示
        return new ValueSymbol(name, SymbolType.ARRAY, lineNumber, true, -1);
    }

    private ValueSymbol(String name, SymbolType symbolType, int lineNumber, boolean isArray, int size) {
        super(name, symbolType, lineNumber);
        this.isArray = isArray;
        this.arraySize = size;
    }

    public void setConstInitVal(ConstInitVal constInitVal) {
        this.constInitVal = constInitVal;
    }

    public void setInitVal(InitVal initVal) {
        this.initVal = initVal;
    }

    public ConstInitVal getConstInitVal() {
        return constInitVal;
    }

    public InitVal getInitVal() {
        return initVal;
    }

    public boolean isArray() {
        return isArray;
    }

    public int getArraySize() {
        return arraySize;
    }

    public void setArraySize(int arraySize) {
        this.arraySize = arraySize;
    }

    public boolean hasInitVal() {
        return initVal != null;
    }

    public boolean hasConstInitVal() {
        return constInitVal != null;
    }
}
