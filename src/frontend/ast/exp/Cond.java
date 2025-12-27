package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.ast.Node;
import frontend.ast.SyntaxType;

public class Cond extends Node {
    private final Exp lOrExp;

    public Cond(Exp lOrExp) {
        this.lOrExp = lOrExp;
    }

    public static Cond parse(Parser parser) {
        Exp lOrExp = LOrExp.parse(parser);
        parser.logComponent(SyntaxType.Cond);

        return new Cond(lOrExp);
    }

    public Exp getLOrExp() {
        return lOrExp;
    }

    @Override
    public void visit() {
        lOrExp.visit();
    }

    @Override
    public int calculate() {
        return lOrExp.calculate();
    }
}
