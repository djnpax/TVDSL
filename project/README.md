# Проект «Компилятор Funny для JVM»

Сквозная реализация по ТЗ: модуль Funny → один `public final` JVM-класс
(`.class`, major 52 = Java 8+), по одному `public static` методу на функцию,
массивы — на рантайм-классе `ImmutableIntArray`, множественный возврат —
кортежем `int[]` (бонус: POJO). Компилятор построен на цепочке ДЗ
HW1–HW4 и замыкает её верификационными бонусами (`--runtime-asserts`,
`--smt`+Z3, `--tuple=pojo`).

```
 .funny ──HW1 ДКА──► токены ──TokenFixer──► HW2 парсер ──► AST ──HW3──►
 ──аннотированное AST──► HW4 IR ──оптимизации──► jvm-эмиттер ──► .class ──Runner──►
```

## Структура

```
project/
├── funnyc/            компилятор (Maven-модуль; packages: funny, jvm, runner, vc, cli)
│   ├── src/main/java  Main (CLI), funny/ (фронтенд+инструментатор+оркестратор),
│   │                  jvm/ (эмиттер: Cp, MethodCode, JvmTypes, Emitter), runner/, vc/
│   └── src/test/java  selftest/SelfTest (без JUnit) + тонкие JUnit-обёртки
├── hw1..hw4/          исходники ДЗ с аддитивными патчами (см. PATCHES.md)
├── runtime/           ImmutableIntArray.java (ТЗ «Предоставляемый рантайм-класс»)
├── examples/          положительные .funny (arith, control, max3, sumTo, gcdIter,
│                      fact, divide, minmax3, growarray (пример ТЗ), sumArr,
│                      aliasing, assertdemo, formulas, exceptions)
├── test/positive/     позитивные регрессии HW3
├── test/negative/     24 негативных файла (синтаксис/типы/семантика/формулы)
├── test/vc/broken/    программы со сломанными аннотациями (VC должен дать sat)
├── harness/Main.java  вызов сгенерированного кода из обычной Java (сценарий ТЗ)
├── scripts/           build.sh (javac-путь), run.sh (демо), vc.sh (Z3-проверка)
├── libs/              funnyc.jar (fat), funny-runtime.jar
└── report-assets/     javap-листинги для отчёта
```

## Быстрый старт

Нужен JDK 21+ (`javac`).

```bash
bash scripts/build.sh          # сборка без Maven и без внешних зависимостей
java -jar libs/funnyc.jar examples/growarray.funny --run grow
# => [42, 0, 0, 17]
```

Полное демо (сборка + SelfTest + все сценарии + harness):

```bash
bash scripts/run.sh
```

Maven-путь (эквивалентен):

```bash
cd hw1 && mvn clean install
cd ../hw2 && mvn clean install
cd ../hw3 && mvn clean install
cd ../hw4 && mvn clean install
cd ../funnyc && mvn clean package
mvn test                       # 64 теста, включая регрессию HW1–HW4
```

## CLI

```
funnyc [опции] FILE.funny                # только файл → скомпилировать в -o
funnyc --runtime-asserts FILE --run f 42 # флаги ДО файла, --run ПОСЛЕДНИЙ
```

| Опции | Назначение |
|---|---|
| `--tokens/--parse/--desugar/--check` | дампы стадий (`--desugar` показывает `a[i]=v → a = set(a,i,v)`) |
| `--ir/--opt-ir/--cfg/--cfg-dot/--conflicts[-dot]/--colors/--metrics/--ir-json` | IR-инструментарий HW4 поверх нашего IR |
| `--no-algsimp --no-constprop --no-cse --no-dce --no-opt` | управление оптимизациями HW4 |
| `-o DIR`, `--class-name NAME` | вывод компиляции |
| `--runtime-asserts` | бонус: проверки assert/assume/requires/ensures/invariant в рантайме |
| `--tuple=pojo` | бонус: множественный возврат через POJO-класс вместо int[] |
| `--smt [DIR]` | бонус: VC (wp по контрактам) в SMT-LIB 2 |
| `--run FUNC args…` | запуск: int — `42`, массив — `[1,2,3]` |
| `--runtime-jar PATH` | путь к funny-runtime.jar (поиск: ., ./libs) |

Коды возврата: 0 — ок; 1 — ошибки компиляции; 2 — рантайм-исключение JVM.

## Верификация (бонусы)

```bash
Z3=/path/to/z3 bash scripts/vc.sh examples/max3.funny examples/sumTo.funny \
    examples/gcdIter.funny examples/fact.funny examples/formulas.funny \
    examples/divide.funny examples/minmax3.funny examples/assertdemo.funny
# → unsat (доказано) для всех функций
Z3=/path/to/z3 bash scripts/vc.sh test/vc/broken/*.funny
# → sat: контрпримеры
```

Тесты:

```bash
java -cp build/fat:libs/funny-runtime.jar selftest.SelfTest   # Z3 из PATH/Z3 env
Z3=... bash scripts/run.sh                                    # то же + демо
```

## Документация

* **REPORT.md** — технический отчёт (ABI, эмиттер, фреймы, оптимизации,
  бонусы, тесты, связь с HW1–HW6, ограничения).
* **PATCHES.md** — точные дельты к исходникам HW1–HW4 и почему они
  обратно совместимы (все прежние тесты зелёные).
* **report-assets/** — javap-листинги сгенерированных классов.

## Замечания

* Funny лексически ASCII-only (ДКА HW1): кириллица запрещена даже в
  комментариях; юникодная стрелка `→` допускается (переводится в `->`).
* Функции без `ensures` по спецификации не имеют постусловия (= false):
  VC-генератор корректно показывает их недоказуемыми, если вычисление
  зависит от результата.
* `funny-runtime.jar` здесь собран из `runtime/ImmutableIntArray.java` строго
  по тексту ТЗ (API идентичен официальному `funny-runtime.jar`; при желании
  замените файл в `libs/` на официальный — байткод к нему совместим).
