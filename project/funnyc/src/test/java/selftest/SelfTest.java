package selftest;

import ast.Ast;
import cfg.CfgBuilder;
import cli.CliArgs;
import funny.Compiler;
import funny.Frontend;
import ir.IrPrinter;
import ir.IrProgram;
import runner.Runner;
import vc.VcGenerator;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;











public final class SelfTest {

    private static final String RT_JAR = "libs/funny-runtime.jar";

    public static void main(String[] args) throws Exception {
        List<String> failures = runAll();
        for (String f : failures) {
            System.out.println("FAIL: " + f);
        }
        System.out.println(failures.isEmpty()
                ? "SELFTEST OK: все проверки прошли"
                : "SELFTEST FAILED: " + failures.size() + " провал(ов)");
        System.exit(failures.isEmpty() ? 0 : 1);
    }

    
    public static List<String> runAll() throws Exception {
        List<String> failures = new ArrayList<>();
        frontend(failures);
        semantic(failures);
        backend(failures);
        runtimeContracts(failures);
        pojo(failures);
        vc(failures);
        optimizations(failures);
        return failures;
    }

    
    
    

    public static void frontend(List<String> failures) {
        try {
            
            Frontend.Parsed fx = Frontend.parse(
                    "f(x: int) => x > 0;\n"
                            + "g(a: int, b: int) requires f(a) and forall (i: int | f(i) and i > 0)"
                            + " returns r: int {\n  r = a;\n}\n");
            check(fx.parsed().ok(), "формулы/кванторы парсятся", failures);
            check(fx.parsed().module().formulas.size() == 1,
                    "определение формулы распознано", failures);
            check(hasToken(fx, "FATARROW", "=>"), "FATARROW '=>'", failures);
            check(hasToken(fx, "PIPE", "|"), "PIPE '|'", failures);
            Frontend.Parsed arrow = Frontend.parse(
                    "h(a: int) requires (a > 1 \u2192 a < 5) returns r: int { r = a; }");
            check(arrow.parsed().ok(), "юникодная импликация →", failures);

            
            Frontend.Parsed gr = Frontend.parse("grow() returns a: int[] {\n  a[0] = 42;\n  a[3] = 17;\n}\n");
            check(gr.parsed().ok(), "growarray парсится", failures);
            int setCalls = 0;
            for (Ast.Function f : gr.parsed().module().functions) {
                setCalls += countSetCalls(f.body);
            }
            check(setCalls == 2, "десугаринг: ровно 2 set-обновления, найдено " + setCalls, failures);

            
            Frontend.Parsed bad = Frontend.parse(
                    "f(a: int) returns r: int {\n  if (forall (i: int | i > 0)) { r = 1; } else { r = 0; }\n}\n");
            check(!bad.parsed().ok(), "квантор в if-условии отвергнут", failures);
        } catch (Exception e) {
            failures.add("frontend: исключение " + e);
        }
    }

    private static int countSetCalls(Ast.Node s) {
        if (s instanceof Ast.Block b) {
            int n = 0;
            for (Ast.Node st : b.statements) {
                n += countSetCalls(st);
            }
            return n;
        }
        if (s instanceof Ast.If i) {
            return countSetCalls(i.thenBranch)
                    + (i.elseBranch != null ? countSetCalls(i.elseBranch) : 0);
        }
        if (s instanceof Ast.While w) {
            return countSetCalls(w.body);
        }
        if (s instanceof Ast.Assign a && a.value instanceof Ast.Call c && "set".equals(c.name)) {
            return 1;
        }
        return 0;
    }

    private static boolean hasToken(Frontend.Parsed fx, String typeName, String lexeme) {
        return fx.tokens().stream()
                .anyMatch(t -> t.type.name().equals(typeName) && t.lexeme.equals(lexeme));
    }

    
    
    

    public static void semantic(List<String> failures) throws Exception {
        List<Path> negatives;
        try (Stream<Path> s = Files.list(Paths.get("test/negative"))) {
            negatives = s.filter(p -> p.toString().endsWith(".funny")).sorted().toList();
        }
        check(!negatives.isEmpty(), "негативные примеры на месте", failures);
        for (Path p : negatives) {
            String text = Files.readString(p);
            Frontend.Checked checked = Frontend.check(text, false);
            check(!checked.ok(),
                    "негатив " + p.getFileName() + " обязан падать (ошибок: "
                            + checked.allErrors().size() + ")", failures);
        }
        
        Frontend.Checked formulas =
                Frontend.check(Files.readString(Paths.get("examples/formulas.funny")), false);
        check(formulas.ok(), "formulas.funny проходит семантику: "
                + String.join("; ", formulas.allErrors()), failures);
    }

    
    
    

    
    private static String[] compileAndRun(String file, String[] cliArgs, String func, String... runArgs) {
        try {
            String text = Files.readString(Paths.get(file));
            List<String> argv = new ArrayList<>(Arrays.asList(cliArgs));
            String className = Paths.get(file).getFileName().toString().replaceAll("\\.funny$", "");
            CliArgs cli = CliArgs.parse(argv.toArray(new String[0]));
            Compiler.Backend backend = Compiler.compilePipeline(text, className, cli);
            if (!backend.errors().isEmpty()) {
                return new String[]{"", String.join("; ", backend.errors()), "1"};
            }
            PrintStream outWas = System.out;
            PrintStream errWas = System.err;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
            int code;
            try {
                code = Runner.run(className, backend.emitted().classes(),
                        backend.emitted().methods(), func, Arrays.asList(runArgs), RT_JAR);
            } finally {
                System.setOut(outWas);
                System.setErr(errWas);
            }
            return new String[]{out.toString().trim(), err.toString().trim(), String.valueOf(code)};
        } catch (Exception e) {
            return new String[]{"", "EXCEPTION " + e, "99"};
        }
    }

    private static void expectRun(List<String> failures, String what, String file,
                                 String func, String expected, String... runArgs) {
        String[] r = compileAndRun(file, new String[0], func, runArgs);
        check(expected.equals(r[0]) && "0".equals(r[2]) && r[1].isEmpty(),
                what + " ⇒ ожидалось '" + expected + "', получено stdout='" + r[0]
                        + "' stderr='" + r[1] + "' exit=" + r[2], failures);
    }

    private static void expectException(List<String> failures, String what, String file,
                                        String func, String marker, String... runArgs) {
        String[] r = compileAndRun(file, new String[0], func, runArgs);
        check("2".equals(r[2]) && r[1].contains(marker),
                what + " ⇒ ожидалось исключение " + marker + ", получено exit=" + r[2]
                        + " stderr='" + r[1] + "'", failures);
    }

    public static void backend(List<String> failures) {
        expectRun(failures, "arith()", "examples/arith.funny", "arith", "4");
        expectRun(failures, "sign(5)", "examples/control.funny", "sign", "1", "5");
        expectRun(failures, "sign(0)", "examples/control.funny", "sign", "0", "0");
        expectRun(failures, "sign(-7)", "examples/control.funny", "sign", "-1", "-7");
        expectRun(failures, "max3(3,9,4)", "examples/max3.funny", "max3", "9", "3", "9", "4");
        expectRun(failures, "sumTo(10)", "examples/sumTo.funny", "sumTo", "55", "10");
        expectRun(failures, "sumTo(0)", "examples/sumTo.funny", "sumTo", "0", "0");
        expectRun(failures, "gcdIter(48,36)", "examples/gcdIter.funny", "gcdIter", "12", "48", "36");
        expectRun(failures, "gcdIter(17,5)", "examples/gcdIter.funny", "gcdIter", "1", "17", "5");
        expectRun(failures, "fact(6)", "examples/fact.funny", "fact", "720", "6");
        expectRun(failures, "divide(17,5)", "examples/divide.funny", "divide", "q = 3, r = 2", "17", "5");
        expectRun(failures, "minmax3(7,2,9)", "examples/minmax3.funny", "minmax3",
                "lo = 2, hi = 9, sum = 18", "7", "2", "9");
        expectRun(failures, "sumArr([1,2,3,4])", "examples/sumArr.funny", "sumArr", "10", "[1,2,3,4]");
        expectRun(failures, "sumArr([])", "examples/sumArr.funny", "sumArr", "0", "[]");
        expectRun(failures, "grow()", "examples/growarray.funny", "grow", "[42, 0, 0, 17]");
        expectRun(failures, "aliasing([1,2,3])", "examples/aliasing.funny", "aliasing", "[99, 2, 3]", "[1,2,3]");
        expectRun(failures, "bounded(5)", "examples/formulas.funny", "bounded", "4", "5");
        expectRun(failures, "doubleSafe(30,40)", "examples/formulas.funny", "doubleSafe", "70", "30", "40");
        expectRun(failures, "assertdemo(42)", "examples/assertdemo.funny", "assertdemo", "10", "42");

        
        expectException(failures, "divzero(5,0)", "examples/exceptions.funny", "divzero",
                "ArithmeticException", "5", "0");
        expectException(failures, "oob([])", "examples/exceptions.funny", "oob",
                "ArrayIndexOutOfBoundsException", "[]");
        expectException(failures, "negwrite()", "examples/exceptions.funny", "negwrite",
                "ArrayIndexOutOfBoundsException");

        
        try {
            String text = Files.readString(Paths.get("examples/arith.funny"));
            Compiler.Backend backend = Compiler.compilePipeline(text, "arith", CliArgs.parse(new String[0]));
            byte[] bytes = backend.emitted().classes().get("arith");
            check(bytes != null && bytes.length > 100, "класс модуля сгенерирован", failures);
            int magic = ((bytes[0] & 0xFF) << 24) | ((bytes[1] & 0xFF) << 16)
                    | ((bytes[2] & 0xFF) << 8) | (bytes[3] & 0xFF);
            check(magic == 0xCAFEBABE, "magic 0xCAFEBABE", failures);
            int major = ((bytes[6] & 0xFF) << 8) | (bytes[7] & 0xFF);
            check(major == 52, "major version 52 (Java 8+), найдено " + major, failures);
            check(backend.emitted().methods().size() == 1
                            && "arith".equals(backend.emitted().methods().get(0).name()),
                    "ровно один public static метод arith", failures);
        } catch (Exception e) {
            failures.add("backend: структура класса: " + e);
        }
    }

    
    
    

    public static void runtimeContracts(List<String> failures) {
        String[] withFlag = {"--runtime-asserts"};
        
        String[] ok = compileAndRun("examples/assertdemo.funny", withFlag, "assertdemo", "42");
        check("10".equals(ok[0]) && "0".equals(ok[2]), "assertdemo(42) + флаг", failures);
        String[] grow = compileAndRun("examples/growarray.funny", withFlag, "grow");
        check("[42, 0, 0, 17]".equals(grow[0]), "grow + флаг (asserts держатся)", failures);
        String[] sumTo = compileAndRun("examples/sumTo.funny", withFlag, "sumTo", "10");
        check("55".equals(sumTo[0]), "sumTo(10) + флаг (инвариант держится)", failures);

        
        String[] bad = compileAndRun("examples/assertdemo.funny", withFlag, "assertdemo", "200");
        check("2".equals(bad[2]) && bad[1].contains("AssertionError")
                        && bad[1].contains("requires failed"),
                "assertdemo(200) + флаг ⇒ AssertionError(requires), получено: " + bad[1], failures);
        String[] badDiv = compileAndRun("examples/divide.funny", withFlag, "divide", "17", "0");
        check("2".equals(badDiv[2]) && badDiv[1].contains("requires failed"),
                "divide(17,0) + флаг ⇒ контракт ловит UB вместо зацикливания", failures);

        
        String[] noFlag = compileAndRun("examples/assertdemo.funny", new String[0], "assertdemo", "200");
        check("10".equals(noFlag[0]) && "0".equals(noFlag[2]),
                "assertdemo(200) без флага: проверок нет", failures);

        
        Path tmp = null;
        try {
            tmp = Files.createTempFile("ra_badens", ".funny");
            Files.writeString(tmp, """
                    // wrong ensures on purpose
                    bad(a: int)
                      requires a >= 0
                      returns r: int
                      ensures r == 0
                    {
                      r = a + 1;
                    }
                    """);
            String[] badEns = compileAndRun(tmp.toString(), withFlag, "bad", "5");
            check("2".equals(badEns[2]) && badEns[1].contains("ensures failed"),
                    "ensures + флаг ловит неверную пост-условие", failures);
        } catch (Exception e) {
            failures.add("runtimeContracts: " + e);
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (Exception ignored) {
                }
            }
        }

        
        try {
            Path inv = Files.createTempFile("ra_badinv", ".funny");
            Files.writeString(inv, """
                    // invariant that does not hold at loop head
                    bad(n: int)
                      requires n >= 0
                      returns s: int
                      uses k: int
                    {
                      s = 0;
                      k = 0;
                      while (k < n) invariant (s == 1) {
                        k = k + 1;
                        s = s + k;
                      }
                    }
                    """);
            String[] badInv = compileAndRun(inv.toString(), withFlag, "bad", "1");
            check("2".equals(badInv[2]) && badInv[1].contains("invariant"),
                    "инвариант + флаг: нарушение на входе цикла", failures);
            Files.deleteIfExists(inv);
        } catch (Exception e) {
            failures.add("runtimeContracts(invariant): " + e);
        }

        
        String[] quant = compileAndRun("examples/formulas.funny", withFlag, "doubleSafe", "3", "4");
        check("1".equals(quant[2]) && quant[1].contains("квантор"),
                "формулы + флаг ⇒ внятный отказ (а не мусорный байткод)", failures);
    }

    
    
    

    public static void pojo(List<String> failures) {
        try {
            String text = Files.readString(Paths.get("examples/divide.funny"));
            Compiler.Backend backend = Compiler.compilePipeline(text, "divide",
                    CliArgs.parse(new String[]{"--tuple=pojo"}));
            check(backend.emitted().classes().containsKey("divide$divideRet"),
                    "POJO-класс divide$divideRet сгенерирован", failures);
            PrintStream outWas = System.out;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
            int code;
            try {
                code = Runner.run("divide", backend.emitted().classes(), backend.emitted().methods(),
                        "divide", Arrays.asList("17", "5"), RT_JAR);
            } finally {
                System.setOut(outWas);
            }
            check(code == 0 && "q = 3, r = 2".equals(out.toString().trim()),
                    "divide + POJO ⇒ геттеры q()/r()", failures);

            String[] mn = compileAndRun("examples/minmax3.funny", new String[]{"--tuple=pojo"},
                    "minmax3", "7", "2", "9");
            check("lo = 2, hi = 9, sum = 18".equals(mn[0]),
                    "minmax3 + POJO (три результата)", failures);
        } catch (Exception e) {
            failures.add("pojo: " + e);
        }
    }

    
    
    

    public static void vc(List<String> failures) {
        try {
            Frontend.Checked checked =
                    Frontend.check(Files.readString(Paths.get("examples/sumTo.funny")), false);
            List<VcGenerator.Obligation> obs =
                    VcGenerator.generate(checked.module(), checked.annotated(), new ArrayList<>());
            String sumToSmt = obs.get(0).smt();
            check(sumToSmt.contains("declare-fun v_n") && sumToSmt.contains("(check-sat)"),
                    "SMT-LIB декларации и check-sat", failures);
            check(sumToSmt.contains("сохранность инварианта"),
                    "обязательства инварианта именованы", failures);

            String z3 = System.getenv("Z3");
            if (z3 == null) {
                z3 = whichZ3();
            }
            if (z3 == null) {
                System.out.println("note: z3 не найден — SMT-файлы проверены текстово, "
                        + "запустите scripts/vc.sh с Z3=...");
                return;
            }
            List<String> correct = List.of(
                    "examples/max3.funny", "examples/sumTo.funny", "examples/gcdIter.funny",
                    "examples/fact.funny", "examples/assertdemo.funny", "examples/formulas.funny",
                    "examples/divide.funny", "examples/minmax3.funny");
            for (String file : correct) {
                Frontend.Checked c = Frontend.check(Files.readString(Paths.get(file)), false);
                List<VcGenerator.Obligation> obligations =
                        VcGenerator.generate(c.module(), c.annotated(), new ArrayList<>());
                for (VcGenerator.Obligation o : obligations) {
                    boolean unsat = z3AllUnsat(z3, o.smt());
                    check(unsat, "VC unsat: " + file + "::" + o.function(), failures);
                }
            }
            List<String> broken = List.of(
                    "test/vc/broken/bad_postcondition.funny", "test/vc/broken/bad_invariant.funny",
                    "test/vc/broken/violated_assert.funny", "test/vc/broken/bad_call.funny");
            for (String file : broken) {
                Frontend.Checked c = Frontend.check(Files.readString(Paths.get(file)), false);
                List<VcGenerator.Obligation> obligations =
                        VcGenerator.generate(c.module(), c.annotated(), new ArrayList<>());
                boolean anySat = false;
                for (VcGenerator.Obligation o : obligations) {
                    anySat |= !z3AllUnsat(z3, o.smt());
                }
                check(anySat, "VC sat (контрпример): " + file, failures);
            }
        } catch (Exception e) {
            failures.add("vc: " + e);
        }
    }

    private static String whichZ3() {
        
        if (runnableInPath("z3")) {
            return "z3";
        }
        return null;
    }

    private static boolean runnableInPath(String cmd) {
        try {
            Process p = new ProcessBuilder(cmd, "--version").start();
            p.waitFor();
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean z3AllUnsat(String z3, String smt) throws Exception {
        Path tmp = Files.createTempFile("vc", ".smt2");
        Files.writeString(tmp, smt);
        Process p = new ProcessBuilder(z3, tmp.toString()).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor();
        Files.deleteIfExists(tmp);
        long total = Arrays.stream(out.split("\n"))
                .filter(line -> line.equals("sat") || line.equals("unsat") || line.equals("unknown"))
                .count();
        long unsat = Arrays.stream(out.split("\n")).filter(line -> line.equals("unsat")).count();
        return total > 0 && total == unsat;
    }

    
    
    

    public static void optimizations(List<String> failures) {
        try {
            Frontend.Checked checked = Frontend.check(
                    Files.readString(Paths.get("examples/arith.funny")), false);
            check(checked.ok(), "arith: семантика", failures);
            codegen.IrGenerator gen = new codegen.IrGenerator(checked.annotated());
            IrProgram program = gen.generate(checked.module(), new ArrayList<>());
            opt.OptPipeline pipe = new opt.OptPipeline(true, true, true, true);
            program.functions().forEach(pipe::run);
            String after = IrPrinter.pretty(program);
            check(after.contains("move 4"),
                    "константное свёртывание: arith сворачивается в r = 4", failures);
            check(!after.contains("binop"),
                    "мёртвые temps вычищены DCE", failures);

            
            program.functions().forEach(f -> {
                cfg.ControlFlowGraph cfg = CfgBuilder.build(f);
                check(!cfg.blocks.isEmpty(), "CFG по оптимизированному IR", failures);
            });
        } catch (Exception e) {
            failures.add("optimizations: " + e);
        }
    }

    
    
    

    private static void check(boolean cond, String what, List<String> failures) {
        if (!cond) {
            failures.add(what);
        }
    }
}
