package frontend.parser;

import error.ErrorRecorder;
import error.ErrorType;
import error.Error;
import frontend.ast.SyntaxType;
import frontend.ast.CompUnit;
import frontend.lexer.Token;
import frontend.lexer.TokenType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Parser {
    private final List<Token> tokens;
    private int currentIndex = 0;
    private final ErrorRecorder errorRecorder;
    private final List<String> outputBuffer = new ArrayList<>();
    private static final boolean ENABLE_TRACE_OUTPUT = true;

    private static final Map<TokenType, ErrorType> MISSING_TOKEN_ERROR_MAP = new HashMap<>();
    static{
        MISSING_TOKEN_ERROR_MAP.put(TokenType.SEMICN, ErrorType.MISSING_SEMICOLON);
        MISSING_TOKEN_ERROR_MAP.put(TokenType.RPARENT, ErrorType.MISSING_RIGHT_PARENTHESIS);
        MISSING_TOKEN_ERROR_MAP.put(TokenType.RBRACK, ErrorType.MISSING_RIGHT_BRACKET);
    }

    public Parser(List<Token> tokens, ErrorRecorder errorRecorder) {
        this.tokens = tokens;
        this.errorRecorder = errorRecorder;
    }
    public CompUnit parse() {
        return CompUnit.parse(this);
    }

    public Token getCurrentToken() {
        if (currentIndex < tokens.size()){
            return tokens.get(currentIndex);
        }
        int lastLine = tokens.isEmpty() ? 1 : tokens.get(tokens.size() - 1).getLineNum();
        return new Token("EOF", TokenType.EOFTK, lastLine);
    }

    public Token peek(int offset) {
        int targetIndex = currentIndex + offset;
        if (targetIndex < tokens.size()) {
            return tokens.get(targetIndex);
        }
        int lastLine = tokens.isEmpty() ? 1 : tokens.get(tokens.size() - 1).getLineNum();
        return new Token("EOF", TokenType.EOFTK, lastLine);
    }

    public Token expect(TokenType expectedType) {
        Token current = getCurrentToken();
        if (current.getTokenType() == expectedType) {
            if (ENABLE_TRACE_OUTPUT) {
                outputBuffer.add(current.toString());
            }
            advance();
            return current;
        } else {
            System.err.println("Unexpected token at line " + current.getLineNum() +
                    ". Expected " + expectedType + ", but got " + current.getTokenType());
            return new Token("", expectedType, current.getLineNum());
        }
    }

    public Token expect(TokenType expectedType, ErrorType errorCode) {
        Token current = this.getCurrentToken();
        if (current.getTokenType() == expectedType) {
            if (ENABLE_TRACE_OUTPUT) {
                outputBuffer.add(current.toString());
            }
            advance();
            return current;
        } else {
            int errorLine = (currentIndex > 0) ?
                    tokens.get(currentIndex - 1).getLineNum() :
                    current.getLineNum();
            errorRecorder.addError(errorLine, errorCode);

            return new Token("", expectedType, errorLine);
        }
    }

    public void logComponent(SyntaxType type) {
        if (ENABLE_TRACE_OUTPUT) {
            outputBuffer.add("<" + type + ">");
        }
    }

    public List<String> getOutput() {
        return this.outputBuffer;
    }

    public List<Error> getErrors() {
        return this.errorRecorder.getErrors();
    }

    public boolean hasErrors() {
        return this.errorRecorder.hasErrors();
    }

    public void advance() {
        if (currentIndex < tokens.size()) {
            currentIndex++;
        }
    }
}
