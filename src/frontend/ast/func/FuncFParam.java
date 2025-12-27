package frontend.ast.func;

import error.ErrorType;
import frontend.parser.Parser;
import midend.symbol.FuncSymbol;
import midend.symbol.SymbolTable;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import midend.symbol.ValueSymbol;

/**
 * BType Ident ['[' ']']
 */

public class FuncFParam extends Node {
    private final Token ident;
    private final boolean isArray;
    private ValueSymbol symbol;
    public FuncFParam(Token ident, boolean isArray) {
        this.ident = ident;
        this.isArray = isArray;
        this.symbol = null;
    }

    public static FuncFParam parse(Parser parser) {
        parser.expect(TokenType.INTTK);
        Token ident = parser.expect(TokenType.IDENFR);

        boolean isArray = false;
        if (parser.getCurrentToken().getTokenType() == TokenType.LBRACK) {
            isArray = true;
            parser.expect(TokenType.LBRACK);
            parser.expect(TokenType.RBRACK, ErrorType.MISSING_RIGHT_BRACKET);
        }

        parser.logComponent(SyntaxType.FuncFParam);
        return new FuncFParam(ident, isArray);
    }

    public void setSymbol(ValueSymbol symbol) {
        this.symbol = symbol;
    }

    public ValueSymbol getSymbol() {
        return symbol;
    }

    public Token getIdent() {
        return ident;
    }

    @Override
    public void visit() {
        
    }

    public void visit(FuncSymbol funcSymbol) {
        String name = ident.getTokenContent();
        int line = ident.getLineNum();

        ValueSymbol symbol;
        if (isArray) {
            symbol = ValueSymbol.createArrayParam(name, line);
        } else {
            symbol = ValueSymbol.createParam(name, line);
        }

        SymbolTable.getCurrentSymbolTable().addSymbol(symbol, line);
        setSymbol(symbol);
        funcSymbol.addParam(symbol);
    }
}
