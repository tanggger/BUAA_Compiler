package frontend.ast.func;

import error.ErrorType;
import frontend.parser.Parser;
import midend.symbol.FuncSymbol;
import midend.symbol.SymbolManager;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.stmt.Block;
import midend.symbol.SymbolType;
import midend.symbol.SymbolTable;

/**
 * MainFuncDef → 'int' 'main' '(' ')' Block
 */
public class MainFuncDef extends Node {
    private final Block block;

    public MainFuncDef(Block block) {
        this.block = block;
    }

    public static MainFuncDef parse(Parser parser) {
        parser.expect(TokenType.INTTK);
        parser.expect(TokenType.MAINTK);
        parser.expect(TokenType.LPARENT);
        parser.expect(TokenType.RPARENT, ErrorType.MISSING_RIGHT_PARENTHESIS);
        Block block = Block.parse(parser);

        parser.logComponent(SyntaxType.MainFuncDef);
        return new MainFuncDef(block);
    }

    public Block getBlock() {
        return block;
    }

    @Override
    public void visit() {
        FuncSymbol mainSymbol = new FuncSymbol("main", SymbolType.INT_FUNC, 0);

        SymbolManager.enterFunc(mainSymbol);
        SymbolTable.enterNewScope();

        block.visit();

        boolean hasReturn = block.hasReturn();
        int endLine = block.getEndLine();
        SymbolManager.checkMissingReturn(hasReturn, endLine);

        SymbolTable.exitScope();
        SymbolManager.exitFunc();
    }
}
