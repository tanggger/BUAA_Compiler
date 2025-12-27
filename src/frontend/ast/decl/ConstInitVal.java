package frontend.ast.decl;

import frontend.parser.Parser;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.ConstExp;

import java.util.ArrayList;
import java.util.List;

/**
 * ConstInitVal → ConstExp | '{' [ ConstExp { ',' ConstExp } ] '}'
 */

public class ConstInitVal extends Node {
    private final ConstExp singleValue;
    private final List<ConstExp> arrayValues;

    public ConstInitVal(ConstExp singleValue) {
        this.singleValue = singleValue;
        this.arrayValues = null;
    }

    public ConstInitVal(List<ConstExp> arrayValues) {
        this.singleValue = null;
        this.arrayValues = arrayValues;
    }

    public static ConstInitVal parse(Parser parser) {
        if (parser.getCurrentToken().getTokenType() == TokenType.LBRACE) {
            parser.expect(TokenType.LBRACE);
            List<ConstExp> values = new ArrayList<>();
            if (parser.getCurrentToken().getTokenType() != TokenType.RBRACE) {
                values.add(ConstExp.parse(parser));
                while (parser.getCurrentToken().getTokenType() == TokenType.COMMA) {
                    parser.expect(TokenType.COMMA);
                    values.add(ConstExp.parse(parser));
                }
            }
            parser.expect(TokenType.RBRACE);
            parser.logComponent(SyntaxType.ConstInitVal);
            return new ConstInitVal(values);
        } else {
            ConstExp value = ConstExp.parse(parser);
            parser.logComponent(SyntaxType.ConstInitVal);
            return new ConstInitVal(value);
        }
    }

    public ConstExp getSingleValue() {
        return singleValue;
    }

    public List<ConstExp> getValues() {
        List<ConstExp> values = new ArrayList<>();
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
            for (ConstExp exp : arrayValues) {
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
