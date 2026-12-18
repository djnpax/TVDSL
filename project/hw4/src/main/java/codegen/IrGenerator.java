package codegen;

import annotated.AnnotatedAst;
import ast.Ast;
import ir.Const;
import ir.Instr;
import ir.IrFunction;
import ir.IrProgram;
import ir.Operand;
import ir.Temp;
import ir.Var;
import semantics.SemanticAnalyzer;
import types.Signature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;













public final class IrGenerator {
    private final AnnotatedAst ann;

    private IrFunction curFunc;
    private String funcName;
    private final Map<String, Var> varBindings = new HashMap<>();
    private int tempCounter = 0;
    private int labelCounter = 0;

    public IrGenerator(AnnotatedAst ann) {
        this.ann = ann;
    }

    public IrProgram generate(Ast.Module module, List<String> errors) {
        IrProgram program = new IrProgram(errors);
        for (Ast.Function f : module.functions) {
            program.add(genFunction(f));
        }
        return program;
    }

    private IrFunction genFunction(Ast.Function f) {
        funcName = f.name;
        Signature sig = ann.get(f).signature();
        String sigText = sig == null ? "" : sig.toString();

        List<Var> params = new ArrayList<>();
        for (Ast.Param p : f.params) {
            Var v = new Var(funcName + "." + p.name);
            varBindings.put(p.name, v);
            params.add(v);
        }
        List<Var> returns = new ArrayList<>();
        for (Ast.Param p : f.returns) {
            Var v = new Var(funcName + "." + p.name);
            varBindings.put(p.name, v);
            returns.add(v);
        }
        List<Var> locals = new ArrayList<>();
        for (Ast.Local l : f.uses) {
            Var v = new Var(funcName + "." + l.name);
            varBindings.put(l.name, v);
            locals.add(v);
        }

        curFunc = new IrFunction(funcName, sigText, params, returns, locals);
        if (f.requires != null) {
            
            
            
            
            Operand c = genExpr(f.requires);
            curFunc.emit(new Instr.Assume(c));
        }
        if (f.body != null) {
            genStmt(f.body);
        }
        curFunc.emit(new Instr.Return());

        varBindings.clear();
        return curFunc;
    }

    

    private void genStmt(Ast.Node s) {
        if (s == null) return;
        switch (s) {
            case Ast.Block b -> {
                for (Ast.Node st : b.statements) genStmt(st);
            }
            case Ast.Assign a -> {
                Operand v = genExpr(a.value);
                Var dst = varBindings.get(a.target);
                curFunc.emit(new Instr.AssignVar(dst, v));
            }
            case Ast.TupleAssign ta -> {
                if (!(ta.value instanceof Ast.Call call)) {
                    
                    
                    
                    return;
                }
                List<Operand> args = new ArrayList<>();
                for (Ast.Node arg : call.args) args.add(genExpr(arg));
                Signature sig = ann.get(call).signature();
                int n = sig == null ? ta.targets.size() : sig.resultCount();
                List<Temp> dsts = new ArrayList<>();
                for (int i = 0; i < n; i++) dsts.add(freshTemp());
                curFunc.emit(new Instr.TupleCall(dsts, call.name, args));
                List<Var> vars = new ArrayList<>();
                for (String tname : ta.targets) vars.add(varBindings.get(tname));
                curFunc.emit(new Instr.TupleAssignVar(vars, dsts));
            }
            case Ast.If iff -> {
                Operand c = genExpr(iff.condition);
                String lThen = freshLabel();
                String lElse = freshLabel();
                String lEnd = freshLabel();
                if (iff.elseBranch == null) {
                    curFunc.emit(new Instr.Branch(c, lThen, lEnd));
                    curFunc.emit(new Instr.Label(lThen));
                    genStmt(iff.thenBranch);
                    curFunc.emit(new Instr.Jump(lEnd));
                    curFunc.emit(new Instr.Label(lEnd));
                } else {
                    curFunc.emit(new Instr.Branch(c, lThen, lElse));
                    curFunc.emit(new Instr.Label(lThen));
                    genStmt(iff.thenBranch);
                    curFunc.emit(new Instr.Jump(lEnd));
                    curFunc.emit(new Instr.Label(lElse));
                    genStmt(iff.elseBranch);
                    curFunc.emit(new Instr.Jump(lEnd));
                    curFunc.emit(new Instr.Label(lEnd));
                }
            }
            case Ast.While w -> {
                String lCond = freshLabel();
                String lBody = freshLabel();
                String lEnd = freshLabel();
                curFunc.emit(new Instr.Label(lCond));
                Operand c = genExpr(w.condition);
                curFunc.emit(new Instr.Branch(c, lBody, lEnd));
                curFunc.emit(new Instr.Label(lBody));
                genStmt(w.body);
                curFunc.emit(new Instr.Jump(lCond));
                curFunc.emit(new Instr.Label(lEnd));
            }
            case Ast.Assert a -> {
                Operand c = genExpr(a.condition);
                curFunc.emit(new Instr.Assert(c));
            }
            case Ast.Assume a -> {
                Operand c = genExpr(a.condition);
                curFunc.emit(new Instr.Assume(c));
            }
            default -> {  }
        }
    }

    

    private Operand genExpr(Ast.Node e) {
        if (e == null) return new Const(0);
        return switch (e) {
            case Ast.IntLit lit -> {
                long v = Long.parseLong(lit.text);
                Temp t = freshTemp();
                curFunc.emit(new Instr.ConstI(t, v));
                yield t;
            }
            case Ast.BoolLit b -> {
                Temp t = freshTemp();
                curFunc.emit(new Instr.ConstI(t, b.value ? 1L : 0L));
                yield t;
            }
            case Ast.Var v -> varBindings.getOrDefault(v.name, new Var(funcName + "." + v.name));
            case Ast.Binary bin -> {
                Operand l = genExpr(bin.left);
                Operand r = genExpr(bin.right);
                Temp t = freshTemp();
                curFunc.emit(new Instr.BinOp(t, bin.op, l, r));
                yield t;
            }
            case Ast.Unary un -> {
                Operand inner = genExpr(un.inner);
                Temp t = freshTemp();
                curFunc.emit(new Instr.UnOp(t, un.op, inner));
                yield t;
            }
            case Ast.Index ix -> {
                Operand arr = genExpr(ix.array);
                Operand idx = genExpr(ix.index);
                Temp t = freshTemp();
                curFunc.emit(new Instr.Index(t, arr, idx));
                yield t;
            }
            case Ast.Call call -> {
                List<Operand> args = new ArrayList<>();
                for (Ast.Node arg : call.args) args.add(genExpr(arg));
                Signature sig = ann.get(call).signature();
                if (sig != null && sig.resultCount() == 1) {
                    Temp t = freshTemp();
                    curFunc.emit(new Instr.Call(t, call.name, args));
                    yield t;
                } else {
                    
                    
                    Temp t = freshTemp();
                    curFunc.emit(new Instr.Call(t, call.name, args));
                    yield t;
                }
            }
            case Ast.ErrorExpr ee -> new Const(0);
            default -> new Const(0);
        };
    }

    private Temp freshTemp() {
        return new Temp(tempCounter++);
    }

    private String freshLabel() {
        return "L" + labelCounter++;
    }

    
    public static IrProgram fromSource(String text, SemanticAnalyzer.Result sema, dfa.DFAState start) {
        
        
        throw new UnsupportedOperationException("use IrGenerator(ann).generate(module, errors)");
    }
}
