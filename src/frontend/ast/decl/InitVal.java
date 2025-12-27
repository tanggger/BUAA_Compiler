package frontend.ast.decl;

import frontend.parser.Parser;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;
import frontend.ast.exp.Exp;
import frontend.ast.Node;

import java.util.ArrayList;
import java.util.List;

public class InitVal extends Node {
    private final Exp singleValue;
    private final List<Exp> arrayValues;

    public InitVal(Exp singleValue) {
        this.singleValue = singleValue;
        this.arrayValues = null;
    }

    public InitVal(List<Exp> arrayValues) {
        this.singleValue = null;
        this.arrayValues = arrayValues;
    }

    public static InitVal parse(Parser parser) {
        if (parser.getCurrentToken().getTokenType() == TokenType.LBRACE) {
            parser.expect(TokenType.LBRACE);
            List<Exp> values = new ArrayList<>();
            if (parser.getCurrentToken().getTokenType() != TokenType.RBRACE) {
                values.add(Exp.parse(parser));
                while (parser.getCurrentToken().getTokenType() == TokenType.COMMA) {
                    parser.expect(TokenType.COMMA);
                    values.add(Exp.parse(parser));
                }
            }
            parser.expect(TokenType.RBRACE);
            parser.logComponent(SyntaxType.InitVal);
            return new InitVal(values);
        } else {
            Exp value = Exp.parse(parser);
            parser.logComponent(SyntaxType.InitVal);
            return new InitVal(value);
        }
    }

    public Exp getSingleValue() {
        return singleValue;
    }

    public List<Exp> getValues() {
        List<Exp> values = new ArrayList<>();
        if (singleValue != null) values.add(singleValue);
        if (arrayValues != null) values.addAll(arrayValues);
        return values;
    }

    @Override
    public void visit() {
        if (singleValue != null) {
            singleValue.visit();
        }
        
        if (arrayValues != null) {
            for (Exp exp : arrayValues) {
                exp.visit();
            }
        }
    }

    @Override
    public int calculate() {
        if (singleValue != null) {
            return singleValue.calculate();
        }
        throw new RuntimeException("Array initializer cannot be calculated as scalar");
    }
}
