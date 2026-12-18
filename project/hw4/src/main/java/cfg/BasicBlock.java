package cfg;

import ir.Instr;
import ir.IrFunction;

import java.util.ArrayList;
import java.util.List;










public final class BasicBlock {
    public final int id;
    public final String label;
    private final List<Instr> instructions = new ArrayList<>();
    private final List<BasicBlock> successors = new ArrayList<>();
    private final List<BasicBlock> predecessors = new ArrayList<>();

    public BasicBlock(int id, String label) {
        this.id = id;
        this.label = label;
    }

    public List<Instr> instructions() { return instructions; }
    public List<BasicBlock> successors() { return successors; }
    public List<BasicBlock> predecessors() { return predecessors; }

    public Instr first() { return instructions.isEmpty() ? null : instructions.get(0); }
    public Instr last() { return instructions.isEmpty() ? null : instructions.get(instructions.size() - 1); }

    public void append(Instr i) { instructions.add(i); }

    public void addSuccessor(BasicBlock b) {
        if (!successors.contains(b)) successors.add(b);
        if (!b.predecessors.contains(this)) b.predecessors.add(this);
    }

    
    public static void rebuildCode(IrFunction func, List<BasicBlock> blocks) {
        List<Instr> code = new ArrayList<>();
        for (BasicBlock b : blocks) {
            code.addAll(b.instructions);
        }
        func.code().clear();
        func.code().addAll(code);
    }

    @Override
    public String toString() {
        return label != null ? label : ("BB" + id);
    }
}
