package symbol;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;











public final class Scope {
    private final Map<String, Symbol> bindings = new HashMap<>();
    private final String description;

    public Scope(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }

    





    public boolean insert(Symbol symbol) {
        if (bindings.containsKey(symbol.name())) {
            return false;
        }
        bindings.put(symbol.name(), symbol);
        return true;
    }

    public Optional<Symbol> lookupLocal(String name) {
        return Optional.ofNullable(bindings.get(name));
    }

    public Map<String, Symbol> bindings() {
        return bindings;
    }
}
