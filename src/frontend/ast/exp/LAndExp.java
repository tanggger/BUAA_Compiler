package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;

/**
 * LAndExp → EqExp { '&&' EqExp }
 */
public class LAndExp extends Exp {
    private final Exp left;
    private final Token op;
    private final Exp right;

    public LAndExp(Exp left, Token op, Exp right) {
        this.left = left;
        this.op = op;
        this.right = right;
    }

    public static Exp parse(Parser parser) {
        Exp left = EqExp.parse(parser);
        parser.logComponent(SyntaxType.LAndExp);

        while (parser.getCurrentToken().getTokenType() == TokenType.AND) {
            Token op = parser.expect(TokenType.AND);
            Exp right = EqExp.parse(parser);
            parser.logComponent(SyntaxType.LAndExp);

            left = new LAndExp(left, op, right);
        }
        return left;
    }

    public Exp getLeft() {
        return left;
    }

    public Token getOp() {
        return op;
    }

    public Exp getRight() {
        return right;
    }

    @Override
    public void visit() {
        left.visit();
        right.visit();
    }

    @Override
    public int calculate() {
        if (op == null) {
            return left.calculate();
        }
        int leftValue = left.calculate();
        if (leftValue == 0) {
            return 0;
        }
        int rightValue = right.calculate();
        return (rightValue != 0) ? 1 : 0;
    }
}
