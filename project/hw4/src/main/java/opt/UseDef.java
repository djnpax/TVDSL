package opt;

import ir.Const;
import ir.Instr;
import ir.Operand;
import ir.Temp;
import ir.Var;

import java.util.ArrayList;
import java.util.List;

















public final class UseDef {
    private UseDef() {}

    public static final class Sets {
        public final List<Operand> use = new ArrayList<>();
        public final List<Operand> def = new ArrayList<>();
    }

    public static Sets of(Instr i) {
        Sets s = new Sets();
        switch (i) {
            case Instr.ConstI c -> s.def.add(c.dst());
            case Instr.Move m -> { s.def.add(m.dst()); addUse(s.use, m.src()); }
            case Instr.BinOp b -> { s.def.add(b.dst()); addUse(s.use, b.a()); addUse(s.use, b.b()); }
            case Instr.UnOp u -> { s.def.add(u.dst()); addUse(s.use, u.a()); }
            case Instr.Index ix -> { s.def.add(ix.dst()); addUse(s.use, ix.arr()); addUse(s.use, ix.idx()); }
            case Instr.Length l -> { s.def.add(l.dst()); addUse(s.use, l.arr()); }
            case Instr.Set st -> { s.def.add(st.dst()); addUse(s.use, st.arr()); addUse(s.use, st.idx()); addUse(s.use, st.val()); }
            case Instr.Call c -> { s.def.add(c.dst()); for (Operand a : c.args()) addUse(s.use, a); }
            case Instr.TupleCall tc -> { for (Temp t : tc.dsts()) s.def.add(t); for (Operand a : tc.args()) addUse(s.use, a); }
            case Instr.AssignVar av -> { s.def.add(av.dst()); addUse(s.use, av.src()); }
            case Instr.TupleAssignVar tav -> { for (ir.Var v : tav.dsts()) s.def.add(v); for (Temp t : tav.srcs()) addUse(s.use, t); }
            case Instr.Branch b -> addUse(s.use, b.cond());
            case Instr.Assert a -> addUse(s.use, a.cond());
            case Instr.Assume a -> addUse(s.use, a.cond());
            default -> {  }
        }
        return s;
    }

    private static void addUse(List<Operand> use, Operand op) {
        if (op != null && op.isRegister()) use.add(op);
    }
}
