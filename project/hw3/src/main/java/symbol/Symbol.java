package symbol;

import ast.Ast;
import types.Signature;
import types.Type;


















public final class Symbol {
    public enum Kind {
        FUNCTION,
        PARAM,
        RESULT,
        LOCAL
    }

    private final String name;
    private final Kind kind;
    private final Type type;          
    private final Signature signature; 
    private final boolean mutable;
    private final int line;
    private final int column;

    private Symbol(String name, Kind kind, Type type, Signature signature,
                   boolean mutable, int line, int column) {
        this.name = name;
        this.kind = kind;
        this.type = type;
        this.signature = signature;
        this.mutable = mutable;
        this.line = line;
        this.column = column;
    }

    public static Symbol function(String name, Signature signature, int line, int column) {
        return new Symbol(name, Kind.FUNCTION, null, signature, false, line, column);
    }

    public static Symbol param(String name, Type type, int line, int column) {
        return new Symbol(name, Kind.PARAM, type, null, false, line, column);
    }

    public static Symbol result(String name, Type type, int line, int column) {
        return new Symbol(name, Kind.RESULT, type, null, true, line, column);
    }

    public static Symbol local(String name, Type type, int line, int column) {
        return new Symbol(name, Kind.LOCAL, type, null, true, line, column);
    }

    public String name() {
        return name;
    }

    public Kind kind() {
        return kind;
    }

    public Type type() {
        return type;
    }

    public Signature signature() {
        return signature;
    }

    public boolean mutable() {
        return mutable;
    }

    public int line() {
        return line;
    }

    public int column() {
        return column;
    }

    public String position() {
        return line + ":" + column;
    }

    
    public String kindLabel() {
        return switch (kind) {
            case FUNCTION -> "function";
            case PARAM -> "param";
            case RESULT -> "result";
            case LOCAL -> "local";
        };
    }

    
    public String qualifiedName(String ownerFunction) {
        if (kind == Kind.FUNCTION) {
            return name;
        }
        return (ownerFunction != null ? ownerFunction + "." : "") + name;
    }
}
