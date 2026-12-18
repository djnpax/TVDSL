package ir;









public record Var(String name) implements Operand {
    @Override
    public String toString() {
        return name.startsWith("%") ? name : "%" + name;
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
