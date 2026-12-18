package jvm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

















final class MethodCode {

    
    static final int ACONST_NULL = 1;
    static final int ICONST_M1 = 2, ICONST_0 = 3, ICONST_1 = 4, ICONST_2 = 5,
            ICONST_3 = 6, ICONST_4 = 7, ICONST_5 = 8;
    static final int BIPUSH = 16, SIPUSH = 17, LDC_W = 19;
    static final int ILOAD = 21, ALOAD = 25;
    static final int IALOAD = 48;
    static final int ISTORE = 54, ASTORE = 58;
    static final int IASTORE = 79;
    static final int DUP = 89;
    static final int IADD = 96, ISUB = 100, IMUL = 104, IDIV = 108,
            INEG = 116, IAND = 126, IOR = 128;
    static final int IFNE = 154;
    static final int IF_ICMPEQ = 159, IF_ICMPNE = 160, IF_ICMPLT = 161,
            IF_ICMPGE = 162, IF_ICMPGT = 163, IF_ICMPLE = 164;
    static final int GOTO_W = 200;
    static final int IRETURN = 172, ARETURN = 176, RETURN = 177;
    static final int GETFIELD = 180, PUTFIELD = 181;
    static final int INVOKEVIRTUAL = 182, INVOKESPECIAL = 183, INVOKESTATIC = 184;
    static final int NEW = 187, NEWARRAY = 188;
    static final int ATHROW = 191;
    static final int WIDE = 196;
    static final int T_INT = 10;

    
    static final class Label {
        final String name;
        int pc = -1;
        boolean isTarget;
        final List<Fixup> fixups = new ArrayList<>();

        Label(String name) {
            this.name = name;
        }
    }

    private record Fixup(int branchPc, int operandPos, boolean wide) {
    }

    final Cp cp;
    
    final List<String> localKinds;

    private final ByteBuf buf = new ByteBuf();
    private final List<String> stack = new ArrayList<>();
    private int maxStack;
    private final List<Cp.Frame> frames = new ArrayList<>();
    private final Map<String, Label> labels = new HashMap<>();
    

    private final Map<Label, List<String>> targetStacks = new HashMap<>();
    


    private boolean lastWasTerminator;
    private int labelCounter;

    MethodCode(Cp cp, List<String> localKinds) {
        this.cp = cp;
        this.localKinds = localKinds;
    }

    
    
    

    Label newLabel() {
        Label l = new Label("C" + (labelCounter++));
        labels.put(l.name, l);
        return l;
    }

    Label label(String name) {
        return labels.computeIfAbsent(name, Label::new);
    }

    

    void place(Label l) {
        if (l.pc >= 0) {
            throw new IllegalStateException("label placed twice: " + l.name);
        }
        l.pc = buf.size();
        for (Fixup f : l.fixups) {
            int delta = l.pc - f.branchPc();
            if (f.wide()) {
                buf.patchU2(f.operandPos(), (delta >>> 16) & 0xFFFF);
                buf.patchU2(f.operandPos() + 2, delta & 0xFFFF);
            } else {
                checkS16(delta, "jump");
                buf.patchU2(f.operandPos(), delta);
            }
        }
        l.fixups.clear();
        if (l.isTarget) {
            List<String> incoming = targetStacks.get(l);
            if (incoming == null) {
                
                
                targetStacks.put(l, List.copyOf(stack));
                incoming = targetStacks.get(l);
            } else if (!incoming.equals(stack)) {
                if (lastWasTerminator) {
                    
                    
                    stack.clear();
                    stack.addAll(incoming);
                    if (stack.size() > maxStack) {
                        maxStack = stack.size();
                    }
                } else {
                    
                    throw new IllegalStateException("несогласованный стек на метке "
                            + l.name + ": " + incoming + " vs " + stack);
                }
            }
            int lastPc = frames.isEmpty() ? -2 : frames.get(frames.size() - 1).pc();
            if (lastPc != l.pc) {
                frames.add(new Cp.Frame(l.pc, List.copyOf(localKinds), incoming));
            }
        }
        
        lastWasTerminator = false;
    }

    private void jump(int opcode, Label target) {
        target.isTarget = true;
        recordTargetStack(target);
        lastWasTerminator = false; 
        int branchPc = buf.size();
        buf.u1(opcode);
        int operandPos = buf.size();
        buf.u2(0);
        if (target.pc >= 0) {
            int delta = target.pc - branchPc;
            checkS16(delta, "jump");
            buf.patchU2(operandPos, delta);
        } else {
            target.fixups.add(new Fixup(branchPc, operandPos, false));
        }
    }

    
    private void recordTargetStack(Label target) {
        List<String> snapshot = List.copyOf(stack);
        List<String> existing = targetStacks.putIfAbsent(target, snapshot);
        if (existing != null && !existing.equals(snapshot)) {
            throw new IllegalStateException("несогласованные рёбра в метку "
                    + target.name + ": " + existing + " vs " + snapshot);
        }
    }

    
    
    

    private void push(String kind) {
        stack.add(kind);
        if (stack.size() > maxStack) {
            maxStack = stack.size();
        }
    }

    private String pop() {
        if (stack.isEmpty()) {
            throw new IllegalStateException("operand stack underflow");
        }
        return stack.remove(stack.size() - 1);
    }

    private void popExpect(String kind) {
        String actual = pop();
        if (!kind.equals(actual) && !"Ljava/lang/Object;".equals(actual)) {
            throw new IllegalStateException("stack kind mismatch: expected " + kind + ", got " + actual);
        }
    }

    
    
    

    void constInt(int value) {
        switch (value) {
            case -1 -> op(ICONST_M1);
            case 0 -> op(ICONST_0);
            case 1 -> op(ICONST_1);
            case 2 -> op(ICONST_2);
            case 3 -> op(ICONST_3);
            case 4 -> op(ICONST_4);
            case 5 -> op(ICONST_5);
            default -> {
                if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE) {
                    opU8(BIPUSH, value);
                } else if (value >= Short.MIN_VALUE && value <= Short.MAX_VALUE) {
                    opU8(SIPUSH, (value >> 8) & 0xFF);
                    buf.u1(value);
                } else {
                    buf.u1(LDC_W);
                    buf.u2(cp.integer(value));
                }
            }
        }
        push("I");
    }

    void ldcString(String s) {
        buf.u1(LDC_W);
        buf.u2(cp.str(s));
        push("Ljava/lang/String;");
    }

    void load(int slot) {
        String kind = localKinds.get(slot);
        if ("I".equals(kind)) {
            wideAware(ILOAD, slot);
        } else {
            wideAware(ALOAD, slot);
        }
        push(kind);
    }

    void store(int slot) {
        String kind = localKinds.get(slot);
        popExpect(kind);
        if ("I".equals(kind)) {
            wideAware(ISTORE, slot);
        } else {
            wideAware(ASTORE, slot);
        }
    }

    private void wideAware(int opcode, int slot) {
        if (slot > 255) {
            buf.u1(WIDE);
            buf.u1(opcode);
            buf.u2(slot);
        } else {
            buf.u1(opcode);
            buf.u1(slot);
        }
    }

    
    void rawLoad(int slot) {
        String kind = localKinds.get(slot);
        wideAware("I".equals(kind) ? ILOAD : ALOAD, slot);
        push(kind);
    }

    void binop(int opcode) {
        popExpect("I");
        popExpect("I");
        buf.u1(opcode);
        push("I");
    }

    void ineg() {
        popExpect("I");
        buf.u1(INEG);
        push("I");
    }

    void iaload() {
        popExpect("I");          
        String arr = pop();       
        if (!"[I".equals(arr) && !"Ljava/lang/Object;".equals(arr)) {
            throw new IllegalStateException("iaload expects int[] scratch, got " + arr);
        }
        buf.u1(IALOAD);
        push("I");
    }

    void iastore() {
        popExpect("I");          
        popExpect("I");          
        pop();                    
        buf.u1(IASTORE);
    }

    void dup() {
        if (stack.isEmpty()) {
            throw new IllegalStateException("dup on empty stack");
        }
        push(stack.get(stack.size() - 1));
        buf.u1(DUP);
    }

    void newarrayTInt() {
        popExpect("I");          
        buf.u1(NEWARRAY);
        buf.u1(T_INT);
        push("[I");
    }

    void newClass(String internalName) {
        buf.u1(NEW);
        buf.u2(cp.classRef(internalName));
        push("L" + internalName + ";");
    }

    void athrow() {
        pop();
        buf.u1(ATHROW);
        lastWasTerminator = true;
    }

    void ifne(Label target) {
        popExpect("I");
        jump(IFNE, target);
    }

    void ifCmp(String relop, Label target) {
        popExpect("I");
        popExpect("I");
        int opcode = switch (relop) {
            case "==" -> IF_ICMPEQ;
            case "!=" -> IF_ICMPNE;
            case "<" -> IF_ICMPLT;
            case "<=" -> IF_ICMPLE;
            case ">" -> IF_ICMPGT;
            case ">=" -> IF_ICMPGE;
            default -> throw new IllegalStateException("unknown relop " + relop);
        };
        jump(opcode, target);
    }

    
    void goTo(Label target) {
        target.isTarget = true;
        recordTargetStack(target);
        lastWasTerminator = true;
        int branchPc = buf.size();
        buf.u1(GOTO_W);
        int operandPos = buf.size();
        buf.u2(0);
        buf.u2(0);
        if (target.pc >= 0) {
            int delta = target.pc - branchPc;
            buf.patchU2(operandPos, (delta >>> 16) & 0xFFFF);
            buf.patchU2(operandPos + 2, delta & 0xFFFF);
        } else {
            target.fixups.add(new Fixup(branchPc, operandPos, true));
        }
    }

    void invokeVirtual(String cls, String name, String desc) {
        emitInvoke(INVOKEVIRTUAL, cls, name, desc, true);
    }

    void invokeStatic(String cls, String name, String desc) {
        emitInvoke(INVOKESTATIC, cls, name, desc, false);
    }

    void invokeSpecial(String cls, String name, String desc) {
        emitInvoke(INVOKESPECIAL, cls, name, desc, true);
    }

    void getField(String cls, String name, String desc) {
        pop();                        
        buf.u1(GETFIELD);
        buf.u2(cp.fieldRef(cls, name, desc));
        push(kindOfDesc(desc));
    }

    void putField(String cls, String name, String desc) {
        pop();                        
        pop();                        
        buf.u1(PUTFIELD);
        buf.u2(cp.fieldRef(cls, name, desc));
    }

    void aconstNull() {
        buf.u1(ACONST_NULL);
        push("Ljava/lang/Object;");
    }

    private void emitInvoke(int opcode, String cls, String name, String desc, boolean hasReceiver) {
        int argSlots = 0;
        int i = 1; 
        while (desc.charAt(i) != ')') {
            char c = desc.charAt(i);
            if (c == 'J' || c == 'D') {
                argSlots += 2;
                i++;
            } else if (c == 'L') {
                argSlots++;
                while (desc.charAt(i) != ';') {
                    i++;
                }
                i++;
            } else if (c == '[') {
                argSlots++;
                while (desc.charAt(i) == '[') {
                    i++;
                }
                if (desc.charAt(i) == 'L') {
                    while (desc.charAt(i) != ';') {
                        i++;
                    }
                }
                i++;
            } else {
                argSlots++;
                i++;
            }
        }
        String retDesc = desc.substring(i + 1);

        
        for (int s = 0; s < argSlots; s++) {
            pop();
        }
        if (hasReceiver) {
            pop();
        }

        buf.u1(opcode);
        buf.u2(cp.methodRef(cls, name, desc));

        if (!"V".equals(retDesc)) {
            push(kindOfDesc(retDesc));
        }
    }

    
    static String kindOfDesc(String desc) {
        return desc;
    }

    void ireturn() {
        popExpect("I");
        buf.u1(IRETURN);
        lastWasTerminator = true;
    }

    void areturn() {
        pop();
        buf.u1(ARETURN);
        lastWasTerminator = true;
    }

    void returnVoid() {
        buf.u1(RETURN);
        lastWasTerminator = true;
    }

    void op(int opcode) {
        buf.u1(opcode);
    }

    void opU8(int opcode, int operand) {
        buf.u1(opcode);
        buf.u1(operand);
    }

    
    
    

    byte[] finish() {
        
        
        for (Label l : labels.values()) {
            if (l.pc < 0 || !l.isTarget) {
                continue;
            }
            boolean hasFrame = false;
            for (Cp.Frame f : frames) {
                if (f.pc() == l.pc) {
                    hasFrame = true;
                    break;
                }
            }
            if (!hasFrame) {
                frames.add(new Cp.Frame(l.pc, List.copyOf(localKinds),
                        targetStacks.getOrDefault(l, List.of())));
            }
        }
        frames.sort((a, b) -> Integer.compare(a.pc(), b.pc()));

        byte[] code = buf.copy();
        byte[] smt = frames.isEmpty() ? null : Cp.stackMapTable(cp, frames);
        return Cp.codeAttribute(cp, maxStack, localKinds.size(), code, smt);
    }

    private static void checkS16(int delta, String what) {
        if (delta < Short.MIN_VALUE || delta > Short.MAX_VALUE) {
            throw new IllegalStateException(what + " offset out of s16 range: " + delta
                    + " (метод слишком велик)");
        }
    }
}
