package symbol;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;


















public final class SymbolTable {
    private final Deque<Scope> scopes = new ArrayDeque<>();

    public void push(String description) {
        scopes.push(new Scope(description));
    }

    public void pop() {
        scopes.pop();
    }

    public Scope current() {
        return scopes.peek();
    }

    public int depth() {
        return scopes.size();
    }

    
    public boolean insert(Symbol symbol) {
        if (scopes.isEmpty()) {
            return false;
        }
        return scopes.peek().insert(symbol);
    }

    




    public Optional<Symbol> lookup(String name) {
        for (Scope scope : scopes) {
            Optional<Symbol> found = scope.lookupLocal(name);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    
    public boolean isVisible(String name) {
        return lookup(name).isPresent();
    }

    





    public boolean isVisibleInAnyScope(String name) {
        return isVisible(name);
    }

    







    public Optional<Symbol> lookupExcludingCurrent(String name) {
        boolean first = true;
        for (Scope scope : scopes) {
            if (first) {
                first = false;
                continue;
            }
            Optional<Symbol> found = scope.lookupLocal(name);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }
}
