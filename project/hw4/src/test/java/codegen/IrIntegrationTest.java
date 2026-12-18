package codegen;

import annotated.AnnotatedAst;
import ast.Ast;
import ir.IrFunction;
import ir.IrPrinter;
import ir.IrProgram;
import ir.Instr;
import lexer.Lexer;
import org.junit.jupiter.api.Test;
import parser.Parser;
import semantics.SemanticAnalyzer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;





class IrIntegrationTest {

    private static final dfa.DFAState LEXER_START = buildLexer();

    private static dfa.DFAState buildLexer() {
        nfa.NFA nfaGraph = nfa.ThompsonBuilder.buildFunnyLexerNFA();
        List<dfa.DFAState> dfaStates = new java.util.ArrayList<>();
        dfa.DFAState dfaStart = dfa.SubsetConstruction.convert(nfaGraph, dfaStates);
        List<dfa.DFAState> minStates = new java.util.ArrayList<>();
        return dfa.HopcroftMinimizer.minimize(dfaStates, dfaStart, minStates);
    }

    private IrProgram compileToIr(String src) {
        List<tokens.Token> tokens = Lexer.scan(src, LEXER_START);
        Parser.Result parsed = new Parser(tokens).parse();
        assertTrue(parsed.errors().isEmpty(), "parse errors: " + parsed.errors());
        SemanticAnalyzer analyzer = new SemanticAnalyzer(true);
        SemanticAnalyzer.Result sema = analyzer.analyze(parsed.module());
        assertTrue(!sema.hasErrors(), "semantic errors: " + sema.errorStrings());
        IrGenerator gen = new IrGenerator(sema.annotated());
        return gen.generate(parsed.module(), List.of());
    }

    @Test
    void factorialEmitsRecursiveCall() {
        IrProgram p = compileToIr("""
                fact(n:int) returns r:int {
                  if (n == 0) {
                    r = 1;
                  } else {
                    r = n * fact(n - 1);
                  }
                }
                """);
        assertEquals(1, p.functions().size());
        IrFunction f = p.functions().get(0);
        String ir = IrPrinter.pretty(f);
        assertTrue(ir.contains("call fact"), "IR должна содержать рекурсивный вызов: " + ir);
        assertTrue(ir.contains("br "), "IR должна содержать условный переход: " + ir);
        assertTrue(ir.contains("ret"), "IR должна заканчиваться ret: " + ir);
    }

    @Test
    void sumEmitsLengthAndIndex() {
        IrProgram p = compileToIr("""
                sum(a:int[]) returns r:int uses i, n {
                  n = length(a);
                  r = 0;
                  i = 0;
                  while (i < n) {
                    r = r + a[i];
                    i = i + 1;
                  }
                }
                """);
        IrFunction f = p.functions().get(0);
        String ir = IrPrinter.pretty(f);
        assertTrue(ir.contains("length"), "IR должна содержать length: " + ir);
        assertTrue(ir.contains("index"), "IR должна содержать index: " + ir);
        assertTrue(ir.contains("while".replace("while", "jmp")), "IR while должен закольцовываться jmp: " + ir);
    }

    @Test
    void swapEmitsTupleCall() {
        IrProgram p = compileToIr("""
                swap(a:int, b:int) returns x:int, y:int {
                  x, y = id(b, a);
                }
                id(p:int, q:int) returns u:int, v:int {
                  u = p;
                  v = q;
                }
                """);
        IrFunction swap = p.functions().get(0);
        String ir = IrPrinter.pretty(swap);
        assertTrue(ir.contains("tcall id"), "IR swap должна содержать tcall id: " + ir);
    }
}
