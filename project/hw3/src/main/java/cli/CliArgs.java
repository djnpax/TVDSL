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
    public boolean help = false;

    public boolean check = false;
    public String checkFile = null;
    public boolean noInference = false;
    public boolean symbols = false;
    public boolean errorsOnly = false;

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
                default -> System.err.println("Invalid arg: " + args[i]);
            }
        }

        if (!a.nfa && !a.dfa && !a.min && !a.test && !a.parse && !a.check && !a.help && !jsonFlag) {
            a.nfa = a.dfa = a.min = a.test = true;
            a.writeJson = true;
        } else {
            a.writeJson = jsonFlag;
        }
        return a;
    }
}
