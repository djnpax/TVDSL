package cli;
























public final class CliArgs {
    
    public boolean nfa = false;
    public boolean dfa = false;
    public boolean min = false;
    public boolean test = false;
    public boolean writeJson = false;
    public String jsonPath = "lexer_dfa.json";
    public String testFile = null;

    
    public boolean parse = false;
    public String parseFile = null;

    
    public boolean check = false;
    public String checkFile = null;
    public boolean noInference = false;
    public boolean symbols = false;
    public boolean errorsOnly = false;

    
    public boolean ir = false;
    public String irFile = null;
    public boolean optIr = false;
    public String optIrFile = null;
    public boolean cfg = false;
    public boolean cfgDot = false;
    public boolean conflicts = false;
    public boolean conflictsDot = false;
    public boolean colors = false;
    public boolean metrics = false;
    public boolean irJson = false;
    public String freeFile = null;

    
    public boolean algsimp = true;
    public boolean constprop = true;
    public boolean cse = true;
    public boolean dce = true;

    public boolean help = false;

    public static CliArgs parse(String[] args) {
        CliArgs a = new CliArgs();
        boolean jsonFlag = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--nfa" -> a.nfa = true;
                case "--dfa" -> a.dfa = true;
                case "--min" -> a.min = true;
                case "--test" -> a.test = true;
                case "--help" -> a.help = true;
                case "--json" -> {
                    jsonFlag = true;
                    if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        a.jsonPath = args[++i];
                    }
                }
                case "--test-file" -> {
                    if (i + 1 < args.length) {
                        a.testFile = args[++i];
                    }
                }
                case "--parse", "--ast" -> {
                    a.parse = true;
                    if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        a.parseFile = args[++i];
                    }
                }
                case "--check", "--semantics", "--semantic" -> {
                    a.check = true;
                    if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        a.checkFile = args[++i];
                    }
                }
                case "--no-inference" -> a.noInference = true;
                case "--symbols" -> a.symbols = true;
                case "--errors-only" -> a.errorsOnly = true;
                
                case "--ir" -> {
                    a.ir = true;
                    if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        a.irFile = args[++i];
                    }
                }
                case "--opt-ir", "--opt" -> {
                    a.optIr = true;
                    if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        a.optIrFile = args[++i];
                    }
                }
                case "--cfg" -> a.cfg = true;
                case "--cfg-dot" -> a.cfgDot = true;
                case "--conflicts", "--interference" -> a.conflicts = true;
                case "--conflicts-dot", "--interference-dot" -> a.conflictsDot = true;
                case "--colors", "--coloring" -> a.colors = true;
                case "--metrics" -> a.metrics = true;
                case "--ir-json" -> a.irJson = true;
                case "--no-algsimp" -> a.algsimp = false;
                case "--no-constprop" -> a.constprop = false;
                case "--no-cse" -> a.cse = false;
                case "--no-dce" -> a.dce = false;
                case "--no-opt" -> {
                    a.algsimp = false;
                    a.constprop = false;
                    a.cse = false;
                    a.dce = false;
                }
                default -> {
                    if (!args[i].startsWith("--")) {
                        if (a.freeFile == null) {
                            a.freeFile = args[i];
                        } else {
                            System.err.println("Invalid arg: " + args[i]);
                        }
                    } else {
                        System.err.println("Invalid arg: " + args[i]);
                    }
                }
            }
        }

        if (!a.nfa && !a.dfa && !a.min && !a.test && !a.parse && !a.check
                && !a.ir && !a.optIr && !a.help && !jsonFlag
                && !a.cfg && !a.cfgDot && !a.conflicts && !a.conflictsDot
                && !a.colors && !a.metrics && !a.irJson) {
            a.nfa = a.dfa = a.min = a.test = true;
            a.writeJson = true;
        } else {
            a.writeJson = jsonFlag;
        }
        return a;
    }
}
