package ir;





public record Const(long value) implements Operand {
    @Override
    public String toString() {
        return Long.toString(value);
    }

    @Override
    public boolean isConst() {
        return true;
    }

    @Override
    public boolean isRegister() {
        return false;
    }
}
