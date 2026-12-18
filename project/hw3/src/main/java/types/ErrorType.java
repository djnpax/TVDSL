package types;










public final class ErrorType implements Type {
    public static final ErrorType INSTANCE = new ErrorType();

    private ErrorType() {
    }

    @Override
    public String pretty() {
        return "error";
    }

    @Override
    public boolean isError() {
        return true;
    }

    @Override
    public String toString() {
        return "error";
    }
}
