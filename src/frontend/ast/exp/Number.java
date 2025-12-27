package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;

public class Number extends Node {
    private final Token intConst;

    public Number(Token intConst) {
        this.intConst = intConst;
    }

    public static Number parse(Parser parser) {
        Token intConst = parser.expect(TokenType.INTCON);
        parser.logComponent(SyntaxType.Number);

        return new Number(intConst);
    }

    public int getValue() {
        return Integer.parseInt(intConst.getTokenContent());
    }

    @Override
    public void visit() {
    }

    @Override
    public int calculate() {
        return getValue();
    }
}
