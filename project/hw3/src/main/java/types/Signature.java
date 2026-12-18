package types;

import java.util.List;
import java.util.Objects;















public final class Signature {
    private final List<Type> paramTypes;
    private final List<Type> returnTypes;

    public Signature(List<Type> paramTypes, List<Type> returnTypes) {
        this.paramTypes = List.copyOf(paramTypes);
        this.returnTypes = List.copyOf(returnTypes);
    }

    public List<Type> paramTypes() {
        return paramTypes;
    }

    public List<Type> returnTypes() {
        return returnTypes;
    }

    public int arity() {
        return paramTypes.size();
    }

    public int resultCount() {
        return returnTypes.size();
    }

    
    public boolean isSingleResult() {
        return returnTypes.size() == 1;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Signature other)) return false;
        return paramTypes.equals(other.paramTypes) && returnTypes.equals(other.returnTypes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(paramTypes, returnTypes);
    }

    @Override
    public String toString() {
        return "(" + join(paramTypes) + ") -> (" + join(returnTypes) + ")";
    }

    private static String join(List<Type> types) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < types.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(types.get(i).pretty());
        }
        return sb.toString();
    }
}
