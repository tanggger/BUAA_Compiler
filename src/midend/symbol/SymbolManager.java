package midend.symbol;

import error.ErrorType;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SymbolManager {

    private static FuncSymbol currentFunc = null;
    private static int loopDepth = 0;

    public static void enterFunc(FuncSymbol func) {
        currentFunc = func;
    }

    public static void exitFunc() {
        currentFunc = null;
    }

    public static FuncSymbol getCurrentFunc() {
        return currentFunc;
    }

    public static boolean isInFunc() {
        return currentFunc != null;
    }

    public static void enterLoop() {
        loopDepth++;
    }

    public static void exitLoop() {
        loopDepth--;
    }

    public static boolean isInLoop() {
        return loopDepth > 0;
    }

    public static int getLoopDepth() {
        return  loopDepth;
    }

    // error h
    public static void checkConstModify(Symbol symbol, int line) {
        if (symbol != null && symbol.isConst()) {
            SymbolTable.getErrorRecorder().addError(line, ErrorType.MODIFYING_CONSTANT);
        }
    }

    // error m
    public static void checkBreakContinue(int line) {
        if (!isInLoop()) {
            SymbolTable.getErrorRecorder().addError(line, ErrorType.MISPLACED_BREAK_OR_CONTINUE);
        }
    }

    // error f
    public static void checkReturnState(boolean hasReturnValue, int line) {
        if (currentFunc.isVoidFunc() && hasReturnValue) {
            SymbolTable.getErrorRecorder().addError(line, ErrorType.RETURN_VALUE_IN_VOID_FUNCTION);
        }
    }

    // error g
    public static void checkMissingReturn(boolean hasReturn, int line) {
        if (currentFunc != null && currentFunc.isIntFunc() && !hasReturn) {
            SymbolTable.getErrorRecorder().addError(line, ErrorType.MISSING_RETURN_STATEMENT);
        }
    }

    // error d
    public static boolean checkFuncParamCount(FuncSymbol func, int actualCount, int line) {
        if (func == null) {
            return false;
        }
        int expectedCount = func.getParamCount();
        if (expectedCount != actualCount) {
            SymbolTable.getErrorRecorder().addError(line, ErrorType.ARGUMENT_COUNT_MISMATCH);
            return false;
        }
        return true;
    }

    // error e
    public static void checkFuncParamTypes(FuncSymbol func, List<Integer> actualParams, int line) {
        List<ValueSymbol> params =  func.getParams();

        for (int i = 0; i < params.size(); i++) {
            ValueSymbol param = params.get(i);
            int actualDim = actualParams.get(i);

            int dim = 0;
            if (param.isArray()) {
                dim = 1;
            }
            if (actualDim != dim) {
                SymbolTable.getErrorRecorder().addError(line, ErrorType.ARGUMENT_TYPE_MISMATCH);
                return;
            }
        }
    }

    // error l
    public static void checkPrintFormat(String formatString, int expCount, int line) {
        int formatCount = countFormatSpecifiers(formatString);
        if (formatCount != expCount) {
            SymbolTable.getErrorRecorder().addError(line, ErrorType.PRINTF_ARGUMENT_MISMATCH);
        }
    }

    private static int countFormatSpecifiers(String formatString) {
        String str = formatString;
        if (str.startsWith("\"") && str.endsWith("\"")) {
            str = str.substring(1, str.length() - 1);
        }

        int count = 0;
        Pattern pattern = Pattern.compile("%d");
        Matcher matcher = pattern.matcher(str);
        while (matcher.find()) {
            count++;
        }

        return count;
    }
}
