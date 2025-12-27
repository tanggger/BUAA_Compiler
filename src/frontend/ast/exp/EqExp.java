package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;

/**
 * EqExp → RelExp | EqExp ('==' | '!=') RelExp
 * EqExp → RelExp { ('==' | '!=') RelExp }
 */
public class EqExp extends Exp {
    private final Exp left;
    private final Token op;
    private final Exp right;

    public EqExp(Exp left, Token op, Exp right) {
        this.left = left;
        this.op = op;
        this.right = right;
    }

    public static Exp parse(Parser parser) {
        Exp left = RelExp.parse(parser);
        parser.logComponent(SyntaxType.EqExp);

        while (parser.getCurrentToken().getTokenType() == TokenType.EQL ||
                parser.getCurrentToken().getTokenType() == TokenType.NEQ) {

            Token op = parser.expect(parser.getCurrentToken().getTokenType());
            Exp right = RelExp.parse(parser);
            parser.logComponent(SyntaxType.EqExp);

            left = new EqExp(left, op, right);
        }
        return left;
    }

    public Exp getLeft() {
        return left;
    }

    public Exp getRight() {
        return right;
    }

    public Token getOp() {
        return op;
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
        int rightValue = right.calculate();
        String operator = op.getTokenContent();

        return switch (operator) {
            case "==" -> (leftValue == rightValue) ? 1 : 0;
            case "!=" -> (leftValue != rightValue) ? 1 : 0;
            default -> throw new RuntimeException("Unknown operator in EqExp: " + operator);
        };
    }
}
