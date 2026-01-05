package frontend.ast.stmt;

import error.ErrorType;
import frontend.parser.Parser;
import frontend.lexer.Token;
import frontend.lexer.TokenType;
import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.Cond;
import frontend.ast.exp.Exp;
import frontend.ast.exp.LVal;
import midend.symbol.Symbol;
import midend.symbol.SymbolManager;
import midend.symbol.SymbolTable;

import java.util.ArrayList;
import java.util.List;

/**
 * Stmt → LVal '=' Exp ';'
 * | [Exp] ';' // i
 * | Block
 * | 'if' '(' Cond ')' Stmt [ 'else' Stmt ]
 * | 'for' '(' [ForStmt] ';' [Cond] ';' [ForStmt] ')' Stmt
 * | 'break' ';' | 'continue' ';'
 * | 'return' [Exp] ';'
 * | 'printf''('StringConst {','Exp}')'';'
 */
public class Stmt extends Node {

    public enum StmtType {
        ASSIGN, EXP_STMT, BLOCK, IF, FOR, BREAK, CONTINUE, RETURN, PRINTF
    }

    private final StmtType type;

    private LVal lVal;
    private Exp assignExp;

    private Exp exp;

    private Block block;

    private Cond cond;
    private Stmt thenStmt;
    private Stmt elseStmt;

    private ForStmt forStmt1;
    private Cond forCond;
    private ForStmt forStmt2;
    private Stmt loopBody;
    private Token formatString;
    private List<Exp> printfExps;

    private Token breakToken;
    private Token continueToken;
    private Token returnToken;

    public Stmt(StmtType type) {
        this.type = type;
    }

    // constructor for break and continue
    public Stmt(StmtType type, Token keywordToken) {
        this.type = type;
        if (type == StmtType.BREAK) {
            this.breakToken = keywordToken;
        } else if (type == StmtType.CONTINUE) {
            this.continueToken = keywordToken;
        }
    }

    // constructor for Assign Stmt
    private Stmt(LVal lVal, Exp assignExp) {
        this.type = StmtType.ASSIGN;
        this.lVal = lVal;
        this.assignExp = assignExp;
    }

    // constructor for Exp Stmt
    private Stmt(Exp exp) {
        this.type = StmtType.EXP_STMT;
        this.exp = exp;
    }

    private Stmt(Exp exp, Token returnToken) {
        this.type = StmtType.RETURN;
        this.exp = exp;
        this.returnToken = returnToken;
    }

    // constructor for Block Stmt
    private Stmt(Block block) {
        this.type = StmtType.BLOCK;
        this.block = block;
    }

    // constructor for if Stmt
    private Stmt(Cond cond, Stmt thenStmt, Stmt elseStmt) {
        this.type = StmtType.IF;
        this.cond = cond;
        this.thenStmt = thenStmt;
        this.elseStmt = elseStmt;
    }

    // constructor for 'for' Stmt
    private Stmt(ForStmt forStmt1, Cond forCond, ForStmt forStmt2, Stmt loopBody) {
        this.type = StmtType.FOR;
        this.forStmt1 = forStmt1;
        this.forCond = forCond;
        this.forStmt2 = forStmt2;
        this.loopBody = loopBody;
    }

    // constructor for printf Stmt
    private Stmt(Token formatString, List<Exp> printfExps) {
        this.type = StmtType.PRINTF;
        this.formatString = formatString;
        this.printfExps = printfExps;
    }

    public StmtType getType() {
        return type;
    }

    public Block getBlock() {
        return block;
    }

    public LVal getlVal() {
        return lVal;
    }

    public Exp getExp() {
        return exp;
    }

    public Exp getAssignExp() {
        return assignExp;
    }

    public Token getFormatString() {
        return formatString;
    }

    public List<Exp> getPrintfExps() {
        return printfExps;
    }

    public Cond getCond() {
        return cond;
    }

    public Stmt getThenStmt() {
        return thenStmt;
    }

    public Stmt getElseStmt() {
        return elseStmt;
    }

    public ForStmt getForStmt1() {
        return forStmt1;
    }

    public ForStmt getForStmt2() {
        return forStmt2;
    }

    public Stmt getLoopBody() {
        return loopBody;
    }

    public Cond getForCond() {
        return forCond;
    }

    public static Stmt parse(Parser parser) {
        Stmt resultStmt;
        TokenType currentType = parser.getCurrentToken().getTokenType();

        if (currentType == TokenType.LBRACE) {
            Block block = Block.parse(parser);
            resultStmt = new Stmt(block);
        } else if (currentType == TokenType.IFTK) {
            parser.expect(TokenType.IFTK);
            parser.expect(TokenType.LPARENT);
            Cond cond = Cond.parse(parser);
            parser.expect(TokenType.RPARENT, ErrorType.MISSING_RIGHT_PARENTHESIS);
            Stmt thenStmt = Stmt.parse(parser);
            Stmt elseStmt = null;
            if (parser.getCurrentToken().getTokenType() == TokenType.ELSETK) {
                parser.expect(TokenType.ELSETK);
                elseStmt = Stmt.parse(parser);
            }
            resultStmt = new Stmt(cond, thenStmt, elseStmt);
        } else if (currentType == TokenType.FORTK) {
            parser.expect(TokenType.FORTK);
            parser.expect(TokenType.LPARENT);
            ForStmt forStmt1 = null;
            if (parser.getCurrentToken().getTokenType() != TokenType.SEMICN) {
                forStmt1 = ForStmt.parse(parser);
            }
            parser.expect(TokenType.SEMICN);
            Cond cond = null;
            if (parser.getCurrentToken().getTokenType() != TokenType.SEMICN) {
                cond = Cond.parse(parser);
            }
            parser.expect(TokenType.SEMICN);
            ForStmt forStmt2 = null;
            if (parser.getCurrentToken().getTokenType() != TokenType.RPARENT) {
                forStmt2 = ForStmt.parse(parser);
            }
            parser.expect(TokenType.RPARENT);
            Stmt loopBody = Stmt.parse(parser);
            resultStmt = new Stmt(forStmt1, cond, forStmt2, loopBody);
        } else if (currentType == TokenType.BREAKTK) {
            Token breakToken = parser.expect(TokenType.BREAKTK);
            parser.expect(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
            resultStmt = new Stmt(StmtType.BREAK, breakToken);
        } else if (currentType == TokenType.CONTINUETK) {
            Token continueToken = parser.expect(TokenType.CONTINUETK);
            parser.expect(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
            resultStmt = new Stmt(StmtType.CONTINUE, continueToken);
        } else if (currentType == TokenType.RETURNTK) {
            Token returnToken = parser.expect(TokenType.RETURNTK);
            Exp returnExp = null;
            if (isExpFirst(parser.getCurrentToken().getTokenType())) {
                returnExp = Exp.parse(parser);
            }
            parser.expect(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
            resultStmt = new Stmt(returnExp, returnToken);
        } else if (currentType == TokenType.PRINTFTK) {
            parser.expect(TokenType.PRINTFTK);
            parser.expect(TokenType.LPARENT);
            Token formatString = parser.expect(TokenType.STRCON);
            List<Exp> printfExps = new ArrayList<>();
            while (parser.getCurrentToken().getTokenType() == TokenType.COMMA) {
                parser.expect(TokenType.COMMA);
                printfExps.add(Exp.parse(parser));
            }
            parser.expect(TokenType.RPARENT, ErrorType.MISSING_RIGHT_PARENTHESIS);
            parser.expect(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
            resultStmt = new Stmt(formatString, printfExps);
        } else {
            int lookahead = 0;
            boolean isAssign = false;
            while (true) {
                TokenType type = parser.peek(lookahead).getTokenType();
                if (type == TokenType.ASSIGN) {
                    isAssign = true;
                    break;
                }
                if (type == TokenType.SEMICN || type == TokenType.EOFTK) {
                    break;
                }
                lookahead++;
            }

            if (isAssign) {
                LVal lVal = LVal.parse(parser);
                parser.expect(TokenType.ASSIGN);
                Exp exp = Exp.parse(parser);
                parser.expect(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
                resultStmt = new Stmt(lVal, exp);
            } else {
                Exp exp = null;
                if (isExpFirst(parser.getCurrentToken().getTokenType())) {
                    exp = Exp.parse(parser);
                }
                parser.expect(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
                resultStmt = new Stmt(exp);
            }
        }
        parser.logComponent(SyntaxType.Stmt);
        return resultStmt;
    }

    private static boolean isExpFirst(TokenType tokenType) {
        return tokenType == TokenType.LPARENT ||
                tokenType == TokenType.IDENFR ||
                tokenType == TokenType.INTCON ||
                tokenType == TokenType.PLUS ||
                tokenType == TokenType.MINU ||
                tokenType == TokenType.NOT;
    }

    @Override
    public void visit() {
        switch (type) {
            case ASSIGN:
                visitAssign();
                break;
            case EXP_STMT:
                visitExp();
                break;
            case BLOCK:
                visitBlock();
                break;
            case IF:
                visitIf();
                break;
            case FOR:
                visitFor();
                break;
            case BREAK:
                visitBreak();
                break;
            case CONTINUE:
                visitContinue();
                break;
            case RETURN:
                visitReturn();
                break;
            case PRINTF:
                visitPrintf();
                break;
        }
    }

    public boolean isReturnStmt() {
        return type == StmtType.RETURN;
    }

    private void visitAssign() {
        Symbol symbol = lVal.visitForAssign();

        int line = lVal.getLineNum();
        SymbolManager.checkConstModify(symbol, line);

        if (assignExp != null) {
            assignExp.visit();
        }
    }

    private void visitExp() {
        if (exp != null) {
            exp.visit();
        }
    }

    private void visitBlock() {
        SymbolTable.enterNewScope();
        block.visit();
        SymbolTable.exitScope();
    }

    private void visitIf() {
        cond.visit();
        thenStmt.visit();

        if (elseStmt != null) {
            elseStmt.visit();
        }
    }

    private void visitFor() {
        if (forStmt1 != null) {
            forStmt1.visit();
        }
        if (forCond != null) {
            forCond.visit();
        }
        if (forStmt2 != null) {
            forStmt2.visit();
        }

        SymbolManager.enterLoop();
        if (loopBody != null) {
            loopBody.visit();
        }
        SymbolManager.exitLoop();
    }

    private void visitBreak() {
        int line = breakToken.getLineNum();
        SymbolManager.checkBreakContinue(line);
    }

    private void visitContinue() {
        int line = continueToken.getLineNum();
        SymbolManager.checkBreakContinue(line);
    }

    private void visitReturn() {
        boolean hasReturnValue = (this.exp != null);

        int line = returnToken.getLineNum();
        SymbolManager.checkReturnState(hasReturnValue, line);

        if (exp != null) {
            exp.visit();
        }
    }

    private void visitPrintf() {
        int line = formatString.getLineNum();
        String format = formatString.getTokenContent();
        int expCount = printfExps != null ? printfExps.size() : 0;

        SymbolManager.checkPrintFormat(format, expCount, line);
        if (printfExps != null) {
            for (Exp exp : printfExps) {
                exp.visit();
            }
        }
    }

}
