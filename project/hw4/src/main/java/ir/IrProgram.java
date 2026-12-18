package ir;

import java.util.ArrayList;
import java.util.List;





public final class IrProgram {
    private final List<IrFunction> functions = new ArrayList<>();
    private final List<String> errors;

    public IrProgram(List<String> errors) {
        this.errors = List.copyOf(errors);
    }

    public List<IrFunction> functions() { return functions; }
    public List<String> errors() { return errors; }
    public boolean hasErrors() { return !errors.isEmpty(); }

    public void add(IrFunction function) { functions.add(function); }

    public int totalInstructions() {
        return functions.stream().mapToInt(IrFunction::instructionCount).sum();
    }

    public int totalTemps() {
        return functions.stream().mapToInt(IrFunction::usedTempCount).sum();
    }
}
