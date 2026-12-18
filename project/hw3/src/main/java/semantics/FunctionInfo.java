package semantics;

import ast.Ast;
import types.Signature;











public record FunctionInfo(Ast.Function function, Signature signature, boolean headerOk) {
}
