package frontend.ast.func;

import frontend.parser.Parser;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.Exp;

import java.util.ArrayList;
import java.util.List;

/**
 * FuncRParams** → Exp { ',' Exp }
 */
public class FuncRParams extends Node {
    private final Exp first;
    private final List<Exp> others;

    public FuncRParams(Exp first, List<Exp> others) {
        this.first = first;
        this.others = others;
    }

    public static FuncRParams parse(Parser parser) {
        Exp exp = Exp.parse(parser);

        ArrayList<Exp> exps =  new ArrayList<>();

        while (parser.getCurrentToken().getTokenType() == TokenType.COMMA) {
            parser.expect(TokenType.COMMA);
            exps.add(Exp.parse(parser));
        }
        parser.logComponent(SyntaxType.FuncRParams);
        return new FuncRParams(exp, exps);
    }

    public int getParamCount() {
        return 1 + others.size();
    }

    public List<Integer> getParamDims() {
        List<Integer> dims = new ArrayList<>();
        dims.add(first.getDimension());
        for (Exp exp : others) {
            dims.add(exp.getDimension());
        }
        return dims;
    }

    public List<Exp> getParams() {
        List<Exp> params = new ArrayList<>();
        params.add(first);
        if (!others.isEmpty()) params.addAll(others);
        return params;
    }

    @Override
    public void visit() {
        first.visit();

        for (Exp exp : others) {
            exp.visit();
        }
    }
}
