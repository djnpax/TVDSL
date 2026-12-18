package opt;

import cfg.BasicBlock;
import ir.Const;
import ir.Instr;
import ir.Operand;
import ir.Temp;
import ir.Var;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;






























public final class ConstantPropagation {
    private ConstantPropagation() {}

    
    public static boolean run(List<BasicBlock> blocks) {
        boolean changed = false;
        for (BasicBlock b : blocks) {
            if (runBlock(b)) changed = true;
        }
        return changed;
    }

    private static boolean runBlock(BasicBlock b) {
        Map<Operand, Long> known = new HashMap<>();
        boolean changed = false;
        List<Instr> instrs = b.instructions();
        for (int i = 0; i < instrs.size(); i++) {
            Instr instr = instrs.get(i);
            Instr repl = substitute(instr, known);
            if (repl != instr) {
                instrs.set(i, repl);
                changed = true;
                instr = repl;
            }
            Instr folded = fold(instr, known);
            if (folded != instr) {
                instrs.set(i, folded);
                changed = true;
                instr = folded;
            }
            updateKnown(instr, known);
        }
        return changed;
    }

    
    private static Instr substitute(Instr instr, Map<Operand, Long> known) {
        return switch (instr) {
            case Instr.Move m -> {
                Operand s = subst(m.src(), known);
                yield s == m.src() ? instr : new Instr.Move(m.dst(), s);
            }
            case Instr.BinOp b -> {
                Operand a = subst(b.a(), known);
                Operand c = subst(b.b(), known);
                yield (a == b.a() && c == b.b()) ? instr : new Instr.BinOp(b.dst(), b.op(), a, c);
            }
            case Instr.UnOp u -> {
                Operand a = subst(u.a(), known);
                yield a == u.a() ? instr : new Instr.UnOp(u.dst(), u.op(), a);
            }
            case Instr.Index ix -> {
                Operand arr = subst(ix.arr(), known);
                Operand idx = subst(ix.idx(), known);
                yield (arr == ix.arr() && idx == ix.idx()) ? instr : new Instr.Index(ix.dst(), arr, idx);
            }
            case Instr.Length l -> {
                Operand arr = subst(l.arr(), known);
                yield arr == l.arr() ? instr : new Instr.Length(l.dst(), arr);
            }
            case Instr.Set st -> {
                Operand arr = subst(st.arr(), known);
                Operand idx = subst(st.idx(), known);
                Operand val = subst(st.val(), known);
                yield (arr == st.arr() && idx == st.idx() && val == st.val()) ? instr
                        : new Instr.Set(st.dst(), arr, idx, val);
            }
            case Instr.Call c -> {
                List<Operand> args = new ArrayList<>(c.args().size());
                boolean changed = false;
                for (Operand a : c.args()) {
                    Operand s = subst(a, known);
                    args.add(s);
                    if (s != a) changed = true;
                }
                yield changed ? new Instr.Call(c.dst(), c.fname(), args) : instr;
            }
            case Instr.TupleCall tc -> {
                List<Operand> args = new ArrayList<>(tc.args().size());
                boolean changed = false;
                for (Operand a : tc.args()) {
                    Operand s = subst(a, known);
                    args.add(s);
                    if (s != a) changed = true;
                }
                yield changed ? new Instr.TupleCall(tc.dsts(), tc.fname(), args) : instr;
            }
            case Instr.AssignVar av -> {
                Operand s = subst(av.src(), known);
                yield s == av.src() ? instr : new Instr.AssignVar(av.dst(), s);
            }
            case Instr.TupleAssignVar tav -> {
                List<Temp> srcs = new ArrayList<>(tav.srcs().size());
                boolean changed = false;
                for (Temp t : tav.srcs()) {
                    Operand s = subst(t, known);
                    if (s instanceof Temp st) {
                        srcs.add(st);
                        if (st != t) changed = true;
                    } else {
                        
                        
                        
                        srcs.add(t);
                    }
                }
                yield changed ? new Instr.TupleAssignVar(tav.dsts(), srcs) : instr;
            }
            case Instr.Branch br -> {
                Operand c = subst(br.cond(), known);
                yield c == br.cond() ? instr : new Instr.Branch(c, br.thenLabel(), br.elseLabel());
            }
            case Instr.Assert a -> {
                Operand c = subst(a.cond(), known);
                yield c == a.cond() ? instr : new Instr.Assert(c);
            }
            case Instr.Assume a -> {
                Operand c = subst(a.cond(), known);
                yield c == a.cond() ? instr : new Instr.Assume(c);
            }
            default -> instr;
        };
    }

    private static Operand subst(Operand op, Map<Operand, Long> known) {
        if (op == null || !op.isRegister()) return op;
        Long v = known.get(op);
        if (v == null) return op;
        return new Const(v);
    }

    
    private static Instr fold(Instr instr, Map<Operand, Long> known) {
        if (instr instanceof Instr.BinOp b
                && b.a() instanceof Const ca && b.b() instanceof Const cb) {
            Long r = eval(b.op(), ca.value(), cb.value());
            if (r != null) {
                return new Instr.ConstI(b.dst(), r);
            }
        }
        if (instr instanceof Instr.UnOp u && u.a() instanceof Const cv) {
            Long r = evalUn(u.op(), cv.value());
            if (r != null) {
                return new Instr.ConstI(u.dst(), r);
            }
        }
        return instr;
    }

    private static Long eval(String op, long a, long b) {
        return switch (op) {
            case "+" -> a + b;
            case "-" -> a - b;
            case "*" -> a * b;
            case "/" -> b == 0 ? null : a / b;
            case "==" -> a == b ? 1L : 0L;
            case "!=" -> a != b ? 1L : 0L;
            case "<"  -> a < b ? 1L : 0L;
            case "<=" -> a <= b ? 1L : 0L;
            case ">"  -> a > b ? 1L : 0L;
            case ">=" -> a >= b ? 1L : 0L;
            case "and" -> (a != 0 && b != 0) ? 1L : 0L;
            case "or"  -> (a != 0 || b != 0) ? 1L : 0L;
            case "->"  -> (a == 0 || b != 0) ? 1L : 0L;
            default -> null;
        };
    }

    private static Long evalUn(String op, long a) {
        return switch (op) {
            case "-" -> -a;
            case "not" -> a == 0 ? 1L : 0L;
            default -> null;
        };
    }

    
    private static void updateKnown(Instr instr, Map<Operand, Long> known) {
        switch (instr) {
            case Instr.ConstI c -> known.put(c.dst(), c.value());
            case Instr.Move m -> {
                Long v = constValueOf(m.src(), known);
                if (v != null) known.put(m.dst(), v);
                else known.remove(m.dst());
            }
            case Instr.AssignVar av -> {
                Long v = constValueOf(av.src(), known);
                if (v != null) known.put(av.dst(), v);
                else known.remove(av.dst());
            }
            case Instr.BinOp b -> {
                if (b.a() instanceof Const ca && b.b() instanceof Const cb) {
                    Long r = eval(b.op(), ca.value(), cb.value());
                    if (r != null) {
                        known.put(b.dst(), r);
                        return;
                    }
                }
                known.remove(b.dst());
            }
            case Instr.UnOp u -> {
                if (u.a() instanceof Const cv) {
                    Long r = evalUn(u.op(), cv.value());
                    if (r != null) {
                        known.put(u.dst(), r);
                        return;
                    }
                }
                known.remove(u.dst());
            }
            case Instr.Index ix -> known.remove(ix.dst());
            case Instr.Length l -> known.remove(l.dst());
            case Instr.Set st -> known.remove(st.dst());
            case Instr.Call c -> known.remove(c.dst());
            case Instr.TupleCall tc -> {
                for (Temp t : tc.dsts()) known.remove(t);
            }
            case Instr.TupleAssignVar tav -> {
                
                
                List<Temp> srcs = tav.srcs();
                List<Var> dsts = tav.dsts();
                for (int i = 0; i < dsts.size() && i < srcs.size(); i++) {
                    Long v = known.get(srcs.get(i));
                    if (v != null) known.put(dsts.get(i), v);
                    else known.remove(dsts.get(i));
                }
            }
            default -> {}
        }
    }

    private static Long constValueOf(Operand op, Map<Operand, Long> known) {
        if (op instanceof Const c) return c.value();
        if (op == null || !op.isRegister()) return null;
        return known.get(op);
    }
}
