package ra;

import ir.Operand;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
















public final class GreedyColoring {
    private final InterferenceGraph graph;
    private final Map<Operand, Integer> colors = new LinkedHashMap<>();
    private int maxColor = -1;

    public GreedyColoring(InterferenceGraph graph) {
        this.graph = graph;
    }

    public Map<Operand, Integer> color() {
        
        List<Operand> order = new ArrayList<>(graph.nodes);
        order.sort(Comparator.comparingInt(graph::degree).reversed()
                .thenComparing(Object::toString));

        for (Operand n : order) {
            boolean[] used = new boolean[graph.nodes.size() + 1];
            for (Operand m : graph.neighbors(n)) {
                Integer c = colors.get(m);
                if (c != null && c < used.length) used[c] = true;
            }
            int c = 0;
            while (c < used.length && used[c]) c++;
            colors.put(n, c);
            if (c > maxColor) maxColor = c;
        }
        return colors;
    }

    public int colorCount() {
        return maxColor + 1;
    }

    public Map<Operand, Integer> colors() {
        return Collections.unmodifiableMap(colors);
    }

    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append("colors: ").append(colorCount()).append('\n');
        for (Map.Entry<Operand, Integer> e : colors.entrySet()) {
            sb.append("  ").append(e.getKey()).append(" -> ").append(e.getValue()).append('\n');
        }
        return sb.toString();
    }
}
