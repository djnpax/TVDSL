package ra;

import cfg.BasicBlock;
import cfg.CfgBuilder;
import cfg.ControlFlowGraph;
import ir.Instr;
import ir.IrFunction;
import ir.Operand;
import ir.Temp;
import ir.Var;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;




class LivenessAndColoringTest {

    @Test
    void twoConflictingTempsGetDifferentColors() {
        
        
        
        
        
        Var r = new Var("f.r");
        Temp t0 = new Temp(0), t1 = new Temp(1), t2 = new Temp(2);
        IrFunction f = new IrFunction("f", "", List.of(), List.of(r), List.of());
        for (Instr i : List.of(
                new Instr.ConstI(t0, 1),
                new Instr.BinOp(t1, "+", t0, t0),
                new Instr.BinOp(t2, "+", t1, t1),
                new Instr.AssignVar(r, t2),
                new Instr.Return()
        )) f.emit(i);

        ControlFlowGraph cfg = CfgBuilder.build(f);
        InterferenceGraph g = InterferenceGraph.build(cfg);
        GreedyColoring coloring = new GreedyColoring(g);
        Map<Operand, Integer> colors = coloring.color();

        
        
        
        assertTrue(coloring.colorCount() >= 1);
        for (Map.Entry<Operand, Integer> e : colors.entrySet()) {
            assertTrue(e.getValue() >= 0, "цвет должен быть >= 0: " + e);
        }

        
        for (Operand a : g.nodes) {
            for (Operand b : g.neighbors(a)) {
                assertNotEquals(colors.get(a), colors.get(b),
                        "конфликтующие " + a + " и " + b + " должны иметь разные цвета");
            }
        }
    }

    @Test
    void nonConflictingTempsCanShareColor() {
        
        
        
        
        Var r = new Var("f.r");
        Temp t0 = new Temp(0), t1 = new Temp(1);
        IrFunction f = new IrFunction("f", "", List.of(), List.of(r), List.of());
        for (Instr i : List.of(
                new Instr.ConstI(t0, 1),
                new Instr.ConstI(t1, 2),
                new Instr.AssignVar(r, t1),
                new Instr.Return()
        )) f.emit(i);

        ControlFlowGraph cfg = CfgBuilder.build(f);
        InterferenceGraph g = InterferenceGraph.build(cfg);
        GreedyColoring coloring = new GreedyColoring(g);
        coloring.color();

        
        assertFalse(g.neighbors(t0).contains(t1),
                "t0 и t1 не должны конфликтовать, t0 мёртв к моменту определения t1");
        assertFalse(g.neighbors(t1).contains(t0),
                "t1 и t0 не должны конфликтовать");
    }
}
