package ir;

import java.util.ArrayList;
import java.util.List;














public final class IrFunction {
    private final String name;
    private final String signatureText;
    private final List<Var> params;
    private final List<Var> returns;
    private final List<Var> locals;
    private final List<Instr> code = new ArrayList<>();
    private int maxTempId = -1;

    public IrFunction(String name, String signatureText, List<Var> params, List<Var> returns, List<Var> locals) {
        this.name = name;
        this.signatureText = signatureText;
        this.params = List.copyOf(params);
        this.returns = List.copyOf(returns);
        this.locals = List.copyOf(locals);
    }

    public String name() { return name; }
    public String signatureText() { return signatureText; }
    public List<Var> params() { return params; }
    public List<Var> returns() { return returns; }
    public List<Var> locals() { return locals; }
    public List<Instr> code() { return code; }

    
    public List<Var> allVars() {
        List<Var> all = new ArrayList<>(params.size() + returns.size() + locals.size());
        all.addAll(params);
        all.addAll(returns);
        all.addAll(locals);
        return all;
    }

    public void emit(Instr instr) {
        code.add(instr);
        updateMaxTemp(instr);
    }

    public void emitAll(List<Instr> instrs) {
        for (Instr i : instrs) {
            code.add(i);
            updateMaxTemp(i);
        }
    }

    private void updateMaxTemp(Instr instr) {
        switch (instr) {
            case Instr.ConstI c -> maxTempId = Math.max(maxTempId, c.dst().id());
            case Instr.Move m -> maxTempId = Math.max(maxTempId, m.dst().id());
            case Instr.BinOp b -> maxTempId = Math.max(maxTempId, b.dst().id());
            case Instr.UnOp u -> maxTempId = Math.max(maxTempId, u.dst().id());
            case Instr.Index i -> maxTempId = Math.max(maxTempId, i.dst().id());
            case Instr.Length l -> maxTempId = Math.max(maxTempId, l.dst().id());
            case Instr.Set s -> maxTempId = Math.max(maxTempId, s.dst().id());
            case Instr.Call c -> maxTempId = Math.max(maxTempId, c.dst().id());
            case Instr.TupleCall tc -> {
                for (Temp t : tc.dsts()) maxTempId = Math.max(maxTempId, t.id());
            }
            case Instr.AssignVar av -> {}
            case Instr.TupleAssignVar tav -> {
                for (Temp t : tav.srcs()) maxTempId = Math.max(maxTempId, t.id());
            }
            default -> {}
        }
    }

    
    public int tempCount() {
        
        int max = -1;
        for (Instr i : code) {
            for (Temp t : collectTemps(i)) {
                if (t.id() > max) max = t.id();
            }
        }
        return max + 1;
    }

    
    public int usedTempCount() {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Instr i : code) {
            for (Temp t : collectTemps(i)) seen.add(t.id());
        }
        return seen.size();
    }

    private static java.util.List<Temp> collectTemps(Instr i) {
        java.util.List<Temp> out = new java.util.ArrayList<>();
        switch (i) {
            case Instr.ConstI c -> { out.add(c.dst()); }
            case Instr.Move m -> { out.add(m.dst()); addOp(out, m.src()); }
            case Instr.BinOp b -> { out.add(b.dst()); addOp(out, b.a()); addOp(out, b.b()); }
            case Instr.UnOp u -> { out.add(u.dst()); addOp(out, u.a()); }
            case Instr.Index ix -> { out.add(ix.dst()); addOp(out, ix.arr()); addOp(out, ix.idx()); }
            case Instr.Length l -> { out.add(l.dst()); addOp(out, l.arr()); }
            case Instr.Set s -> { out.add(s.dst()); addOp(out, s.arr()); addOp(out, s.idx()); addOp(out, s.val()); }
            case Instr.Call c -> { out.add(c.dst()); for (Operand a : c.args()) addOp(out, a); }
            case Instr.TupleCall tc -> { out.addAll(tc.dsts()); for (Operand a : tc.args()) addOp(out, a); }
            case Instr.AssignVar av -> { addOp(out, av.src()); }
            case Instr.TupleAssignVar tav -> { out.addAll(tav.srcs()); }
            case Instr.Branch b -> { addOp(out, b.cond()); }
            case Instr.Assert a -> { addOp(out, a.cond()); }
            case Instr.Assume a -> { addOp(out, a.cond()); }
            default -> { }
        }
        return out;
    }

    private static void addOp(java.util.List<Temp> out, Operand op) {
        if (op instanceof Temp t) out.add(t);
    }

    
    public int instructionCount() {
        int n = 0;
        for (Instr i : code) {
            if (!(i instanceof Instr.Label) && !(i instanceof Instr.Return)) n++;
        }
        return n;
    }
}
