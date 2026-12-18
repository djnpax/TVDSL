package cfg;

import ir.Instr;
import ir.IrPrinter;




public final class CfgPrinter {
    private CfgPrinter() {}

    
    public static String text(ControlFlowGraph cfg) {
        StringBuilder sb = new StringBuilder();
        sb.append("cfg for ").append(cfg.function.name()).append(":\n");
        for (BasicBlock b : cfg.blocks) {
            sb.append("  ").append(b).append(":\n");
            for (Instr i : b.instructions()) {
                sb.append("    ").append(IrPrinter.format(i)).append('\n');
            }
            if (!b.successors().isEmpty()) {
                sb.append("    -> ");
                for (int k = 0; k < b.successors().size(); k++) {
                    if (k > 0) sb.append(", ");
                    sb.append(b.successors().get(k));
                }
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    
    public static String dot(ControlFlowGraph cfg) {
        StringBuilder sb = new StringBuilder();
        sb.append("digraph cfg_").append(safe(cfg.function.name())).append(" {\n");
        sb.append("  node [shape=box fontname=\"monospace\"];\n");
        for (BasicBlock b : cfg.blocks) {
            sb.append("  ").append(quote(b.toString())).append(" [label=\"");
            sb.append(b).append(":\\n");
            for (Instr i : b.instructions()) {
                sb.append(escape(IrPrinter.format(i))).append("\\n");
            }
            sb.append("\"];\n");
        }
        for (BasicBlock b : cfg.blocks) {
            for (BasicBlock s : b.successors()) {
                sb.append("  ").append(quote(b.toString())).append(" -> ")
                        .append(quote(s.toString())).append(";\n");
            }
        }
        sb.append("}\n");
        return sb.toString();
    }

    private static String quote(String s) {
        return "\"" + s + "\"";
    }

    private static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9_]", "_");
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
