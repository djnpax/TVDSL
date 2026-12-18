package ir;

import java.util.List;
































public sealed interface Instr permits
        Instr.Label,
        Instr.ConstI,
        Instr.Move,
        Instr.BinOp,
        Instr.UnOp,
        Instr.Index,
        Instr.Length,
        Instr.Set,
        Instr.Call,
        Instr.TupleCall,
        Instr.AssignVar,
        Instr.TupleAssignVar,
        Instr.Branch,
        Instr.Jump,
        Instr.Assert,
        Instr.Assume,
        Instr.Return {

    
    default boolean isLeader() {
        return this instanceof Label;
    }

    
    default boolean isBlockTerminator() {
        return this instanceof Branch || this instanceof Jump || this instanceof Return;
    }

    
    default boolean hasSideEffects() {
        return this instanceof Call
                || this instanceof TupleCall
                || this instanceof Assert
                || this instanceof Assume
                || this instanceof Branch
                || this instanceof Jump
                || this instanceof Return;
    }

    
    String mnemonic();

    record Label(String name) implements Instr {
        @Override public String mnemonic() { return "label"; }
    }

    record ConstI(Temp dst, long value) implements Instr {
        @Override public String mnemonic() { return "const"; }
    }

    record Move(Temp dst, Operand src) implements Instr {
        @Override public String mnemonic() { return "move"; }
    }

    record BinOp(Temp dst, String op, Operand a, Operand b) implements Instr {
        @Override public String mnemonic() { return "binop"; }
    }

    record UnOp(Temp dst, String op, Operand a) implements Instr {
        @Override public String mnemonic() { return "unop"; }
    }

    record Index(Temp dst, Operand arr, Operand idx) implements Instr {
        @Override public String mnemonic() { return "index"; }
    }

    record Length(Temp dst, Operand arr) implements Instr {
        @Override public String mnemonic() { return "length"; }
    }

    record Set(Temp dst, Operand arr, Operand idx, Operand val) implements Instr {
        @Override public String mnemonic() { return "set"; }
    }

    record Call(Temp dst, String fname, List<Operand> args) implements Instr {
        @Override public String mnemonic() { return "call"; }
    }

    record TupleCall(List<Temp> dsts, String fname, List<Operand> args) implements Instr {
        @Override public String mnemonic() { return "tcall"; }
    }

    record AssignVar(Var dst, Operand src) implements Instr {
        @Override public String mnemonic() { return "assign"; }
    }

    record TupleAssignVar(List<Var> dsts, List<Temp> srcs) implements Instr {
        @Override public String mnemonic() { return "tassign"; }
    }

    record Branch(Operand cond, String thenLabel, String elseLabel) implements Instr {
        @Override public String mnemonic() { return "br"; }
    }

    record Jump(String target) implements Instr {
        @Override public String mnemonic() { return "jmp"; }
    }

    record Assert(Operand cond) implements Instr {
        @Override public String mnemonic() { return "assert"; }
    }

    record Assume(Operand cond) implements Instr {
        @Override public String mnemonic() { return "assume"; }
    }

    record Return() implements Instr {
        @Override public String mnemonic() { return "ret"; }
    }
}
