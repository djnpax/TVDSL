package opt;

import cfg.BasicBlock;
import ir.Const;
import ir.Instr;
import ir.Operand;
import ir.Temp;

import java.util.List;
































public final class AlgebraicSimplifier {
    private AlgebraicSimplifier() {}

    public static boolean run(List<BasicBlock> blocks) {
        boolean changed = false;
        for (BasicBlock b : blocks) {
            if (runBlock(b)) changed = true;
        }
        return changed;
    }

    private static boolean runBlock(BasicBlock b) {
        boolean changed = false;
        List<Instr> instrs = b.instructions();
        for (int i = 0; i < instrs.size(); i++) {
            Instr instr = instrs.get(i);
            Instr repl = simplify(instr);
            if (repl != instr) {
                instrs.set(i, repl);
                changed = true;
            }
        }
        return changed;
    }

    static Instr simplify(Instr instr) {
        if (instr instanceof Instr.BinOp b) {
            return simplifyBin(b);
        }
        if (instr instanceof Instr.UnOp u && "not".equals(u.op())) {
            if (u.a() instanceof Temp t) {
                
                
                
            }
        }
        return instr;
    }

    private static Instr simplifyBin(Instr.BinOp b) {
        Operand a = b.a();
        Operand c = b.b();
        Temp dst = b.dst();
        long av = constValue(a);
        long cv = constValue(c);
        boolean aIsConst = a instanceof Const;
        boolean cIsConst = c instanceof Const;
        boolean sameOperand = !aIsConst && !cIsConst && a.equals(c);

        return switch (b.op()) {
            case "+" -> {
                if (cIsConst && cv == 0) yield new Instr.Move(dst, a);
                if (aIsConst && av == 0) yield new Instr.Move(dst, c);
                yield b;
            }
            case "-" -> {
                if (cIsConst && cv == 0) yield new Instr.Move(dst, a);
                if (sameOperand) yield new Instr.ConstI(dst, 0L);
                yield b;
            }
            case "*" -> {
                if ((aIsConst && av == 0) || (cIsConst && cv == 0)) yield new Instr.ConstI(dst, 0L);
                if (cIsConst && cv == 1) yield new Instr.Move(dst, a);
                if (aIsConst && av == 1) yield new Instr.Move(dst, c);
                yield b;
            }
            case "/" -> {
                if (cIsConst && cv == 1) yield new Instr.Move(dst, a);
                yield b;
            }
            case "and" -> {
                if ((aIsConst && av == 0) || (cIsConst && cv == 0)) yield new Instr.ConstI(dst, 0L);
                if (cIsConst && cv == 1) yield new Instr.Move(dst, a);
                if (aIsConst && av == 1) yield new Instr.Move(dst, c);
                yield b;
            }
            case "or" -> {
                if ((aIsConst && av == 1) || (cIsConst && cv == 1)) yield new Instr.ConstI(dst, 1L);
                if (cIsConst && cv == 0) yield new Instr.Move(dst, a);
                if (aIsConst && av == 0) yield new Instr.Move(dst, c);
                yield b;
            }
            case "->" -> {
                if (cIsConst && cv == 1) yield new Instr.ConstI(dst, 1L);
                if (cIsConst && cv == 0) yield new Instr.UnOp(dst, "not", a);
                if (aIsConst && av == 0) yield new Instr.ConstI(dst, 1L);
                yield b;
            }
            case "==" -> {
                if (sameOperand) yield new Instr.ConstI(dst, 1L);
                yield b;
            }
            case "!=" -> {
                if (sameOperand) yield new Instr.ConstI(dst, 0L);
                yield b;
            }
            default -> b;
        };
    }

    private static long constValue(Operand op) {
        return op instanceof Const c ? c.value() : Long.MIN_VALUE;
    }
}
