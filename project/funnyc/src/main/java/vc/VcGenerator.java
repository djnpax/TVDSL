package vc;

import ast.Ast;
import annotated.AnnotatedAst;
import types.IntArrayType;
import types.IntType;
import types.Signature;
import types.Type;
import types.TypeLogic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;






























public final class VcGenerator {

    
    public record Obligation(String function, String smt) {
    }

    
    
    

    private sealed interface Term permits Sym, Num, Arith, Neg, Cmp, And, Or, Impl, Not,
            Forall, Exists, BoolLit {
    }

    private record Sym(String name) implements Term {
    }

    private record Num(long value) implements Term {
    }

    private record Arith(String op, Term a, Term b) implements Term {
    }

    private record Neg(Term a) implements Term {
    }

    private record Cmp(String op, Term a, Term b) implements Term {
    }

    private record And(Term a, Term b) implements Term {
    }

    private record Or(Term a, Term b) implements Term {
    }

    private record Impl(Term a, Term b) implements Term {
    }

    private record Not(Term a) implements Term {
    }

    private record Forall(String sym, Term body) implements Term {
    }

    private record Exists(String sym, Term body) implements Term {
    }

    private record BoolLit(boolean value) implements Term {
    }

    
    
    

    
    private record Obl(String name, Term term) {
    }

    private final class Fn {
        final Ast.Function function;
        final Signature signature;
        final Map<String, Ast.Function> byName;
        final Map<String, Ast.FormulaDecl> formulas;
        final Map<String, Signature> sigs;
        final AnnotatedAst ann;
        final Set<String> declared = new LinkedHashSet<>();
        final List<String> errors;
        final List<Obl> obligations = new ArrayList<>();
        int fresh;
        int expansionDepth;

        Fn(Ast.Function function, Signature signature, Ast.Module module,
           Map<String, Signature> sigs, AnnotatedAst ann, List<String> errors) {
            this.function = function;
            this.signature = signature;
            this.sigs = sigs;
            this.ann = ann;
            this.errors = errors;
            this.byName = new HashMap<>();
            for (Ast.Function f : module.functions) {
                byName.put(f.name, f);
            }
            this.formulas = new HashMap<>();
            for (Ast.FormulaDecl d : module.formulas) {
                formulas.put(d.name, d);
            }
        }

        Term symbol(String hint) {
            String name = "u" + (fresh++) + "_" + sanitize(hint);
            declared.add(name);
            return new Sym(name);
        }
    }

    
    
    

    public static List<Obligation> generate(Ast.Module module, AnnotatedAst ann,
                                            List<String> errors) {
        List<Obligation> out = new ArrayList<>();
        VcGenerator gen = new VcGenerator();
        for (Ast.Function f : module.functions) {
            var a = ann.peek(f);
            Signature sig = a != null ? a.signature() : null;
            if (sig == null) {
                errors.add("VC: нет сигнатуры функции '" + f.name + "'");
                continue;
            }
            List<String> fnErrors = new ArrayList<>();
            String smt = gen.functionVc(module, f, sig, ann, fnErrors);
            if (smt == null) {
                for (String e : fnErrors) {
                    
                    errors.add("VC-skip " + e);
                }
                continue;
            }
            out.add(new Obligation(f.name, smt));
        }
        return out;
    }

    private String functionVc(Ast.Module module, Ast.Function f, Signature sig,
                              AnnotatedAst ann, List<String> errors) {
        Fn fn = new Fn(f, sig, module, collectSigs(module, ann), ann, errors);

        
        for (Ast.Param p : f.params) {
            if (!isInt(ann.typeOf(p))) {
                errors.add(f.name + ": параметр '" + p.name + "' не int (VC-подмножество без массивов)");
                return null;
            }
        }
        for (Ast.Param r : f.returns) {
            if (!isInt(ann.typeOf(r))) {
                errors.add(f.name + ": результат '" + r.name + "' не int");
                return null;
            }
        }
        for (Ast.Local l : f.uses) {
            Type t = TypeLogic.resolve(ann.typeOf(l));
            if (t instanceof IntArrayType) {
                errors.add(f.name + ": локальная '" + l.name + "' — массив");
                return null;
            }
        }

        
        for (Ast.Param p : f.params) {
            fn.declared.add("v_" + p.name);
        }
        for (Ast.Param r : f.returns) {
            fn.declared.add("v_" + r.name);
        }
        for (Ast.Local l : f.uses) {
            fn.declared.add("v_" + l.name);
        }

        
        Term pre = f.requires != null ? predicate(f.requires, fn, new HashMap<>(), new LinkedHashSet<>())
                : new BoolLit(true);
        Term post = f.ensures != null ? predicate(f.ensures, fn, new HashMap<>(), new LinkedHashSet<>())
                : new BoolLit(false); 
        Term wp = wpBlock(f.body, fn, post, new LinkedHashSet<>());
        fn.obligations.add(0, new Obl("requires ⇒ wp(тело, ensures)", new Impl(pre, wp)));

        StringBuilder sb = new StringBuilder();
        sb.append("; VC для функции '").append(f.name).append("' — funnyc --smt\n");
        sb.append("; обязательства: requires ⇒ wp(тела, ensures), вход в инварианты циклов,\n");
        sb.append("; сохранность инвариантов, выход из циклов. Частичная корректность.\n");
        sb.append("; ВСЕ check-sat должны быть unsat (доказано); любой sat — контрпример.\n");
        
        
        
        for (String d : fn.declared) {
            sb.append("(declare-fun ").append(d).append(" () Int)\n");
        }
        for (int i = 0; i < fn.obligations.size(); i++) {
            Obl o = fn.obligations.get(i);
            sb.append("; [" ).append(i + 1).append("/").append(fn.obligations.size()).append("] ")
                    .append(o.name()).append("\n");
            sb.append("(push 1)\n");
            sb.append("(assert ").append(render(new Not(o.term()))).append(")\n");
            sb.append("(check-sat)\n");
            sb.append("(get-model)\n");
            sb.append("(pop 1)\n");
        }
        return sb.toString();
    }

    private static Map<String, Signature> collectSigs(Ast.Module module, AnnotatedAst ann) {
        Map<String, Signature> sigs = new HashMap<>();
        for (Ast.Function f : module.functions) {
            var a = ann.peek(f);
            if (a != null && a.signature() != null) {
                sigs.put(f.name, a.signature());
            }
        }
        return sigs;
    }

    private static boolean isInt(Type t) {
        return TypeLogic.resolve(t) instanceof IntType;
    }

    
    
    

    private Term wpBlock(Ast.Node s, Fn fn, Term q, Set<String> activeFormulas) {
        if (s instanceof Ast.Block b) {
            Term acc = q;
            for (int i = b.statements.size() - 1; i >= 0; i--) {
                acc = wpStmt(b.statements.get(i), fn, acc, activeFormulas);
            }
            return acc;
        }
        return wpStmt(s, fn, q, activeFormulas);
    }

    private Term wpStmt(Ast.Node s, Fn fn, Term q, Set<String> activeFormulas) {
        if (s instanceof Ast.Assign a) {
            List<Term> reqs = new ArrayList<>();
            List<Term> enss = new ArrayList<>();
            Term value = expr(a.value, fn, reqs, enss, activeFormulas);
            Term body = subst(q, "v_" + a.target, value);
            Term result = body;
            for (Term ens : enss) {
                result = new Impl(ens, result);
            }
            for (Term req : reqs) {
                result = new And(req, result);
            }
            return result;
        }
        if (s instanceof Ast.TupleAssign ta) {
            if (!(ta.value instanceof Ast.Call call)) {
                return q; 
            }
            List<Term> reqs = new ArrayList<>();
            List<Term> enss = new ArrayList<>();
            List<Term> args = new ArrayList<>();
            for (Ast.Node arg : call.args) {
                args.add(expr(arg, fn, reqs, enss, activeFormulas));
            }
            Ast.Function callee = fn.byName.get(call.name);
            Signature sig = fn.sigs.get(call.name);
            if (callee == null || sig == null) {
                fn.errors.add("VC " + fn.function.name + ": вызов неизвестной функции '" + call.name + "'");
                return q;
            }
            Map<String, Term> retTerms = new HashMap<>();
            for (int i = 0; i < sig.resultCount() && i < ta.targets.size(); i++) {
                Term u = fn.symbol(call.name + "_ret" + i);
                retTerms.put("v_" + ta.targets.get(i), u);
            }
            Term body = q;
            for (Map.Entry<String, Term> e : retTerms.entrySet()) {
                body = subst(body, e.getKey(), e.getValue());
            }
            
            for (Term req : contract(callee, args, null, fn, activeFormulas, true)) {
                body = new And(req, body);
            }
            for (Term ens : contract(callee, args, retTerms.values().toArray(new Term[0]),
                    fn, activeFormulas, false)) {
                body = new Impl(ens, body);
            }
            for (Term extra : enss) {
                body = new Impl(extra, body);
            }
            for (Term req : reqs) {
                body = new And(req, body);
            }
            return body;
        }
        if (s instanceof Ast.Assert a) {
            return new And(predicate(a.condition, fn, new HashMap<>(), activeFormulas), q);
        }
        if (s instanceof Ast.Assume a) {
            return new Impl(predicate(a.condition, fn, new HashMap<>(), activeFormulas), q);
        }
        if (s instanceof Ast.If i) {
            Term cond = predicate(i.condition, fn, new HashMap<>(), activeFormulas);
            Term thenWp = wpBlock(i.thenBranch, fn, q, activeFormulas);
            Term elseWp = i.elseBranch != null
                    ? wpBlock(i.elseBranch, fn, q, activeFormulas)
                    : q;
            return new And(new Impl(cond, thenWp), new Impl(new Not(cond), elseWp));
        }
        if (s instanceof Ast.While w) {
            Term cond = predicate(w.condition, fn, new HashMap<>(), activeFormulas);
            Term inv = w.invariant != null
                    ? predicate(w.invariant, fn, new HashMap<>(), activeFormulas)
                    : new BoolLit(true);
            
            
            
            
            Term bodyWp = wpBlock(w.body, fn, inv, activeFormulas);
            fn.obligations.add(new Obl("сохранность инварианта цикла в '" + fn.function.name + "'",
                    new Impl(new And(inv, cond), bodyWp)));
            fn.obligations.add(new Obl("выход из цикла в '" + fn.function.name + "'",
                    new Impl(new And(inv, new Not(cond)), q)));
            
            
            
            return inv;
        }
        return q;
    }

    



    private List<Term> contract(Ast.Function callee, List<Term> args, Term[] rets,
                                Fn fn, Set<String> activeFormulas, boolean requires) {
        if (requires) {
            if (callee.requires == null) {
                return List.of();
            }
            Map<String, Term> env = new HashMap<>();
            for (int i = 0; i < callee.params.size() && i < args.size(); i++) {
                env.put("v_" + callee.params.get(i).name, args.get(i));
            }
            return List.of(substEnv(predicate(callee.requires, fn, new HashMap<>(), activeFormulas), env));
        }
        if (callee.ensures == null) {
            
            return List.of(new BoolLit(false));
        }
        Map<String, Term> env = new HashMap<>();
        for (int i = 0; i < callee.params.size() && i < args.size(); i++) {
            env.put("v_" + callee.params.get(i).name, args.get(i));
        }
        for (int i = 0; i < callee.returns.size() && rets != null && i < rets.length; i++) {
            env.put("v_" + callee.returns.get(i).name, rets[i]);
        }
        return List.of(substEnv(predicate(callee.ensures, fn, new HashMap<>(), activeFormulas), env));
    }

    
    
    

    private Term expr(Ast.Node e, Fn fn, List<Term> reqs, List<Term> enss,
                      Set<String> activeFormulas) {
        if (e instanceof Ast.IntLit lit) {
            return new Num(Long.parseLong(lit.text));
        }
        if (e instanceof Ast.Var v) {
            return new Sym("v_" + v.name);
        }
        if (e instanceof Ast.Unary u && "-".equals(u.op)) {
            return new Neg(expr(u.inner, fn, reqs, enss, activeFormulas));
        }
        if (e instanceof Ast.Binary b && isArith(b.op)) {
            Term l = expr(b.left, fn, reqs, enss, activeFormulas);
            Term r = expr(b.right, fn, reqs, enss, activeFormulas);
            return new Arith(b.op, l, r);
        }
        if (e instanceof Ast.Call c) {
            Ast.Function callee = fn.byName.get(c.name);
            Signature sig = fn.sigs.get(c.name);
            if (callee == null || sig == null) {
                fn.errors.add("VC " + fn.function.name + ": вызов '" + c.name
                        + "' вне VC-подмножества (массивы/builtin)");
                return new Num(0);
            }
            List<Term> args = new ArrayList<>();
            for (Ast.Node arg : c.args) {
                args.add(expr(arg, fn, reqs, enss, activeFormulas));
            }
            Term u = fn.symbol(c.name + "_ret");
            reqs.addAll(contract(callee, args, null, fn, activeFormulas, true));
            enss.addAll(contract(callee, args, new Term[]{u}, fn, activeFormulas, false));
            return u;
        }
        fn.errors.add("VC " + fn.function.name + ": выражение вне VC-подмножества");
        return new Num(0);
    }

    private Term predicate(Ast.Node p, Fn fn, Map<String, Term> env,
                           Set<String> activeFormulas) {
        if (p instanceof Ast.BoolLit b) {
            return new BoolLit(b.value);
        }
        if (p instanceof Ast.Binary b && isArith(b.op)) {
            
            return binary(b, fn, env, activeFormulas);
        }
        if (p instanceof Ast.Binary b) {
            return binary(b, fn, env, activeFormulas);
        }
        if (p instanceof Ast.Unary u) {
            if ("not".equals(u.op)) {
                return new Not(predicate(u.inner, fn, env, activeFormulas));
            }
            Term inner = expr(u, fn, new ArrayList<>(), new ArrayList<>(), activeFormulas);
            return new Cmp(">", inner, new Num(0));
        }
        if (p instanceof Ast.Quant q) {
            String sym = "u" + (fn.fresh++) + "_" + sanitize(q.varName);
            fn.declared.add(sym);
            Map<String, Term> shadow = new HashMap<>(env);
            shadow.put("v_" + q.varName, new Sym(sym));
            Term body = predicate(q.body, fn, shadow, activeFormulas);
            return q.universal ? new Forall(sym, body) : new Exists(sym, body);
        }
        if (p instanceof Ast.FormulaRef fr) {
            Ast.FormulaDecl decl = fn.formulas.get(fr.name);
            if (decl == null) {
                fn.errors.add("VC " + fn.function.name + ": ссылка на неизвестную формулу '" + fr.name + "'");
                return new BoolLit(false);
            }
            if (activeFormulas.contains(fr.name)) {
                fn.errors.add("VC: рекурсивная формула '" + fr.name + "'");
                return new BoolLit(false);
            }
            Set<String> nested = new LinkedHashSet<>(activeFormulas);
            nested.add(fr.name);
            Map<String, Term> args = new HashMap<>(env);
            for (int i = 0; i < decl.params.size() && i < fr.args.size(); i++) {
                Term argTerm = expr(fr.args.get(i), fn, new ArrayList<>(), new ArrayList<>(), nested);
                args.put("v_" + decl.params.get(i).name, argTerm);
            }
            return substEnv(predicate(decl.body, fn, args, nested), args);
        }
        if (p instanceof Ast.IntLit lit) {
            
            return new Cmp(">", new Num(Long.parseLong(lit.text)), new Num(0));
        }
        if (p instanceof Ast.Var v) {
            
            Term t = expr(v, fn, new ArrayList<>(), new ArrayList<>(), activeFormulas);
            return new Cmp(">", t, new Num(0));
        }
        if (p instanceof Ast.Call c) {
            Term t = expr(c, fn, new ArrayList<>(), new ArrayList<>(), activeFormulas);
            return new Cmp(">", t, new Num(0));
        }
        fn.errors.add("VC " + fn.function.name + ": узел вне VC-подмножества");
        return new BoolLit(false);
    }

    private Term binary(Ast.Binary b, Fn fn, Map<String, Term> env, Set<String> activeFormulas) {
        if (isArith(b.op)) {
            return exprArith(b, fn, env, activeFormulas);
        }
        switch (b.op) {
            case "and" -> {
                return new And(predicate(b.left, fn, env, activeFormulas),
                        predicate(b.right, fn, env, activeFormulas));
            }
            case "or" -> {
                return new Or(predicate(b.left, fn, env, activeFormulas),
                        predicate(b.right, fn, env, activeFormulas));
            }
            case "->" -> {
                return new Impl(predicate(b.left, fn, env, activeFormulas),
                        predicate(b.right, fn, env, activeFormulas));
            }
            case "==", "!=", "<", "<=", ">", ">=" -> {
                Term l = exprArithOrTerm(b.left, fn, env, activeFormulas);
                Term r = exprArithOrTerm(b.right, fn, env, activeFormulas);
                String op = b.op.equals("==") ? "=" : b.op;
                return new Cmp(op, l, r);
            }
            default -> {
                fn.errors.add("VC " + fn.function.name + ": оператор '" + b.op + "' вне подмножества");
                return new BoolLit(false);
            }
        }
    }

    private Term exprArithOrTerm(Ast.Node e, Fn fn, Map<String, Term> env, Set<String> activeFormulas) {
        if (e instanceof Ast.Binary b && isArith(b.op)) {
            return exprArith(b, fn, env, activeFormulas);
        }
        if (e instanceof Ast.IntLit lit) {
            return new Num(Long.parseLong(lit.text));
        }
        if (e instanceof Ast.Var v) {
            String name = "v_" + v.name;
            Term mapped = env.get(name);
            if (mapped != null) {
                return mapped;
            }
            return new Sym(name);
        }
        if (e instanceof Ast.Unary u && "-".equals(u.op)) {
            return new Neg(exprArithOrTerm(u.inner, fn, env, activeFormulas));
        }
        if (e instanceof Ast.Call c) {
            Ast.Function callee = fn.byName.get(c.name);
            if (callee == null) {
                fn.errors.add("VC " + fn.function.name + ": вызов '" + c.name + "' вне подмножества");
                return new Num(0);
            }
            List<Term> reqs = new ArrayList<>();
            List<Term> enss = new ArrayList<>();
            Term t = expr(c, fn, reqs, enss, activeFormulas);
            return t; 
        }
        return expr(e, fn, new ArrayList<>(), new ArrayList<>(), activeFormulas);
    }

    private Term exprArith(Ast.Binary b, Fn fn, Map<String, Term> env, Set<String> activeFormulas) {
        Term l = exprArithOrTerm(b.left, fn, env, activeFormulas);
        Term r = exprArithOrTerm(b.right, fn, env, activeFormulas);
        return new Arith(b.op, l, r);
    }

    
    
    

    private static Term subst(Term t, String symbol, Term replacement) {
        if (t instanceof Sym s) {
            return s.name().equals(symbol) ? replacement : s;
        }
        if (t instanceof Num) {
            return t;
        }
        if (t instanceof Arith a) {
            return new Arith(a.op(), subst(a.a(), symbol, replacement), subst(a.b(), symbol, replacement));
        }
        if (t instanceof Neg n) {
            return new Neg(subst(n.a(), symbol, replacement));
        }
        if (t instanceof Cmp c) {
            return new Cmp(c.op(), subst(c.a(), symbol, replacement), subst(c.b(), symbol, replacement));
        }
        if (t instanceof And x) {
            return new And(subst(x.a(), symbol, replacement), subst(x.b(), symbol, replacement));
        }
        if (t instanceof Or x) {
            return new Or(subst(x.a(), symbol, replacement), subst(x.b(), symbol, replacement));
        }
        if (t instanceof Impl x) {
            return new Impl(subst(x.a(), symbol, replacement), subst(x.b(), symbol, replacement));
        }
        if (t instanceof Not x) {
            return new Not(subst(x.a(), symbol, replacement));
        }
        if (t instanceof Forall q) {
            if (q.sym().equals(symbol)) {
                return q; 
            }
            return new Forall(q.sym(), subst(q.body(), symbol, replacement));
        }
        if (t instanceof Exists q) {
            if (q.sym().equals(symbol)) {
                return q;
            }
            return new Exists(q.sym(), subst(q.body(), symbol, replacement));
        }
        return t; 
    }

    private static Term substEnv(Term t, Map<String, Term> env) {
        if (t instanceof Sym s) {
            Term mapped = env.get(s.name());
            return mapped != null ? mapped : s;
        }
        if (t instanceof Num) {
            return t;
        }
        if (t instanceof Arith a) {
            return new Arith(a.op(), substEnv(a.a(), env), substEnv(a.b(), env));
        }
        if (t instanceof Neg n) {
            return new Neg(substEnv(n.a(), env));
        }
        if (t instanceof Cmp c) {
            return new Cmp(c.op(), substEnv(c.a(), env), substEnv(c.b(), env));
        }
        if (t instanceof And x) {
            return new And(substEnv(x.a(), env), substEnv(x.b(), env));
        }
        if (t instanceof Or x) {
            return new Or(substEnv(x.a(), env), substEnv(x.b(), env));
        }
        if (t instanceof Impl x) {
            return new Impl(substEnv(x.a(), env), substEnv(x.b(), env));
        }
        if (t instanceof Not x) {
            return new Not(substEnv(x.a(), env));
        }
        if (t instanceof Forall q) {
            Map<String, Term> reduced = new HashMap<>(env);
            reduced.remove(q.sym());
            return new Forall(q.sym(), substEnv(q.body(), reduced));
        }
        if (t instanceof Exists q) {
            Map<String, Term> reduced = new HashMap<>(env);
            reduced.remove(q.sym());
            return new Exists(q.sym(), substEnv(q.body(), reduced));
        }
        return t;
    }

    
    

    
    
    

    private static String render(Term t) {
        if (t instanceof Sym s) {
            return s.name();
        }
        if (t instanceof Num n) {
            return Long.toString(n.value());
        }
        if (t instanceof Arith a) {
            String op = a.op().equals("/") ? "div" : a.op();
            return "(" + op + " " + render(a.a()) + " " + render(a.b()) + ")";
        }
        if (t instanceof Neg n) {
            return "(- " + render(n.a()) + ")";
        }
        if (t instanceof Cmp c) {
            
            String op = c.op().equals("!=") ? "distinct" : c.op();
            return "(" + op + " " + render(c.a()) + " " + render(c.b()) + ")";
        }
        if (t instanceof And x) {
            return "(and " + render(x.a()) + " " + render(x.b()) + ")";
        }
        if (t instanceof Or x) {
            return "(or " + render(x.a()) + " " + render(x.b()) + ")";
        }
        if (t instanceof Impl x) {
            return "(=> " + render(x.a()) + " " + render(x.b()) + ")";
        }
        if (t instanceof Not x) {
            return "(not " + render(x.a()) + ")";
        }
        if (t instanceof Forall q) {
            return "(forall ((" + q.sym() + " Int)) " + render(q.body()) + ")";
        }
        if (t instanceof Exists q) {
            return "(exists ((" + q.sym() + " Int)) " + render(q.body()) + ")";
        }
        if (t instanceof BoolLit b) {
            return b.value() ? "true" : "false";
        }
        throw new IllegalStateException("render: unknown term");
    }

    private static boolean isArith(String op) {
        return op.equals("+") || op.equals("-") || op.equals("*") || op.equals("/");
    }

    private static String sanitize(String name) {
        StringBuilder sb = new StringBuilder();
        for (char c : name.toCharArray()) {
            sb.append(Character.isJavaIdentifierPart(c) ? c : '_');
        }
        return sb.toString();
    }

    private VcGenerator() {
    }
}
