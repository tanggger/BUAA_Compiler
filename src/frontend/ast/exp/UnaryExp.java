package frontend.ast.exp;

import java.util.List;

import error.ErrorType;
import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.SyntaxType;
import frontend.ast.func.FuncRParams;
import midend.symbol.FuncSymbol;
import midend.symbol.Symbol;
import midend.symbol.SymbolManager;
import midend.symbol.SymbolTable;

/**
 * UnaryExp** → PrimaryExp | Ident '(' [FuncRParams] ')' | UnaryOp UnaryExp
 */
public class UnaryExp extends Exp {
    public enum Type {
        PRIMARY, FUNC_CALL, UNARY_OP
    }

    private Type type;
    private PrimaryExp primaryExp;
    private Token ident;
    private FuncRParams funcRParams;
    private UnaryOp op;
    private UnaryExp unaryExp;

    private UnaryExp(PrimaryExp primaryExp) {
        this.type = Type.PRIMARY;
        this.primaryExp = primaryExp;
    }

    private UnaryExp(Token ident, FuncRParams funcRParams) {
        this.type = Type.FUNC_CALL;
        this.ident = ident;
        this.funcRParams = funcRParams;
    }

    private UnaryExp(UnaryOp unaryOp, UnaryExp unaryExp) {
        this.type = Type.UNARY_OP;
        this.unaryExp = unaryExp;
        this.op = unaryOp;
    }

    public static UnaryExp parse(Parser parser) {
        Token current =  parser.getCurrentToken();
        TokenType currentType = current.getTokenType();
        UnaryExp result = null;

        if (currentType == TokenType.PLUS || currentType == TokenType.MINU || currentType == TokenType.NOT) {
            UnaryOp op = UnaryOp.parse(parser);
            UnaryExp exp = UnaryExp.parse(parser);
            result = new UnaryExp(op, exp);
        } else if ((currentType == TokenType.IDENFR) && parser.peek(1).getTokenType() == TokenType.LPARENT) {
            Token ident = parser.expect(TokenType.IDENFR);
            parser.expect(TokenType.LPARENT);

            FuncRParams params = null;
            TokenType type = parser.getCurrentToken().getTokenType();
            if (type == TokenType.IDENFR || type == TokenType.INTCON ||
                    type == TokenType.LPARENT || type == TokenType.PLUS ||
                    type == TokenType.MINU || type == TokenType.NOT) {
                params = FuncRParams.parse(parser);
            }
            parser.expect(TokenType.RPARENT, ErrorType.MISSING_RIGHT_PARENTHESIS);
            result = new UnaryExp(ident, params);
        } else {
            PrimaryExp primaryExp = PrimaryExp.parse(parser);
            result = new UnaryExp(primaryExp);
        }
        parser.logComponent(SyntaxType.UnaryExp);
        return result;
    }

    public Type getType() {
        return type;
    }

    public UnaryExp getUnaryExp() {
        return unaryExp;
    }

    public UnaryOp getOp() {
        return op;
    }

    public PrimaryExp getPrimaryExp() {
        return primaryExp;
    }

    public Token getIdent() {
        return ident;
    }

    public FuncRParams getFuncRParams() {
        return funcRParams;
    }

    @Override
    public void visit() {
        if (type == Type.PRIMARY) {
            primaryExp.visit();
        } else if (type == Type.FUNC_CALL) {
            visitFuncCall();
        } else if (type == Type.UNARY_OP) {
            unaryExp.visit();
        }
    }

    @Override
    public int getDimension() {
        if (type == Type.PRIMARY) {
            return primaryExp.getDimension();
        } 
        return 0;
    }

    private void visitFuncCall() {
        String name = ident.getTokenContent();
        int line = ident.getLineNum();

        Symbol symbol = SymbolTable.getSymbolWithErrorCheck(name, line);

        if (symbol == null || !symbol.isFunction()) {
            return;
        }

        FuncSymbol funcSymbol = (FuncSymbol) symbol;
        int actualParamCount = 0;

        if (funcRParams != null) {
            actualParamCount = funcRParams.getParamCount();
        }

        if (!SymbolManager.checkFuncParamCount(funcSymbol, actualParamCount, line)) {
            return;
        }

        if (funcRParams != null) {
            List<Integer> actualDims = funcRParams.getParamDims();
            SymbolManager.checkFuncParamTypes(funcSymbol, actualDims, line);
            funcRParams.visit();
        }
    }

    @Override
    public int calculate() {
        if  (type == Type.PRIMARY) {
            return primaryExp.calculate();
        } else if (type == Type.UNARY_OP) {
            int value = unaryExp.calculate();
            String opString = op.getOp().getTokenContent();

            return switch (opString) {
                case "+" -> value;
                case "-" -> -value;
                case "!" -> value == 0 ? 1 : 0;
                default -> throw new RuntimeException("Unknown unary operator: " + op);
            };
        } else {
            throw new RuntimeException("Function call in constant expression");
        }
    }

}
