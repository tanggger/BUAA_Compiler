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

public class ConstDef extends Node {
    private final Token ident;
    private final ConstExp arrayDimension;
    private final ConstInitVal constInitVal;
    private ValueSymbol symbol;

    public ConstDef(Token ident, ConstExp arrayDimension, ConstInitVal constInitVal) {
        this.ident = ident;
        this.arrayDimension = arrayDimension;
        this.constInitVal = constInitVal;
        this.symbol = null;
    }

    public static ConstDef parse(Parser parser) {
        Token ident = parser.expect(TokenType.IDENFR);
        ConstExp arrayDimension = null;
        if (parser.getCurrentToken().getTokenType() == TokenType.LBRACK) {
            parser.expect(TokenType.LBRACK);
            arrayDimension = ConstExp.parse(parser);
            parser.expect(TokenType.RBRACK, ErrorType.MISSING_RIGHT_BRACKET);
        }
        parser.expect(TokenType.ASSIGN);
        ConstInitVal val = ConstInitVal.parse(parser);

        parser.logComponent(SyntaxType.ConstDef);
        return new ConstDef(ident, arrayDimension, val);
    }

    public void setSymbol(ValueSymbol symbol) {
        this.symbol = symbol;
    }

    public ValueSymbol getSymbol() {
        return this.symbol;
    }

    public Token getIdent() {
        return this.ident;
    }

    @Override
    public void visit() {
        String name = ident.getTokenContent();
        int line = ident.getLineNum();

        boolean isArray = arrayDimension != null;

        ValueSymbol symbol;
        if (isArray) {
            symbol = ValueSymbol.createConstArray(name, line, 0);
            arrayDimension.visit();
            int size = arrayDimension.calculate();
            symbol.setArraySize(size);
        } else {
            symbol = ValueSymbol.createConst(name, line);
        }

        symbol.setConstInitVal(constInitVal);
        SymbolTable.getCurrentSymbolTable().addSymbol(symbol, line);
        setSymbol(symbol);

        constInitVal.visit();
    }
}
