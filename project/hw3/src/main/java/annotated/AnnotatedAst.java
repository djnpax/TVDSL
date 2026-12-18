package annotated;

import ast.Ast;
import java.util.IdentityHashMap;
import java.util.Map;
import symbol.Symbol;
import types.Signature;
import types.Type;








public final class AnnotatedAst {
    private final Map<Ast.Node, Annotation> table = new IdentityHashMap<>();

    public Annotation get(Ast.Node node) {
        Annotation a = table.get(node);
        if (a == null) {
            a = new Annotation();
            table.put(node, a);
        }
        return a;
    }

    
    public Annotation peek(Ast.Node node) {
        return table.get(node);
    }

    public Type typeOf(Ast.Node node) {
        Annotation a = table.get(node);
        return a == null ? null : a.type();
    }

    public Symbol symbolOf(Ast.Node node) {
        Annotation a = table.get(node);
        return a == null ? null : a.symbol();
    }

    public void setType(Ast.Node node, Type type) {
        get(node).setType(type);
    }

    public void setSymbol(Ast.Node node, Symbol symbol) {
        get(node).setSymbol(symbol);
    }

    public void setSignature(Ast.Node node, Signature signature) {
        get(node).setSignature(signature);
    }

    public void setSortPred(Ast.Node node) {
        get(node).setSortPred(true);
    }
}
