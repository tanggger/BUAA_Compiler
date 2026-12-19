package frontend.ast.exp;

import error.ErrorType;
import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;

public class PrimaryExp extends Exp {
    public enum Type {
        Exp, LVAL, NUMBER
    }

    private Type type;
    private Exp exp;
    private LVal lval;
    private Number number;

    private PrimaryExp(Exp exp) {
        this.type = Type.Exp;
        this.exp = exp;
    }

    private PrimaryExp(LVal lval) {
        this.type = Type.LVAL;
        this.lval = lval;
    }

    private PrimaryExp(Number number) {
        this.type = Type.NUMBER;
        this.number = number;
    }

    public static PrimaryExp parse(Parser parser) {
        Token current = parser.getCurrentToken();
        PrimaryExp result = null;

        if (current.getTokenType() == TokenType.LPARENT) {
            parser.expect(TokenType.LPARENT);
            Exp exp = Exp.parse(parser);
            parser.expect(TokenType.RPARENT, ErrorType.MISSING_RIGHT_PARENTHESIS);
            result = new PrimaryExp(exp);
        } else if (current.getTokenType() == TokenType.INTCON) {
            Number number = Number.parse(parser);
            result = new PrimaryExp(number);
        } else {
            LVal lval = LVal.parse(parser);
            result = new PrimaryExp(lval);
        }

        parser.logComponent(SyntaxType.PrimaryExp);
        return result;
    }

    public Type getType() {
        return type;
    }

    public Exp getExp() {
        return exp;
    }

    public LVal getLval() {
        return lval;
    }

    public Number getNumber() {
        return number;
    }

    @Override
    public void visit() {
        if (type == Type.Exp) {
            exp.visit();
        } else if (type == Type.LVAL) {
            lval.visit();
        } else if (type == Type.NUMBER) {
            number.visit();
        }
    }

    @Override
    public int getDimension() {
        return switch (type) {
            case Exp -> exp.getDimension();
            case LVAL -> lval.getDimension();
            case NUMBER -> 0;
        };
    }

    @Override
    public int calculate() {
        if (type == Type.Exp) {
            return exp.calculate();
        } else if (type == Type.LVAL) {
            return lval.calculate();
        } else if (type == Type.NUMBER) {
            return number.calculate();
        }
        throw new RuntimeException("Invalid PrimaryExp");
    }
}
