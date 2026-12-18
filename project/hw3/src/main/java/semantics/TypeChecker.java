package semantics;

import ast.Ast;
import annotated.AnnotatedAst;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import symbol.Symbol;
import symbol.SymbolTable;
import types.ErrorType;
import types.IntArrayType;
import types.IntType;
import types.PredType;
import types.Signature;
import types.Type;
import types.TypeLogic;
import types.TypeVar;


























public final class TypeChecker {
    private final ErrorReporter errors;
    private final SymbolTable moduleTable;
    private final AnnotatedAst annotated;
    private final List<FunctionInfo> functions;
    private final List<FormulaInfo> formulas;
    private final boolean bonusInference;

    private SymbolTable functionTable;
    private FunctionInfo currentFunction;
    private Signature currentSignature;

    public TypeChecker(ErrorReporter errors,
                       SymbolTable moduleTable,
                       AnnotatedAst annotated,
                       List<FunctionInfo> functions,
                       List<FormulaInfo> formulas,
                       boolean bonusInference) {
        this.errors = errors;
        this.moduleTable = moduleTable;
        this.annotated = annotated;
        this.functions = functions;
        this.formulas = formulas;
        this.bonusInference = bonusInference;
    }

    public void check() {
        for (FunctionInfo info : functions) {
            checkFunction(info);
        }
        for (FormulaInfo info : formulas) {
            checkFormula(info);
        }
    }

    
    public Symbol resolveSymbol(Ast.Var v) {
        if (functionTable != null) {
            Optional<Symbol> s = functionTable.lookup(v.name);
            if (s.isPresent()) {
                return s.get();
            }
        }
        return moduleTable.lookup(v.name).orElse(null);
    }

    private void checkFunction(FunctionInfo info) {
        Ast.Function f = info.function();
        currentFunction = info;
        currentSignature = info.signature();

        
        annotated.setSignature(f, info.signature());

        
        functionTable = new SymbolTable();
        functionTable.push("module");
        
        
        for (Symbol ms : moduleTable.current().bindings().values()) {
            functionTable.current().insert(ms);
        }
        functionTable.push("function " + f.name);

        
        for (Ast.Param p : f.params) {
            Type t = FunctionSignaturesPass.typeFromString(p.type, p);
            Symbol sym = Symbol.param(p.name, t, p.line, p.column);
            registerDecl(p.name, sym, p);
            annotated.setSymbol(p, sym);
            annotated.setType(p, t);
        }

        
        for (Ast.Param r : f.returns) {
            Type t = FunctionSignaturesPass.typeFromString(r.type, r);
            Symbol sym = Symbol.result(r.name, t, r.line, r.column);
            registerDecl(r.name, sym, r);
            annotated.setSymbol(r, sym);
            annotated.setType(r, t);
        }

        
        
        
        List<Symbol> localSymbols = new ArrayList<>();
        for (Ast.Local l : f.uses) {
            Type t;
            if (l.type != null) {
                t = FunctionSignaturesPass.typeFromString(l.type, l);
            } else {
                if (!bonusInference) {
                    errors.report(l.line, l.column,
                            "локальная переменная '" + l.name
                                    + "' без аннотации типа — вывод типов отключён (бонус)");
                    t = ErrorType.INSTANCE;
                } else {
                    t = new TypeVar();
                }
            }
            Symbol sym = Symbol.local(l.name, t, l.line, l.column);
            registerDecl(l.name, sym, l);
            annotated.setSymbol(l, sym);
            annotated.setType(l, t);
            localSymbols.add(sym);
        }

        
        if (f.requires != null) {
            checkPredicate(f.requires, "requires");
        }

        
        if (f.ensures != null) {
            checkPredicate(f.ensures, "ensures");
        }

        
        
        checkBody(f.body);

        
        Set<String> defined = new HashSet<>();
        for (Ast.Param p : f.params) {
            defined.add(p.name);
        }
        
        
        
        
        
        for (Ast.Param r : f.returns) {
            if (isPreinitializedArray(r)) {
                defined.add(r.name);
            }
        }
        for (Ast.Local l : f.uses) {
            if (isPreinitializedArray(l)) {
                defined.add(l.name);
            }
        }
        new DefiniteAssignment(errors, this).analyze(f, defined);

        
        
        for (Symbol ls : localSymbols) {
            Type t = ls.type();
            if (t instanceof TypeVar tv) {
                Type r = tv.resolve();
                if (r instanceof TypeVar) {
                    errors.report(ls.line(), ls.column(),
                            "не удалось вывести тип локальной переменной '" + ls.name()
                                    + "': нет ограничивающих использований");
                }
            }
        }

        
        functionTable.pop();
        functionTable.pop();
        functionTable = null;
        currentFunction = null;
        currentSignature = null;
    }

    





    private void checkFormula(FormulaInfo info) {
        Ast.FormulaDecl d = info.decl();
        annotated.setSignature(d, info.signature());

        functionTable = new SymbolTable();
        functionTable.push("module");
        for (Symbol ms : moduleTable.current().bindings().values()) {
            functionTable.current().insert(ms);
        }
        functionTable.push("formula " + d.name);

        for (Ast.Param p : d.params) {
            Type t = FunctionSignaturesPass.typeFromString(p.type, p);
            Symbol sym = Symbol.param(p.name, t, p.line, p.column);
            registerDecl(p.name, sym, p);
            annotated.setSymbol(p, sym);
            annotated.setType(p, t);
        }

        checkPredicate(d.body, "formula");

        functionTable.pop();
        functionTable.pop();
        functionTable = null;
    }

    
    private boolean isPreinitializedArray(Ast.Node decl) {
        Type t = annotated.typeOf(decl);
        return t != null && TypeLogic.resolve(t) instanceof IntArrayType;
    }

    






    private void registerDecl(String name, Symbol sym, Ast.Node node) {
        
        if (functionTable.current().lookupLocal(name).isPresent()) {
            Symbol prev = functionTable.current().lookupLocal(name).get();
            errors.report(node.line, node.column,
                    "повторное объявление имени '" + name + "' в области видимости функции"
                            + " (предыдущее: " + prev.position() + ")");
            return;
        }
        
        
        
        
        
        Optional<Symbol> outer = functionTable.lookupExcludingCurrent(name);
        if (outer.isPresent()) {
            Symbol prev = outer.get();
            if (prev.kind() != Symbol.Kind.FUNCTION) {
                errors.report(node.line, node.column,
                        "запрещённое затенение: имя '" + name
                                + "' уже видно во внешней области (" + prev.kindLabel()
                                + ", объявление: " + prev.position() + ")");
                return;
            }
        }
        functionTable.insert(sym);
    }

    
    
    

    private void checkPredicate(Ast.Node pred, String context) {
        Type t = inferExprType(pred, true);
        if (!t.isError() && !(t instanceof PredType)) {
            errors.report(pred.line, pred.column,
                    "в " + context + " ожидается предикат, найден " + t.pretty());
        }
        annotated.setType(pred, t);
        annotated.setSortPred(pred);
    }

    
    
    

    private void checkBody(Ast.Node body) {
        checkStmt(body);
    }

    private void checkStmt(Ast.Node stmt) {
        if (stmt instanceof Ast.Block b) {
            for (Ast.Node s : b.statements) {
                checkStmt(s);
            }
            return;
        }
        if (stmt instanceof Ast.Assign a) {
            checkAssign(a);
            return;
        }
        if (stmt instanceof Ast.TupleAssign ta) {
            checkTupleAssign(ta);
            return;
        }
        if (stmt instanceof Ast.If i) {
            Type condType = inferExprType(i.condition, true);
            if (!condType.isError() && !(condType instanceof PredType)) {
                errors.report(i.condition.line, i.condition.column,
                        "условие if должно быть предикатом, найден " + condType.pretty());
            }
            annotated.setType(i.condition, condType);
            annotated.setSortPred(i.condition);
            checkStmt(i.thenBranch);
            if (i.elseBranch != null) {
                checkStmt(i.elseBranch);
            }
            return;
        }
        if (stmt instanceof Ast.While w) {
            Type condType = inferExprType(w.condition, true);
            if (!condType.isError() && !(condType instanceof PredType)) {
                errors.report(w.condition.line, w.condition.column,
                        "условие while должно быть предикатом, найден " + condType.pretty());
            }
            annotated.setType(w.condition, condType);
            annotated.setSortPred(w.condition);
            if (w.invariant != null) {
                Type invType = inferExprType(w.invariant, true);
                if (!invType.isError() && !(invType instanceof PredType)) {
                    errors.report(w.invariant.line, w.invariant.column,
                            "инвариант должен быть предикатом, найден " + invType.pretty());
                }
                annotated.setType(w.invariant, invType);
                annotated.setSortPred(w.invariant);
            }
            checkStmt(w.body);
            return;
        }
        if (stmt instanceof Ast.Assert a) {
            Type t = inferExprType(a.condition, true);
            if (!t.isError() && !(t instanceof PredType)) {
                errors.report(a.condition.line, a.condition.column,
                        "аргумент assert должен быть предикатом, найден " + t.pretty());
            }
            annotated.setType(a.condition, t);
            annotated.setSortPred(a.condition);
            return;
        }
        if (stmt instanceof Ast.Assume a) {
            Type t = inferExprType(a.condition, true);
            if (!t.isError() && !(t instanceof PredType)) {
                errors.report(a.condition.line, a.condition.column,
                        "аргумент assume должен быть предикатом, найден " + t.pretty());
            }
            annotated.setType(a.condition, t);
            annotated.setSortPred(a.condition);
            return;
        }
        if (stmt instanceof Ast.ErrorExpr) {
            
            annotated.setType(stmt, ErrorType.INSTANCE);
        }
    }

    
    
    

    private void checkAssign(Ast.Assign a) {
        
        Optional<Symbol> opt = functionTable.lookup(a.target);
        if (opt.isEmpty()) {
            errors.report(a.line, a.column,
                    "присваивание в неизвестное имя '" + a.target + "'");
            
            Type rt = inferExprType(a.value, false);
            annotated.setType(a.value, rt);
            annotated.setType(a, ErrorType.INSTANCE);
            return;
        }
        Symbol target = opt.get();
        if (target.kind() == Symbol.Kind.FUNCTION) {
            errors.report(a.line, a.column,
                    "присваивание в имя функции '" + a.target + "' недопустимо");
            Type rt = inferExprType(a.value, false);
            annotated.setType(a.value, rt);
            annotated.setType(a, ErrorType.INSTANCE);
            return;
        }
        
        if (!target.mutable()) {
            errors.report(a.line, a.column,
                    "запись в readonly-переменную '" + a.target + "' ("
                            + target.kindLabel() + ") недопустима");
        }
        annotated.setSymbol(a, target);

        
        Type rt = inferExprType(a.value, false);
        annotated.setType(a.value, rt);
        annotated.setType(a, rt);

        
        
        
        

        
        Type leftType = target.type();
        
        if (leftType instanceof TypeVar tv) {
            if (!rt.isError()) {
                if (!tv.bind(rt)) {
                    errors.report(a.line, a.column,
                            "несовместимый тип в присваивании: '" + a.target
                                    + "' ранее связан с " + tv.resolve().pretty()
                                    + ", присваивается " + rt.pretty());
                }
            }
        } else if (!rt.isError() && !TypeLogic.unifiable(leftType, rt)) {
            errors.report(a.line, a.column,
                    "несовместимый тип в присваивании: '" + a.target + "' : "
                            + leftType.pretty() + ", значение : " + rt.pretty());
        }
    }

    private void checkTupleAssign(Ast.TupleAssign ta) {
        
        
        if (!(ta.value instanceof Ast.Call call)) {
            errors.report(ta.line, ta.column,
                    "кортежное присваивание требует вызова функции справа");
            Type rt = inferExprType(ta.value, false);
            annotated.setType(ta.value, rt);
            annotated.setType(ta, ErrorType.INSTANCE);
            return;
        }

        
        Signature sig = resolveCallSignature(call);
        if (sig == null) {
            
            
            for (Ast.Node arg : call.args) {
                Type at = inferExprType(arg, false);
                annotated.setType(arg, at);
            }
            annotated.setType(ta, ErrorType.INSTANCE);
            return;
        }
        annotated.setSignature(call, sig);

        
        if (ta.targets.size() != sig.resultCount()) {
            errors.report(ta.line, ta.column,
                    "кортежное присваивание: слева " + ta.targets.size()
                            + " имён, функция возвращает " + sig.resultCount());
            
        }

        
        List<Type> argTypes = new ArrayList<>();
        for (int i = 0; i < call.args.size(); i++) {
            Ast.Node arg = call.args.get(i);
            Type at = inferExprType(arg, false);
            annotated.setType(arg, at);
            argTypes.add(at);
        }
        checkArgumentTypes(call, sig, argTypes);

        
        for (int i = 0; i < ta.targets.size(); i++) {
            String name = ta.targets.get(i);
            Optional<Symbol> opt = functionTable.lookup(name);
            if (opt.isEmpty()) {
                errors.report(ta.line, ta.column,
                        "кортежное присваивание: неизвестное имя '" + name + "'");
                continue;
            }
            Symbol target = opt.get();
            if (target.kind() == Symbol.Kind.FUNCTION) {
                errors.report(ta.line, ta.column,
                        "кортежное присваивание в имя функции '" + name + "' недопустимо");
                continue;
            }
            if (!target.mutable()) {
                errors.report(ta.line, ta.column,
                        "запись в readonly-переменную '" + name + "' ("
                                + target.kindLabel() + ") недопустима");
            }
            if (i < sig.resultCount()) {
                Type expected = sig.returnTypes().get(i);
                Type actual = target.type();
                if (actual instanceof TypeVar tv) {
                    if (!tv.bind(expected)) {
                        errors.report(ta.line, ta.column,
                                "несовместимый тип в кортежном присваивании: '"
                                        + name + "' ранее связан с " + tv.resolve().pretty()
                                        + ", ожидается " + expected.pretty());
                    }
                } else if (!actual.isError() && !TypeLogic.unifiable(actual, expected)) {
                    errors.report(ta.line, ta.column,
                            "несовместимый тип в кортежном присваивании: '"
                                    + name + "' : " + actual.pretty()
                                    + ", ожидается " + expected.pretty());
                }
            }
        }

        annotated.setType(call, ErrorType.INSTANCE); 
        annotated.setType(ta, ErrorType.INSTANCE);
    }

    
    
    

    



    private Type inferExprType(Ast.Node e, boolean expectPred) {
        if (e instanceof Ast.IntLit) {
            Type t = IntType.INSTANCE;
            annotated.setType(e, t);
            return t;
        }
        if (e instanceof Ast.BoolLit) {
            Type t = PredType.INSTANCE;
            annotated.setType(e, t);
            return t;
        }
        if (e instanceof Ast.Var v) {
            return inferVarType(v);
        }
        if (e instanceof Ast.Binary b) {
            return inferBinaryType(b);
        }
        if (e instanceof Ast.Unary u) {
            return inferUnaryType(u);
        }
        if (e instanceof Ast.Call c) {
            return inferCallType(c, false);
        }
        if (e instanceof Ast.Index i) {
            return inferIndexType(i);
        }
        if (e instanceof Ast.Quant q) {
            return inferQuantType(q);
        }
        if (e instanceof Ast.FormulaRef fr) {
            return inferFormulaRefType(fr);
        }
        if (e instanceof Ast.ErrorExpr) {
            Type t = ErrorType.INSTANCE;
            annotated.setType(e, t);
            return t;
        }
        
        Type t = ErrorType.INSTANCE;
        annotated.setType(e, t);
        return t;
    }

    private Type inferVarType(Ast.Var v) {
        
        Optional<Symbol> opt = functionTable != null ? functionTable.lookup(v.name) : Optional.empty();
        if (opt.isEmpty()) {
            opt = moduleTable.lookup(v.name);
        }
        if (opt.isEmpty()) {
            errors.report(v.line, v.column, "неизвестное имя '" + v.name + "'");
            Type t = ErrorType.INSTANCE;
            annotated.setType(v, t);
            return t;
        }
        Symbol sym = opt.get();
        if (sym.kind() == Symbol.Kind.FUNCTION) {
            
            
            
            errors.report(v.line, v.column,
                    "функция '" + v.name + "' используется как значение без вызова");
            Type t = ErrorType.INSTANCE;
            annotated.setType(v, t);
            return t;
        }
        annotated.setSymbol(v, sym);
        Type t = sym.type();
        
        
        annotated.setType(v, t);
        return t;
    }

    private Type inferBinaryType(Ast.Binary b) {
        String op = b.op;
        
        if (isLogicalOp(op)) {
            Type lt = inferExprType(b.left, true);
            Type rt = inferExprType(b.right, true);
            if (!lt.isError() && !(lt instanceof PredType)) {
                errors.report(b.left.line, b.left.column,
                        "оператор '" + op + "' требует предикат, найден " + lt.pretty());
            }
            if (!rt.isError() && !(rt instanceof PredType)) {
                errors.report(b.right.line, b.right.column,
                        "оператор '" + op + "' требует предикат, найден " + rt.pretty());
            }
            Type result = (lt.isError() || rt.isError()) ? ErrorType.INSTANCE : PredType.INSTANCE;
            annotated.setType(b, result);
            return result;
        }
        
        if (isComparisonOp(op)) {
            Type lt = inferExprType(b.left, false);
            Type rt = inferExprType(b.right, false);
            
            requireInt(b.left, lt, "операнд сравнения '" + op + "'");
            requireInt(b.right, rt, "операнд сравнения '" + op + "'");
            Type result = (lt.isError() || rt.isError()) ? ErrorType.INSTANCE : PredType.INSTANCE;
            annotated.setType(b, result);
            return result;
        }
        
        if (isArithOp(op)) {
            Type lt = inferExprType(b.left, false);
            Type rt = inferExprType(b.right, false);
            requireInt(b.left, lt, "операнд арифметики '" + op + "'");
            requireInt(b.right, rt, "операнд арифметики '" + op + "'");
            Type result = (lt.isError() || rt.isError()) ? ErrorType.INSTANCE : IntType.INSTANCE;
            annotated.setType(b, result);
            return result;
        }
        errors.report(b.line, b.column, "неизвестный бинарный оператор '" + op + "'");
        annotated.setType(b, ErrorType.INSTANCE);
        return ErrorType.INSTANCE;
    }

    private Type inferUnaryType(Ast.Unary u) {
        String op = u.op;
        if ("-".equals(op)) {
            Type inner = inferExprType(u.inner, false);
            requireInt(u.inner, inner, "операнд унарного минуса");
            Type result = inner.isError() ? ErrorType.INSTANCE : IntType.INSTANCE;
            annotated.setType(u, result);
            return result;
        }
        if ("not".equals(op)) {
            Type inner = inferExprType(u.inner, true);
            if (!inner.isError() && !(inner instanceof PredType)) {
                errors.report(u.inner.line, u.inner.column,
                        "оператор 'not' требует предикат, найден " + inner.pretty());
            }
            Type result = inner.isError() ? ErrorType.INSTANCE : PredType.INSTANCE;
            annotated.setType(u, result);
            return result;
        }
        errors.report(u.line, u.column, "неизвестный унарный оператор '" + op + "'");
        annotated.setType(u, ErrorType.INSTANCE);
        return ErrorType.INSTANCE;
    }

    private Type inferIndexType(Ast.Index i) {
        Type arrType = inferExprType(i.array, false);
        Type idxType = inferExprType(i.index, false);
        
        if (!arrType.isError() && !(arrType instanceof IntArrayType) && !(arrType instanceof TypeVar)) {
            errors.report(i.array.line, i.array.column,
                    "индексация требует int[], найден " + arrType.pretty());
        }
        if (arrType instanceof TypeVar tv) {
            
            tv.bind(IntArrayType.INSTANCE);
        }
        requireInt(i.index, idxType, "индекс массива");
        Type result = (arrType.isError() || idxType.isError()) ? ErrorType.INSTANCE : IntType.INSTANCE;
        annotated.setType(i, result);
        return result;
    }

    private Type inferCallType(Ast.Call c, boolean allowMultiResult) {
        Signature sig = resolveCallSignature(c);
        if (sig == null) {
            
            for (Ast.Node arg : c.args) {
                Type at = inferExprType(arg, false);
                annotated.setType(arg, at);
            }
            Type t = ErrorType.INSTANCE;
            annotated.setType(c, t);
            return t;
        }
        annotated.setSignature(c, sig);
        
        
        
        if (sig.isSingleResult() && sig.returnTypes().get(0) instanceof PredType) {
            errors.report(c.line, c.column,
                    "формула '" + c.name + "' не может использоваться в выражении или условии"
                            + " (только в предикатах)");
            Type t = ErrorType.INSTANCE;
            annotated.setType(c, t);
            return t;
        }
        
        List<Type> argTypes = new ArrayList<>();
        for (Ast.Node arg : c.args) {
            Type at = inferExprType(arg, false);
            annotated.setType(arg, at);
            argTypes.add(at);
        }
        checkArgumentTypes(c, sig, argTypes);

        
        if (sig.isSingleResult()) {
            Type t = sig.returnTypes().get(0);
            annotated.setType(c, t);
            return t;
        }
        
        
        if (!allowMultiResult) {
            errors.report(c.line, c.column,
                    "функция '" + c.name + "' возвращает " + sig.resultCount()
                            + " значений — вызов допустим только в кортежном присваивании");
        }
        Type t = ErrorType.INSTANCE;
        annotated.setType(c, t);
        return t;
    }

    






    private Type inferQuantType(Ast.Quant q) {
        functionTable.push("quantifier");
        Type varType = FunctionSignaturesPass.typeFromString(q.varType, q);
        Symbol sym = Symbol.param(q.varName, varType, q.line, q.column);
        registerDecl(q.varName, sym, q);
        annotated.setSymbol(q, sym);

        Type body = inferExprType(q.body, true);
        if (!body.isError() && !(body instanceof PredType)) {
            errors.report(q.body.line, q.body.column,
                    "тело квантора должно быть предикатом, найден " + body.pretty());
        }
        functionTable.pop();

        Type result = body.isError() ? ErrorType.INSTANCE : PredType.INSTANCE;
        annotated.setType(q, result);
        return result;
    }

    





    private Type inferFormulaRefType(Ast.FormulaRef fr) {
        Optional<Symbol> opt = functionTable != null ? functionTable.lookup(fr.name) : Optional.empty();
        if (opt.isEmpty()) {
            opt = moduleTable.lookup(fr.name);
        }
        if (opt.isEmpty()) {
            errors.report(fr.line, fr.column, "ссылка на неизвестную формулу '" + fr.name + "'");
            for (Ast.Node arg : fr.args) {
                Type at = inferExprType(arg, false);
                annotated.setType(arg, at);
            }
            Type t = ErrorType.INSTANCE;
            annotated.setType(fr, t);
            return t;
        }
        Symbol sym = opt.get();
        if (sym.kind() != Symbol.Kind.FUNCTION
                || sym.signature() == null
                || sym.signature().resultCount() != 1
                || !(sym.signature().returnTypes().get(0) instanceof PredType)) {
            errors.report(fr.line, fr.column,
                    "имя '" + fr.name + "' не является формулой"
                            + (sym.kind() == Symbol.Kind.FUNCTION ? " (функция)" : " (" + sym.kindLabel() + ")"));
            for (Ast.Node arg : fr.args) {
                Type at = inferExprType(arg, false);
                annotated.setType(arg, at);
            }
            Type t = ErrorType.INSTANCE;
            annotated.setType(fr, t);
            return t;
        }
        Signature sig = sym.signature();
        annotated.setSignature(fr, sig);

        if (fr.args.size() != sig.arity()) {
            errors.report(fr.line, fr.column,
                    "ссылка на формулу '" + fr.name + "': передано " + fr.args.size()
                            + " аргументов, ожидается " + sig.arity());
        }
        List<Type> argTypes = new ArrayList<>();
        for (int i = 0; i < fr.args.size(); i++) {
            Ast.Node arg = fr.args.get(i);
            Type at = inferExprType(arg, false);
            annotated.setType(arg, at);
            argTypes.add(at);
            if (i < sig.paramTypes().size()) {
                Type expected = sig.paramTypes().get(i);
                if (!at.isError() && !expected.isError() && !TypeLogic.unifiable(expected, at)) {
                    errors.report(arg.line, arg.column,
                            "аргумент " + (i + 1) + " ссылки на формулу '" + fr.name
                                    + "': ожидается " + expected.pretty() + ", найден " + at.pretty());
                }
            }
        }
        Type t = PredType.INSTANCE;
        annotated.setType(fr, t);
        return t;
    }

    
    private Signature resolveCallSignature(Ast.Call c) {
        Optional<Symbol> opt = functionTable != null ? functionTable.lookup(c.name) : Optional.empty();
        if (opt.isEmpty()) {
            opt = moduleTable.lookup(c.name);
        }
        if (opt.isEmpty()) {
            errors.report(c.line, c.column, "вызов неизвестной функции '" + c.name + "'");
            return null;
        }
        Symbol sym = opt.get();
        if (sym.kind() != Symbol.Kind.FUNCTION) {
            errors.report(c.line, c.column,
                    "имя '" + c.name + "' не является функцией (" + sym.kindLabel() + ")");
            return null;
        }
        Signature sig = sym.signature();
        
        if (c.args.size() != sig.arity()) {
            errors.report(c.line, c.column,
                    "вызов '" + c.name + "': передано " + c.args.size()
                            + " аргументов, ожидается " + sig.arity());
            return null;
        }
        return sig;
    }

    
    private void checkArgumentTypes(Ast.Call c, Signature sig, List<Type> argTypes) {
        for (int i = 0; i < argTypes.size() && i < sig.paramTypes().size(); i++) {
            Type expected = sig.paramTypes().get(i);
            Type actual = argTypes.get(i);
            if (actual.isError() || expected.isError()) {
                continue;
            }
            if (!TypeLogic.unifiable(expected, actual)) {
                errors.report(c.args.get(i).line, c.args.get(i).column,
                        "аргумент " + (i + 1) + " вызова '" + c.name
                                + "': ожидается " + expected.pretty()
                                + ", найден " + actual.pretty());
            }
        }
    }

    
    private void requireInt(Ast.Node node, Type t, String context) {
        if (t.isError()) {
            return;
        }
        if (t instanceof IntType) {
            return;
        }
        if (t instanceof TypeVar tv) {
            if (!tv.bind(IntType.INSTANCE)) {
                errors.report(node.line, node.column,
                        context + ": переменная типа связана с " + tv.resolve().pretty()
                                + ", ожидается int");
            }
            return;
        }
        errors.report(node.line, node.column,
                context + ": ожидается int, найден " + t.pretty());
    }

    
    
    

    private static boolean isLogicalOp(String op) {
        return op.equals("and") || op.equals("or") || op.equals("->");
    }

    private static boolean isComparisonOp(String op) {
        return op.equals("==") || op.equals("!=") || op.equals("<")
                || op.equals(">") || op.equals("<=") || op.equals(">=");
    }

    private static boolean isArithOp(String op) {
        return op.equals("+") || op.equals("-") || op.equals("*") || op.equals("/");
    }
}
