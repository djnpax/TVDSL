# HW3. Report

This report describes the design of the semantic analyzer for Funny (TVDSL),
the type system, the scope rules, the diagnostics strategy, and the annotated
AST format. The spec is Chapter 5 and Appendix V of the course textbook.

## 1. Supported types and signatures

Funny has two value types and one predicate sort (Appendix V, §V.2; Chapter 5,
§5.5):

```
tau ::= int | int[]      -- value types
sort pred               -- separate sort for conditions and predicates
```

There is no stored `bool` type. Conditions in `if` / `while`, arguments of
`assert` / `assume`, and contracts (`requires`, `ensures`, `invariant`) all
require the sort `pred`:

- Comparisons of two `int` expressions yield `pred`.
- Logical connectives `and`, `or`, `not`, `->` require `pred` operands and
  return `pred`.
- `true` and `false` are literals of sort `pred`.

Function signatures follow `(τ_1, ..., τ_n) -> (ρ_1, ..., ρ_m)`. Per §5.8 of the
textbook, when a function returns several values each must be `int`; a single
return value may be `int` or `int[]`. This rule is checked in
`FunctionSignaturesPass` so that the project's JVM ABI encoding (single result
keeps its type; multi-result is packed into `int[]`) is unambiguous.

Two built-in functions are pre-registered in the module symbol table:

| Name | Signature | Source |
| --- | --- | --- |
| `length` | `(int[]) -> (int)` | §5.6 «Индексация и встроенная функция length» |
| `set` | `(int[], int, int) -> (int[])` | §5.8 «Функциональное обновление массивов» — `a[i] = v` desugars to `a = set(a, i, v)` in HW2's parser |

## 2. Symbol table and scopes

The symbol-table entry is the tuple `(name, kind, shape, mutable, declPos)` of
§5.2:

| Field | Meaning |
| --- | --- |
| `name` | identifier |
| `kind` | `FUNCTION`, `PARAM`, `RESULT`, or `LOCAL` |
| `shape` | `Type` for variables; `Signature` for functions |
| `mutable` | `false` for parameters (incl. array parameters), `true` for results and locals |
| `declPos` | `line:column` of the declaration token |

Scopes are stacked (§5.3 «Глубина областей видимости»). Lookup goes from the
innermost scope outward — this is lexical scoping.

For one function we open two scopes:

1. `module` scope (with all module-level function symbols and built-ins);
2. `function <name>` scope holding parameters, returns, and `uses` locals.

This single function scope is intentional: per the textbook (§5.3) parameters,
returns, and `uses` locals form one namespace inside a function, and Funny
forbids shadowing inside that namespace. A local whose name matches a parameter
or another local therefore produces either a «запрещённое затенение» or a
«повторное объявление» error — both name the same rule violation.

The Funny scope-visibility matrix (§5.3 «Видимость имён в контрактах») is
implemented by checking each contract in the right order:

| Context | Visible names |
| --- | --- |
| `requires` | only parameters |
| `ensures` | parameters and return values |
| function body | parameters, returns, locals from `uses` |
| `invariant` | parameters, returns, locals |

## 3. Two-pass organization

The analyzer follows the two-pass discipline of §5.9:

1. `FunctionSignaturesPass` walks the `Module` and collects all function
   signatures into the module symbol table. Built-ins `length` and `set` are
   inserted first. Duplicate function names are reported. This pass makes
   recursion and mutual recursion work regardless of textual order (Chapter 5,
   §5.3: «имена функций и формул считаются доступными на модульном уровне после
   предварительного сбора сигнатур»).
2. `TypeChecker` walks each function's contracts and body, resolves names,
   synthesizes types for expressions, checks the special Funny restrictions,
   and builds the annotated AST. After type checking, `DefiniteAssignment`
   runs the dataflow analysis for definite assignment.

This split mirrors what the textbook prescribes and lets us produce several
independent diagnostics in one run instead of stopping at the first error.

## 4. Typing rules

Implemented in `TypeChecker.inferExprType` and helpers; the rules follow §5.6
and §5.7 of the textbook.

| Expression | Rule |
| --- | --- |
| `n` (integer literal) | `: int` |
| `x` (variable) | `: lookup(x).type` |
| `e1 + e2`, `e1 - e2`, `e1 * e2`, `e1 / e2` | operands `int`, result `int` |
| `-e` | operand `int`, result `int` |
| `a[i]` | `a : int[]`, `i : int`, result `int` |
| `length(a)` | `a : int[]`, result `int` (built-in) |
| `f(e_1, ..., e_n)` | arity and argument types must match the signature; if `m = 1`, result is `ρ_1`; if `m > 1`, the call is only valid in a tuple assignment |
| `e1 == e2`, `e1 != e2`, `e1 < e2`, `e1 <= e2`, `e1 > e2`, `e1 >= e2` | operands `int`, result `pred` |
| `not p`, `p and q`, `p or q`, `p -> q` | operands `pred`, result `pred` |
| `true`, `false` | `: pred` |

Statements:

| Statement | Checks |
| --- | --- |
| `x = e;` | `x` resolves to a non-function symbol; `x.mutable` (parameters incl. arrays are readonly); types compatible |
| `x_1, ..., x_m = f(...);` | right side is a call; signature returns `m` results; each `x_i` is mutable and its type matches `ρ_i` |
| `if (c) {...} else {...}` | `c : pred` |
| `while (c) invariant I {...}` | `c : pred`, `I : pred` |
| `assert p;`, `assume p;` | `p : pred` |
| `a[i] = v;` (desugared to `a = set(a, i, v)`) | `a` must be mutable — so writing to an array parameter is rejected (§5.8) |

## 5. Special Funny restrictions (§5.8)

- **Parameters are read-only**, including array parameters. Writing to a
  parameter directly or via `a[i] = v` (which desugars to `a = set(a, i, v)`)
  is an error.
- **Multi-result functions**: if `m > 1`, every `ρ_i` must be `int` (checked
  in `FunctionSignaturesPass`).
- **Multi-result calls in expressions**: a call returning more than one value
  is only allowed in a tuple assignment; using it inside arithmetic or as a
  value is rejected.
- **No shadowing**: a local whose name matches an already-visible parameter,
  result, or local is rejected (§5.3).
- **Definite assignment** (§5.7): a local or return variable must be defined
  on every path that leads to a read; every return variable must be defined on
  every normal exit. The analysis is a forward dataflow with intersection at
  joins:
  - `D_entry = { parameters }`
  - `x = e;` → check reads in `e` against `D`, then `D' = D ∪ {x}`
  - `if (c) {s1} else {s2}` → `D' = D_after(s1) ∩ D_after(s2)`; if no `else`,
    the second set is the unchanged entry set
  - `while (c) {s}` → `D' = D` (the body may not execute)
  - at every normal exit, all return variables must be in `D`.

## 6. Local type inference (bonus, +2)

Per §5.5 and §5.8, a local declared without `:type` gets a type variable
`α_x`. Every usage produces an equality constraint:

- `x = e;` adds `α_x = type(e)`.
- `x + 1` requires `α_x = int`.
- `length(x)` requires `α_x = int[]`.
- `x[i]` requires `α_x = int[]`.
- `f(x)` adds `α_x = τ_i` for the corresponding parameter type.

Unification is implemented in `TypeVar.bind` / `TypeLogic.unifiable`: `α_x` may
be unified only with `int`, `int[]`, or another `TypeVar` (which then shares
the same eventual binding). After type checking, every `α_x` must resolve to
one of the base types. Two failure modes are diagnosed:

| Failure | Error |
| --- | --- |
| Constraints disagree (e.g. `x = length(a)` and `x = a` in the same function) | «несовместимый тип в присваивании: 'x' ранее связан с int, присваивается int[]» |
| No constraint at all (the local is never used in a typing context) | «не удалось вывести тип локальной переменной 'x': нет ограничивающих использований» |

## 7. Diagnostics

Every error carries the `line:column` of the offending AST node and is printed
as `error <line>:<col>: <message>`, matching the format HW2 already uses, so
the user sees a uniform style across all stages.

Errors do not stop after the first one — the analyzer continues through the
rest of the module (§5.9 «При обнаружении нескольких ошибок - не
останавливать после первой»). To suppress cascading errors, the special
`ErrorType` is propagated upward: if a sub-expression already has type
`error`, the parent expression does not emit a secondary «type mismatch»
diagnostic on top of it (§5.9 «узел всё равно можно пометить как error и
продолжить типизацию родительского выражения»).

Representative messages produced by the analyzer:

```
error 2:28: неизвестное имя 'x'
error 1:21: повторное объявление функции 'f' (предыдущее объявление: 1:3)
error 2:3:  запись в readonly-переменную 'a' (param) недопустима
error 3:3:  несовместимый тип в присваивании: 'r' : int[], значение : int
error 4:9:  аргумент 1 вызова 'f': ожидается int, найден int[]
error 2:28: функция 'pair' возвращает 2 значений — вызов допустим только в кортежном присваивании
error 2:5:  чтение 'i' до его определения на этом пути
error 1:21: возвращаемое значение 'r' может быть не определено на некотором пути выполнения
error 2:5:  условие if должно быть предикатом, найден int
error 3:2:  несовместимый тип в присваивании: 'x' ранее связан с int, присваивается int[]
error 1:26: не удалось вывести тип локальной переменной 's': нет ограничивающих использований
```

## 8. Annotated AST

The annotated AST is an `IdentityHashMap<ast.Ast.Node, Annotation>` over the
existing HW2 AST nodes (see `annotated/AnnotatedAst.java`). The `Annotation`
record holds:

- `type` — synthesized type of the expression (set bottom-up);
- `symbol` — for `Var`, `Assign`, `TupleAssign` targets, `Param`, `Local`: the
  resolved `Symbol` entry;
- `signature` — for `Function` and `Call`: the resolved `Signature`;
- `sortPred` — flag marking nodes used in a predicate context (conditions and
  contract bodies);
- `suppressed` — reserved for cascade-suppression bookkeeping.

The pretty-printer (`AnnotatedPrinter`) walks the AST and emits the format
documented in `README.md`: type suffix on every expression, `->owner.name`
reference on `Var` and `Assign`, `:: (params) -> (results)` on `Call`,
`signature: ...` under `Function`, and `[param, readonly]` /
`[result, mutable]` / `[local, mutable]` tags on declarations. Inferred types
are marked with `(inferred)`.

This object is what HW4 / the project middle-end will consume as «annotated
AST as the first IR» (Chapter 6, §6.3).

## 9. Tests

`SemanticAnalyzerTest` (27 tests) covers:

- **Positive**: `inc`, `gcdIter` with contracts and inferred locals, recursion
  via `fact`, arrays and `length` via `sum`, `a[i] = v` on a local array,
  tuple assignment with multiple returns, contracts seeing only allowed
  names, inferred local of type `int[]`.
- **Negative**: unknown name, unknown function call, duplicate function name,
  forbidden shadowing, write to parameter, array update on a parameter (the
  `a = set(...)` desugaring exposes the readonly-ness), type mismatch in
  assignment, arithmetic on an array, wrong argument count, wrong argument
  type, multi-result call in expression, read before definition, return
  undefined on a path, `if`/`while` condition not a predicate, contradictory
  inference, impossible inference, multiple errors in one function (must not
  stop after the first), error format contains `line:col: message`.

All 27 HW3 tests and 16 HW2 regression tests pass.

## 10. Limitations and relation to HW4

The semantic analyzer is bounded by what HW2's parser produces. Per
`hw2/grammar.txt`, the HW2 parser does **not** parse formulas (`f(...) => p`)
or quantifiers (`forall`/`exists`) because the HW1 lexer does not produce a
`|` token. Consequently:

- formula references in predicates are not supported;
- quantifier-bound variables and the corresponding §5.3 scope rule for
  quantifier bodies are not implemented because the input AST never contains
  a quantifier node;
- textbook examples that use `exists` in `ensures` (e.g. `findFirst`) cannot
  be parsed by HW2, so the contracts-only variant without quantifiers is what
  HW3 accepts.

This matches the HW3 task spec: «Использовать парсер/AST из HW2». Extending
the lexer and parser to support `|`, `=>`, `forall`, `exists` is a separate
HW-level change; once done, the type checker would extend naturally because
the symbol table already supports nested scopes.

The annotated AST format is stable and ready for HW4: it is a regular Java
object graph, the type information is accessible via `annotated.typeOf(node)`,
and the symbol information via `annotated.symbolOf(node)`. The next homework
can lower it into three-address-like IR by walking the same AST nodes and
consulting the annotations, exactly as Chapter 6 prescribes.
