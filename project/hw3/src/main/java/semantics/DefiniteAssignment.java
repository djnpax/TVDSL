package semantics;

import ast.Ast;
import java.util.HashSet;
import java.util.Set;
import symbol.Symbol;



























public final class DefiniteAssignment {
    private final ErrorReporter errors;
    private final TypeChecker checker;

    public DefiniteAssignment(ErrorReporter errors, TypeChecker checker) {
        this.errors = errors;
        this.checker = checker;
    }

    




    public void analyze(Ast.Function function, Set<String> defined) {
        
        
        Set<String> after = analyzeStmt(function.body, new HashSet<>(defined));
        for (Ast.Param r : function.returns) {
            if (!after.contains(r.name)) {
                errors.report(r.line, r.column,
                        "возвращаемое значение '" + r.name
                                + "' может быть не определено на некотором пути выполнения");
            }
        }
    }

    



    private Set<String> analyzeStmt(Ast.Node stmt, Set<String> defined) {
        if (stmt instanceof Ast.Block b) {
            Set<String> cur = defined;
            for (Ast.Node s : b.statements) {
                cur = analyzeStmt(s, cur);
            }
            return cur;
        }
        if (stmt instanceof Ast.Assign a) {
            
            checkReads(a.value, defined);
            Set<String> next = new HashSet<>(defined);
            next.add(a.target);
            return next;
        }
        if (stmt instanceof Ast.TupleAssign ta) {
            
            
            checkReads(ta.value, defined);
            Set<String> next = new HashSet<>(defined);
            next.addAll(ta.targets);
            return next;
        }
        if (stmt instanceof Ast.If i) {
            checkReads(i.condition, defined);
            Set<String> thenOut = analyzeStmt(i.thenBranch, new HashSet<>(defined));
            Set<String> elseOut;
            if (i.elseBranch != null) {
                elseOut = analyzeStmt(i.elseBranch, new HashSet<>(defined));
            } else {
                
                elseOut = new HashSet<>(defined);
            }
            
            thenOut.retainAll(elseOut);
            return thenOut;
        }
        if (stmt instanceof Ast.While w) {
            
            checkReads(w.condition, defined);
            
            if (w.invariant != null) {
                checkReads(w.invariant, defined);
            }
            
            
            analyzeStmt(w.body, new HashSet<>(defined));
            return new HashSet<>(defined);
        }
        if (stmt instanceof Ast.Assert a) {
            checkReads(a.condition, defined);
            return defined;
        }
        if (stmt instanceof Ast.Assume a) {
            checkReads(a.condition, defined);
            return defined;
        }
        if (stmt instanceof Ast.ErrorExpr) {
            return defined;
        }
        
        return defined;
    }

    





    private void checkReads(Ast.Node e, Set<String> defined) {
        if (e == null) {
            return;
        }
        if (e instanceof Ast.Var v) {
            Symbol sym = checker.resolveSymbol(v);
            if (sym == null) {
                
                return;
            }
            if (sym.kind() == Symbol.Kind.PARAM || sym.kind() == Symbol.Kind.FUNCTION) {
                
                return;
            }
            if (!defined.contains(v.name)) {
                errors.report(v.line, v.column,
                        "чтение '" + v.name + "' до его определения на этом пути");
            }
            return;
        }
        if (e instanceof Ast.Binary b) {
            checkReads(b.left, defined);
            checkReads(b.right, defined);
            return;
        }
        if (e instanceof Ast.Unary u) {
            checkReads(u.inner, defined);
            return;
        }
        if (e instanceof Ast.Call c) {
            for (Ast.Node arg : c.args) {
                checkReads(arg, defined);
            }
            return;
        }
        if (e instanceof Ast.Index i) {
            checkReads(i.array, defined);
            checkReads(i.index, defined);
            return;
        }
        
    }
}
