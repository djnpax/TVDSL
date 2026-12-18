package cfg;

import ir.Instr;
import ir.IrFunction;






















public final class CfgBuilder {
    private CfgBuilder() {}

    public static ControlFlowGraph build(IrFunction func) {
        ControlFlowGraph cfg = new ControlFlowGraph(func);
        if (func.code().isEmpty()) {
            cfg.newBlock("entry");
            return cfg;
        }

        
        boolean[] isLeader = new boolean[func.code().size()];
        isLeader[0] = true;
        for (int i = 0; i < func.code().size(); i++) {
            Instr instr = func.code().get(i);
            if (instr instanceof Instr.Label) {
                if (i > 0) isLeader[i] = true;
            } else if (instr instanceof Instr.Branch || instr instanceof Instr.Jump || instr instanceof Instr.Return) {
                if (i + 1 < func.code().size()) isLeader[i + 1] = true;
            }
        }

        
        
        
        BasicBlock current = null;
        for (int i = 0; i < func.code().size(); i++) {
            Instr instr = func.code().get(i);
            if (isLeader[i]) {
                String name = (instr instanceof Instr.Label l) ? l.name() : null;
                if (name == null && current == null) name = "entry";
                current = cfg.newBlock(name);
            }
            current.append(instr);
            if (instr instanceof Instr.Branch || instr instanceof Instr.Jump || instr instanceof Instr.Return) {
                current = null;
            }
        }

        
        for (int bi = 0; bi < cfg.blocks.size(); bi++) {
            BasicBlock b = cfg.blocks.get(bi);
            Instr last = b.last();
            if (last instanceof Instr.Branch br) {
                BasicBlock thenB = cfg.labelToBlock.get(br.thenLabel());
                BasicBlock elseB = cfg.labelToBlock.get(br.elseLabel());
                if (thenB != null) b.addSuccessor(thenB);
                if (elseB != null) b.addSuccessor(elseB);
            } else if (last instanceof Instr.Jump j) {
                BasicBlock t = cfg.labelToBlock.get(j.target());
                if (t != null) b.addSuccessor(t);
            } else if (last instanceof Instr.Return) {
                
            } else {
                
                if (bi + 1 < cfg.blocks.size()) b.addSuccessor(cfg.blocks.get(bi + 1));
            }
        }

        return cfg;
    }
}
