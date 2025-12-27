package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.ast.Node;
import frontend.ast.SyntaxType;

public class UnaryOp extends Node {
    private final Token op;

    public UnaryOp(Token op) {
        this.op = op;
    }

    public static UnaryOp parse(Parser parser) {
        Token token = parser.getCurrentToken();
        parser.expect(token.getTokenType());
        parser.logComponent(SyntaxType.UnaryOp);
        return new UnaryOp(token);
    }

    public Token getOp() {
        return op;
    }

    @Override
    public void visit() {
    }
}
