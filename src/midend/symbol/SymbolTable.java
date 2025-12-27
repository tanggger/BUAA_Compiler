package midend.symbol;

import error.ErrorRecorder;
import error.ErrorType;
import frontend.ast.exp.LVal;

import java.util.ArrayList;
import java.util.Hashtable;

public class SymbolTable {
    private final int depth;
    private int index; // Index used to traverse the child symbol table

    private final ArrayList<Symbol> symbolList;
    private final Hashtable<String, Symbol> symbolTable;

    private final SymbolTable fatherTable;
    private final ArrayList<SymbolTable> sonTables;

    private static SymbolTable currentSymbolTable;
    private static ErrorRecorder errorRecorder;

    private static int scopeCounter = 0;
    private final int scopeId;

    public SymbolTable(SymbolTable fatherTable, int depth) {
        this.depth = depth;
        this.index = -1;
        this.scopeId = ++scopeCounter;
        this.symbolList = new ArrayList<>();
        this.symbolTable = new Hashtable<>();
        this.fatherTable = fatherTable;
        this.sonTables = new ArrayList<>();
    }

    public static void initGlobalTable(ErrorRecorder recorder) {
        errorRecorder = recorder;
        scopeCounter = 0;
        currentSymbolTable = new SymbolTable(null, 1);
        addBuiltInFunctions();
    }

    private static void addBuiltInFunctions() {
        FuncSymbol getIntFunc = new FuncSymbol("getint", SymbolType.INT_FUNC, 0);
        getIntFunc.setBuiltIn();
        currentSymbolTable.symbolList.add(getIntFunc);
        currentSymbolTable.symbolTable.put("getint", getIntFunc);
    }

    public static SymbolTable getCurrentSymbolTable() {
        return currentSymbolTable;
    }

    public static void enterNewScope() {
        int newDepth = currentSymbolTable.depth + 1;
        SymbolTable newTable = new SymbolTable(currentSymbolTable, newDepth);
        currentSymbolTable.addSonTable(newTable);
        currentSymbolTable = newTable;
    }

    public static void exitScope() {
        if (currentSymbolTable.fatherTable != null) {
            currentSymbolTable = currentSymbolTable.fatherTable;
        }
    }

    public void addSymbol(Symbol symbol, int line) {
        String symbolName = symbol.getSymbolName();
        if (!this.symbolTable.containsKey(symbolName)) {
            symbol.setScopeId(this.scopeId);
            symbol.setDepth(this.depth);
            this.symbolList.add(symbol);
            this.symbolTable.put(symbolName, symbol);
        } else {
            errorRecorder.addError(line, ErrorType.NAME_REDEFINITION);
        }
    }

    public Symbol getSymbol(String symbolName) {
        return this.symbolTable.get(symbolName);
    }

    public static Symbol getSymbolGlobal(String symbolName) {
        SymbolTable table = currentSymbolTable;
        while (table != null) {
            Symbol symbol = table.getSymbol(symbolName);
            if (symbol != null) {
                return symbol;
            }
            table = table.fatherTable;
        }
        throw new RuntimeException("cannot find symbol with name " + symbolName);
    }

    public static Symbol getSymbolGlobal(String symbolName, LVal lVal) {
        SymbolTable table = currentSymbolTable;
        while (table != null) {
            Symbol symbol = table.getSymbol(symbolName);
            if (symbol == null) {
                table = table.fatherTable;
                continue;
            }
            boolean isArray = symbol.isArray();
            boolean isLValArray = lVal.getSymbol().isArray();
            if (isArray == isLValArray) {
                return symbol;
            }
            table = table.fatherTable;
        }
        throw new RuntimeException("cannot find symbol with name " + symbolName);
    }

    public static Symbol getSymbolWithErrorCheck(String symbolName, int line) {
        Symbol symbol = getSymbolGlobal(symbolName);
        if (symbol == null) {
            errorRecorder.addError(line, ErrorType.UNDEFINED_NAME);
        }
        return symbol;
    }

    public boolean containsSymbol(String symbolName) {
        return this.symbolTable.containsKey(symbolName);
    }

    public ArrayList<Symbol> getSymbolList() {
        return new ArrayList<>(this.symbolList);
    }

    public void addSonTable(SymbolTable symbolTable) {
        this.sonTables.add(symbolTable);
    }

    public SymbolTable getNextSonTable() {
        return this.sonTables.get(++index);
    }

    public SymbolTable getFatherTable() {
        return this.fatherTable;
    }

    public static void gotoNextSonTable() {
        currentSymbolTable = currentSymbolTable.getNextSonTable();
    }

    public static void gotoFatherTable() {
        currentSymbolTable = currentSymbolTable.getFatherTable();
    }

    public static ErrorRecorder getErrorRecorder() {
        return errorRecorder;
    }

    public static void resetTraversal() {
        resetTraversalRecursive(currentSymbolTable);
    }

    private static void resetTraversalRecursive(SymbolTable table) {
        if (table == null) {
            return;
        }
        table.index = -1;
        for (SymbolTable sonTable : table.sonTables) {
            resetTraversalRecursive(sonTable);
        }
    }

    public int getScopeId() {
        return scopeId;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        toStringRecur(sb);
        return sb.toString();
    }

    private void toStringRecur(StringBuilder sb) {
        for (Symbol symbol : symbolList) {
            String name = symbol.getSymbolName();
            if (name.equals("main") || symbol.isBuiltIn()) {
                continue;
            }

            sb.append(scopeId)
                    .append(" ")
                    .append(name)
                    .append(" ")
                    .append(symbol.getSymbolType().toString())
                    .append("\n");
        }

        for (SymbolTable sonTable : sonTables) {
            sonTable.toStringRecur(sb);
        }
    }
}
