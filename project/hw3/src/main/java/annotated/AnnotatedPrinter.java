package annotated;

import ast.Ast;
import symbol.Symbol;
import types.Type;





















public final class AnnotatedPrinter {
    private final AnnotatedAst ast;
    private final String moduleClassName;
    private String currentOwner;

    public AnnotatedPrinter(AnnotatedAst ast) {
        this(ast, null);
    }

    public AnnotatedPrinter(AnnotatedAst ast, String moduleClassName) {
        this.ast = ast;
        this.moduleClassName = moduleClassName;
    }

    public String pretty(Ast.Module module) {
        StringBuilder out = new StringBuilder();
        write(module, 0, out);
        return out.toString();
    }

    private void write(Ast.Node node, int indent, StringBuilder out) {
        if (node instanceof Ast.Module m) {
            line(out, indent, "Module" + (moduleClassName != null ? " " + moduleClassName : ""));
            for (Ast.FormulaDecl d : m.formulas) {
                write(d, indent + 1, out);
            }
            for (Ast.Function f : m.functions) {
                write(f, indent + 1, out);
            }
        } else if (node instanceof Ast.FormulaDecl d) {
            currentOwner = d.name;
            line(out, indent, "Formula " + d.name);
            var ann = ast.peek(d);
            if (ann != null && ann.signature() != null) {
                line(out, indent + 1, "signature: " + ann.signature());
            }
            line(out, indent + 1, "params");
            for (Ast.Param p : d.params) {
                writeParamAs(p, indent + 2, out, "param");
            }
            line(out, indent + 1, "body");
            write(d.body, indent + 2, out);
            currentOwner = null;
        } else if (node instanceof Ast.Function f) {
            writeFunction(f, indent, out);
        } else if (node instanceof Ast.Param p) {
            writeParam(p, indent, out);
        } else if (node instanceof Ast.Local l) {
            writeLocal(l, indent, out);
        } else if (node instanceof Ast.Block b) {
            line(out, indent, "Block");
            for (Ast.Node s : b.statements) {
                write(s, indent + 1, out);
            }
        } else if (node instanceof Ast.Assign a) {
            writeAssign(a, indent, out);
        } else if (node instanceof Ast.TupleAssign ta) {
            line(out, indent, "TupleAssign " + String.join(", ", ta.targets));
            write(ta.value, indent + 1, out);
        } else if (node instanceof Ast.If i) {
            line(out, indent, "If");
            write(i.condition, indent + 1, out);
            line(out, indent + 1, "then");
            write(i.thenBranch, indent + 2, out);
            if (i.elseBranch != null) {
                line(out, indent + 1, "else");
                write(i.elseBranch, indent + 2, out);
            }
        } else if (node instanceof Ast.While w) {
            line(out, indent, "While");
            write(w.condition, indent + 1, out);
            if (w.invariant != null) {
                line(out, indent + 1, "invariant");
                write(w.invariant, indent + 2, out);
            }
            line(out, indent + 1, "body");
            write(w.body, indent + 2, out);
        } else if (node instanceof Ast.Assert a) {
            line(out, indent, "Assert");
            write(a.condition, indent + 1, out);
        } else if (node instanceof Ast.Assume a) {
            line(out, indent, "Assume");
            write(a.condition, indent + 1, out);
        } else if (node instanceof Ast.Binary b) {
            Type t = ast.typeOf(b);
            line(out, indent, "Binary " + b.op + typeSuffix(t));
            write(b.left, indent + 1, out);
            write(b.right, indent + 1, out);
        } else if (node instanceof Ast.Unary u) {
            Type t = ast.typeOf(u);
            line(out, indent, "Unary " + u.op + typeSuffix(t));
            write(u.inner, indent + 1, out);
        } else if (node instanceof Ast.Call c) {
            writeCall(c, indent, out);
        } else if (node instanceof Ast.Index i) {
            Type t = ast.typeOf(i);
            line(out, indent, "Index" + typeSuffix(t));
            write(i.array, indent + 1, out);
            write(i.index, indent + 1, out);
        } else if (node instanceof Ast.Quant q) {
            Type t = ast.typeOf(q);
            line(out, indent, (q.universal ? "Forall " : "Exists ") + q.varName + " : " + q.varType + typeSuffix(t));
            write(q.body, indent + 1, out);
        } else if (node instanceof Ast.FormulaRef fr) {
            Type t = ast.typeOf(fr);
            var ann = ast.peek(fr);
            String sigStr = ann != null && ann.signature() != null
                    ? "    :: " + ann.signature()
                    : "";
            line(out, indent, "FormulaRef " + fr.name + typeSuffix(t) + sigStr);
            for (Ast.Node arg : fr.args) {
                write(arg, indent + 1, out);
            }
        } else if (node instanceof Ast.Var v) {
            writeVar(v, indent, out);
        } else if (node instanceof Ast.IntLit n) {
            line(out, indent, "Int " + n.text + "    : int");
        } else if (node instanceof Ast.BoolLit b) {
            line(out, indent, "Bool " + b.value + "    : pred");
        } else if (node instanceof Ast.ErrorExpr) {
            line(out, indent, "Error    : error");
        } else {
            line(out, indent, "<? " + node.getClass().getSimpleName() + ">");
        }
    }

    private void writeFunction(Ast.Function f, int indent, StringBuilder out) {
        currentOwner = f.name;
        line(out, indent, "Function " + f.name);
        var ann = ast.peek(f);
        if (ann != null && ann.signature() != null) {
            line(out, indent + 1, "signature: " + ann.signature());
        }
        line(out, indent + 1, "params");
        for (Ast.Param p : f.params) {
            writeParamAs(p, indent + 2, out, "param");
        }
        if (f.requires != null) {
            line(out, indent + 1, "requires");
            write(f.requires, indent + 2, out);
        }
        line(out, indent + 1, "returns");
        for (Ast.Param p : f.returns) {
            writeParamAs(p, indent + 2, out, "result");
        }
        if (f.ensures != null) {
            line(out, indent + 1, "ensures");
            write(f.ensures, indent + 2, out);
        }
        if (!f.uses.isEmpty()) {
            line(out, indent + 1, "uses");
            for (Ast.Local l : f.uses) {
                write(l, indent + 2, out);
            }
        }
        line(out, indent + 1, "body");
        write(f.body, indent + 2, out);
        currentOwner = null;
    }

    private void writeParam(Ast.Param p, int indent, StringBuilder out) {
        
        writeParamAs(p, indent, out, "param");
    }

    private void writeParamAs(Ast.Param p, int indent, StringBuilder out, String defaultKind) {
        var sym = ast.symbolOf(p);
        String kind = sym != null ? sym.kindLabel() : defaultKind;
        String mut = sym != null && sym.mutable() ? "mutable" : "readonly";
        line(out, indent, "Param " + p.name + " : " + p.type + "    [" + kind + ", " + mut + "]");
    }

    private void writeLocal(Ast.Local l, int indent, StringBuilder out) {
        Type t = ast.typeOf(l);
        String typeStr = t != null ? t.pretty() : (l.type != null ? l.type : "?");
        String origin = l.type == null && t != null ? " (inferred)" : "";
        line(out, indent, "Local " + l.name + " : " + typeStr + origin + "    [local, mutable]");
    }

    private void writeAssign(Ast.Assign a, int indent, StringBuilder out) {
        var sym = ast.symbolOf(a);
        String suffix = sym != null ? " ->" + ownerPrefix() + sym.name() : "";
        line(out, indent, "Assign " + a.target + suffix);
        write(a.value, indent + 1, out);
    }

    private void writeCall(Ast.Call c, int indent, StringBuilder out) {
        Type t = ast.typeOf(c);
        var ann = ast.peek(c);
        String sigStr = ann != null && ann.signature() != null
                ? "    :: " + ann.signature()
                : "";
        line(out, indent, "Call " + c.name + typeSuffix(t) + sigStr);
        for (Ast.Node arg : c.args) {
            write(arg, indent + 1, out);
        }
    }

    private void writeVar(Ast.Var v, int indent, StringBuilder out) {
        var sym = ast.symbolOf(v);
        Type t = ast.typeOf(v);
        String ref = sym != null ? " ->" + ownerPrefix() + sym.name() : "";
        line(out, indent, "Var " + v.name + ref + typeSuffix(t));
    }

    private String ownerPrefix() {
        return currentOwner != null ? currentOwner + "." : "";
    }

    private String typeSuffix(Type t) {
        if (t == null) {
            return "";
        }
        return "    : " + t.pretty();
    }

    private static void line(StringBuilder out, int indent, String text) {
        out.append("  ".repeat(indent)).append(text).append('\n');
    }
}
