package ir;







public record Temp(int id) implements Operand {
    @Override
    public String toString() {
        return "t" + id;
    }

    @Override
    public boolean isConst() {
        return false;
    }

    @Override
    public boolean isRegister() {
        return true;
    }
}
