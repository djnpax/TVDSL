package ir;

import java.util.List;








public final class IrPrinter {
    private IrPrinter() {}

    public static String pretty(IrProgram program) {
        StringBuilder sb = new StringBuilder();
        for (IrFunction f : program.functions()) {
            sb.append("function ").append(f.name());
            if (!f.signatureText().isEmpty()) {
                sb.append("  ").append(f.signatureText());
            }
            sb.append('\n');
            for (Instr i : f.code()) {
                sb.append("  ").append(format(i)).append('\n');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    public static String pretty(IrFunction f) {
        StringBuilder sb = new StringBuilder();
        sb.append("function ").append(f.name());
        if (!f.signatureText().isEmpty()) {
            sb.append("  ").append(f.signatureText());
        }
        sb.append('\n');
        for (Instr i : f.code()) {
            sb.append("  ").append(format(i)).append('\n');
        }
        return sb.toString();
    }

    public static String format(Instr i) {
        return switch (i) {
            case Instr.Label l -> "label " + l.name();
            case Instr.ConstI c -> c.dst() + " = const " + c.value();
            case Instr.Move m -> m.dst() + " = move " + m.src();
            case Instr.BinOp b -> b.dst() + " = binop " + b.op() + " " + b.a() + " " + b.b();
            case Instr.UnOp u -> u.dst() + " = unop " + u.op() + " " + u.a();
            case Instr.Index ix -> ix.dst() + " = index " + ix.arr() + " " + ix.idx();
            case Instr.Length l -> l.dst() + " = length " + l.arr();
            case Instr.Set s -> s.dst() + " = set " + s.arr() + " " + s.idx() + " " + s.val();
            case Instr.Call c -> c.dst() + " = call " + c.fname() + joinArgs(c.args());
            case Instr.TupleCall tc -> "tcall " + tc.fname() + joinArgs(tc.args())
                    + " : " + joinTemps(tc.dsts());
            case Instr.AssignVar av -> av.dst() + " = move " + av.src();
            case Instr.TupleAssignVar tav -> joinVars(tav.dsts()) + " = move " + joinTemps(tav.srcs());
            case Instr.Branch b -> "br " + b.cond() + " " + b.thenLabel() + " " + b.elseLabel();
            case Instr.Jump j -> "jmp " + j.target();
            case Instr.Assert a -> "assert " + a.cond();
            case Instr.Assume a -> "assume " + a.cond();
            case Instr.Return r -> "ret";
        };
    }

    private static String joinArgs(List<Operand> args) {
        if (args.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Operand a : args) sb.append(' ').append(a);
        return sb.toString();
    }

    private static String joinTemps(List<Temp> temps) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < temps.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(temps.get(i));
        }
        return sb.toString();
    }

    private static String joinVars(List<Var> vars) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < vars.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(vars.get(i));
        }
        return sb.toString();
    }
}
