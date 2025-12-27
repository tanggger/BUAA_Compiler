package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;

/**
 * RelExp → AddExp | RelExp ('<' | '>' | '<=' | '>=') AddExp
 * RelExp → AddExp { ('<' | '>' | '<=' | '>=') AddExp }
 */
public class RelExp extends Exp {
    private final Exp left;
    private final Token op;
    private final Exp right;

    public RelExp(Exp left, Token op, Exp right) {
        this.left = left;
        this.op = op;
        this.right = right;
    }

    public static Exp parse(Parser parser) {
        Exp left = AddExp.parse(parser);
        parser.logComponent(SyntaxType.RelExp);

        while (parser.getCurrentToken().getTokenType() == TokenType.LSS ||
                parser.getCurrentToken().getTokenType() == TokenType.GRE ||
                parser.getCurrentToken().getTokenType() == TokenType.LEQ ||
                parser.getCurrentToken().getTokenType() == TokenType.GEQ) {

            Token op = parser.expect(parser.getCurrentToken().getTokenType());
            Exp right = AddExp.parse(parser);
            parser.logComponent(SyntaxType.RelExp);

            left = new RelExp(left, op, right);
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
            case "<" -> (leftValue < rightValue) ? 1 : 0;
            case ">" -> (leftValue > rightValue) ? 1 : 0;
            case "<=" -> (leftValue <= rightValue) ? 1 : 0;
            case ">=" -> (leftValue >= rightValue) ? 1 : 0;
            default -> throw new RuntimeException("Unknown operator in RelExp: " + operator);
        };
    }
}
