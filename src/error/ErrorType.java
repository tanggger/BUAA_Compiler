package error;

public enum ErrorType {
    ILLEGAL_SYMBOL("a"),
    NAME_REDEFINITION("b"),
    UNDEFINED_NAME("c"),
    ARGUMENT_COUNT_MISMATCH("d"),
    ARGUMENT_TYPE_MISMATCH("e"),
    RETURN_VALUE_IN_VOID_FUNCTION("f"),
    MISSING_RETURN_STATEMENT("g"),
    MODIFYING_CONSTANT("h"),
    MISSING_SEMICOLON("i"),
    MISSING_RIGHT_PARENTHESIS("j"),
    MISSING_RIGHT_BRACKET("k"),
    PRINTF_ARGUMENT_MISMATCH("l"),
    MISPLACED_BREAK_OR_CONTINUE("m");

    private final String code;

    ErrorType(String code) {
        this.code = code;
    }
    @Override
    public String toString() {
        return code;
    }
}
