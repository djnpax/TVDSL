package ir;

import cfg.BasicBlock;
import cfg.CfgBuilder;
import cfg.ControlFlowGraph;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;





class IrAndCfgTest {

    @Test
    void ifWithElseProducesThreeBlocks() {
        
        
        
        
        
        
        
        
        
        
        Temp t0 = new Temp(0);
        Var r = new Var("f.r");
        List<Instr> code = List.of(
                new Instr.ConstI(t0, 1),
                new Instr.Branch(t0, "Lthen", "Lelse"),
                new Instr.Label("Lthen"),
                new Instr.AssignVar(r, t0),
                new Instr.Jump("Lend"),
                new Instr.Label("Lelse"),
                new Instr.AssignVar(r, t0),
                new Instr.Jump("Lend"),
                new Instr.Label("Lend"),
                new Instr.Return()
        );
        ir.IrFunction f = new ir.IrFunction("f", "", List.of(), List.of(r), List.of());
        for (Instr i : code) f.emit(i);
        ControlFlowGraph cfg = CfgBuilder.build(f);

        
        assertEquals(4, cfg.blocks.size(), "if-then-else должен дать 4 блока (entry, then, else, end)");

        
        BasicBlock entry = cfg.blocks.get(0);
        assertEquals(2, entry.successors().size(), "entry должен иметь 2 successor-а");
    }

    @Test
    void whileLoopProducesThreeBlocks() {
        
        
        
        
        
        
        
        
        Temp t0 = new Temp(0);
        Var r = new Var("f.r");
        List<Instr> code = List.of(
                new Instr.Label("Lcond"),
                new Instr.ConstI(t0, 1),
                new Instr.Branch(t0, "Lbody", "Lend"),
                new Instr.Label("Lbody"),
                new Instr.AssignVar(r, t0),
                new Instr.Jump("Lcond"),
                new Instr.Label("Lend"),
                new Instr.Return()
        );
        ir.IrFunction f = new ir.IrFunction("f", "", List.of(), List.of(r), List.of());
        for (Instr i : code) f.emit(i);
        ControlFlowGraph cfg = CfgBuilder.build(f);

        assertEquals(3, cfg.blocks.size(), "while должен дать 3 блока (cond, body, end)");
        BasicBlock cond = cfg.labelToBlock.get("Lcond");
        BasicBlock body = cfg.labelToBlock.get("Lbody");
        BasicBlock end = cfg.labelToBlock.get("Lend");
        assertNotNull(cond); assertNotNull(body); assertNotNull(end);
        assertTrue(cond.successors().contains(body), "Lcond → Lbody");
        assertTrue(cond.successors().contains(end), "Lcond → Lend");
        assertTrue(body.successors().contains(cond), "Lbody → Lcond (back edge)");
    }

    @Test
    void fallThroughBetweenNonTerminatorBlocks() {
        
        
        
        Temp t0 = new Temp(0);
        List<Instr> code = List.of(
                new Instr.ConstI(t0, 1),
                new Instr.ConstI(new Temp(1), 2),
                new Instr.Return()
        );
        ir.IrFunction f = new ir.IrFunction("f", "", List.of(), List.of(), List.of());
        for (Instr i : code) f.emit(i);
        ControlFlowGraph cfg = CfgBuilder.build(f);
        assertEquals(1, cfg.blocks.size(), "без переходов — один блок");
    }
}
