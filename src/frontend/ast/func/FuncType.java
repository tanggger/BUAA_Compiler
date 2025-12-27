package frontend.ast.func;

import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import midend.symbol.SymbolType;

/**
 * FuncType → 'void' | 'int'
 */

public class FuncType extends Node {
    private final Token typeToken;

    public FuncType(Token typeToken) {
        this.typeToken = typeToken;
    }

    public static FuncType parse(Parser parser) {
        Token current = parser.getCurrentToken();
        Token typeToken;
        if (current.getTokenType() == TokenType.VOIDTK) {
            typeToken = parser.expect(TokenType.VOIDTK);
        } else {
            typeToken = parser.expect(TokenType.INTTK);
        }

        parser.logComponent(SyntaxType.FuncType);
        return new FuncType(typeToken);
    }

    public SymbolType getSymbolType() {
        if (typeToken.getTokenType() == TokenType.VOIDTK) {
            return SymbolType.VOID_FUNC;
        } else {
            return SymbolType.INT_FUNC;
        }
    }

    public Token getTypeToken() {
        return typeToken;
    }

    @Override
    public void visit() {
        
    }
}
