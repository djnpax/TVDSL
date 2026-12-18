package opt;

import cfg.BasicBlock;
import cfg.CfgBuilder;
import cfg.ControlFlowGraph;
import ir.Instr;
import ir.IrFunction;
import ir.Temp;
import ir.Var;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;





class OptimizationsTest {

    private static IrFunction funcWithBlock(List<Instr> body) {
        IrFunction f = new IrFunction("f", "", List.of(), List.of(), List.of());
        for (Instr i : body) f.emit(i);
        return f;
    }

    private static List<Instr> runOpt(IrFunction f, boolean algsimp, boolean constprop,
                                      boolean cse, boolean dce) {
        ControlFlowGraph cfg = CfgBuilder.build(f);
        OptPipeline pipe = new OptPipeline(algsimp, constprop, cse, dce);
        pipe.run(cfg);
        BasicBlock.rebuildCode(f, cfg.blocks);
        return f.code();
    }

    @Test
    void constantPropagationFoldsArithmetic() {
        
        
        
        
        
        Var r = new Var("f.r");
        Temp t0 = new Temp(0), t1 = new Temp(1), t2 = new Temp(2);
        IrFunction f = funcWithBlock(List.of(
                new Instr.ConstI(t0, 5),
                new Instr.ConstI(t1, 4),
                new Instr.BinOp(t2, "+", t0, t1),
                new Instr.AssignVar(r, t2),
                new Instr.Return()
        ));
        List<Instr> after = runOpt(f, true, true, false, true);

        
        
        boolean hasRConst9 = after.stream().anyMatch(i ->
                i instanceof Instr.AssignVar av && av.src() instanceof ir.Const c && c.value() == 9);
        assertTrue(hasRConst9, "после свёртки %f.r должно стать const 9, получили: " + after);
    }

    @Test
    void algebraicSimplificationXPlus0BecomesMoveX() {
        
        Var a = new Var("f.a");
        Temp t1 = new Temp(1);
        IrFunction f = funcWithBlock(List.of(
                new Instr.BinOp(t1, "+", a, new ir.Const(0)),
                new Instr.Return()
        ));
        List<Instr> after = runOpt(f, true, false, false, false);
        boolean hasMove = after.stream().anyMatch(i -> i instanceof Instr.Move);
        assertTrue(hasMove, "x + 0 → move x, получили: " + after);
    }

    @Test
    void algebraicSimplificationXMinusXBecomesConst0() {
        Var a = new Var("f.a");
        Temp t1 = new Temp(1);
        IrFunction f = funcWithBlock(List.of(
                new Instr.BinOp(t1, "-", a, a),
                new Instr.Return()
        ));
        List<Instr> after = runOpt(f, true, false, false, false);
        boolean hasZero = after.stream().anyMatch(i ->
                i instanceof Instr.ConstI c && c.value() == 0);
        assertTrue(hasZero, "x - x → const 0, получили: " + after);
    }

    @Test
    void localDceRemovesDeadTemp() {
        
        
        
        
        Var r = new Var("f.r");
        Temp t0 = new Temp(0), t1 = new Temp(1);
        IrFunction f = funcWithBlock(List.of(
                new Instr.ConstI(t0, 5),
                new Instr.ConstI(t1, 6),
                new Instr.AssignVar(r, t0),
                new Instr.Return()
        ));
        List<Instr> after = runOpt(f, false, false, false, true);

        boolean hasConst6 = after.stream().anyMatch(i ->
                i instanceof Instr.ConstI c && c.value() == 6);
        assertFalse(hasConst6, "мёртвый t1 = const 6 должен удалиться, получили: " + after);
    }

    @Test
    void cseReplacesDuplicateExpression() {
        
        
        
        Var a = new Var("f.a"), b = new Var("f.b");
        Temp t0 = new Temp(0), t1 = new Temp(1), t2 = new Temp(2);
        IrFunction f = funcWithBlock(List.of(
                new Instr.BinOp(t0, "+", a, b),
                new Instr.BinOp(t1, "+", a, b),
                new Instr.BinOp(t2, "+", t0, t1),
                new Instr.Return()
        ));
        List<Instr> after = runOpt(f, false, false, true, false);
        boolean hasMove = after.stream().anyMatch(i -> i instanceof Instr.Move m && m.src().equals(t0));
        assertTrue(hasMove, "CSE должен заменить t1 на move t0, получили: " + after);
    }

    @Test
    void sideEffectCallIsNotRemovedByDce() {
        
        Var a = new Var("f.a");
        Temp t0 = new Temp(0);
        IrFunction f = funcWithBlock(List.of(
                new Instr.Call(t0, "foo", List.of(a)),
                new Instr.Return()
        ));
        List<Instr> after = runOpt(f, false, false, false, true);
        boolean stillHasCall = after.stream().anyMatch(i -> i instanceof Instr.Call);
        assertTrue(stillHasCall, "call с побочным эффектом не должен удаляться DCE, получили: " + after);
    }
}
