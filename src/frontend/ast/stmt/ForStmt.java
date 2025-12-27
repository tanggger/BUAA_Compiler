package frontend.ast.stmt;

import frontend.parser.Parser;
import midend.symbol.Symbol;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.Exp;
import frontend.ast.exp.LVal;
import midend.symbol.SymbolManager;

import java.util.ArrayList;
import java.util.List;

/**
 * ForStmt → LVal '=' Exp { ',' LVal '=' Exp }
 */
public class ForStmt extends Node {
    private final List<LVal> lVals;
    private final List<Exp> exps;

    public ForStmt(List<LVal> lVals, List<Exp> exps) {
        this.lVals = lVals;
        this.exps = exps;
    }

    public static ForStmt parse(Parser parser) {
        List<LVal> lVals = new ArrayList<>();
        List<Exp> exps = new ArrayList<>();
        lVals.add(LVal.parse(parser));
        parser.expect(TokenType.ASSIGN);
        exps.add(Exp.parse(parser));

        while (parser.getCurrentToken().getTokenType() == TokenType.COMMA) {
            parser.expect(TokenType.COMMA);
            lVals.add(LVal.parse(parser));
            parser.expect(TokenType.ASSIGN);
            exps.add(Exp.parse(parser));
        }
        parser.logComponent(SyntaxType.ForStmt);
        return new ForStmt(lVals, exps);
    }

    public List<LVal> getlVals() {
        return lVals;
    }

    public List<Exp> getExps() {
        return exps;
    }

    @Override
    public void visit() {
        for (int i = 0; i < lVals.size(); i++) {
            LVal lVal = lVals.get(i);
            Exp exp = exps.get(i);

            Symbol symbol = lVal.visitForAssign();

            if (symbol != null) {
                int line = lVal.getLineNum();
                SymbolManager.checkConstModify(symbol, line);
            }
            if (exp != null) {
                exp.visit();
            }
        }
    }
}
