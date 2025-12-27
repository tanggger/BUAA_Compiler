package frontend.ast.decl;

import error.ErrorType;
import frontend.parser.Parser;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;

import java.util.ArrayList;
import java.util.List;

/**
 * VarDecl → [ 'static' ] BType VarDef { ',' VarDef } ';'
 */

public class VarDecl extends Node {
    private final boolean isStatic;
    private final VarDef first;
    private final List<VarDef> others;

    public VarDecl(boolean isStatic, VarDef first, List<VarDef> others) {
        this.isStatic = isStatic;
        this.first = first;
        this.others = others;
    }

    public static VarDecl parse(Parser parser) {
        boolean isStatic = false;
        if (parser.getCurrentToken().getTokenType() == TokenType.STATICTK) {
            parser.expect(TokenType.STATICTK);
            isStatic = true;
        }
        parser.expect(TokenType.INTTK);
        VarDef first = VarDef.parse(parser);
        List<VarDef> others = new ArrayList<>();

        while (parser.getCurrentToken().getTokenType() == TokenType.COMMA) {
            parser.expect(TokenType.COMMA);
            others.add(VarDef.parse(parser));
        }

        parser.expect(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
        parser.logComponent(SyntaxType.VarDecl);
        return new VarDecl(isStatic, first, others);
    }

    public boolean isStatic() {
        return isStatic;
    }

    public List<VarDef> getVarDefs() {
        List<VarDef> varDefs = new ArrayList<>();
        varDefs.add(first);
        varDefs.addAll(others);
        return varDefs;
    }

    @Override
    public void visit() {
        if (first != null) {
            first.visit(isStatic);
        }

        for (VarDef varDef : others) {
            varDef.visit(isStatic);
        }
    }
}
