package frontend.lexer;

@SuppressWarnings("SpellCheckingInspection")
public enum TokenType {
    IDENFR("IDENFR"),
    INTCON("INTCON"),
    STRCON("STRCON"),
    CONSTTK("CONSTTK"),
    INTTK("INTTK"),
    STATICTK("STATICTK"),
    BREAKTK("BREAKTK"),
    CONTINUETK("CONTINUETK"),
    IFTK("IFTK"),
    MAINTK("MAINTK"),
    ELSETK("ELSETK"),
    NOT("NOT"),
    AND("AND"),
    OR("OR"),
    FORTK("FORTK"),
    RETURNTK("RETURNTK"),
    VOIDTK("VOIDTK"),
    PLUS("PLUS"),
    MINU("MINU"),
    PRINTFTK("PRINTFTK"),
    MULT("MULT"),
    DIV("DIV"),
    MOD("MOD"),
    LSS("LSS"),
    LEQ("LEQ"),
    GRE("GRE"),
    GEQ("GEQ"),
    EQL("EQL"),
    NEQ("NEQ"),
    SEMICN("SEMICN"),
    COMMA("COMMA"),
    LPARENT("LPARENT"),
    RPARENT("RPARENT"),
    LBRACK("LBRACK"),
    RBRACK("RBRACK"),
    LBRACE("LBRACE"),
    RBRACE("RBRACE"),
    ASSIGN("ASSIGN"),
    EOFTK("EOFTK");

    private final String value;

    TokenType(String value) {
        this.value = value;
    }

    @Override
    public String toString() {
        return value;
    }
}
