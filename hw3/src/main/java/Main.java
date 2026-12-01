import annotated.AnnotatedPrinter;
import cli.CliArgs;
import dfa.DFAState;
import dfa.HopcroftMinimizer;
import dfa.SubsetConstruction;
import json.DfaJsonExporter;
import lexer.Lexer;
import nfa.NFA;
import nfa.ThompsonBuilder;
import parser.Parser;
import semantics.SemanticAnalyzer;
import tokens.Token;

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
        if (cli.nfa) {
            printNfa(nfa);
        }

        List<DFAState> dfaStates = new ArrayList<>();
        DFAState dfaStart = SubsetConstruction.convert(nfa, dfaStates);
        if (cli.dfa) {
            printDfa(dfaStates, dfaStart);
        }

        int dfaBefore = dfaStates.size();
        List<DFAState> minStates = new ArrayList<>();
        DFAState minStart = HopcroftMinimizer.minimize(dfaStates, dfaStart, minStates);
        if (cli.min) {
            System.out.println("DFA before:    " + dfaBefore);
            System.out.println("DFA after: " + minStates.size());
        }

        if (cli.test) {
            runTests(minStart, cli.testFile);
        }

        if (cli.parse) {
            String text = cli.parseFile != null
                    ? Files.readString(Paths.get(cli.parseFile))
                    : new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            int code = parseAndPrint(text, minStart);
            if (code != 0) {
                System.exit(code);
            }
        }

        if (cli.check) {
            String text = cli.checkFile != null
                    ? Files.readString(Paths.get(cli.checkFile))
                    : new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            int code = checkAndPrint(text, minStart, cli);
            if (code != 0) {
                System.exit(code);
            }
        }

        if (cli.writeJson) {
            String json = DfaJsonExporter.export(minStates, minStart);
            Files.writeString(Paths.get(cli.jsonPath), json);
            System.out.println("JSON: " + cli.jsonPath);
        }
    }

    public static int parseAndPrint(String text, DFAState start) {
        List<Token> tokens = Lexer.scan(text, start);
        Parser.Result result = new Parser(tokens).parse();
        System.out.print(result.module().pretty());
        for (String error : result.errors()) {
            System.out.println("error " + error);
        }
        return result.ok() ? 0 : 1;
    }

    public static int checkAndPrint(String text, DFAState start, CliArgs cli) {
        List<Token> tokens = Lexer.scan(text, start);
        Parser.Result parsed = new Parser(tokens).parse();

        List<String> allErrors = new ArrayList<>(parsed.errors());
        semantics.SemanticAnalyzer analyzer = new semantics.SemanticAnalyzer(!cli.noInference);
        semantics.SemanticAnalyzer.Result sema = analyzer.analyze(parsed.module());

        if (!cli.errorsOnly) {
            AnnotatedPrinter printer = new AnnotatedPrinter(sema.annotated());
            System.out.print(printer.pretty(parsed.module()));
        }

        for (String error : parsed.errors()) {
            System.out.println("error " + error);
        }
        for (String error : sema.errorStrings()) {
            System.out.println("error " + error);
        }

        return parsed.errors().isEmpty() && !sema.hasErrors() ? 0 : 1;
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
        // Делегируем в HW2-style демо лексера.
        List<String> tests = new ArrayList<>();
        if (testFile == null) {
            tests = List.of("", " ", "42", "x", "if", "+", "1+2");
        } else {
            String content = Files.readString(Paths.get(testFile));
            String[] blocks = content.split("(?m)^\\s*---\\s*$");
            for (String block : blocks) {
                String t = block.strip();
                if (!t.isEmpty()) {
                    tests.add(t);
                }
            }
        }
        for (String test : tests) {
            Lexer.tokenize(test, start);
        }
    }

    private static void printHelp() {
        System.out.println("""
                Usage:
                  --check [FILE]     parse + semantic analysis, print annotated AST + errors
                  --errors-only      with --check, print only errors (no AST)
                  --symbols          with --check, also print symbol table (reserved)
                  --no-inference     disable local type inference (bonus feature)
                  --parse [FILE]     parse Funny program (stdin if no file) and print AST
                  --ast [FILE]       same as --parse
                  --nfa              print NFA
                  --dfa              print DFA
                  --min              print DFA size before and after minimization
                  --test             print lexer demo
                  --test-file FILE   lexer demo blocks separated by ---
                  --json [PATH]      write DFA JSON (default: lexer_dfa.json)
                  --help
                """);
    }
}
