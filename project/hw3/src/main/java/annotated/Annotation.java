package annotated;

import ast.Ast;
import java.util.IdentityHashMap;
import symbol.Symbol;
import types.Signature;
import types.Type;
























public final class Annotation {
    private Type type;
    private Symbol symbol;
    private Signature signature;
    private boolean sortPred;
    private boolean suppressed;

    public Type type() {
        return type;
    }

    public void setType(Type type) {
        this.type = type;
    }

    public Symbol symbol() {
        return symbol;
    }

    public void setSymbol(Symbol symbol) {
        this.symbol = symbol;
    }

    public Signature signature() {
        return signature;
    }

    public void setSignature(Signature signature) {
        this.signature = signature;
    }

    public boolean isSortPred() {
        return sortPred;
    }

    public void setSortPred(boolean sortPred) {
        this.sortPred = sortPred;
    }

    public boolean isSuppressed() {
        return suppressed;
    }

    public void setSuppressed(boolean suppressed) {
        this.suppressed = suppressed;
    }
}
