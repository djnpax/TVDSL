package semantics;

import ast.Ast;
import annotated.AnnotatedAst;
import java.util.List;
import symbol.SymbolTable;





















public final class SemanticAnalyzer {

    private final boolean bonusInference;

    public SemanticAnalyzer() {
        this(true);
    }

    public SemanticAnalyzer(boolean bonusInference) {
        this.bonusInference = bonusInference;
    }

    public Result analyze(Ast.Module module) {
        ErrorReporter errors = new ErrorReporter();
        SymbolTable moduleTable = new SymbolTable();
        moduleTable.push("module");

        
        
        FunctionSignaturesPass pass1 = new FunctionSignaturesPass(errors, moduleTable);
        List<FunctionInfo> infos = pass1.collect(module);
        List<FormulaInfo> formulaInfos = pass1.collectFormulas(module);

        
        AnnotatedAst annotated = new AnnotatedAst();
        TypeChecker pass2 = new TypeChecker(errors, moduleTable, annotated,
                infos, formulaInfos, bonusInference);
        pass2.check();

        moduleTable.pop();
        return new Result(annotated, errors.errorStrings(), errors.errors(), errors.hasErrors());
    }

    
    public record Result(AnnotatedAst annotated,
                         List<String> errorStrings,
                         List<SemanticError> errors,
                         boolean hasErrors) {
    }
}
