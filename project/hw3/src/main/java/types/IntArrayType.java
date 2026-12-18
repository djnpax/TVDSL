package types;


public final class IntArrayType implements Type {
    public static final IntArrayType INSTANCE = new IntArrayType();

    private IntArrayType() {
    }

    @Override
    public String pretty() {
        return "int[]";
    }

    @Override
    public boolean isError() {
        return false;
    }

    @Override
    public String toString() {
        return "int[]";
    }
}
