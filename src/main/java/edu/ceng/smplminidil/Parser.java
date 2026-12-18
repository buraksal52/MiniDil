package edu.ceng.smplminidil;

import java.util.ArrayList;
import java.util.List;

// Recursive-descent parser: turns the token list into a list of statements (AST).
// Each grammar rule is one method. See the grammar in the project description.
public class Parser {
    private final List<Token> tokens;
    private int current = 0;

    public Parser(List<Token> tokens) { this.tokens = tokens; }

    // program = { statement } ;
    public List<Stmt> parseProgram() {
        List<Stmt> stmts = new ArrayList<>();
        while (!isAtEnd()) {
            stmts.add(statement());
        }
        return stmts;
    }

    // ---------- STATEMENTS ----------

    // statement = varDecl | assign | printStmt | ifStmt | whileStmt | forStmt | block ;
    private Stmt statement() {
        if (match(TokenType.LET)) return varDecl();
        if (match(TokenType.PRINT)) return printStmt();
        if (match(TokenType.IF)) return ifStmt();
        if (check(TokenType.LEFT_PAREN)) return whileStmt();
        if (check(TokenType.LEFT_BRACE)) return block();
        if (check(TokenType.IDENT) && checkNext(TokenType.EQUAL))
            return assign();

        if (match(TokenType.FOR)) return forStmt();

        throw error(peek(), "Deyim bekleniyor.");
    }

    // varDecl = "tanım" IDENT "=" expression ";" ;
    private Stmt varDecl() {
        Token name = consume(TokenType.IDENT, "'tanım' sonrası değişken adı bekleniyor.");
        consume(TokenType.EQUAL, "Değişken adından sonra '=' bekleniyor.");

        Expr value = expression();
        consume(TokenType.SEMICOLON, "';' bekleniyor.");

        return new Var(name.lexeme, value);
    }

    // assign = IDENT "=" expression ";" ;
    private Stmt assign() {
        Token name = consume(TokenType.IDENT, "Atama için değişken adı bekleniyor.");

        consume(TokenType.EQUAL, "'=' bekleniyor.");
        Expr value = expression();
        consume(TokenType.SEMICOLON, "';' bekleniyor.");

        return new Assign(name.lexeme, value);
    }

    // printStmt = "yaz" expression ";" ;
    private Stmt printStmt() {
        Expr value = expression();
        consume(TokenType.SEMICOLON, "'yaz' sonrası ';' bekleniyor.");
        return new Print(value);
    }

    // ifStmt = "eğer" "(" expression ")" "ise" block [ "değilse" block ] ;
    private Stmt ifStmt() {
        consume(TokenType.LEFT_PAREN, "'eğer' sonrasında '(' bekleniyor.");
        Expr cond = expression();

        consume(TokenType.RIGHT_PAREN, "')' bekleniyor.");
        consume(TokenType.THEN, "'ise' bekleniyor.");

        Block thenBlk = block();
        Block elseBlk = null;

        if (match(TokenType.ELSE)) {
            elseBlk = block();
        }

        return new If(cond, thenBlk, elseBlk);
    }

    // whileStmt = "(" expression ")" "doğruyken" block ;
    private Stmt whileStmt() {
        consume(TokenType.LEFT_PAREN, "'(' bekleniyor.");

        Expr cond = expression();

        consume(TokenType.RIGHT_PAREN, "')' bekleniyor.");
        consume(TokenType.WHILE, "'doğruyken' bekleniyor.");

        Block body = block();

        return new While(cond, body);
    }

    // forStmt = "dön" "(" IDENT "=" expression "," expression "," "adım" "=" expression ")" block ;
    private Stmt forStmt() {
        consume(TokenType.LEFT_PAREN, "'(' bekleniyor.");

        Token name = consume(TokenType.IDENT, "Değişken adı bekleniyor.");
        consume(TokenType.EQUAL, "'=' bekleniyor.");
        Expr initValue = expression();

        consume(TokenType.COMMA, "',' bekleniyor.");
        Expr condition = expression();

        consume(TokenType.COMMA, "',' bekleniyor.");
        consume(TokenType.STEP, "'adım' bekleniyor.");
        consume(TokenType.EQUAL, "'=' bekleniyor.");
        Expr stepValue = expression();

        consume(TokenType.RIGHT_PAREN, "')' bekleniyor.");
        Block body = block();

        return new For(name.lexeme, initValue, condition, stepValue, body);
    }

    // block = "{" { statement } "}" ;
    private Block block() {
        consume(TokenType.LEFT_BRACE, "Blok başında '{' bekleniyor.");
        return blockBody();
    }

    // The rest of a block, after its '{' has been consumed.
    private Block blockBody() {
        List<Stmt> stmts = new ArrayList<>();
        while (!check(TokenType.RIGHT_BRACE) && !isAtEnd()) {
            stmts.add(statement());
        }
        consume(TokenType.RIGHT_BRACE, "Blok sonunda '}' bekleniyor.");
        return new Block(stmts);
    }

    // ---------- EXPRESSIONS ----------
    // One method per precedence level, from lowest (||) to highest (primary).

    // expression = logicOr ;
    private Expr expression() { return logicOr(); }

    // logicOr = logicAnd { "||" logicAnd } ;
    private Expr logicOr() {
        Expr expr = logicAnd();

        while (match(TokenType.OR_OR)) {
            Token op = previous();
            Expr right = logicAnd();
            expr = new Binary(expr, op, right);
        }

        return expr;
    }

    // logicAnd = equality { "&&" equality } ;
    private Expr logicAnd() {
        Expr expr = equality();

        while (match(TokenType.AND_AND)) {
            Token op = previous();
            Expr right = equality();
            expr = new Binary(expr, op, right);
        }

        return expr;
    }

    // equality = comparison { ( "==" | "!=" ) comparison } ;
    private Expr equality() {
        Expr expr = comparison();

        while (match(TokenType.EQUAL_EQUAL, TokenType.BANG_EQUAL)) {
            Token op = previous();
            Expr right = comparison();
            expr = new Binary(expr, op, right);
        }

        return expr;
    }

    // comparison = term { ( "<" | "<=" | ">" | ">=" ) term } ;
    private Expr comparison() {
        Expr expr = term();

        while (match(TokenType.LESS, TokenType.LESS_EQUAL,
                TokenType.GREATER, TokenType.GREATER_EQUAL)) {
            Token op = previous();
            Expr right = term();
            expr = new Binary(expr, op, right);
        }

        return expr;
    }

    // term = factor { ( "+" | "-" ) factor } ;
    private Expr term() {
        Expr expr = factor();

        while (match(TokenType.PLUS, TokenType.MINUS)) {
            Token op = previous();
            Expr right = factor();
            expr = new Binary(expr, op, right);
        }

        return expr;
    }

    // factor = unary { ( "*" | "/" | "%" ) unary } ;
    // This method is complete: use it as the model for the levels above.
    private Expr factor() {
        Expr expr = unary();
        while (match(TokenType.STAR, TokenType.SLASH, TokenType.PERCENT)) {
            Token op = previous();
            Expr right = unary();
            expr = new Binary(expr, op, right);
        }
        return expr;
    }

    // unary = ( "!" | "-" ) unary | primary ;
    private Expr unary() {
        if (match(TokenType.BANG, TokenType.MINUS)) {
            Token op = previous();
            Expr right = unary();
            return new Unary(op, right);
        }

        return primary();
    }

    // primary = NUMBER | "doğru" | "yanlış" | IDENT | "(" expression ")" ;
    private Expr primary() {
        if (match(TokenType.FALSE))
            return new Literal(false);

        if (match(TokenType.TRUE))
            return new Literal(true);

        if (match(TokenType.NUMBER))
            return new Literal(previous().literal);

        if (match(TokenType.IDENT))
            return new VarExpr(previous().lexeme);

        if (match(TokenType.LEFT_PAREN)) {
            Expr expr = expression();
            consume(TokenType.RIGHT_PAREN, "')' bekleniyor.");
            return new Grouping(expr);
        }

        throw error(peek(), "İfade bekleniyor.");
    }

    // ------------------------------------------------------------
    // Helper functions. DO NOT MODIFY.
    // ------------------------------------------------------------
    private boolean match(TokenType... types) {
        for (TokenType t : types) {
            if (check(t)) { advance(); return true; }
        }
        return false;
    }

    private boolean check(TokenType type) {
        if (isAtEnd()) return false;
        return peek().type == type;
    }

    private boolean checkNext(TokenType type) {
        if (current + 1 >= tokens.size()) return false;
        return tokens.get(current + 1).type == type;
    }

    private Token advance() {
        if (!isAtEnd()) current++;
        return previous();
    }

    private boolean isAtEnd() { return peek().type == TokenType.EOF; }
    private Token peek() { return tokens.get(current); }
    private Token previous() { return tokens.get(current - 1); }

    private Token consume(TokenType type, String msg) {
        if (check(type)) return advance();
        throw error(peek(), msg);
    }

    private ParseError error(Token t, String msg) {
        return new ParseError("Ayrıştırma hatası " + t.line + ":" + t.col + " '" + t.lexeme + "' yakınında: " + msg);
    }

    private static UnsupportedOperationException todo(String id) {
        return new UnsupportedOperationException("TODO " + id + " is not implemented yet");
    }

    static class ParseError extends RuntimeException {
        ParseError(String m) { super(m); }
    }
}
