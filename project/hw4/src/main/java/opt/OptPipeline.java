package opt;

import cfg.BasicBlock;
import cfg.CfgBuilder;
import cfg.ControlFlowGraph;
import ir.IrFunction;

import java.util.List;



















public final class OptPipeline {
    public final boolean algsimp;
    public final boolean constprop;
    public final boolean cse;
    public final boolean dce;

    public OptPipeline(boolean algsimp, boolean constprop, boolean cse, boolean dce) {
        this.algsimp = algsimp;
        this.constprop = constprop;
        this.cse = cse;
        this.dce = dce;
    }

    
    public void run(IrFunction func) {
        ControlFlowGraph cfg = CfgBuilder.build(func);
        run(cfg);
        BasicBlock.rebuildCode(func, cfg.blocks);
    }

    public void run(ControlFlowGraph cfg) {
        List<BasicBlock> blocks = cfg.blocks;
        for (int iter = 0; iter < 32; iter++) {
            boolean changed = false;
            if (algsimp)   changed |= AlgebraicSimplifier.run(blocks);
            if (constprop) changed |= ConstantPropagation.run(blocks);
            if (cse)       changed |= CommonSubexpressionElimination.run(blocks);
            if (dce)       changed |= LocalDCE.run(blocks);
            if (!changed) return;
        }
    }
}
