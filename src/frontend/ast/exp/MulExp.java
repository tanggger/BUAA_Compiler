package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;

/**
 * MulExp → UnaryExp | MulExp ('*' | '/' | '%') UnaryExp
 * MulExp → UnaryExp { ('*' | '/' | '%') UnaryExp }
 */
public class MulExp extends Exp {
    private final Exp left;
    private final Token op;
    private final Exp right;

    public MulExp(Exp left, Token op, Exp right) {
        this.left = left;
        this.op = op;
        this.right = right;
    }

    public static Exp parse(Parser parser) {
        Exp left = UnaryExp.parse(parser);
        parser.logComponent(SyntaxType.MulExp);

        while (parser.getCurrentToken().getTokenType() == TokenType.MULT ||
                parser.getCurrentToken().getTokenType() == TokenType.DIV ||
                parser.getCurrentToken().getTokenType() == TokenType.MOD) {

            Token op = parser.expect(parser.getCurrentToken().getTokenType());
            Exp right = UnaryExp.parse(parser);
            parser.logComponent(SyntaxType.MulExp);

            left = new MulExp(left, op, right);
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
    public int getDimension() {
        if (op != null) {
            return 0;
        } else {
            return left.getDimension();
        }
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
            case "*" -> leftValue * rightValue;
            case "/" -> leftValue / rightValue;
            case "%" -> leftValue % rightValue;
            default -> throw new RuntimeException("Unknown operator in AddExp: " + operator);
        };
    }
}
