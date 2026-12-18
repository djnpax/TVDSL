# HW3. Semantic analysis and type checking for Funny (TVDSL)

Semantic analyzer and type checker for the Funny language, built on top of
[HW1](../hw1) (lexer) and [HW2](../hw2) (LL(1) parser + AST). The spec is
**Chapter 5** and **Appendix V** of the course textbook («Трансляция и
верификация предметно-ориентированных языков», Марьясов, Злыгостев, 2026).

## What this homework implements

Per the HW3 task spec, the module adds:

1. **Symbol tables**: scopes, redeclaration detection, use-before-declaration.
2. **Typing**: rules for expressions, operators, function calls; signature and
   argument-count checking.
3. **Unification** for the simple type universe of Funny (`int`, `int[]`,
   `pred`, function signatures).
4. **Diagnostics**: error messages with token / node positions.
5. **Annotated AST**: every expression node carries its type, every `Var`
   carries a reference to its symbol-table entry.
6. **Bonus (+2)**: local type inference — locals without an explicit `:type`
   annotation get their type inferred from the system of constraints collected
   from all usages (Chapter 5, §5.5 «Неизвестный тип локальной переменной» and
   §5.8 «Локальный вывод типов»). Contradictions and impossible inferences are
   reported as errors.

## Build

JDK 21 and Maven 3.8+ are required. HW1 and HW2 must be installed into the
local Maven cache first (one-time):

```
cd hw1 && mvn clean install
cd ../hw2 && mvn clean install
cd ../hw3 && mvn clean package
```

`mvn test` runs `semantics.SemanticAnalyzerTest` (HW3) plus `parser.ParserTest`
and `lexer.FunnyLexerTest` (regression from HW2).

## Run

`--check [FILE]` runs the full pipeline lexer → parser → semantic analyzer and
prints the annotated AST followed by any errors. Exit code is `0` if there are
no errors, `1` otherwise. Each diagnostic is printed as
`error <line>:<column>: <message>`, the same format HW2 already uses, so the
user sees one consistent style across the whole pipeline.

```
java -jar target/hw3-1.0-SNAPSHOT.jar --check examples/gcdIter.funny
java -jar target/hw3-1.0-SNAPSHOT.jar --check --errors-only test/negative/write_to_param.funny
printf 'main() returns r:int { r = x + 1; }\n' | java -jar target/hw3-1.0-SNAPSHOT.jar --check
```

Supported CLI flags:

| Flag | Effect |
| --- | --- |
| `--check [FILE]` | parse + semantic analysis, print annotated AST + errors |
| `--errors-only` | with `--check`, print only errors (skip AST) |
| `--no-inference` | disable local type inference (bonus); locals must have `:type` |
| `--parse [FILE]`, `--ast [FILE]` | HW2 behavior: print plain AST |
| `--nfa`, `--dfa`, `--min`, `--test`, `--json` | HW1 behavior: lexer DFA tooling |
| `--help` | usage |

## Supported constructs

The full set supported by HW2's parser is covered (see `hw2/grammar.txt`):

- **Functions** with parameters, `requires`, `returns` (one or several),
  `ensures`, `uses`, body.
- **Statements**: assignment, tuple assignment, `if`/`else`, `while` with
  optional `invariant`, `assert`, `assume`, block.
- **Expressions**: `+`, `-`, `*`, `/`, unary `-`, comparisons
  (`==`, `!=`, `<`, `>`, `<=`, `>=`), function calls, `length(a)`, array
  indexing `a[i]`, integer literals, parenthesized expressions.
- **Conditions and predicates**: `and`, `or`, `not`, right-associative `->`,
  `true`, `false`.
- **Built-ins**: `length : (int[]) → (int)`, `set : (int[], int, int) → (int[])`
  — the latter comes from the desugaring `a[i] = v` ⇒ `a = set(a, i, v)` that
  HW2's parser already performs.
- **Array semantics**: functional update of arrays; assignment of arrays by
  value (sharing/copy-on-write is a runtime concern, not a static one).

## What is intentionally not supported

These follow HW2's grammar (`hw2/grammar.txt`, «Отклонения от приложения В»)
and are out of scope for HW3:

- **Formulas with `=>`** and **quantifiers `forall`/`exists`** — the HW1 lexer
  does not produce a `|` token, so HW2's parser cannot recognize them.
  Contract examples in the textbook that use `exists` (e.g. `findFirst`) are
  therefore not parseable as written; the corresponding inference and
  scope-shadowing rules for quantifier variables are not implemented because
  the input AST never contains a quantifier node.
- **Multi-dimensional arrays** `a[i][j]` — explicitly rejected by the HW2
  parser.
- The `function` keyword — recognized by the lexer but reported as an error by
  the parser ( Funny declares functions without it).

## Annotated AST format

The annotated AST extends HW2's plain-AST format with type and symbol
annotations, keeping two-space indentation per level so that diffs against HW2
output stay readable. Example (excerpt from `examples/gcdIter.funny`):

```
Module
  Function gcdIter
    signature: (int, int) -> (int)
    params
      Param a : int    [param, readonly]
      Param b : int    [param, readonly]
    requires
      Binary and    : pred
        Binary >    : pred
          Var a ->gcdIter.a    : int
          Int 0    : int
        ...
    returns
      Param g : int    [result, mutable]
    uses
      Local x : int (inferred)    [local, mutable]
      Local y : int (inferred)    [local, mutable]
    body
      Block
        Assign x ->gcdIter.x
          Var a ->gcdIter.a    : int
        ...
```

Concretely:

- `Function` gets a `signature: ...` line right under the name.
- Every expression node (`Binary`, `Unary`, `Call`, `Index`, `Var`, `IntLit`,
  `BoolLit`) gets a `    : <type>` suffix.
- `Var` gets a `    -><owner>.<name>` reference to the symbol-table entry.
- `Call` additionally gets `    :: (params) -> (results)` showing the resolved
  signature.
- `Assign` gets a `    -><owner>.<name>` reference for its target.
- `Param` shows `[param, readonly]` or `[result, mutable]`.
- `Local` shows `[local, mutable]`, and if the type was inferred rather than
  annotated, the type is followed by ` (inferred)`.

The annotated AST is stored as an `IdentityHashMap<Node, Annotation>` over the
HW2 AST nodes (see `annotated/AnnotatedAst.java`), so HW4 / project phases can
reuse the same AST object together with the attached type / symbol info
(Chapter 6, §6.3 «Аннотированное AST как первая IR»).

## Test examples

```
examples/        # small standalone programs (positive)
test/positive/   # positive test inputs used by tests
test/negative/   # negative test inputs used by tests
```

Each negative example exercises a distinct class of error from §5.9 of the
textbook:

| File | Error class |
| --- | --- |
| `unknown_name.funny` | unknown identifier |
| `write_to_param.funny` | writing to a readonly parameter |
| `array_update_on_param.funny` | `a[i] = v` on a parameter desugars to `a = set(...)`; `a` is readonly |
| `shadowing.funny` | local name shadows a parameter (Funny forbids shadowing) |
| `type_mismatch.funny` | assigning `int` to an `int[]` variable |
| `wrong_arity.funny` | wrong argument count |
| `multi_result_in_expr.funny` | multi-result call used inside an expression |
| `read_before_def.funny` | reading a local before its first assignment |
| `return_undefined.funny` | return value not defined on every path |
| `if_not_predicate.funny` | `if` condition is not a predicate |
| `inference_conflict.funny` (bonus) | contradictory constraints during type inference |
| `inference_impossible.funny` (bonus) | no constraints available to infer the type |

See `REPORT.md` for the type rules, scope rules, limitations, and the design of
each analysis pass.
