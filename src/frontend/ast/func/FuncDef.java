package frontend.ast.func;

import error.ErrorType;
import frontend.parser.Parser;
import midend.symbol.FuncSymbol;
import midend.symbol.SymbolManager;
import midend.symbol.SymbolTable;
import midend.symbol.SymbolType;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.stmt.Block;

import java.util.List;

/**
 * FuncDef → FuncType Ident '(' [FuncFParams] ')' Block
 */
public class FuncDef extends Node {
    private final FuncType funcType;
    private final Token ident;
    private final FuncFParams funcFParams;
    private final Block block;
    private FuncSymbol symbol;

    public FuncDef(FuncType funcType, Token ident, FuncFParams funcFParams, Block block) {
        this.funcType = funcType;
        this.ident = ident;
        this.funcFParams = funcFParams;
        this.block = block;
        this.symbol = null;
    }

    public static FuncDef parse(Parser parser) {
        FuncType funcType = FuncType.parse(parser);
        Token ident = parser.expect(TokenType.IDENFR);
        parser.expect(TokenType.LPARENT);

        FuncFParams params = null;
        if (parser.getCurrentToken().getTokenType() == TokenType.INTTK) {
            params = FuncFParams.parse(parser);
        }

        parser.expect(TokenType.RPARENT, ErrorType.MISSING_RIGHT_PARENTHESIS);
        Block block = Block.parse(parser);

        parser.logComponent(SyntaxType.FuncDef);
        return new FuncDef(funcType, ident, params, block);
    }

    public void setSymbol(FuncSymbol symbol) {
        this.symbol = symbol;
    }

    public FuncSymbol getSymbol() {
        return this.symbol;
    }

    public FuncType getFuncType() {
        return this.funcType;
    }

    public Token getFuncName() {
        return this.ident;
    }

    public FuncFParams getFuncFParams() {
        return this.funcFParams;
    }

    public Block getBlock() {
        return this.block;
    }

    @Override
    public void visit() {
        String name = ident.getTokenContent();
        int line = ident.getLineNum();

        SymbolType type = funcType.getSymbolType();
        FuncSymbol symbol = new FuncSymbol(name, type, line);

        SymbolTable.getCurrentSymbolTable().addSymbol(symbol, line);
        setSymbol(symbol);

        SymbolManager.enterFunc(symbol);
        SymbolTable.enterNewScope();

        if (funcFParams != null) {
            funcFParams.visit(symbol);
        }

        block.visit();

        if (type == SymbolType.INT_FUNC) {
            boolean hasReturn = block.hasReturn();
            int endLine = block.getEndLine();
            SymbolManager.checkMissingReturn(hasReturn, endLine);
        }

        SymbolTable.exitScope();
        SymbolManager.exitFunc();
    }
}
