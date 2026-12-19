package frontend.lexer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import error.ErrorRecorder;
import error.ErrorType;

public class Lexer {
    private final String source;
    private final List<Token> tokens = new ArrayList<>();
    private final ErrorRecorder recorder;
    private int start = 0;
    private int currentIndex = 0;
    private int lineNumber = 1;

    private static final Map<String, TokenType> KEYWORDS;
    static {
        KEYWORDS = new HashMap<>();
        KEYWORDS.put("const", TokenType.CONSTTK);
        KEYWORDS.put("int", TokenType.INTTK);
        KEYWORDS.put("void", TokenType.VOIDTK);
        KEYWORDS.put("main", TokenType.MAINTK);
        KEYWORDS.put("if", TokenType.IFTK);
        KEYWORDS.put("else", TokenType.ELSETK);
        KEYWORDS.put("for", TokenType.FORTK);
        KEYWORDS.put("break", TokenType.BREAKTK);
        KEYWORDS.put("continue", TokenType.CONTINUETK);
        KEYWORDS.put("return", TokenType.RETURNTK);
        KEYWORDS.put("printf", TokenType.PRINTFTK);
        KEYWORDS.put("static", TokenType.STATICTK);
    }

    public Lexer(String source, ErrorRecorder errorRecorder) {
        this.source = source;
        this.recorder = errorRecorder;
    }

    public List<Token> getTokens() {
        return tokens;
    }

    public void analyze() {
        while (!isAtEnd()) {
            start = currentIndex;
            scanToken();
        }
    }

    private void scanToken() {
        char c = advance();
        switch (c) {
            case '+':
                addToken(TokenType.PLUS);
                break;
            case '-':
                addToken(TokenType.MINU);
                break;
            case '*':
                addToken(TokenType.MULT);
                break;
            case '%':
                addToken(TokenType.MOD);
                break;
            case ';':
                addToken(TokenType.SEMICN);
                break;
            case ',':
                addToken(TokenType.COMMA);
                break;
            case '(':
                addToken(TokenType.LPARENT);
                break;
            case ')':
                addToken(TokenType.RPARENT);
                break;
            case '[':
                addToken(TokenType.LBRACK);
                break;
            case ']':
                addToken(TokenType.RBRACK);
                break;
            case '{':
                addToken(TokenType.LBRACE);
                break;
            case '}':
                addToken(TokenType.RBRACE);
                break;

            // Processing operators that may be double characters.
            case '=':
                addToken(match('=') ? TokenType.EQL : TokenType.ASSIGN);
                break;
            case '!':
                addToken(match('=') ? TokenType.NEQ : TokenType.NOT);
                break;
            case '<':
                addToken(match('=') ? TokenType.LEQ : TokenType.LSS);
                break;
            case '>':
                addToken(match('=') ? TokenType.GEQ : TokenType.GRE);
                break;

            // Handle && and ||, and catch 'a' class errors.
            case '&':
                if (match('&')) {
                    addToken(TokenType.AND);
                } else {
                    recorder.addError(lineNumber, ErrorType.ILLEGAL_SYMBOL);
                    addToken(TokenType.AND);
                }
                break;
            case '|':
                if (match('|')) {
                    addToken(TokenType.OR);
                } else {
                    recorder.addError(lineNumber, ErrorType.ILLEGAL_SYMBOL);
                    addToken(TokenType.OR);
                }
                break;

            // Handle comments and division sign
            case '/':
                if (match('/')) {
                    while (peek() != '\n' && !isAtEnd())
                        advance();
                } else if (match('*')) {
                    while (!(peek() == '*' && peekNext() == '/') && !isAtEnd()) {
                        if (peek() == '\n')
                            lineNumber++;
                        advance();
                    }
                    if (!isAtEnd()) {
                        advance();
                        advance();
                    }
                } else {
                    addToken(TokenType.DIV);
                }
                break;

            case ' ':
            case '\t':
            case '\r':
                break;

            case '\n':
                lineNumber++;
                break;
            case '"':
                scanString();
                break;

            default:
                if (Character.isDigit(c)) {
                    scanNumber();
                } else if (Character.isLetter(c) || c == '_') {
                    scanIdentifier();
                }
                break;
        }

    }

    private void scanIdentifier() {
        while (Character.isLetterOrDigit(peek()) || peek() == '_') {
            advance();
        }
        String text = source.substring(start, currentIndex);
        TokenType type = KEYWORDS.getOrDefault(text, TokenType.IDENFR);
        addToken(type);
    }

    private void scanNumber() {
        while (Character.isDigit(peek())) {
            advance();
        }
        addToken(TokenType.INTCON);
    }

    private void scanString() {
        while (peek() != '"' && !isAtEnd()) {
            if (peek() == '\n')
                lineNumber++;
            advance();
        }
        if (!isAtEnd()) {
            advance();
        }
        addToken(TokenType.STRCON);
    }

    private boolean isAtEnd() {
        return currentIndex >= source.length();
    }

    private boolean match(char expected) {
        if (isAtEnd() || source.charAt(currentIndex) != expected) {
            return false;
        }
        currentIndex++;
        return true;
    }

    private char advance() {
        return source.charAt(currentIndex++);
    }

    private char peek() {
        if (isAtEnd())
            return '\0';
        return source.charAt(currentIndex);
    }

    private char peekNext() {
        if (currentIndex + 1 >= source.length())
            return '\0';
        return source.charAt(currentIndex + 1);
    }

    private void addToken(TokenType type) {
        String text = source.substring(start, currentIndex);
        tokens.add(new Token(text, type, lineNumber));
    }
}
