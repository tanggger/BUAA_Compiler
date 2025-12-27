package frontend.ast.decl;

import error.ErrorType;
import frontend.parser.Parser;
import midend.symbol.Symbol;
import midend.symbol.SymbolTable;
import midend.symbol.ValueSymbol;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.ConstExp;

/**
 * VarDef → Ident [ '[' ConstExp ']' ] | Ident [ '[' ConstExp ']' ] '=' InitVal
 */

public class VarDef extends Node {
    private final Token ident;
    private final ConstExp arrayDimension;
    private final InitVal initVal;
    private ValueSymbol symbol;

    public VarDef(Token ident, ConstExp arrayDimension, InitVal initVal) {
        this.ident = ident;
        this.arrayDimension = arrayDimension;
        this.initVal = initVal;
        this.symbol = null;
    }

    public static VarDef parse(Parser parser) {
        Token ident = parser.expect(TokenType.IDENFR);
        ConstExp arrayDimension = null;
        if (parser.getCurrentToken().getTokenType() == TokenType.LBRACK) {
            parser.expect(TokenType.LBRACK);
            arrayDimension = ConstExp.parse(parser);
            parser.expect(TokenType.RBRACK, ErrorType.MISSING_RIGHT_BRACKET);
        }

        InitVal val = null;
        if (parser.getCurrentToken().getTokenType() == TokenType.ASSIGN) {
            parser.expect(TokenType.ASSIGN);
            val = InitVal.parse(parser);
        }
        parser.logComponent(SyntaxType.VarDef);
        return new VarDef(ident, arrayDimension, val);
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
        visit(false);
    }

    public void visit(boolean isStatic) {
        String name = ident.getTokenContent();
        int line = ident.getLineNum();

        boolean isArray = arrayDimension != null;

        ValueSymbol symbol;

        if (isStatic) {
            if (isArray) {
                arrayDimension.visit();
                int size = arrayDimension.calculate();
                symbol = ValueSymbol.createStaticArray(name, line, size);
            } else {
                symbol = ValueSymbol.createStaticVar(name, line);
            }
        } else {
            if (isArray) {
                arrayDimension.visit();
                int size = arrayDimension.calculate();
                symbol = ValueSymbol.createArray(name, line, size);
            } else {
                symbol = ValueSymbol.createVar(name, line);
            }
        }

        if (initVal != null) {
            symbol.setInitVal(initVal);
        }

        SymbolTable.getCurrentSymbolTable().addSymbol(symbol, line);
        setSymbol(symbol);

        if (initVal != null) {
            initVal.visit();
        }
    }
}
