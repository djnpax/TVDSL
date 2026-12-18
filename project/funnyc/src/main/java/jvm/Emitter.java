package jvm;

import annotated.AnnotatedAst;
import ast.Ast;
import funny.ChecksInstrumenter;
import ir.Const;
import ir.Instr;
import ir.IrFunction;
import ir.IrProgram;
import ir.Operand;
import ir.Temp;
import ir.Var;
import types.Signature;
import types.Type;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;






























public final class Emitter {

    
    public enum TupleAbi { ARRAY, POJO }

    public static final class Options {
        public final String className;
        public final boolean runtimeAsserts;
        public final TupleAbi tupleAbi;

        public Options(String className, boolean runtimeAsserts, TupleAbi tupleAbi) {
            this.className = className;
            this.runtimeAsserts = runtimeAsserts;
            this.tupleAbi = tupleAbi;
        }
    }

    
    public record MethodSummary(String name, String descriptor, List<String> paramDescs,
                                List<String> resultDescs, List<String> resultNames,
                                int results, String resultKind) {
    }

    public record Result(Map<String, byte[]> classes, List<MethodSummary> methods) {
    }

    
    private final Options opts;
    private final AnnotatedAst ann;
    private final Map<String, Signature> sigs;
    private final Map<String, Ast.Function> functions = new HashMap<>();
    private final Map<String, List<ChecksInstrumenter.Check>> checks;
    private final List<String> errors;

    private Cp cp;
    private final List<Cp.MethodEntry> methodEntries = new ArrayList<>();

    
    private String currentFunction;
    private IrFunction irFunction;
    private MethodCode mc;
    private Map<Operand, Integer> slots;
    private Map<Operand, String> kinds;
    private int tupleScratch = -1;
    private String tupleScratchKind;
    private Iterator<ChecksInstrumenter.Check> checkIterator;
    private final Map<String, Integer> pojoMarker = new HashMap<>(); 

    private Emitter(Options opts, AnnotatedAst ann, Map<String, Signature> sigs,
                    Map<String, List<ChecksInstrumenter.Check>> checks, List<String> errors) {
        this.opts = opts;
        this.ann = ann;
        this.sigs = sigs;
        this.checks = checks;
        this.errors = errors;
    }

    public static Result emit(IrProgram program, Ast.Module module, AnnotatedAst ann,
                             Map<String, Signature> sigs,
                             Map<String, List<ChecksInstrumenter.Check>> checks,
                             Options opts, List<String> errors) {
        Emitter e = new Emitter(opts, ann, sigs, checks, errors);
        return e.run(program, module);
    }

    private Result run(IrProgram program, Ast.Module module) {
        for (Ast.Function f : module.functions) {
            functions.put(f.name, f);
        }
        cp = new Cp();
        List<MethodSummary> summaries = new ArrayList<>();

        for (IrFunction f : program.functions()) {
            summaries.add(emitFunction(f));
        }

        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(opts.className,
                cp.classFile(0x0031 , opts.className,
                        "java/lang/Object", methodEntries, opts.className + ".funny"));

        
        if (opts.tupleAbi == TupleAbi.POJO) {
            for (Map.Entry<String, Integer> e : pojoMarker.entrySet()) {
                Ast.Function af = functions.get(e.getKey());
                if (af != null) {
                    String pojo = pojoName(e.getKey());
                    classes.put(pojo, pojoClass(pojo, af));
                }
            }
        }
        return new Result(classes, summaries);
    }

    
    
    

    private MethodSummary emitFunction(IrFunction f) {
        currentFunction = f.name();
        irFunction = f;
        Ast.Function af = functions.get(f.name());
        if (af == null) {
            errors.add("IR-функция '" + f.name() + "' не найдена в AST");
            return null;
        }
        Signature sig = sigs.get(f.name());

        
        Map<String, String> varDescs = new LinkedHashMap<>();
        for (Ast.Param p : af.params) {
            varDescs.put(f.name() + "." + p.name, JvmTypes.descOf(ann.typeOf(p)));
        }
        for (Ast.Param p : af.returns) {
            varDescs.put(f.name() + "." + p.name, JvmTypes.descOf(ann.typeOf(p)));
        }
        for (Ast.Local l : af.uses) {
            varDescs.put(f.name() + "." + l.name, JvmTypes.descOf(ann.typeOf(l)));
        }

        
        kinds = JvmTypes.infer(f, varDescs, sigs, errors);

        
        
        slots = new LinkedHashMap<>();
        List<String> localKinds = new ArrayList<>();
        for (Var p : f.params()) {
            slots.put(p, localKinds.size());
            localKinds.add(kindOfVar(p));
        }
        for (Var v : f.returns()) {
            slots.put(v, localKinds.size());
            localKinds.add(kindOfVar(v));
        }
        for (Var v : f.locals()) {
            slots.put(v, localKinds.size());
            localKinds.add(kindOfVar(v));
        }
        for (int id = 0; id < f.tempCount(); id++) {
            Temp t = new Temp(id);
            slots.put(t, localKinds.size());
            localKinds.add(kinds.getOrDefault(t, JvmTypes.INT));
        }
        tupleScratch = -1;
        boolean hasTupleCall = f.code().stream().anyMatch(i -> i instanceof Instr.TupleCall);
        int results = sig == null ? 1 : sig.resultCount();
        if (hasTupleCall) {
            if (results > 1 && opts.tupleAbi == TupleAbi.POJO) {
                tupleScratchKind = "L" + pojoName(f.name()) + ";";
            } else {
                tupleScratchKind = "[I";
            }
            tupleScratch = localKinds.size();
            localKinds.add(tupleScratchKind);
            Temp scratchKey = scratchTemp();
            slots.put(scratchKey, tupleScratch);
            kinds.put(scratchKey, MethodCode.kindOfDesc(tupleScratchKind));
        }

        
        StringBuilder descBuilder = new StringBuilder("(");
        for (Var p : f.params()) {
            descBuilder.append(kindOfVar(p).equals("I") ? "I" : "LImmutableIntArray;");
        }
        descBuilder.append(')');
        String resultDesc;
        if (results == 1) {
            String d = JvmTypes.descOf(sig.returnTypes().get(0));
            descBuilder.append(d);
            resultDesc = d;
        } else if (opts.tupleAbi == TupleAbi.POJO) {
            pojoMarker.put(f.name(), results);
            String d = "L" + pojoName(f.name()) + ";";
            descBuilder.append(d);
            resultDesc = d;
        } else {
            descBuilder.append("[I");
            resultDesc = "[I";
        }

        
        mc = new MethodCode(cp, localKinds);
        checkIterator = checks != null && checks.containsKey(f.name())
                ? checks.get(f.name()).iterator()
                : null;

        prologue(f);
        for (Instr instr : f.code()) {
            emit(instr);
        }

        byte[] codeAttr = mc.finish();
        methodEntries.add(new Cp.MethodEntry(0x0009 ,
                f.name(), descBuilder.toString(), codeAttr));

        List<String> paramDescs = new ArrayList<>();
        for (Var p : f.params()) {
            paramDescs.add(kindOfVar(p).equals("I") ? "I" : "LImmutableIntArray;");
        }
        List<String> resultDescs = new ArrayList<>();
        for (Ast.Param r : af.returns) {
            resultDescs.add(JvmTypes.descOf(ann.typeOf(r)));
        }
        List<String> resultNames = new ArrayList<>();
        for (Ast.Param r : af.returns) {
            resultNames.add(r.name);
        }
        String kind = results == 1
                ? (resultDescs.get(0).equals("I") ? "int" : "ImmutableIntArray")
                : (opts.tupleAbi == TupleAbi.POJO ? "POJO" : "int[]");
        MethodSummary summary = new MethodSummary(f.name(), descBuilder.toString(),
                paramDescs, resultDescs, resultNames, results, kind);
        currentFunction = null;
        irFunction = null;
        return summary;
    }

    private Temp scratchTemp() {
        return new Temp(Integer.MAX_VALUE - 1);
    }

    private String pojoName(String function) {
        return opts.className + "$" + function + "Ret";
    }

    private String kindOfVar(Var v) {
        return kinds.getOrDefault(v, JvmTypes.INT);
    }

    
    
    

    private void prologue(IrFunction f) {
        Set<String> params = new java.util.HashSet<>();
        for (Var p : f.params()) {
            params.add(p.name());
        }
        for (Map.Entry<Operand, Integer> e : slots.entrySet()) {
            if (e.getKey() instanceof Var v && params.contains(v.name())) {
                continue; 
            }
            initSlot(e.getValue());
        }
    }

    private void initSlot(int slot) {
        String kind = mc.localKinds.get(slot);
        if ("I".equals(kind)) {
            mc.constInt(0);
            mc.store(slot);
        } else if ("LImmutableIntArray;".equals(kind)) {
            
            mc.constInt(0);
            mc.newarrayTInt();
            mc.invokeStatic("ImmutableIntArray", "of", "([I)LImmutableIntArray;");
            mc.store(slot);
        } else if ("[I".equals(kind)) {
            mc.aconstNull();
            mc.store(slot);
        } else {
            mc.aconstNull(); 
            mc.store(slot);
        }
    }

    
    
    

    private void emit(Instr instr) {
        switch (instr) {
            case Instr.Label l -> mc.place(mc.label(l.name()));
            case Instr.ConstI c -> {
                mc.constInt((int) c.value());
                mc.store(slot(c.dst()));
            }
            case Instr.Move m -> {
                load(m.src());
                mc.store(slot(m.dst()));
            }
            case Instr.BinOp b -> emitBinop(b);
            case Instr.UnOp u -> {
                load(u.a());
                if ("-".equals(u.op())) {
                    mc.ineg();
                } else if ("not".equals(u.op())) {
                    
                    mc.constInt(1);
                    mc.binop(MethodCode.ISUB);
                } else {
                    throw new IllegalStateException("unknown unop " + u.op());
                }
                mc.store(slot(u.dst()));
            }
            case Instr.Index ix -> {
                load(ix.arr());
                load(ix.idx());
                mc.invokeVirtual("ImmutableIntArray", "get", "(I)I");
                mc.store(slot(ix.dst()));
            }
            case Instr.Length l -> {
                load(l.arr());
                mc.invokeVirtual("ImmutableIntArray", "length", "()I");
                mc.store(slot(l.dst()));
            }
            case Instr.Set s -> {
                load(s.arr());
                load(s.idx());
                load(s.val());
                mc.invokeVirtual("ImmutableIntArray", "with", "(II)LImmutableIntArray;");
                mc.store(slot(s.dst()));
            }
            case Instr.Call call -> emitCall(call);
            case Instr.TupleCall tc -> emitTupleCall(tc);
            case Instr.AssignVar av -> {
                load(av.src());
                mc.store(slot(av.dst()));
            }
            case Instr.TupleAssignVar tav -> {
                for (int i = 0; i < tav.dsts().size(); i++) {
                    mc.load(slot(tav.srcs().get(i)));
                    mc.store(slot(tav.dsts().get(i)));
                }
            }
            case Instr.Branch br -> {
                load(br.cond());
                mc.ifne(mc.label(br.thenLabel()));
                mc.goTo(mc.label(br.elseLabel()));
            }
            case Instr.Jump j -> mc.goTo(mc.label(j.target()));
            case Instr.Assert a -> emitCheck(a.cond(), "assert");
            case Instr.Assume a -> emitCheck(a.cond(), "assume");
            case Instr.Return r -> emitReturn();
            default -> throw new IllegalStateException("unsupported instr " + instr.mnemonic());
        }
    }

    private void emitBinop(Instr.BinOp b) {
        switch (b.op()) {
            case "+", "-", "*", "/" -> {
                load(b.a());
                load(b.b());
                mc.binop(switch (b.op()) {
                    case "+" -> MethodCode.IADD;
                    case "-" -> MethodCode.ISUB;
                    case "*" -> MethodCode.IMUL;
                    default -> MethodCode.IDIV;
                });
            }
            
            
            case "==", "!=", "<", "<=", ">", ">=" -> {
                load(b.a());
                load(b.b());
                MethodCode.Label lt = mc.newLabel();
                MethodCode.Label end = mc.newLabel();
                mc.ifCmp(b.op(), lt);
                mc.constInt(0);
                mc.goTo(end);
                mc.place(lt);
                mc.constInt(1);
                mc.place(end);
            }
            
            case "and" -> {
                load(b.a());
                load(b.b());
                mc.binop(MethodCode.IAND);
            }
            case "or" -> {
                load(b.a());
                load(b.b());
                mc.binop(MethodCode.IOR);
            }
            case "->" -> {
                
                mc.constInt(1);
                load(b.a());
                mc.binop(MethodCode.ISUB);
                load(b.b());
                mc.binop(MethodCode.IOR);
            }
            default -> throw new IllegalStateException("unknown binop " + b.op());
        }
        mc.store(slot(b.dst()));
    }

    private void emitCall(Instr.Call call) {
        switch (call.fname()) {
            case "length" -> {
                load(call.args().get(0));
                mc.invokeVirtual("ImmutableIntArray", "length", "()I");
            }
            case "set" -> {
                load(call.args().get(0));
                load(call.args().get(1));
                load(call.args().get(2));
                mc.invokeVirtual("ImmutableIntArray", "with", "(II)LImmutableIntArray;");
            }
            default -> {
                Signature sig = sigs.get(call.fname());
                if (sig == null) {
                    errors.add("функция '" + currentFunction + "': вызов неизвестной '"
                            + call.fname() + "'");
                    return;
                }
                String desc = JvmTypes.methodDesc(sig) + JvmTypes.descOf(sig.returnTypes().get(0));
                for (Operand arg : call.args()) {
                    load(arg);
                }
                mc.invokeStatic(opts.className, call.fname(), desc);
            }
        }
        mc.store(slot(call.dst()));
    }

    private void emitTupleCall(Instr.TupleCall tc) {
        Signature sig = sigs.get(tc.fname());
        if (sig == null) {
            errors.add("функция '" + currentFunction + "': tcall неизвестной '" + tc.fname() + "'");
            return;
        }
        String tupleDesc;
        if (sig.resultCount() == 1) {
            tupleDesc = JvmTypes.descOf(sig.returnTypes().get(0));
        } else if (opts.tupleAbi == TupleAbi.POJO) {
            tupleDesc = "L" + pojoName(tc.fname()) + ";";
        } else {
            tupleDesc = "[I";
        }
        String callDesc = JvmTypes.methodDesc(sig) + tupleDesc;
        for (Operand arg : tc.args()) {
            load(arg);
        }
        mc.invokeStatic(opts.className, tc.fname(), callDesc);
        mc.store(tupleScratch);

        for (int i = 0; i < tc.dsts().size(); i++) {
            mc.load(tupleScratch);
            if ("[I".equals(tupleScratchKind)) {
                mc.constInt(i);
                mc.iaload();
            } else {
                
                Ast.Function callee = functions.get(tc.fname());
                String getter = callee.returns.get(i).name;
                mc.invokeVirtual(pojoName(tc.fname()), getter, "()I");
            }
            mc.store(slot(tc.dsts().get(i)));
        }
    }

    private void emitReturn() {
        List<Var> rets = irFunction.returns();
        if (rets.size() == 1) {
            String kind = kindOfVar(rets.get(0));
            mc.load(slot(rets.get(0)));
            if ("I".equals(kind)) {
                mc.ireturn();
            } else {
                mc.areturn();
            }
            return;
        }
        if (opts.tupleAbi == TupleAbi.POJO) {
            String pojo = pojoName(currentFunction);
            StringBuilder ctor = new StringBuilder("(");
            mc.newClass(pojo);
            mc.dup();
            for (Var r : rets) {
                mc.load(slot(r));
                ctor.append("I");
            }
            ctor.append(")V");
            mc.invokeSpecial(pojo, "<init>", ctor.toString());
            mc.areturn();
        } else {
            mc.constInt(rets.size());
            mc.newarrayTInt();
            for (int i = 0; i < rets.size(); i++) {
                mc.dup();
                mc.constInt(i);
                mc.load(slot(rets.get(i)));
                mc.iastore();
            }
            mc.areturn();
        }
    }

    
    
    

    private void emitCheck(Operand cond, String instrKind) {
        if (!opts.runtimeAsserts) {
            return; 
        }
        if (checkIterator == null || !checkIterator.hasNext()) {
            errors.add("функция '" + currentFunction + "': таблица проверок не согласована с IR ("
                    + instrKind + ")");
            return;
        }
        ChecksInstrumenter.Check check = checkIterator.next();
        boolean recordIsAssume = check.kind().equals("assume") || check.kind().equals("requires");
        if ("assume".equals(instrKind) != recordIsAssume) {
            errors.add("функция '" + currentFunction + "': несоответствие вида проверки: IR="
                    + instrKind + ", таблица=" + check.kind());
        }
        load(cond);
        MethodCode.Label pass = mc.newLabel();
        mc.ifne(pass);
        
        mc.newClass("java/lang/AssertionError");
        mc.dup();
        mc.ldcString(check.message(currentFunction));
        mc.invokeSpecial("java/lang/AssertionError", "<init>", "(Ljava/lang/Object;)V"); 
        mc.athrow();
        mc.place(pass);
    }

    
    
    

    private int slot(Operand op) {
        Integer s = slots.get(op);
        if (s == null) {
            throw new IllegalStateException("нет слота для " + op + " в '" + currentFunction + "'");
        }
        return s;
    }

    private void load(Operand op) {
        if (op instanceof Const c) {
            mc.constInt((int) c.value());
        } else {
            mc.load(slot(op));
        }
    }

    
    
    

    private byte[] pojoClass(String pojo, Ast.Function af) {
        Cp p = new Cp();
        List<Cp.FieldEntry> fields = new ArrayList<>();
        List<Cp.MethodEntry> methods = new ArrayList<>();

        
        for (Ast.Param r : af.returns) {
            fields.add(new Cp.FieldEntry(0x0011, r.name, "I"));
        }

        
        {
            StringBuilder desc = new StringBuilder("(");
            for (int i = 0; i < af.returns.size(); i++) {
                desc.append('I');
            }
            desc.append(")V");
            List<String> locals = new ArrayList<>();
            locals.add(pojo);            
            for (int i = 0; i < af.returns.size(); i++) {
                locals.add("I");
            }
            MethodCode ctor = new MethodCode(p, locals);
            ctor.load(0);
            ctor.invokeSpecial("java/lang/Object", "<init>", "()V");
            for (int i = 0; i < af.returns.size(); i++) {
                ctor.load(0);
                ctor.load(i + 1);
                ctor.putField(pojo, af.returns.get(i).name, "I");
            }
            ctor.returnVoid();
            methods.add(new Cp.MethodEntry(0x0001, "<init>", desc.toString(), ctor.finish()));
        }

        
        for (Ast.Param r : af.returns) {
            MethodCode getter = new MethodCode(p, List.of(pojo));
            getter.load(0);
            getter.getField(pojo, r.name, "I");
            getter.ireturn();
            methods.add(new Cp.MethodEntry(0x0001, r.name, "()I", getter.finish()));
        }

        return p.classFile(0x0031, pojo, "java/lang/Object", fields, methods, opts.className + ".funny");
    }
}
