package frontend.ast.func;

import frontend.parser.Parser;
import midend.symbol.FuncSymbol;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;

import java.util.ArrayList;
import java.util.List;

/**
 * FuncFParams → FuncFParam { ',' FuncFParam }
 */

public class FuncFParams extends Node {
    private final List<FuncFParam> params;

    public FuncFParams(List<FuncFParam> params) {
        this.params = params;
    }

    public static FuncFParams parse(Parser parser) {
        List<FuncFParam> params = new ArrayList<>();
        params.add(FuncFParam.parse(parser));

        while (parser.getCurrentToken().getTokenType() == TokenType.COMMA) {
            parser.expect(TokenType.COMMA);
            params.add(FuncFParam.parse(parser));
        }

        parser.logComponent(SyntaxType.FuncFParams);
        return new FuncFParams(params);
    }

    public List<FuncFParam> getParams() {
        return params;
    }

    @Override
    public void visit() {

    }

    public void visit(FuncSymbol funcSymbol) {
        for (FuncFParam param : params) {
            param.visit(funcSymbol);
        }
    }
}
