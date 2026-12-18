package types;






public final class TypeLogic {
    private TypeLogic() {
    }

    
    public static boolean unifiable(Type a, Type b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.isError() || b.isError()) {
            
            return true;
        }
        if (a instanceof TypeVar tvA) {
            return tvA.bind(b);
        }
        if (b instanceof TypeVar tvB) {
            return tvB.bind(a);
        }
        if (a instanceof PredType && b instanceof PredType) {
            return true;
        }
        if (a instanceof IntType && b instanceof IntType) {
            return true;
        }
        if (a instanceof IntArrayType && b instanceof IntArrayType) {
            return true;
        }
        return false;
    }

    
    public static Type resolve(Type type) {
        if (type instanceof TypeVar tv) {
            return tv.resolve();
        }
        return type;
    }

    
    public static boolean isValueType(Type type) {
        Type r = resolve(type);
        return r instanceof IntType || r instanceof IntArrayType;
    }
}
