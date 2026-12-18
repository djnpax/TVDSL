package cfg;

import ir.Instr;
import ir.IrFunction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;








public final class ControlFlowGraph {
    public final IrFunction function;
    public final List<BasicBlock> blocks = new ArrayList<>();
    public final Map<String, BasicBlock> labelToBlock = new HashMap<>();
    public BasicBlock entry;

    public ControlFlowGraph(IrFunction function) {
        this.function = function;
    }

    public BasicBlock newBlock(String preferredLabel) {
        int id = blocks.size();
        String label = preferredLabel != null ? preferredLabel : ("BB" + id);
        BasicBlock b = new BasicBlock(id, label);
        blocks.add(b);
        if (preferredLabel != null) labelToBlock.put(preferredLabel, b);
        if (entry == null) entry = b;
        return b;
    }
}
