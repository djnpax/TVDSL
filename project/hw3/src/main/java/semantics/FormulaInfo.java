package semantics;

import ast.Ast;
import types.Signature;








public record FormulaInfo(Ast.FormulaDecl decl, Signature signature, boolean headerOk) {
}
