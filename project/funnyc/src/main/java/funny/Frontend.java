package funny;

import annotated.AnnotatedAst;
import ast.Ast;
import dfa.DFAState;
import dfa.HopcroftMinimizer;
import dfa.SubsetConstruction;
import lexer.Lexer;
import nfa.NFA;
import nfa.ThompsonBuilder;
import parser.Parser;
import semantics.SemanticAnalyzer;
import tokens.Token;
import types.Signature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;










public final class Frontend {

    private static DFAState cachedStart;

    private Frontend() {
    }

    
    public static DFAState lexerDfa() {
        if (cachedStart == null) {
            NFA nfa = ThompsonBuilder.buildFunnyLexerNFA();
            List<dfa.DFAState> dfaStates = new ArrayList<>();
            DFAState dfaStart = SubsetConstruction.convert(nfa, dfaStates);
            List<dfa.DFAState> minStates = new ArrayList<>();
            cachedStart = HopcroftMinimizer.minimize(dfaStates, dfaStart, minStates);
        }
        return cachedStart;
    }

    
    public record Parsed(List<Token> tokens, Parser.Result parsed) {
    }

    public static Parsed parse(String text) {
        List<Token> raw = Lexer.scan(text, lexerDfa());
        List<Token> fixed = TokenFixer.fix(raw);
        Parser.Result parsed = new Parser(fixed).parse();
        return new Parsed(fixed, parsed);
    }

    
    public record Checked(Parsed front, SemanticAnalyzer.Result sema,
                          List<String> allErrors,
                          Map<String, Signature> signatures) {
        public Ast.Module module() {
            return front.parsed().module();
        }

        public AnnotatedAst annotated() {
            return sema.annotated();
        }

        public boolean ok() {
            return allErrors().isEmpty();
        }
    }

    public static Checked check(String text, boolean noInference) {
        Parsed front = parse(text);
        SemanticAnalyzer sema = new SemanticAnalyzer(!noInference);
        SemanticAnalyzer.Result result = sema.analyze(front.parsed().module());

        List<String> all = new ArrayList<>(front.parsed().errors());
        all.addAll(result.errorStrings());

        
        
        Map<String, Signature> sigs = new HashMap<>();
        for (Ast.Function f : front.parsed().module().functions) {
            var ann = result.annotated().peek(f);
            if (ann != null && ann.signature() != null) {
                sigs.put(f.name, ann.signature());
            }
        }
        return new Checked(front, result, all, sigs);
    }
}
