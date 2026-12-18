package semantics;

import annotated.AnnotatedAst;
import annotated.AnnotatedPrinter;
import ast.Ast;
import dfa.DFAState;
import dfa.HopcroftMinimizer;
import dfa.SubsetConstruction;
import lexer.Lexer;
import nfa.ThompsonBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import parser.Parser;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;



























class SemanticAnalyzerTest {
    private static DFAState start;

    @BeforeAll
    static void buildLexer() {
        var raw = new ArrayList<DFAState>();
        DFAState rawStart = SubsetConstruction.convert(ThompsonBuilder.buildFunnyLexerNFA(), raw);
        var min = new ArrayList<DFAState>();
        start = HopcroftMinimizer.minimize(raw, rawStart, min);
    }

    
    
    

    @Test
    void incFunctionTypeChecks() {
        Result r = analyze("""
                inc(a:int) returns r:int {
                  r = a + 1;
                }
                """);
        assertTrue(r.errors().isEmpty(), r.errors().toString());
        
        assertTrue(r.annotatedText().contains("Binary +    : int"));
        assertTrue(r.annotatedText().contains("Var a ->inc.a    : int"));
        assertTrue(r.annotatedText().contains("signature: (int) -> (int)"));
    }

    @Test
    void gcdIterWithContractsAndInferredLocals() {
        Result r = analyze("""
                gcdIter(a:int, b:int)
                requires a > 0 and b > 0
                returns g:int
                uses x, y
                {
                  x = a;
                  y = b;
                  while (x != y)
                  invariant x > 0 and y > 0
                  {
                    if (x > y) { x = x - y; }
                    else { y = y - x; }
                  }
                  g = x;
                }
                """);
        assertTrue(r.errors().isEmpty(), r.errors().toString());
        
        assertTrue(r.annotatedText().contains("Local x : int (inferred)"));
        assertTrue(r.annotatedText().contains("Local y : int (inferred)"));
    }

    @Test
    void recursionAndFunctionSignaturesCollectedFirst() {
        
        
        Result r = analyze("""
                fact(n:int) returns r:int {
                  if (n == 0) { r = 1; }
                  else { r = n * fact(n - 1); }
                }
                """);
        assertTrue(r.errors().isEmpty(), r.errors().toString());
    }

    @Test
    void arrayAccessAndLength() {
        Result r = analyze("""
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
        assertTrue(r.errors().isEmpty(), r.errors().toString());
        
        assertTrue(r.annotatedText().contains("Call length    : int"));
        assertTrue(r.annotatedText().contains("Index    : int"));
    }

    @Test
    void arrayUpdateOnLocalArray() {
        
        
        Result r = analyze("""
                copy(a:int[]) returns r:int[] uses tmp {
                  tmp = a;
                  tmp = set(tmp, 0, 42);
                  r = tmp;
                }
                """);
        assertTrue(r.errors().isEmpty(), r.errors().toString());
        assertTrue(r.annotatedText().contains("Call set    : int[]"));
    }

    @Test
    void tupleAssignmentWithMultipleReturns() {
        Result r = analyze("""
                swap(a:int, b:int) returns x:int, y:int {
                  x, y = id(b, a);
                }

                id(p:int, q:int) returns u:int, v:int {
                  u = p;
                  v = q;
                }
                """);
        assertTrue(r.errors().isEmpty(), r.errors().toString());
    }

    @Test
    void contractsSeeAllowedNames() {
        
        Result r = analyze("""
                f(a:int) requires a > 0 returns r:int ensures r > a {
                  r = a + 1;
                }
                """);
        assertTrue(r.errors().isEmpty(), r.errors().toString());
    }

    @Test
    void localIntArrayTypeInferred() {
        
        Result r = analyze("""
                copy(a:int[]) returns r:int[] uses tmp {
                  tmp = a;
                  r = tmp;
                }
                """);
        assertTrue(r.errors().isEmpty(), r.errors().toString());
        assertTrue(r.annotatedText().contains("Local tmp : int[] (inferred)"));
    }

    
    
    

    @Test
    void unknownVariableInBody() {
        Result r = analyze("""
                main() returns r:int {
                  r = x + 1;
                }
                """);
        assertFalse(r.errors().isEmpty());
        assertAnyContains(r.errors(), "неизвестное имя 'x'");
        assertAnyStartsWith(r.errors(), "2:");
    }

    @Test
    void unknownFunctionCall() {
        Result r = analyze("""
                main() returns r:int {
                  r = ghost(1);
                }
                """);
        assertAnyContains(r.errors(), "вызов неизвестной функции 'ghost'");
    }

    @Test
    void duplicateFunctionName() {
        Result r = analyze("""
                f(a:int) returns r:int { r = a; }
                f(a:int) returns r:int { r = a; }
                """);
        assertAnyContains(r.errors(), "повторное объявление функции 'f'");
    }

    @Test
    void forbiddenShadowingOfParameter() {
        
        
        
        
        
        Result r = analyze("""
                f(a:int) returns r:int uses a {
                  r = a;
                }
                """);
        boolean found = false;
        for (String e : r.errors()) {
            if (e.contains("затенение") || e.contains("повторное объявление имени 'a'")) {
                found = true;
                break;
            }
        }
        assertTrue(found, "expected shadowing/redeclaration error for 'a', got: " + r.errors());
    }

    @Test
    void writeToParameterIsForbidden() {
        Result r = analyze("""
                bad(a:int) returns r:int {
                  a = a - 1;
                  r = a;
                }
                """);
        assertAnyContains(r.errors(), "запись в readonly-переменную 'a'");
        assertAnyStartsWith(r.errors(), "2:");
    }

    @Test
    void arrayUpdateOnParameterIsForbidden() {
        
        
        Result r = analyze("""
                bad(a:int[], i:int) returns r:int {
                  a[i] = 0;
                  r = a[i];
                }
                """);
        assertAnyContains(r.errors(), "запись в readonly-переменную 'a'");
    }

    @Test
    void typeMismatchInAssignment() {
        Result r = analyze("""
                bad() returns r:int[] {
                  r = 1;
                }
                """);
        assertAnyContains(r.errors(), "несовместимый тип в присваивании");
        assertAnyContains(r.errors(), "'r'");
    }

    @Test
    void arithmeticOnArray() {
        Result r = analyze("""
                bad(a:int[]) returns r:int {
                  r = a + 1;
                }
                """);
        assertAnyContains(r.errors(), "операнд арифметики");
    }

    @Test
    void wrongArgumentCount() {
        Result r = analyze("""
                f(a:int) returns r:int { r = a; }
                main() returns r:int {
                  r = f(1, 2);
                }
                """);
        assertAnyContains(r.errors(), "передано 2 аргументов, ожидается 1");
    }

    @Test
    void wrongArgumentType() {
        
        Result r = analyze("""
                f(a:int) returns r:int { r = a; }
                bad(arr:int[]) returns r:int {
                  r = f(arr);
                }
                """);
        assertAnyContains(r.errors(), "аргумент 1 вызова 'f'");
        assertAnyContains(r.errors(), "ожидается int, найден int[]");
    }

    @Test
    void multiResultCallInsideExpression() {
        Result r = analyze("""
                pair(a:int) returns x:int, y:int { x = a; y = a; }
                main() returns r:int {
                  r = pair(1) + 2;
                }
                """);
        assertAnyContains(r.errors(), "возвращает 2 значений");
        assertAnyContains(r.errors(), "кортежном присваивании");
    }

    @Test
    void readBeforeDefinition() {
        
        Result r = analyze("""
                bad() returns r:int uses i {
                  r = i;
                  i = 0;
                }
                """);
        assertAnyContains(r.errors(), "чтение 'i' до его определения");
    }

    @Test
    void returnUndefinedOnPath() {
        
        Result r = analyze("""
                bad(a:int) returns r:int {
                  if (a > 0) {
                    a = a;
                  } else {
                    r = 0;
                  }
                }
                """);
        assertAnyContains(r.errors(), "возвращаемое значение 'r' может быть не определено");
    }

    @Test
    void ifConditionMustBePredicate() {
        Result r = analyze("""
                bad() returns r:int {
                  if (1) { r = 0; } else { r = 1; }
                }
                """);
        assertAnyContains(r.errors(), "условие if должно быть предикатом");
    }

    @Test
    void whileConditionMustBePredicate() {
        Result r = analyze("""
                bad() returns r:int uses i {
                  i = 0;
                  while (i) { i = i - 1; }
                  r = i;
                }
                """);
        assertAnyContains(r.errors(), "условие while должно быть предикатом");
    }

    @Test
    void localTypeInferenceContradiction() {
        
        Result r = analyze("""
                bad(a:int[]) returns r:int uses x {
                  x = length(a);
                  x = a;
                  r = x;
                }
                """);
        
        
        assertFalse(r.errors().isEmpty(), r.errors().toString());
    }

    @Test
    void localTypeInferenceImpossible() {
        
        Result r = analyze("""
                bad() returns r:int uses s {
                  r = 0;
                }
                """);
        assertAnyContains(r.errors(), "не удалось вывести тип локальной переменной 's'");
    }

    @Test
    void multipleErrorsDoNotStopAfterFirst() {
        
        
        Result r = analyze("""
                bad(a:int) returns r:int {
                  a = a - 1;
                  r = ghost + 1;
                }
                """);
        
        assertAnyContains(r.errors(), "запись в readonly-переменную 'a'");
        assertAnyContains(r.errors(), "неизвестное имя 'ghost'");
    }

    @Test
    void errorsContainPositionAndDescription() {
        Result r = analyze("""
                main() returns r:int {
                  r = ghost;
                }
                """);
        assertFalse(r.errors().isEmpty());
        String first = r.errors().get(0);
        
        assertTrue(first.matches("\\d+:\\d+: .*"), "expected line:col: message, got: " + first);
    }

    
    
    

    private record Result(String annotatedText, List<String> errors, boolean hasErrors) {
    }

    private Result analyze(String source) {
        List<tokens.Token> tokens = Lexer.scan(source, start);
        Parser.Result parsed = new Parser(tokens).parse();
        SemanticAnalyzer analyzer = new SemanticAnalyzer(true);
        SemanticAnalyzer.Result sema = analyzer.analyze(parsed.module());
        AnnotatedPrinter printer = new AnnotatedPrinter(sema.annotated());
        String text = printer.pretty(parsed.module());
        List<String> all = new ArrayList<>(parsed.errors());
        all.addAll(sema.errorStrings());
        return new Result(text, all, !all.isEmpty());
    }

    private static void assertAnyContains(List<String> errors, String fragment) {
        boolean found = false;
        for (String e : errors) {
            if (e.contains(fragment)) {
                found = true;
                break;
            }
        }
        assertTrue(found, "expected an error containing '" + fragment
                + "', got: " + errors);
    }

    private static void assertAnyStartsWith(List<String> errors, String prefix) {
        boolean found = false;
        for (String e : errors) {
            if (e.startsWith(prefix)) {
                found = true;
                break;
            }
        }
        assertTrue(found, "expected an error starting with '" + prefix
                + "', got: " + errors);
    }
}
