package opt;

import cfg.BasicBlock;
import ir.Const;
import ir.Instr;
import ir.Operand;
import ir.Temp;
import ir.Var;

import java.util.HashMap;
import java.util.List;
import java.util.Map;




























public final class CommonSubexpressionElimination {
    private CommonSubexpressionElimination() {}

    public static boolean run(List<BasicBlock> blocks) {
        boolean changed = false;
        for (BasicBlock b : blocks) {
            if (runBlock(b)) changed = true;
        }
        return changed;
    }

    private static boolean runBlock(BasicBlock b) {
        Map<String, Temp> available = new HashMap<>();
        boolean changed = false;
        List<Instr> instrs = b.instructions();
        for (int i = 0; i < instrs.size(); i++) {
            Instr instr = instrs.get(i);
            String key = keyOf(instr);
            if (key != null) {
                Temp prev = available.get(key);
                if (prev != null && !(instr instanceof Instr.ConstI)) {
                    
                    Temp dst = defTemp(instr);
                    if (dst != null && !dst.equals(prev)) {
                        Instr.Move mv = new Instr.Move(dst, prev);
                        instrs.set(i, mv);
                        changed = true;
                        
                        invalidateWith(available, dst);
                        continue;
                    }
                }
                if (instr instanceof Instr.ConstI c) {
                    
                    available.put(key, c.dst());
                } else {
                    Temp dst = defTemp(instr);
                    if (dst != null) available.put(key, dst);
                }
            }
            
            for (Operand d : UseDef.of(instr).def) {
                invalidateWith(available, d);
            }
        }
        return changed;
    }

    private static Temp defTemp(Instr instr) {
        return switch (instr) {
            case Instr.ConstI c -> c.dst();
            case Instr.Move m -> m.dst();
            case Instr.BinOp b -> b.dst();
            case Instr.UnOp u -> u.dst();
            case Instr.Index ix -> ix.dst();
            case Instr.Length l -> l.dst();
            case Instr.Set s -> s.dst();
            case Instr.Call c -> c.dst();
            default -> null;
        };
    }

    private static String keyOf(Instr instr) {
        return switch (instr) {
            case Instr.ConstI c -> "const " + c.value();
            case Instr.Move m -> m.src().isRegister() ? "move " + m.src() : null;
            case Instr.BinOp b -> "binop " + b.op() + " " + orderArgs(b.op(), b.a(), b.b());
            case Instr.UnOp u -> "unop " + u.op() + " " + u.a();
            case Instr.Index ix -> "index " + ix.arr() + " " + ix.idx();
            case Instr.Length l -> "length " + l.arr();
            default -> null;
        };
    }

    private static String orderArgs(String op, Operand a, Operand b) {
        if (isCommutative(op)) {
            
            String sa = a.toString();
            String sb = b.toString();
            return sa.compareTo(sb) <= 0 ? sa + " " + sb : sb + " " + sa;
        }
        return a + " " + b;
    }

    private static boolean isCommutative(String op) {
        return switch (op) {
            case "+", "*", "==", "!=", "and", "or" -> true;
            default -> false;
        };
    }

    private static void invalidateWith(Map<String, Temp> available, Operand reg) {
        String name = reg.toString();
        available.entrySet().removeIf(e -> {
            String k = e.getKey();
            
            String[] parts = k.split(" ");
            for (int i = 1; i < parts.length; i++) {
                if (parts[i].equals(name)) return true;
            }
            
            
            
            if (k.endsWith(" " + name)) return true;
            return false;
        });
    }
}
