package frontend.ast;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.decl.ConstDecl;
import frontend.ast.decl.VarDecl;
import frontend.ast.func.FuncDef;
import frontend.ast.func.MainFuncDef;

import java.util.ArrayList;
import java.util.List;

/**
 * CompUnit -> {Decl} {FuncDef} MainFuncDef
 * This is the root node of the Abstract Syntax Tree.
 */
public class CompUnit extends Node {
    private final List<Node> topLevelDefs;

    public CompUnit(List<Node> topLevelDefs) {
        this.topLevelDefs = topLevelDefs;
    }

    public static CompUnit parse(Parser parser) {
        List<Node> topLevelDefs = new ArrayList<>();

        while (parser.getCurrentToken().getTokenType() != TokenType.EOFTK) {
            Token token1 = parser.getCurrentToken();
            Token token2 = parser.peek(1);

            if (token1.getTokenType() == TokenType.CONSTTK) {
                topLevelDefs.add(ConstDecl.parse(parser));
            } else if (token1.getTokenType() == TokenType.VOIDTK) {
                topLevelDefs.add(FuncDef.parse(parser));
            } else if (token1.getTokenType() == TokenType.STATICTK) {
                topLevelDefs.add(VarDecl.parse(parser));
            } else if (token1.getTokenType() == TokenType.INTTK && token2.getTokenType() != TokenType.MAINTK) {
                int offset = 1;
                while(parser.peek(offset).getTokenType() != TokenType.LPARENT && parser.peek(offset).getTokenType() != TokenType.SEMICN) {
                    offset++;
                }
                if (parser.peek(offset).getTokenType() == TokenType.LPARENT) {
                    topLevelDefs.add(FuncDef.parse(parser));
                } else {
                    topLevelDefs.add(VarDecl.parse(parser));
                }
            } else {
                topLevelDefs.add(MainFuncDef.parse(parser));
                break;
            }
        }
        parser.logComponent(SyntaxType.CompUnit);
        return new CompUnit(topLevelDefs);
    }

    public List<Node> getDecls() {
        List<Node> decls = new ArrayList<>();
        for (Node decl : topLevelDefs) {
            if (decl instanceof VarDecl || decl instanceof ConstDecl) {
                decls.add(decl);
            }
        }
        return decls;
    }

    public List<FuncDef> getFuncDefs() {
        List<FuncDef> funcDefs = new ArrayList<>();
        for (Node decl : topLevelDefs) {
            if (decl instanceof FuncDef) {
                funcDefs.add((FuncDef) decl);
            }
        }
        return funcDefs;
    }

    public MainFuncDef getMainFuncDef() {
        for (Node mainFuncDef : topLevelDefs) {
            if (mainFuncDef instanceof MainFuncDef) {
                return (MainFuncDef) mainFuncDef;
            }
        }
        return null;
    }

    @Override
    public void visit() {
        for (Node node : topLevelDefs) {
            node.visit();
        }
    }
}
