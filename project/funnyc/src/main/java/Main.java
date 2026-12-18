import annotated.AnnotatedPrinter;
import ast.Ast;
import cli.CliArgs;
import funny.Compiler;
import funny.Frontend;
import ir.Instr;
import ir.IrFunction;
import ir.IrPrinter;
import ir.IrProgram;
import jvm.Emitter;
import cfg.CfgBuilder;
import cfg.CfgPrinter;
import cfg.ControlFlowGraph;
import ra.GreedyColoring;
import ra.InterferenceGraph;
import runner.Runner;
import tokens.Token;
import tokens.TokenType;
import vc.VcGenerator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;









public class Main {

    public static void main(String[] args) throws IOException {
        CliArgs cli = CliArgs.parse(args);
        if (cli.help) {
            printHelp();
            return;
        }
        boolean defaultCompile = !cli.anyModeSet() && cli.freeFile != null;
        boolean doCompile = cli.compileRequested || cli.runFunc != null || defaultCompile;
        if (cli.freeFile == null && !cli.anyModeSet()) {
            printHelp();
            return;
        }

        
        if (cli.tokens) {
            String text = readInput(cli.tokensFile, cli.freeFile);
            Frontend.Parsed front = Frontend.parse(text);
            for (Token t : front.tokens()) {
                if (t.type == TokenType.EOF) {
                    System.out.printf("  [EOF] %d:%d%n", t.line, t.column);
                } else {
                    System.out.printf("  [%-12s] '%s' %d:%d%n", t.type, t.lexeme, t.line, t.column);
                }
            }
            if (!anyOther(cli, doCompile)) {
                System.exit(pipelineExit(front));
            }
        }

        
        if (cli.parse || cli.desugar) {
            String text = readInput(firstOf(cli.parseFile, cli.desugarFile, cli.freeFile), null);
            Frontend.Parsed front = Frontend.parse(text);
            if (cli.parse) {
                System.out.print(front.parsed().module().pretty());
            }
            if (cli.desugar) {
                System.out.println("=== Desugared AST (a[i] = v → a = set(a, i, v); "
                        + "десугаринг выполняется в парсере) ===");
                System.out.print(desugaredView(front.parsed().module()));
            }
            for (String error : front.parsed().errors()) {
                System.out.println("error " + error);
            }
            if (!anyOther(cli, doCompile)) {
                System.exit(pipelineExit(front));
            }
        }

        
        if (cli.check) {
            String text = readInput(cli.checkFile, cli.freeFile);
            Frontend.Checked checked = Frontend.check(text, cli.noInference);
            if (!cli.errorsOnly) {
                AnnotatedPrinter printer = new AnnotatedPrinter(checked.annotated());
                System.out.print(printer.pretty(checked.module()));
            }
            for (String error : checked.allErrors()) {
                System.out.println("error " + error);
            }
            if (!anyOther(cli, doCompile)) {
                System.exit(checked.ok() ? 0 : 1);
            }
        }

        
        boolean backend = doCompile || cli.ir || cli.optIr || cli.cfg || cli.cfgDot
                || cli.conflicts || cli.conflictsDot || cli.colors || cli.metrics
                || cli.irJson || cli.smt;
        if (backend) {
            String file = firstOf(cli.freeFile, cli.optIrFile, cli.irFile,
                    cli.checkFile, cli.parseFile, cli.tokensFile, cli.desugarFile);
            if (file == null && cli.runFunc != null) {
                System.err.println("error: для --run укажите .funny файл до --run FUNC [args] "
                        + "(--run забирает остаток аргументов)");
                System.exit(1);
            }
            String text = file != null
                    ? Files.readString(Paths.get(file))
                    : new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            String className = classNameFor(cli, file);
            Compiler.Backend result = Compiler.compilePipeline(text, className, cli);
            if (!result.errors().isEmpty()) {
                for (String e : result.errors()) {
                    System.out.println("error " + e);
                }
                System.exit(1);
            }

            printIrDumps(result, cli);

            if (cli.smt) {
                printSmt(result, cli, className);
            }

            if (doCompile) {
                Path out = Paths.get(cli.outDir);
                Files.createDirectories(out);
                for (Map.Entry<String, byte[]> e : result.emitted().classes().entrySet()) {
                    Path target = out.resolve(e.getKey() + ".class");
                    Files.write(target, e.getValue());
                    System.out.println("wrote " + target + " (" + e.getValue().length + " bytes)");
                }
                System.out.println("=== Compiled: " + className + " ===");
                for (Emitter.MethodSummary m : result.emitted().methods()) {
                    System.out.println("method: " + prettyMethod(m));
                }
            }

            if (cli.runFunc != null) {
                int code = Runner.run(className, result.emitted().classes(),
                        result.emitted().methods(), cli.runFunc, cli.runArgs, cli.runtimeJar);
                if (code != 0) {
                    System.exit(code);
                }
            }
        }
    }

    
    
    
    

    private static void printIrDumps(Compiler.Backend result, CliArgs cli) {
        int beforeInstr = 0;
        int beforeTemps = 0;
        if (cli.ir) {
            System.out.println("=== IR (before optimization) ===");
            IrProgram before = Compiler.unoptimizedIr(result, cli);
            beforeInstr = before.totalInstructions();
            beforeTemps = before.totalTemps();
            System.out.print(IrPrinter.pretty(before));
        }
        if (cli.optIr || cli.ir) {
            System.out.println("=== IR (after optimization) ===");
            System.out.print(IrPrinter.pretty(result.program()));
        }

        if (cli.cfg || cli.cfgDot) {
            for (IrFunction f : result.program().functions()) {
                ControlFlowGraph cfg = CfgBuilder.build(f);
                if (cli.cfg) {
                    System.out.println("--- CFG for " + f.name() + " ---");
                    System.out.print(CfgPrinter.text(cfg));
                }
                if (cli.cfgDot) {
                    System.out.println("--- CFG DOT for " + f.name() + " ---");
                    System.out.print(CfgPrinter.dot(cfg));
                }
            }
        }

        int totalColors = 0;
        if (cli.conflicts || cli.conflictsDot || cli.colors || cli.metrics || cli.irJson) {
            for (IrFunction f : result.program().functions()) {
                ControlFlowGraph cfg = CfgBuilder.build(f);
                InterferenceGraph g = InterferenceGraph.build(cfg);
                GreedyColoring coloring = new GreedyColoring(g);
                coloring.color();
                totalColors = Math.max(totalColors, coloring.colorCount());
                if (cli.conflicts) {
                    System.out.println("--- Interference graph for " + f.name() + " ---");
                    System.out.print(g.toText());
                }
                if (cli.conflictsDot) {
                    System.out.println("--- Interference DOT for " + f.name() + " ---");
                    System.out.print(g.toDot(f.name()));
                }
                if (cli.colors) {
                    System.out.println("--- Coloring for " + f.name() + " ---");
                    System.out.print(coloring.toText());
                }
            }
        }

        if (cli.metrics || cli.ir) {
            
            if (beforeInstr == 0) {
                IrProgram before = Compiler.unoptimizedIr(result, cli);
                beforeInstr = before.totalInstructions();
                beforeTemps = before.totalTemps();
            }
            if (cli.metrics) {
                System.out.println("=== Metrics ===");
                System.out.println("instructions before: " + beforeInstr);
                System.out.println("instructions after:  " + result.program().totalInstructions());
                System.out.println("temps before:        " + beforeTemps);
                System.out.println("temps after:         " + result.program().totalTemps());
                System.out.println("max colors:          " + totalColors);
            }
        }

        if (cli.irJson) {
            System.out.println("{");
            System.out.println("  \"before\": { \"instructions\": " + beforeInstr
                    + ", \"temps\": " + beforeTemps + " },");
            System.out.println("  \"after\":  { \"instructions\": " + result.program().totalInstructions()
                    + ", \"temps\": " + result.program().totalTemps() + " },");
            System.out.println("  \"maxColors\": " + totalColors);
            System.out.println("}");
        }
    }

    private static void printSmt(Compiler.Backend result, CliArgs cli, String className) {
        List<String> errors = new ArrayList<>();
        List<VcGenerator.Obligation> obligations =
                VcGenerator.generate(result.module(), result.checked().annotated(), errors);
        for (String error : errors) {
            System.out.println("error " + error);
        }
        Path dir = cli.smtDir != null ? Paths.get(cli.smtDir) : null;
        if (dir != null) {
            try {
                Files.createDirectories(dir);
            } catch (IOException e) {
                System.out.println("error: не создать каталог " + dir + ": " + e.getMessage());
                return;
            }
        }
        for (VcGenerator.Obligation o : obligations) {
            if (dir != null) {
                Path target = dir.resolve(className + "." + o.function() + ".smt2");
                try {
                    Files.writeString(target, o.smt());
                    System.out.println("wrote " + target);
                } catch (IOException e) {
                    System.out.println("error: " + e.getMessage());
                }
            } else {
                System.out.println("=== SMT for " + o.function() + " ===");
                System.out.print(o.smt());
            }
        }
    }

    private static String desugaredView(Ast.Module module) {
        StringBuilder sb = new StringBuilder();
        for (Ast.Function f : module.functions) {
            sb.append(desugaredFunction(f, new ArrayList<>()));
        }
        return sb.toString();
    }

    private static String desugaredFunction(Ast.Function f, List<String> found) {
        StringBuilder sb = new StringBuilder();
        collectDesugars(f.body, found);
        sb.append("function ").append(f.name).append(": десугаренных обновлений массива: ")
                .append(found.size()).append('\n');
        for (String s : found) {
            sb.append("  ").append(s).append('\n');
        }
        return sb.toString();
    }

    private static void collectDesugars(Ast.Node s, List<String> found) {
        if (s instanceof Ast.Block b) {
            for (Ast.Node st : b.statements) {
                collectDesugars(st, found);
            }
        } else if (s instanceof Ast.If i) {
            collectDesugars(i.thenBranch, found);
            if (i.elseBranch != null) {
                collectDesugars(i.elseBranch, found);
            }
        } else if (s instanceof Ast.While w) {
            collectDesugars(w.body, found);
        } else if (s instanceof Ast.Assign a) {
            if (a.value instanceof Ast.Call c && "set".equals(c.name)) {
                found.add(a.target + "[" + exprText(c.args.get(1)) + "] = "
                        + exprText(c.args.get(2)) + "  →  " + a.target
                        + " = set(" + a.target + ", " + exprText(c.args.get(1)) + ", "
                        + exprText(c.args.get(2)) + ")");
            }
        } else if (s instanceof Ast.TupleAssign ta) {
            
        }
    }

    private static String exprText(Ast.Node e) {
        if (e instanceof Ast.IntLit lit) {
            return lit.text;
        }
        if (e instanceof Ast.Var v) {
            return v.name;
        }
        if (e instanceof Ast.Binary b) {
            return "(" + exprText(b.left) + " " + b.op + " " + exprText(b.right) + ")";
        }
        if (e instanceof Ast.Unary u) {
            return "(" + u.op + " " + exprText(u.inner) + ")";
        }
        if (e instanceof Ast.Call c) {
            List<String> args = new ArrayList<>();
            for (Ast.Node a : c.args) {
                args.add(exprText(a));
            }
            return c.name + "(" + String.join(", ", args) + ")";
        }
        if (e instanceof Ast.Index ix) {
            return exprText(ix.array) + "[" + exprText(ix.index) + "]";
        }
        return "?";
    }

    
    
    

    private static String prettyMethod(Emitter.MethodSummary m) {
        List<String> params = new ArrayList<>();
        for (String d : m.paramDescs()) {
            params.add(d.equals("I") ? "int" : "ImmutableIntArray");
        }
        String result;
        if (m.results() == 1) {
            result = m.resultDescs().get(0).equals("I") ? "int" : "ImmutableIntArray";
        } else if ("POJO".equals(m.resultKind())) {
            result = "<module>$" + m.name() + "Ret";
        } else {
            result = "int[]";
        }
        String tupleInfo = m.results() > 1
                ? "   // кортеж: " + String.join(", ", m.resultNames())
                : "";
        return "public static " + result + " " + m.name() + "(" + String.join(", ", params) + ")"
                + tupleInfo;
    }

    private static String classNameFor(CliArgs cli, String file) {
        if (cli.className != null) {
            return sanitize(cli.className);
        }
        if (file != null) {
            String stem = Paths.get(file).getFileName().toString();
            int dot = stem.lastIndexOf('.');
            if (dot > 0) {
                stem = stem.substring(0, dot);
            }
            return sanitize(stem);
        }
        return "FunnyModule";
    }

    private static String sanitize(String name) {
        StringBuilder sb = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (Character.isJavaIdentifierPart(c)) {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        if (sb.isEmpty() || !Character.isJavaIdentifierStart(sb.charAt(0))) {
            sb.insert(0, "_");
        }
        return sb.toString();
    }

    private static String readInput(String file, String freeFile) throws IOException {
        String target = firstOf(file, freeFile);
        return target != null
                ? Files.readString(Paths.get(target))
                : new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
    }

    private static String firstOf(String... values) {
        for (String v : values) {
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    private static boolean anyOther(CliArgs cli, boolean doCompile) {
        return doCompile || cli.check || cli.ir || cli.optIr || cli.cfg || cli.cfgDot
                || cli.conflicts || cli.conflictsDot || cli.colors || cli.metrics
                || cli.irJson || cli.runFunc != null || cli.smt;
    }

    private static int pipelineExit(Frontend.Parsed front) {
        return front.parsed().ok() ? 0 : 1;
    }

    private static void printHelp() {
        System.out.println("""
                funnyc — компилятор Funny → JVM (проект; переиспользует конвейер HW1–HW4)

                Использование:
                  funnyc [опции] FILE.funny          # по умолчанию: скомпилировать FILE
                  funnyc --run FUNC ARGS... FILE     # скомпилировать и выполнить FUNC

                Дампы стадий:
                  --tokens [FILE]     токены (включая =>, |, ->/→)
                  --parse [FILE]      AST (синоним: --ast)
                  --desugar [FILE]    показать результаты десугаринга a[i]=v → set
                  --check [FILE]      аннотированное AST + ошибки (HW3)
                  --errors-only       с --check: только ошибки
                  --no-inference      отключить локальный вывод типов
                  --ir [FILE]         IR до/после оптимизаций (HW4)
                  --opt-ir [FILE]     IR только после оптимизаций
                  --cfg / --cfg-dot   CFG текстом / DOT
                  --conflicts[-dot]   граф конфликтов регистров
                  --colors            жадная раскраска
                  --metrics           метрики IR
                  --ir-json           метрики IR в JSON
                  --no-algsimp / --no-constprop / --no-cse / --no-dce / --no-opt

                Компиляция и запуск:
                  -c / --compile      выдать .class (неявно, если задан только файл)
                  -o, --out DIR       каталог вывода (по умолчанию '.')
                  --class-name NAME   имя класса модуля (по умолчанию — имя файла)
                  --runtime-asserts   вставлять проверки контрактов в байткод
                  --tuple=pojo        множественный возврат через POJO-класс (бонус)
                  --run FUNC ARGS...  запустить FUNC; int: 42, массив: [1,2,3]
                  --runtime-jar PATH  путь к funny-runtime.jar (иначе ./, ./libs/)

                Верификация (бонус):
                  --smt [DIR]         VC (wp по контрактам) в SMT-LIB 2; проверять z3

                  --help              эта справка
                """);
    }
}
