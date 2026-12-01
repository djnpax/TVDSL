package types;


public final class IntType implements Type {
    public static final IntType INSTANCE = new IntType();

    private IntType() {
    }

    @Override
    public String pretty() {
        return "int";
    }

    @Override
    public boolean isError() {
        return false;
    }

    @Override
    public String toString() {
        return "int";
    }
}
