package semantics;

import ast.Ast;
import java.util.ArrayList;
import java.util.List;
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






















public final class FunctionSignaturesPass {
    private final ErrorReporter errors;
    private final SymbolTable moduleTable;

    public FunctionSignaturesPass(ErrorReporter errors, SymbolTable moduleTable) {
        this.errors = errors;
        this.moduleTable = moduleTable;
    }

    




    public List<FunctionInfo> collect(Ast.Module module) {
        registerBuiltins();
        List<FunctionInfo> infos = new ArrayList<>();
        for (Ast.Function function : module.functions) {
            FunctionInfo info = collectFunction(function);
            infos.add(info);
        }
        return infos;
    }

    







    public List<FormulaInfo> collectFormulas(Ast.Module module) {
        List<FormulaInfo> out = new ArrayList<>();
        for (Ast.FormulaDecl d : module.formulas) {
            List<Type> paramTypes = new ArrayList<>();
            boolean headerOk = true;
            for (Ast.Param p : d.params) {
                Type t = typeFromString(p.type, p);
                paramTypes.add(t);
                if (t.isError()) {
                    headerOk = false;
                }
            }
            if ("length".equals(d.name) || "set".equals(d.name)) {
                errors.report(d.line, d.column,
                        "имя '" + d.name + "' зарезервировано встроенной функцией");
                headerOk = false;
            }
            Signature sig = new Signature(paramTypes, List.of(PredType.INSTANCE));
            Symbol sym = Symbol.function(d.name, sig, d.line, d.column);
            if (!moduleTable.insert(sym)) {
                Symbol prev = moduleTable.lookup(d.name).orElse(null);
                String prevPos = prev != null ? " (предыдущее объявление: " + prev.position() + ")" : "";
                errors.report(d.line, d.column,
                        "повторное объявление имени '" + d.name + "'" + prevPos);
                headerOk = false;
            }
            out.add(new FormulaInfo(d, sig, headerOk));
        }
        return out;
    }

    private void registerBuiltins() {
        
        Symbol length = Symbol.function(
                "length",
                new Signature(List.of(IntArrayType.INSTANCE), List.of(IntType.INSTANCE)),
                0, 0);
        moduleTable.insert(length);

        
        
        Symbol set = Symbol.function(
                "set",
                new Signature(
                        List.of(IntArrayType.INSTANCE, IntType.INSTANCE, IntType.INSTANCE),
                        List.of(IntArrayType.INSTANCE)),
                0, 0);
        moduleTable.insert(set);
    }

    private FunctionInfo collectFunction(Ast.Function f) {
        
        List<Type> paramTypes = new ArrayList<>();
        boolean headerOk = true;
        for (Ast.Param p : f.params) {
            Type t = typeFromString(p.type, p);
            paramTypes.add(t);
            if (t.isError()) {
                headerOk = false;
            }
        }

        
        List<Type> returnTypes = new ArrayList<>();
        for (Ast.Param r : f.returns) {
            Type t = typeFromString(r.type, r);
            returnTypes.add(t);
            if (t.isError()) {
                headerOk = false;
            }
        }

        
        
        if (returnTypes.size() > 1) {
            for (int i = 0; i < returnTypes.size(); i++) {
                Type rt = returnTypes.get(i);
                if (!rt.isError() && !(rt instanceof IntType)) {
                    Ast.Param rp = f.returns.get(i);
                    errors.report(rp.line, rp.column,
                            "функция с несколькими результатами требует, чтобы каждый был int; найден " + rt.pretty());
                    headerOk = false;
                }
            }
        }

        
        Signature sig = new Signature(paramTypes, returnTypes);
        if ("length".equals(f.name)) {
            errors.report(f.line, f.column, "имя 'length' зарезервировано встроенной функцией");
            headerOk = false;
        } else if ("set".equals(f.name)) {
            errors.report(f.line, f.column, "имя 'set' зарезервировано встроенной функцией");
            headerOk = false;
        }
        Symbol sym = Symbol.function(f.name, sig, f.line, f.column);
        if (!moduleTable.insert(sym)) {
            Symbol prev = moduleTable.lookup(f.name).orElse(null);
            String prevPos = prev != null ? " (предыдущее объявление: " + prev.position() + ")" : "";
            errors.report(f.line, f.column,
                    "повторное объявление функции '" + f.name + "'" + prevPos);
            headerOk = false;
        }

        return new FunctionInfo(f, sig, headerOk);
    }

    
    public static Type typeFromString(String text, Ast.Node node) {
        if (text == null) {
            
            return new TypeVar();
        }
        return switch (text) {
            case "int" -> IntType.INSTANCE;
            case "int[]" -> IntArrayType.INSTANCE;
            default -> {
                if (node != null) {
                    
                    
                    
                }
                yield ErrorType.INSTANCE;
            }
        };
    }
}
