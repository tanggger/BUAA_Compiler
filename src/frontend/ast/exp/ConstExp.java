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

    public int calculateArraySize() {
        try {
            return calculate();
        } catch (UnresolvedConstantException e) {
            // 未定义名称已在语义分析中报错，保留未知长度并继续检查后续语句。
            return -1;
        }
    }

    static class UnresolvedConstantException extends RuntimeException {
        UnresolvedConstantException(String name) {
            super("Unresolved constant: " + name);
        }
    }
}
