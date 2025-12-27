package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;

/**
 * LOrExp** → LAndExp | LOrExp '||' LAndExp
 * LOrExp → LAndExp { '||' LAndExp }
 */
public class LOrExp extends Exp {
    private final Exp left;
    private final Token op;
    private final Exp right;

    public LOrExp(Exp left, Token op, Exp right) {
        this.left = left;
        this.op = op;
        this.right = right;
    }

    public static Exp parse(Parser parser) {
        Exp left = LAndExp.parse(parser);
        parser.logComponent(SyntaxType.LOrExp);

        while (parser.getCurrentToken().getTokenType() == TokenType.OR) {
            Token op = parser.expect(TokenType.OR);
            Exp right = LAndExp.parse(parser);
            parser.logComponent(SyntaxType.LOrExp);

            left = new LOrExp(left, op, right);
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
        if (leftValue != 0) {
            return 1;
        }
        int rightValue = right.calculate();
        return (rightValue != 0) ? 1 : 0;
    }
}
