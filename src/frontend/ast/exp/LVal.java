package frontend.ast.exp;

import error.ErrorType;
import frontend.ast.decl.ConstInitVal;
import frontend.parser.Parser;
import midend.symbol.Symbol;
import midend.symbol.SymbolTable;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;
import midend.symbol.ValueSymbol;
import java.util.List;

/**
 * LVal → Ident ['[' Exp ']']
 */
public class LVal extends Exp {
    private final Token ident;
    private Exp exp;
    private Symbol symbol;

    public LVal(Token ident) {
        this.ident = ident;
    }

    public LVal(Token ident, Exp exp) {
        this.ident = ident;
        this.exp = exp;
        this.symbol = null;
    }

    public static LVal parse(Parser parser) {
        Token ident = parser.expect(TokenType.IDENFR);
        LVal result = null;

        if (parser.getCurrentToken().getTokenType() == TokenType.LBRACK) {
            parser.expect(TokenType.LBRACK);
            Exp exp = Exp.parse(parser);
            parser.expect(TokenType.RBRACK, ErrorType.MISSING_RIGHT_BRACKET);
            result = new LVal(ident, exp);
        } else {
            result = new LVal(ident);
        }
        parser.logComponent(SyntaxType.LVal);
        return result;
    }

    public Symbol getSymbol() {
        return this.symbol;
    }

    public void setSymbol(Symbol symbol) {
        this.symbol = symbol;
    }

    public boolean hasIndex() {
        return exp != null;
    }

    public Exp getExp() {
        return exp;
    }

    @Override
    public void visit() {
        String name = ident.getTokenContent();
        int line = ident.getLineNum();

        Symbol symbol = SymbolTable.getSymbolWithErrorCheck(name, line);
        setSymbol(symbol);

        if (exp != null) {
            exp.visit();
        }
    }

    public Symbol visitForAssign() {
        String name = ident.getTokenContent();
        int line = ident.getLineNum();

        Symbol symbol = SymbolTable.getSymbolWithErrorCheck(name, line);
        setSymbol(symbol);
        if (exp != null) {
            exp.visit();
        }
        return symbol;
    }

    public int getLineNum() {
        return ident.getLineNum();
    }

    @Override
    public int getDimension() {
        if (exp != null) {
            return 0;
        }

        String name = ident.getTokenContent();
        Symbol symbol = SymbolTable.getSymbolGlobal(name);
        if (symbol != null && symbol.isArray()) {
            return 1;
        }

        return 0;
    }

    public Token getIdent() {
        return this.ident;
    }

    @Override
    public int calculate() {
        String name = this.ident.getTokenContent();
        if (symbol == null) {
            throw new ConstExp.UnresolvedConstantException(name);
        }

        if (!(symbol instanceof ValueSymbol valueSymbol)) {
            throw new RuntimeException("Undefined symbol in constant expression: " + name);
        }

        ConstInitVal constInitVal = valueSymbol.getConstInitVal();

        if (this.exp != null) {
            int index = this.exp.calculate();
            List<ConstExp> values = constInitVal.getValues();
            int arraySize = valueSymbol.getArraySize();
            if (arraySize < 0) {
                throw new ConstExp.UnresolvedConstantException(name);
            }
            if (index >= 0 && index < arraySize) {
                if (index < values.size()) {
                    return values.get(index).calculate();
                }
                return 0;
            } else {
                throw new RuntimeException("Index out of bounds");
            }
        }

        return constInitVal.calculate();

    }
}
