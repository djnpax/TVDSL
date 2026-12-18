package funny;

import tokens.Token;
import tokens.TokenType;

import java.util.ArrayList;
import java.util.List;
























public final class TokenFixer {

    private TokenFixer() {
    }

    public static List<Token> fix(List<Token> tokens) {
        List<Token> out = new ArrayList<>(tokens.size());
        int i = 0;
        while (i < tokens.size()) {
            Token t = tokens.get(i);

            
            if (t.type == TokenType.ASSIGN && i + 1 < tokens.size()) {
                Token next = tokens.get(i + 1);
                if (next.type == TokenType.GREATER && next.offset == t.endOffset) {
                    out.add(new Token(TokenType.FATARROW, "=>", t.offset, next.endOffset, t.line, t.column));
                    i += 2;
                    continue;
                }
            }

            
            if (t.type == TokenType.ERROR) {
                if ("|".equals(t.lexeme)) {
                    out.add(new Token(TokenType.PIPE, "|", t.offset, t.endOffset, t.line, t.column));
                    i++;
                    continue;
                }
                if ("\u2192".equals(t.lexeme)) {
                    out.add(new Token(TokenType.ARROW, "->", t.offset, t.endOffset, t.line, t.column));
                    i++;
                    continue;
                }
            }

            out.add(t);
            i++;
        }
        return out;
    }
}
