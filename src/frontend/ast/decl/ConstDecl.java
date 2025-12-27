package frontend.ast.decl;

import error.ErrorType;
import frontend.parser.Parser;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;

import java.util.ArrayList;
import java.util.List;

/**
 * ConstDecl → 'const' BType ConstDef { ',' ConstDef } ';'
 */

public class ConstDecl extends Node {
    private final ConstDef firstConDef;
    private final List<ConstDef> otherConDefs;

    public ConstDecl(ConstDef firstConDef, List<ConstDef> otherConDefs) {
        this.firstConDef = firstConDef;
        this.otherConDefs = otherConDefs;
    }

    public static ConstDecl parse(Parser parser) {
        parser.expect(TokenType.CONSTTK);
        parser.expect(TokenType.INTTK);

        ConstDef first = ConstDef.parse(parser);
        List<ConstDef> others = new ArrayList<>();
        while (parser.getCurrentToken().getTokenType() == TokenType.COMMA) {
            parser.expect(TokenType.COMMA);
            others.add(ConstDef.parse(parser));
        }
        parser.expect(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
        parser.logComponent(SyntaxType.ConstDecl);
        return new ConstDecl(first, others);
    }

    public List<ConstDef> getConstDefs() {
        List<ConstDef> constDefs = new ArrayList<>();
        constDefs.add(firstConDef);
        constDefs.addAll(otherConDefs);
        return constDefs;
    }

    @Override
    public void visit() {
        firstConDef.visit();

        for (ConstDef constDef : otherConDefs) {
            constDef.visit();
        }
    }

}
