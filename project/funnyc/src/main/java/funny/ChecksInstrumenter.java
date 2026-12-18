package funny;

import annotated.AnnotatedAst;
import ast.Ast;
import tokens.Token;
import tokens.TokenType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
































public final class ChecksInstrumenter {

    
    public record Check(String kind, int line, int column, String text) {
        public String message(String function) {
            return "[" + line + ":" + column + "] " + kind + " failed in function '"
                    + function + "': " + text;
        }
    }

    
    public static final class Result {
        public final Ast.Module module;
        public final Map<String, List<Check>> checks;

        Result(Ast.Module module, Map<String, List<Check>> checks) {
            this.module = module;
            this.checks = checks;
        }
    }

    public static Result instrument(Ast.Module module, AnnotatedAst ann) {
        Map<String, List<Check>> checks = new HashMap<>();
        List<Ast.Function> rebuilt = new ArrayList<>();
        for (Ast.Function f : module.functions) {
            List<Check> records = new ArrayList<>();

            
            if (f.requires != null) {
                records.add(check("requires", f.requires));
            }

            Ast.Node newBody = walk(f.body, records);

            
            if (f.ensures != null) {
                newBody = appendAssert(newBody, f.ensures, records, "ensures");
            }

            Ast.Function nf = new Ast.Function(synthToken(f), f.name, f.params,
                    f.requires, f.returns, f.ensures, f.uses, newBody);
            
            
            var oldAnn = ann.peek(f);
            if (oldAnn != null && oldAnn.signature() != null) {
                ann.setSignature(nf, oldAnn.signature());
            }
            rebuilt.add(nf);
            checks.put(f.name, records);
        }
        return new Result(new Ast.Module(rebuilt, module.formulas), checks);
    }

    
    
    

    private static Ast.Node walk(Ast.Node s, List<Check> records) {
        if (s instanceof Ast.Block b) {
            List<Ast.Node> stmts = new ArrayList<>();
            for (Ast.Node st : b.statements) {
                stmts.add(walk(st, records));
            }
            return new Ast.Block(synthToken(b), stmts);
        }
        if (s instanceof Ast.If i) {
            Ast.Node thenB = walk(i.thenBranch, records);
            Ast.Node elseB = i.elseBranch == null ? null : walk(i.elseBranch, records);
            return new Ast.If(synthToken(i), i.condition, thenB, elseB);
        }
        if (s instanceof Ast.While w) {
            if (w.invariant != null) {
                
                records.add(check("invariant (entry)", w.invariant));
                Ast.Node inner = walk(w.body, records);
                
                inner = appendAssert(inner, w.invariant, records, "invariant (back edge)");
                Ast.While wh = new Ast.While(synthToken(w), w.condition, w.invariant, inner);
                Ast.Assert pre = new Ast.Assert(synthToken(w), w.invariant);
                return new Ast.Block(synthToken(w), List.of(pre, wh));
            }
            Ast.Node inner = walk(w.body, records);
            return new Ast.While(synthToken(w), w.condition, null, inner);
        }
        if (s instanceof Ast.Assert a) {
            records.add(check("assert", a.condition));
            return a;
        }
        if (s instanceof Ast.Assume a) {
            records.add(check("assume", a.condition));
            return a;
        }
        
        return s;
    }

    private static Ast.Node appendAssert(Ast.Node body, Ast.Node predicate,
                                         List<Check> records, String kind) {
        Ast.Assert assertion = new Ast.Assert(synthToken(predicate), predicate);
        records.add(check(kind, predicate));
        if (body instanceof Ast.Block b) {
            List<Ast.Node> stmts = new ArrayList<>(b.statements);
            stmts.add(assertion);
            return new Ast.Block(synthToken(b), stmts);
        }
        return new Ast.Block(synthToken(body), List.of(body, assertion));
    }

    private static Check check(String kind, Ast.Node predicate) {
        return new Check(kind, predicate.line, predicate.column, oneLine(predicate));
    }

    
    private static String oneLine(Ast.Node n) {
        if (n instanceof Ast.Binary b) {
            return "(" + oneLine(b.left) + " " + b.op + " " + oneLine(b.right) + ")";
        }
        if (n instanceof Ast.Unary u) {
            return "(" + u.op + " " + oneLine(u.inner) + ")";
        }
        if (n instanceof Ast.Var v) {
            return v.name;
        }
        if (n instanceof Ast.IntLit lit) {
            return lit.text;
        }
        if (n instanceof Ast.BoolLit b) {
            return String.valueOf(b.value);
        }
        if (n instanceof Ast.Call c) {
            List<String> args = new ArrayList<>();
            for (Ast.Node a : c.args) {
                args.add(oneLine(a));
            }
            return c.name + "(" + String.join(", ", args) + ")";
        }
        if (n instanceof Ast.Index ix) {
            return oneLine(ix.array) + "[" + oneLine(ix.index) + "]";
        }
        if (n instanceof Ast.Quant q) {
            return (q.universal ? "forall (" : "exists (") + q.varName + ": " + q.varType
                    + " | " + oneLine(q.body) + ")";
        }
        if (n instanceof Ast.FormulaRef fr) {
            List<String> args = new ArrayList<>();
            for (Ast.Node a : fr.args) {
                args.add(oneLine(a));
            }
            return fr.name + "(" + String.join(", ", args) + ")";
        }
        return "...";
    }

    private static Token synthToken(Ast.Node node) {
        return new Token(TokenType.IDENT, "", node.line, node.column, node.line, node.column);
    }

    
    
    

    



    public static List<String> validateRuntimeCheckable(Ast.Module module) {
        List<String> errors = new ArrayList<>();
        for (Ast.Function f : module.functions) {
            if (f.requires != null) {
                validatePredicate(f.requires, "requires функции '" + f.name + "'", errors);
            }
            if (f.ensures != null) {
                validatePredicate(f.ensures, "ensures функции '" + f.name + "'", errors);
            }
            scanStatements(f.body, f.name, errors);
        }
        return errors;
    }

    private static void scanStatements(Ast.Node s, String fname, List<String> errors) {
        if (s instanceof Ast.Block b) {
            for (Ast.Node st : b.statements) {
                scanStatements(st, fname, errors);
            }
        } else if (s instanceof Ast.If i) {
            scanStatements(i.thenBranch, fname, errors);
            if (i.elseBranch != null) {
                scanStatements(i.elseBranch, fname, errors);
            }
        } else if (s instanceof Ast.While w) {
            if (w.invariant != null) {
                validatePredicate(w.invariant, "invariant в функции '" + fname + "'", errors);
            }
            scanStatements(w.body, fname, errors);
        } else if (s instanceof Ast.Assert a) {
            validatePredicate(a.condition, "assert в функции '" + fname + "'", errors);
        } else if (s instanceof Ast.Assume a) {
            validatePredicate(a.condition, "assume в функции '" + fname + "'", errors);
        }
    }

    private static void validatePredicate(Ast.Node p, String what, List<String> errors) {
        if (!isRuntimeCheckable(p)) {
            errors.add(p.line + ":" + p.column + ": " + what
                    + " содержит квантор или ссылку на формулу — исполнимая проверка"
                    + " недоступна (кванторы/формулы проверяет VC-генератор --smt);"
                    + " уберите --runtime-asserts или упростите предикат");
        }
    }

    private static boolean isRuntimeCheckable(Ast.Node p) {
        if (p instanceof Ast.Quant || p instanceof Ast.FormulaRef) {
            return false;
        }
        if (p instanceof Ast.Binary b) {
            return isRuntimeCheckable(b.left) && isRuntimeCheckable(b.right);
        }
        if (p instanceof Ast.Unary u) {
            return isRuntimeCheckable(u.inner);
        }
        if (p instanceof Ast.Call c) {
            for (Ast.Node arg : c.args) {
                if (!isRuntimeCheckable(arg)) {
                    return false;
                }
            }
        }
        if (p instanceof Ast.Index ix) {
            return isRuntimeCheckable(ix.array) && isRuntimeCheckable(ix.index);
        }
        return true;
    }
}
