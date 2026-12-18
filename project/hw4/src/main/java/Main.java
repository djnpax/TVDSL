import annotated.AnnotatedPrinter;
import cfg.CfgBuilder;
import cfg.CfgPrinter;
import cfg.ControlFlowGraph;
import cli.CliArgs;
import codegen.IrGenerator;
import dfa.DFAState;
import dfa.HopcroftMinimizer;
import dfa.SubsetConstruction;
import ir.IrFunction;
import ir.IrPrinter;
import ir.IrProgram;
import json.DfaJsonExporter;
import lexer.Lexer;
import nfa.NFA;
import nfa.ThompsonBuilder;
import opt.OptPipeline;
import parser.Parser;
import ra.GreedyColoring;
import ra.InterferenceGraph;
import semantics.SemanticAnalyzer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;







public class Main {
    public static void main(String[] args) throws IOException {
        CliArgs cli = CliArgs.parse(args);
        if (cli.help) {
            printHelp();
            return;
        }

        NFA nfa = ThompsonBuilder.buildFunnyLexerNFA();
        if (cli.nfa) printNfa(nfa);

        List<DFAState> dfaStates = new ArrayList<>();
        DFAState dfaStart = SubsetConstruction.convert(nfa, dfaStates);
        if (cli.dfa) printDfa(dfaStates, dfaStart);

        int dfaBefore = dfaStates.size();
        List<DFAState> minStates = new ArrayList<>();
        DFAState minStart = HopcroftMinimizer.minimize(dfaStates, dfaStart, minStates);
        if (cli.min) {
            System.out.println("DFA before:    " + dfaBefore);
            System.out.println("DFA after: " + minStates.size());
        }
        if (cli.test) runTests(minStart, cli.testFile);

        if (cli.parse) {
            String text = cli.parseFile != null
                    ? Files.readString(Paths.get(cli.parseFile))
                    : new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            int code = parseAndPrint(text, minStart);
            if (code != 0) System.exit(code);
        }

        if (cli.check) {
            String text = cli.checkFile != null
                    ? Files.readString(Paths.get(cli.checkFile))
                    : new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            int code = checkAndPrint(text, minStart, cli);
            if (code != 0) System.exit(code);
        }

        if (cli.ir || cli.optIr || cli.cfg || cli.cfgDot || cli.conflicts
                || cli.conflictsDot || cli.colors || cli.metrics || cli.irJson) {
            String file = cli.optIrFile != null ? cli.optIrFile
                    : cli.irFile != null ? cli.irFile : cli.freeFile;
            String text = file != null
                    ? Files.readString(Paths.get(file))
                    : new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            int code = irPipeline(text, minStart, cli);
            if (code != 0) System.exit(code);
        }

        if (cli.writeJson) {
            String json = DfaJsonExporter.export(minStates, minStart);
            Files.writeString(Paths.get(cli.jsonPath), json);
            System.out.println("JSON: " + cli.jsonPath);
        }
    }

    
    public static int parseAndPrint(String text, DFAState start) {
        List<tokens.Token> tokens = Lexer.scan(text, start);
        Parser.Result result = new Parser(tokens).parse();
        System.out.print(result.module().pretty());
        for (String error : result.errors()) System.out.println("error " + error);
        return result.ok() ? 0 : 1;
    }

    
    public static int checkAndPrint(String text, DFAState start, CliArgs cli) {
        List<tokens.Token> tokens = Lexer.scan(text, start);
        Parser.Result parsed = new Parser(tokens).parse();
        semantics.SemanticAnalyzer analyzer = new semantics.SemanticAnalyzer(!cli.noInference);
        semantics.SemanticAnalyzer.Result sema = analyzer.analyze(parsed.module());

        if (!cli.errorsOnly) {
            AnnotatedPrinter printer = new AnnotatedPrinter(sema.annotated());
            System.out.print(printer.pretty(parsed.module()));
        }
        for (String error : parsed.errors()) System.out.println("error " + error);
        for (String error : sema.errorStrings()) System.out.println("error " + error);
        return parsed.errors().isEmpty() && !sema.hasErrors() ? 0 : 1;
    }

    
    public static int irPipeline(String text, DFAState start, CliArgs cli) {
        List<tokens.Token> tokens = Lexer.scan(text, start);
        Parser.Result parsed = new Parser(tokens).parse();
        List<String> allErrors = new ArrayList<>(parsed.errors());
        semantics.SemanticAnalyzer analyzer = new semantics.SemanticAnalyzer(!cli.noInference);
        semantics.SemanticAnalyzer.Result sema = analyzer.analyze(parsed.module());
        allErrors.addAll(sema.errorStrings());

        if (!allErrors.isEmpty()) {
            for (String e : allErrors) System.out.println("error " + e);
            return 1;
        }

        IrGenerator gen = new IrGenerator(sema.annotated());
        IrProgram program = gen.generate(parsed.module(), allErrors);

        int beforeInstr = program.totalInstructions();
        int beforeTemps = program.totalTemps();

        
        OptPipeline opt = new OptPipeline(cli.algsimp, cli.constprop, cli.cse, cli.dce);
        for (IrFunction f : program.functions()) {
            opt.run(f);
        }
        int afterInstr = program.totalInstructions();
        int afterTemps = program.totalTemps();

        if (cli.ir) {
            System.out.println("=== IR (before optimization) ===");
            System.out.print(restoreAndPrintBefore(parsed, sema, cli));
        }
        if (cli.optIr || cli.ir) {
            System.out.println("=== IR (after optimization) ===");
            System.out.print(IrPrinter.pretty(program));
        }

        if (cli.cfg || cli.cfgDot) {
            for (IrFunction f : program.functions()) {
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
            for (IrFunction f : program.functions()) {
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

        if (cli.metrics) {
            System.out.println("=== Metrics ===");
            System.out.println("instructions before: " + beforeInstr);
            System.out.println("instructions after:  " + afterInstr);
            System.out.println("temps before:        " + beforeTemps);
            System.out.println("temps after:         " + afterTemps);
            System.out.println("max colors:          " + totalColors);
        }

        if (cli.irJson) {
            System.out.println("{");
            System.out.println("  \"before\": { \"instructions\": " + beforeInstr + ", \"temps\": " + beforeTemps + " },");
            System.out.println("  \"after\":  { \"instructions\": " + afterInstr + ", \"temps\": " + afterTemps + " },");
            System.out.println("  \"maxColors\": " + totalColors);
            System.out.println("}");
        }

        return 0;
    }

    
    private static String restoreAndPrintBefore(Parser.Result parsed,
                                                SemanticAnalyzer.Result sema,
                                                CliArgs cli) {
        IrGenerator gen = new IrGenerator(sema.annotated());
        IrProgram program = gen.generate(parsed.module(), List.of());
        
        
        
        return IrPrinter.pretty(program);
    }

    private static void printNfa(NFA nfa) {
        System.out.println("=== NFA ===");
        System.out.println("Start: " + nfa.start.id);
        System.out.println("End:   " + nfa.end.id);
    }

    private static void printDfa(List<DFAState> states, DFAState start) {
        System.out.println("=== DFA ===");
        System.out.println("Start:  " + start.id);
        System.out.println("States: " + states.size());
        long accepting = states.stream().filter(s -> s.accept != null).count();
        System.out.println("Accepting: " + accepting);
    }

    private static void runTests(DFAState start, String testFile) throws IOException {
        List<String> tests = new ArrayList<>();
        if (testFile == null) {
            tests = List.of("", " ", "42", "x", "if", "+", "1+2");
        } else {
            String content = Files.readString(Paths.get(testFile));
            String[] blocks = content.split("(?m)^\\s*---\\s*$");
            for (String block : blocks) {
                String t = block.strip();
                if (!t.isEmpty()) tests.add(t);
            }
        }
        for (String test : tests) Lexer.tokenize(test, start);
    }

    private static void printHelp() {
        System.out.println("""
                Usage:
                  --ir [FILE]          build IR and print it (before + after optimization)
                  --opt-ir [FILE]      same as --ir but emphasizes optimized output
                  --no-algsimp         disable algebraic simplification pass
                  --no-constprop       disable constant propagation
                  --no-cse             disable local CSE
                  --no-dce             disable local dead-code elimination
                  --no-opt             disable all local optimizations
                  --cfg                print CFG (text)
                  --cfg-dot            print CFG (DOT)
                  --conflicts          print interference graph (text)
                  --conflicts-dot      print interference graph (DOT)
                  --colors             print greedy coloring
                  --metrics            print instruction/temp counts before/after + colors
                  --ir-json            print IR metrics as JSON
                  --check [FILE]       HW3 mode: print annotated AST + errors
                  --errors-only        with --check, print only errors
                  --no-inference       disable local type inference (bonus)
                  --parse [FILE]       HW2 mode: print AST
                  --ast [FILE]         alias for --parse
                  --nfa                print NFA
                  --dfa                print DFA
                  --min                print DFA before/after minimization
                  --test               print lexer demo
                  --test-file FILE     lexer demo blocks separated by ---
                  --json [PATH]        write DFA JSON (default: lexer_dfa.json)
                  --help
                """);
    }
}
