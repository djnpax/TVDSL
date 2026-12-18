package semantics;







public record SemanticError(int line, int column, String message) {

    public String position() {
        return line + ":" + column;
    }

    @Override
    public String toString() {
        return position() + ": " + message;
    }
}
