package types;










public final class PredType implements Type {
    public static final PredType INSTANCE = new PredType();

    private PredType() {
    }

    @Override
    public String pretty() {
        return "pred";
    }

    @Override
    public boolean isError() {
        return false;
    }

    @Override
    public String toString() {
        return "pred";
    }
}
