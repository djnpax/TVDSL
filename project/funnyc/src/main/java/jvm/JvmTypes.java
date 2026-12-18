package jvm;

import ir.Const;
import ir.Instr;
import ir.IrFunction;
import ir.Operand;
import ir.Temp;
import ir.Var;
import types.IntArrayType;
import types.IntType;
import types.Signature;
import types.Type;
import types.TypeLogic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
















public final class JvmTypes {

    
    public static final String INT = "I";
    public static final String ARR = "LImmutableIntArray;";

    public static String descOf(Type type) {
        Type resolved = TypeLogic.resolve(type);
        if (resolved instanceof IntType) {
            return INT;
        }
        if (resolved instanceof IntArrayType) {
            return ARR;
        }
        throw new IllegalStateException("не поддерживаемый в байткоде тип: " + type.pretty());
    }

    
    public static String methodDesc(Signature sig) {
        StringBuilder sb = new StringBuilder("(");
        for (Type t : sig.paramTypes()) {
            sb.append(descOf(t));
        }
        return sb.append(')').toString();
    }

    




    public static Map<Operand, String> infer(IrFunction f,
                                             Map<String, String> varDescs,
                                             Map<String, Signature> moduleSigs,
                                             List<String> errors) {
        Map<Operand, String> kinds = new HashMap<>();
        for (Map.Entry<String, String> e : varDescs.entrySet()) {
            kinds.put(new Var(e.getKey()), e.getValue());
        }

        boolean changed = true;
        for (int iter = 0; changed && iter < 8; iter++) {
            changed = false;
            for (Instr instr : f.code()) {
                switch (instr) {
                    case Instr.ConstI c -> changed |= put(kinds, c.dst(), INT);
                    case Instr.Move m -> changed |= put(kinds, m.dst(), kindOf(kinds, m.src()));
                    case Instr.BinOp b -> changed |= put(kinds, b.dst(), INT);
                    case Instr.UnOp u -> changed |= put(kinds, u.dst(), INT);
                    case Instr.Index ix -> changed |= put(kinds, ix.dst(), INT);
                    case Instr.Length l -> changed |= put(kinds, l.dst(), INT);
                    case Instr.Set s -> changed |= put(kinds, s.dst(), ARR);
                    case Instr.Call call -> {
                        String kind = callKind(call.fname(), call.dst(), moduleSigs, errors);
                        changed |= put(kinds, call.dst(), kind);
                    }
                    case Instr.TupleCall tc -> {
                        Signature sig = moduleSigs.get(tc.fname());
                        if (sig == null) {
                            errors.add("функция '" + f.name() + "': вызов неизвестной функции '"
                                    + tc.fname() + "' в tcall");
                            break;
                        }
                        List<Temp> dsts = tc.dsts();
                        for (int i = 0; i < dsts.size() && i < sig.returnTypes().size(); i++) {
                            changed |= put(kinds, dsts.get(i), descOf(sig.returnTypes().get(i)));
                        }
                    }
                    default -> { 
                    }
                }
            }
        }

        
        for (Instr instr : f.code()) {
            for (Operand used : uses(instr)) {
                if (kindOf(kinds, used) == null) {
                    errors.add("функция '" + f.name() + "': не удалось восстановить тип операнда "
                            + used + " (" + instr.mnemonic() + ")");
                }
            }
        }
        return kinds;
    }

    private static String callKind(String fname, Temp dst,
                                   Map<String, Signature> moduleSigs, List<String> errors) {
        if ("length".equals(fname)) {
            return INT;
        }
        if ("set".equals(fname)) {
            return ARR;
        }
        Signature sig = moduleSigs.get(fname);
        if (sig == null) {
            errors.add("вызов неизвестной функции '" + fname + "'");
            return INT;
        }
        if (sig.resultCount() != 1) {
            
            errors.add("многозначный вызов '" + fname + "' в однозначной позиции");
            return INT;
        }
        return descOf(sig.returnTypes().get(0));
    }

    private static boolean put(Map<Operand, String> kinds, Operand key, String value) {
        if (value == null) {
            return false;
        }
        String prev = kinds.get(key);
        if (value.equals(prev)) {
            return false;
        }
        if (prev != null) {
            throw new IllegalStateException("тип регистра " + key + " конфликтует: " + prev + " vs " + value);
        }
        kinds.put(key, value);
        return true;
    }

    private static String kindOf(Map<Operand, String> kinds, Operand op) {
        if (op instanceof Const) {
            return INT;
        }
        return kinds.get(op);
    }

    private static List<Operand> uses(Instr instr) {
        return switch (instr) {
            case Instr.Move m -> List.of(m.src());
            case Instr.BinOp b -> List.of(b.a(), b.b());
            case Instr.UnOp u -> List.of(u.a());
            case Instr.Index ix -> List.of(ix.arr(), ix.idx());
            case Instr.Length l -> List.of(l.arr());
            case Instr.Set s -> List.of(s.arr(), s.idx(), s.val());
            case Instr.Call c -> c.args();
            case Instr.TupleCall tc -> tc.args();
            case Instr.AssignVar av -> List.of(av.src());
            case Instr.TupleAssignVar tav -> List.copyOf(tav.srcs());
            case Instr.Branch b -> List.of(b.cond());
            case Instr.Assert a -> List.of(a.cond());
            case Instr.Assume a -> List.of(a.cond());
            default -> List.of();
        };
    }
}
