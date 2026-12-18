package ra;

import cfg.BasicBlock;
import cfg.ControlFlowGraph;
import ir.Instr;
import ir.Operand;
import ir.Var;
import liveness.LivenessAnalysis;
import opt.UseDef;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
















public final class InterferenceGraph {
    
    public final Set<Operand> nodes = new LinkedHashSet<>();
    
    public final Map<Operand, Set<Operand>> adj = new HashMap<>();

    public static InterferenceGraph build(ControlFlowGraph cfg) {
        LivenessAnalysis live = new LivenessAnalysis(cfg);
        live.compute();

        InterferenceGraph g = new InterferenceGraph();
        
        for (BasicBlock b : cfg.blocks) {
            for (Instr i : b.instructions()) {
                UseDef.Sets ud = UseDef.of(i);
                for (Operand d : ud.def) g.addNode(d);
                for (Operand u : ud.use) if (u.isRegister()) g.addNode(u);
            }
        }

        
        for (BasicBlock b : cfg.blocks) {
            List<Instr> instrs = b.instructions();
            for (int idx = 0; idx < instrs.size(); idx++) {
                Instr i = instrs.get(idx);
                UseDef.Sets ud = UseDef.of(i);
                Set<Operand> liveAfter = live.liveAfterInstr(b, idx);
                Operand moveSrc = moveSource(i);
                for (Operand d : ud.def) {
                    for (Operand other : liveAfter) {
                        if (other.equals(d)) continue;
                        if (moveSrc != null && other.equals(moveSrc)) continue;
                        g.addEdge(d, other);
                    }
                }
            }
        }
        return g;
    }

    
    private static Operand moveSource(Instr i) {
        if (i instanceof Instr.Move m) return m.src();
        if (i instanceof Instr.AssignVar av) return av.src();
        return null;
    }

    public void addNode(Operand n) {
        if (!n.isRegister()) return;
        nodes.add(n);
        adj.computeIfAbsent(n, k -> new LinkedHashSet<>());
    }

    public void addEdge(Operand a, Operand b) {
        if (a.equals(b)) return;
        adj.computeIfAbsent(a, k -> new LinkedHashSet<>()).add(b);
        adj.computeIfAbsent(b, k -> new LinkedHashSet<>()).add(a);
    }

    public Set<Operand> neighbors(Operand n) {
        return adj.getOrDefault(n, Set.of());
    }

    public int degree(Operand n) {
        return adj.getOrDefault(n, Set.of()).size();
    }

    
    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append("nodes: ").append(nodes.size()).append('\n');
        for (Operand n : nodes) {
            sb.append(n).append(" (deg ").append(degree(n)).append("): ");
            Set<Operand> ns = neighbors(n);
            int k = 0;
            for (Operand m : ns) {
                if (k++ > 0) sb.append(", ");
                sb.append(m);
            }
            sb.append('\n');
        }
        
        Set<String> seen = new HashSet<>();
        sb.append("edges:\n");
        for (Operand n : nodes) {
            for (Operand m : neighbors(n)) {
                String a = n.toString();
                String b = m.toString();
                String key = a.compareTo(b) <= 0 ? a + " -- " + b : b + " -- " + a;
                if (seen.add(key)) {
                    sb.append("  ").append(key).append('\n');
                }
            }
        }
        return sb.toString();
    }

    
    public String toDot(String functionName) {
        StringBuilder sb = new StringBuilder();
        sb.append("graph interference_").append(safe(functionName)).append(" {\n");
        sb.append("  node [shape=circle fontname=\"monospace\"];\n");
        for (Operand n : nodes) {
            sb.append("  \"").append(n).append("\";\n");
        }
        Set<String> seen = new HashSet<>();
        for (Operand n : nodes) {
            for (Operand m : neighbors(n)) {
                String a = n.toString();
                String b = m.toString();
                String key = a.compareTo(b) <= 0 ? a + " -- " + b : b + " -- " + a;
                if (seen.add(key)) {
                    sb.append("  \"").append(a).append("\" -- \"").append(b).append("\";\n");
                }
            }
        }
        sb.append("}\n");
        return sb.toString();
    }

    private static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9_]", "_");
    }
}
