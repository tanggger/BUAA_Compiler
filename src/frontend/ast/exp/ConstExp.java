package frontend.ast.exp;

import frontend.parser.Parser;
import frontend.ast.SyntaxType;

public class ConstExp extends Exp {
    private final Exp addExp;

    public ConstExp(Exp addExp) {
        this.addExp = addExp;
    }

    public static ConstExp parse(Parser parser) {
        Exp addExp = AddExp.parse(parser);
        parser.logComponent(SyntaxType.ConstExp);
        return new ConstExp(addExp);
    }

    public Exp getAddExp() {
        return addExp;
    }

    @Override
    public void visit() {
        addExp.visit();
    }

    @Override
    public int calculate() {
        return addExp.calculate();
    }
}
