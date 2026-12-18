package liveness;

import cfg.BasicBlock;
import cfg.ControlFlowGraph;
import ir.Instr;
import ir.Operand;
import opt.UseDef;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;





















public final class LivenessAnalysis {
    private final ControlFlowGraph cfg;
    private final List<Set<Operand>> liveBefore = new ArrayList<>();
    private final List<Set<Operand>> liveAfter = new ArrayList<>();

    public LivenessAnalysis(ControlFlowGraph cfg) {
        this.cfg = cfg;
        for (int i = 0; i < cfg.blocks.size(); i++) {
            liveBefore.add(new HashSet<>());
            liveAfter.add(new HashSet<>());
        }
    }

    
    public void compute() {
        
        boolean changed = true;
        int maxIter = 64 * (cfg.blocks.size() + 1);
        int iter = 0;
        while (changed && iter < maxIter) {
            changed = false;
            iter++;
            for (int bi = cfg.blocks.size() - 1; bi >= 0; bi--) {
                BasicBlock b = cfg.blocks.get(bi);
                Set<Operand> newOut = new HashSet<>();
                for (BasicBlock s : b.successors()) {
                    newOut.addAll(liveBefore.get(s.id));
                }
                Set<Operand> newIn = blockUse(b);
                Set<Operand> outMinusDef = new HashSet<>(newOut);
                outMinusDef.removeAll(blockDef(b));
                newIn.addAll(outMinusDef);

                if (!newIn.equals(liveBefore.get(bi)) || !newOut.equals(liveAfter.get(bi))) {
                    liveBefore.set(bi, newIn);
                    liveAfter.set(bi, newOut);
                    changed = true;
                }
            }
        }
    }

    




    private Set<Operand> blockUse(BasicBlock b) {
        Set<Operand> use = new HashSet<>();
        Set<Operand> def = new HashSet<>();
        for (Instr i : b.instructions()) {
            UseDef.Sets ud = UseDef.of(i);
            for (Operand u : ud.use) {
                if (!def.contains(u)) use.add(u);
            }
            def.addAll(ud.def);
        }
        return use;
    }

    
    private Set<Operand> blockDef(BasicBlock b) {
        Set<Operand> def = new HashSet<>();
        for (Instr i : b.instructions()) {
            def.addAll(UseDef.of(i).def);
        }
        return def;
    }

    public Set<Operand> liveIn(BasicBlock b) { return liveBefore.get(b.id); }
    public Set<Operand> liveOut(BasicBlock b) { return liveAfter.get(b.id); }

    




    public Set<Operand> liveAfterInstr(BasicBlock b, int indexInBlock) {
        Set<Operand> live = new HashSet<>(liveOut(b));
        for (int i = b.instructions().size() - 1; i > indexInBlock; i--) {
            UseDef.Sets ud = UseDef.of(b.instructions().get(i));
            live.removeAll(ud.def);
            live.addAll(ud.use);
        }
        return live;
    }
}
