package testutil;

import ir.IrFunction;
import ir.IrProgram;
import ir.Var;

import java.util.List;





public final class TestIrs {
    private TestIrs() {}

    public static IrFunction func(String name, List<ir.Instr> code) {
        IrFunction f = new IrFunction(name, "", List.of(), List.of(), List.of());
        for (ir.Instr i : code) f.emit(i);
        return f;
    }

    public static IrFunction func(String name, List<Var> params, List<Var> returns,
                                  List<Var> locals, List<ir.Instr> code) {
        IrFunction f = new IrFunction(name, "", params, returns, locals);
        for (ir.Instr i : code) f.emit(i);
        return f;
    }

    public static IrProgram program(IrFunction... functions) {
        IrProgram p = new IrProgram(List.of());
        for (IrFunction f : functions) p.add(f);
        return p;
    }
}
