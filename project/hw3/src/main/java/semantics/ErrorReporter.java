package semantics;

import ast.Ast;
import java.util.ArrayList;
import java.util.List;













public final class ErrorReporter {
    private final List<SemanticError> errors = new ArrayList<>();
    private final int limit;

    public ErrorReporter() {
        this(200);
    }

    public ErrorReporter(int limit) {
        this.limit = limit;
    }

    
    public void report(Ast.Node node, String message) {
        report(node.line, node.column, message);
    }

    
    public void report(int line, int column, String message) {
        if (errors.size() >= limit) {
            return;
        }
        errors.add(new SemanticError(line, column, message));
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public List<SemanticError> errors() {
        return List.copyOf(errors);
    }

    
    public List<String> errorStrings() {
        List<String> out = new ArrayList<>(errors.size());
        for (SemanticError e : errors) {
            out.add(e.toString());
        }
        return out;
    }
}
