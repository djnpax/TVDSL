package opt;

import cfg.BasicBlock;
import ir.Instr;
import ir.Operand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;



















public final class LocalDCE {
    private LocalDCE() {}

    public static boolean run(List<BasicBlock> blocks) {
        boolean changed = false;
        for (BasicBlock b : blocks) {
            if (runBlock(b)) changed = true;
        }
        return changed;
    }

    private static boolean runBlock(BasicBlock b) {
        List<Instr> instrs = b.instructions();
        Set<Operand> liveInTail = new HashSet<>();
        
        
        
        
        for (Instr i : instrs) {
            for (Operand d : UseDef.of(i).def) {
                if (d instanceof ir.Var) {
                    liveInTail.add(d);
                }
            }
        }

        boolean changed = false;
        
        List<Integer> toRemove = new ArrayList<>();
        Set<Operand> live = new HashSet<>(liveInTail);
        for (int i = instrs.size() - 1; i >= 0; i--) {
            Instr instr = instrs.get(i);
            UseDef.Sets ud = UseDef.of(instr);
            boolean dead = false;
            if (!instr.hasSideEffects() && isPureDef(ud)) {
                
                boolean anyLive = false;
                for (Operand d : ud.def) {
                    if (live.contains(d)) {
                        anyLive = true;
                        break;
                    }
                }
                if (!anyLive) dead = true;
            }
            if (dead) {
                toRemove.add(i);
                changed = true;
            } else {
                
                live.removeAll(ud.def);
                live.addAll(ud.use);
            }
        }
        
        
        for (Integer idx : toRemove) {
            instrs.remove((int) idx);
        }
        return changed;
    }

    
    private static boolean isPureDef(UseDef.Sets ud) {
        if (ud.def.isEmpty()) return false;
        for (Operand d : ud.def) {
            if (!(d instanceof ir.Temp)) return false;
        }
        return true;
    }
}
