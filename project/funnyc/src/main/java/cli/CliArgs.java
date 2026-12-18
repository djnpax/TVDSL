package cli;

import jvm.Emitter;

import java.util.ArrayList;
import java.util.List;


































public final class CliArgs {
    public boolean help;

    public boolean tokens;
    public String tokensFile;

    public boolean parse;
    public String parseFile;

    public boolean desugar;
    public String desugarFile;

    public boolean check;
    public String checkFile;
    public boolean errorsOnly;
    public boolean noInference;

    public boolean ir;
    public String irFile;
    public boolean optIr;
    public String optIrFile;
    public boolean cfg;
    public boolean cfgDot;
    public boolean conflicts;
    public boolean conflictsDot;
    public boolean colors;
    public boolean metrics;
    public boolean irJson;

    public boolean algsimp = true;
    public boolean constprop = true;
    public boolean cse = true;
    public boolean dce = true;

    public boolean runtimeAsserts;
    public Emitter.TupleAbi tupleAbi = Emitter.TupleAbi.ARRAY;
    public String outDir = ".";
    public String className;
    public String freeFile;

    public String runFunc;
    public final List<String> runArgs = new ArrayList<>();
    public String runtimeJar;

    public boolean smt;
    public String smtDir;

    public boolean compileRequested;

    
    public boolean anyModeSet() {
        return tokens || parse || desugar || check || ir || optIr || cfg || cfgDot
                || conflicts || conflictsDot || colors || metrics || irJson
                || runFunc != null || smt || compileRequested;
    }

    public static CliArgs parse(String[] args) {
        CliArgs cli = new CliArgs();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--help", "-h" -> cli.help = true;
                case "--tokens" -> {
                    cli.tokens = true;
                    if (nextIsValue(args, i)) {
                        cli.tokensFile = args[++i];
                    }
                }
                case "--parse", "--ast" -> {
                    cli.parse = true;
                    if (nextIsValue(args, i)) {
                        cli.parseFile = args[++i];
                    }
                }
                case "--desugar" -> {
                    cli.desugar = true;
                    if (nextIsValue(args, i)) {
                        cli.desugarFile = args[++i];
                    }
                }
                case "--check", "--semantics", "--semantic" -> {
                    cli.check = true;
                    if (nextIsValue(args, i)) {
                        cli.checkFile = args[++i];
                    }
                }
                case "--errors-only" -> cli.errorsOnly = true;
                case "--no-inference" -> cli.noInference = true;
                case "--ir" -> {
                    cli.ir = true;
                    if (nextIsValue(args, i)) {
                        cli.irFile = args[++i];
                    }
                }
                case "--opt-ir" -> {
                    cli.optIr = true;
                    if (nextIsValue(args, i)) {
                        cli.optIrFile = args[++i];
                    }
                }
                case "--cfg" -> cli.cfg = true;
                case "--cfg-dot" -> cli.cfgDot = true;
                case "--conflicts", "--interference" -> cli.conflicts = true;
                case "--conflicts-dot", "--interference-dot" -> cli.conflictsDot = true;
                case "--colors", "--coloring" -> cli.colors = true;
                case "--metrics" -> cli.metrics = true;
                case "--ir-json" -> cli.irJson = true;
                case "--no-algsimp" -> cli.algsimp = false;
                case "--no-constprop" -> cli.constprop = false;
                case "--no-cse" -> cli.cse = false;
                case "--no-dce" -> cli.dce = false;
                case "--no-opt" -> {
                    cli.algsimp = false;
                    cli.constprop = false;
                    cli.cse = false;
                    cli.dce = false;
                }
                case "--runtime-asserts" -> cli.runtimeAsserts = true;
                case "--tuple=pojo", "--pojo-tuples" -> cli.tupleAbi = Emitter.TupleAbi.POJO;
                case "--tuple=array" -> cli.tupleAbi = Emitter.TupleAbi.ARRAY;
                case "-o", "--out", "--output" -> {
                    if (i + 1 < args.length) {
                        cli.outDir = args[++i];
                    }
                }
                case "--class-name" -> {
                    if (i + 1 < args.length) {
                        cli.className = args[++i];
                    }
                }
                case "--compile", "-c" -> cli.compileRequested = true;
                case "--run" -> {
                    if (i + 1 < args.length) {
                        cli.runFunc = args[++i];
                        while (i + 1 < args.length) {
                            cli.runArgs.add(args[++i]);
                        }
                    }
                }
                case "--runtime-jar" -> {
                    if (i + 1 < args.length) {
                        cli.runtimeJar = args[++i];
                    }
                }
                case "--smt", "--vc" -> {
                    cli.smt = true;
                    if (nextIsValue(args, i)) {
                        cli.smtDir = args[++i];
                    }
                }
                default -> {
                    if (arg.startsWith("--tuple=")) {
                        System.err.println("Invalid tuple ABI: " + arg + " (ожидалось --tuple=pojo|array)");
                    } else if (arg.startsWith("-")) {
                        System.err.println("Invalid arg: " + arg);
                    } else {
                        if (cli.freeFile == null) {
                            cli.freeFile = arg;
                        } else {
                            System.err.println("Invalid arg: " + arg + " (лишний позиционный аргумент)");
                        }
                    }
                }
            }
        }
        return cli;
    }

    private static boolean nextIsValue(String[] args, int i) {
        return i + 1 < args.length && !args[i + 1].startsWith("-") || i + 1 < args.length
                && args[i + 1].length() > 1 && args[i + 1].charAt(0) == '-'
                && Character.isDigit(args[i + 1].charAt(1));
    }
}
