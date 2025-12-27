package frontend.ast.stmt;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;
import frontend.ast.Node;

import java.util.ArrayList;
import java.util.List;

public class Block extends Node {
    private final List<BlockItem> blockItems;
    private final Token rBrace;

    public Block(List<BlockItem> blockItems, Token rBrace) {
        this.blockItems = blockItems;
        this.rBrace = rBrace;
    }

    public static Block parse(Parser parser) {
        parser.expect(TokenType.LBRACE);
        List<BlockItem> items = new ArrayList<>();
        while (parser.getCurrentToken().getTokenType() != TokenType.RBRACE) {
            items.add(BlockItem.parse(parser));
        }
        Token rBrace = parser.expect(TokenType.RBRACE);
        parser.logComponent(SyntaxType.Block);
        return new Block(items, rBrace);
    }

    public List<BlockItem> getBlockItems() {
        return blockItems;
    }

    @Override
    public void visit() {
        for (BlockItem item : blockItems) {
            item.visit();
        }
    }

    public boolean hasReturn() {
        if (blockItems == null || blockItems.isEmpty()) {
            return false;
        }

        BlockItem lastItem = blockItems.get(blockItems.size() - 1);
        return lastItem.isReturnStmt();
    }

    public int getEndLine() {
        return rBrace.getLineNum();
    }
}
