package types;

import java.util.Objects;











public final class TypeVar implements Type {
    private static int counter = 0;

    private final int id;
    private Type bound = null;   

    public TypeVar() {
        this.id = counter++;
    }

    public int id() {
        return id;
    }

    
    public Type bound() {
        return bound;
    }

    
    public boolean bind(Type type) {
        if (bound == null) {
            if (type instanceof TypeVar tv) {
                if (tv.bound != null) {
                    return bind(tv.bound);
                }
                
                bound = tv;
                return true;
            }
            if (type instanceof IntType || type instanceof IntArrayType) {
                bound = type;
                return true;
            }
            
            return false;
        }
        
        return TypeLogic.unifiable(bound, type);
    }

    
    public Type resolve() {
        Type current = this;
        while (current instanceof TypeVar tv) {
            if (tv.bound == null) {
                return tv;            
            }
            if (tv.bound instanceof TypeVar inner) {
                current = inner;
                continue;
            }
            return tv.bound;
        }
        return current;
    }

    @Override
    public String pretty() {
        Type r = resolve();
        if (r == this) {
            return "alpha_" + id;
        }
        return r.pretty();
    }

    @Override
    public boolean isError() {
        Type r = resolve();
        return r != this && r.isError();
    }

    @Override
    public String toString() {
        Type r = resolve();
        return r == this ? "alpha_" + id : r.toString();
    }
}
