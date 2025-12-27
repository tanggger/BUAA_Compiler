package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.ast.Node;
import frontend.ast.SyntaxType;

public class Exp extends Node {
    public static Exp parse(Parser parser) {
        Exp addExp = AddExp.parse(parser);
        parser.logComponent(SyntaxType.Exp);
        return addExp;
    }

    @Override
    public void visit() {
        if (this instanceof AddExp) {
            ((AddExp) this).visit();
        }
    }

    public int getDimension() {
        return this.getDimension();
    }

    @Override
    public int calculate() {
        return ((AddExp) this).calculate();
    }
}
