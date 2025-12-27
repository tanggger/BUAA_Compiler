package frontend.ast.stmt;

import frontend.parser.Parser;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.decl.ConstDecl;
import frontend.ast.decl.VarDecl;

public class BlockItem extends Node {
    private final Node item;

    public BlockItem(Node item) {
        this.item = item;
    }

    public static BlockItem parse(Parser parser) {
        TokenType currentType = parser.getCurrentToken().getTokenType();

        if (currentType == TokenType.CONSTTK) {
            return new BlockItem(ConstDecl.parse(parser));
        } else if (currentType == TokenType.INTTK || currentType == TokenType.STATICTK) {
            return new BlockItem(VarDecl.parse(parser));
        } else {
            return new BlockItem(Stmt.parse(parser));
        }
    }

    public Node getItem() {
        return item;
    }

    @Override
    public void visit() {
        item.visit();
    }

    public boolean isReturnStmt() {
        if (item instanceof Stmt) {
            return ((Stmt) item).isReturnStmt();
        }
        return false;
    }
}
