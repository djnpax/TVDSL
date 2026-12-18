package funny;

import ast.Ast;
import cli.CliArgs;
import codegen.IrGenerator;
import ir.Instr;
import ir.IrFunction;
import ir.IrProgram;
import jvm.Emitter;
import opt.OptPipeline;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;










public final class Compiler {

    
    public static final class Backend {
        private final Frontend.Checked checked;
        private final Ast.Module irModule;
        private final Map<String, List<ChecksInstrumenter.Check>> checks;
        private final IrProgram program;
        private final Emitter.Result emitted;
        private final String className;
        private final List<String> errors;

        Backend(Frontend.Checked checked, Ast.Module irModule,
                Map<String, List<ChecksInstrumenter.Check>> checks,
                IrProgram program, Emitter.Result emitted,
                String className, List<String> errors) {
            this.checked = checked;
            this.irModule = irModule;
            this.checks = checks;
            this.program = program;
            this.emitted = emitted;
            this.className = className;
            this.errors = errors;
        }

        public Frontend.Checked checked() {
            return checked;
        }

        public IrProgram program() {
            return program;
        }

        
        public Ast.Module module() {
            return checked.module();
        }

        
        public Ast.Module irModuleForIr() {
            return irModule;
        }

        public Map<String, List<ChecksInstrumenter.Check>> checks() {
            return checks;
        }

        public String className() {
            return className;
        }

        public List<String> errors() {
            return errors;
        }

        public Emitter.Result emitted() {
            return emitted;
        }

        public boolean ok() {
            return errors.isEmpty();
        }
    }

    public static Backend compilePipeline(String text, String className, CliArgs cli) {
        Frontend.Checked checked = Frontend.check(text, cli.noInference);
        if (!checked.ok()) {
            return new Backend(checked, checked.module(), null, null, null,
                    className, checked.allErrors());
        }

        
        Ast.Module irModule = checked.module();
        Map<String, List<ChecksInstrumenter.Check>> checks = null;
        if (cli.runtimeAsserts) {
            List<String> invalid = ChecksInstrumenter.validateRuntimeCheckable(irModule);
            if (!invalid.isEmpty()) {
                return new Backend(checked, irModule, null, null, null, className, invalid);
            }
            ChecksInstrumenter.Result instrumented =
                    ChecksInstrumenter.instrument(irModule, checked.annotated());
            irModule = instrumented.module;
            checks = instrumented.checks;
        }

        
        IrGenerator gen = new IrGenerator(checked.annotated());
        IrProgram program = gen.generate(irModule, new ArrayList<>());

        
        
        if (!cli.runtimeAsserts) {
            for (IrFunction f : program.functions()) {
                f.code().removeIf(i -> i instanceof Instr.Assert || i instanceof Instr.Assume);
            }
        }

        
        OptPipeline opt = new OptPipeline(cli.algsimp, cli.constprop, cli.cse, cli.dce);
        for (IrFunction f : program.functions()) {
            opt.run(f);
        }

        
        List<String> emitErrors = new ArrayList<>();
        Emitter.Options options = new Emitter.Options(className, cli.runtimeAsserts, cli.tupleAbi);
        Emitter.Result emitted = Emitter.emit(program, irModule, checked.annotated(),
                checked.signatures(), checks, options, emitErrors);
        if (!emitErrors.isEmpty()) {
            return new Backend(checked, irModule, checks, program, null, className, emitErrors);
        }
        return new Backend(checked, irModule, checks, program, emitted, className, List.of());
    }

    
    public static IrProgram unoptimizedIr(Backend backend, CliArgs cli) {
        IrGenerator gen = new IrGenerator(backend.checked().annotated());
        IrProgram before = gen.generate(backend.irModuleForIr(), new ArrayList<>());
        if (!cli.runtimeAsserts) {
            for (IrFunction f : before.functions()) {
                f.code().removeIf(i -> i instanceof Instr.Assert || i instanceof Instr.Assume);
            }
        }
        return before;
    }

    private Compiler() {
    }
}
