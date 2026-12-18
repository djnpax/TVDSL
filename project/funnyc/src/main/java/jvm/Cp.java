package jvm;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;













final class Cp {
    private final List<byte[]> entries = new ArrayList<>();
    private final Map<String, Integer> utf8s = new HashMap<>();
    private final Map<String, Integer> classes = new HashMap<>();
    private final Map<String, Integer> strings = new HashMap<>();
    private final Map<Integer, Integer> integers = new HashMap<>();
    private final Map<String, Integer> nameAndTypes = new HashMap<>();
    private final Map<String, Integer> memberRefs = new HashMap<>();

    
    
    

    int utf8(String s) {
        return intern(utf8s, s, () -> {
            byte[] bytes = modifiedUtf8(s);
            ByteBuf b = new ByteBuf();
            b.u1(1); 
            b.u2(bytes.length);
            for (byte aByte : bytes) {
                b.u1(aByte);
            }
            return b;
        });
    }

    int classRef(String internalName) {
        
        
        int nameIdx = utf8(internalName);
        return intern(classes, internalName, () -> {
            ByteBuf b = new ByteBuf();
            b.u1(7); 
            b.u2(nameIdx);
            return b;
        });
    }

    int str(String s) {
        int utf = utf8(s);
        return intern(strings, s, () -> {
            ByteBuf b = new ByteBuf();
            b.u1(8); 
            b.u2(utf);
            return b;
        });
    }

    int integer(int value) {
        return intern(integers, value, () -> {
            ByteBuf b = new ByteBuf();
            b.u1(3); 
            b.u4(value);
            return b;
        });
    }

    int nameAndType(String name, String descriptor) {
        int nameIdx = utf8(name);
        int descIdx = utf8(descriptor);
        return intern(nameAndTypes, name + "::" + descriptor, () -> {
            ByteBuf b = new ByteBuf();
            b.u1(12); 
            b.u2(nameIdx);
            b.u2(descIdx);
            return b;
        });
    }

    int methodRef(String className, String name, String descriptor) {
        int clsIdx = classRef(className);
        int natIdx = nameAndType(name, descriptor);
        return intern(memberRefs, "m:" + className + "." + name + descriptor, () -> {
            ByteBuf b = new ByteBuf();
            b.u1(10); 
            b.u2(clsIdx);
            b.u2(natIdx);
            return b;
        });
    }

    int fieldRef(String className, String name, String descriptor) {
        int clsIdx = classRef(className);
        int natIdx = nameAndType(name, descriptor);
        return intern(memberRefs, "f:" + className + "." + name + descriptor, () -> {
            ByteBuf b = new ByteBuf();
            b.u1(9); 
            b.u2(clsIdx);
            b.u2(natIdx);
            return b;
        });
    }

    private interface EntrySupplier {
        ByteBuf make();
    }

    private <K> int intern(Map<K, Integer> map, K key, EntrySupplier supplier) {
        Integer existing = map.get(key);
        if (existing != null) {
            return existing;
        }
        int index = entries.size() + 1;
        entries.add(supplier.make().copy());
        map.put(key, index);
        if (index > 0xFFFF) {
            throw new IllegalStateException("constant pool overflow (>65535 entries)");
        }
        return index;
    }

    
    
    

    
    record MethodEntry(int access, String name, String descriptor, byte[] codeAttribute) {
    }

    
    record FieldEntry(int access, String name, String descriptor) {
    }

    byte[] classFile(int access, String thisClass, String superClass,
                     List<MethodEntry> methods, String sourceFile) {
        return classFile(access, thisClass, superClass, List.of(), methods, sourceFile);
    }

    byte[] classFile(int access, String thisClass, String superClass,
                     List<FieldEntry> fields, List<MethodEntry> methods, String sourceFile) {
        int thisIdx = classRef(thisClass);
        int superIdx = classRef(superClass);
        
        
        
        for (MethodEntry m : methods) {
            utf8(m.name());
            utf8(m.descriptor());
        }
        for (FieldEntry fl : fields) {
            utf8(fl.name());
            utf8(fl.descriptor());
        }
        utf8("Code");
        utf8("SourceFile");
        utf8(sourceFile);

        ByteBuf out = new ByteBuf();
        out.u4(0xCAFEBABEL);
        out.u2(0);            
        out.u2(52);           

        
        out.u2(entries.size() + 1);
        for (byte[] e : entries) {
            for (byte b : e) {
                out.u1(b);
            }
        }

        out.u2(access);
        out.u2(thisIdx);
        out.u2(superIdx);
        out.u2(0);            
        out.u2(fields.size());
        for (FieldEntry fl : fields) {
            out.u2(fl.access());
            out.u2(utf8(fl.name()));
            out.u2(utf8(fl.descriptor()));
            out.u2(0);        
        }
        out.u2(methods.size());
        for (MethodEntry m : methods) {
            out.u2(m.access());
            out.u2(utf8(m.name()));
            out.u2(utf8(m.descriptor()));
            out.u2(1);        
            for (byte b : m.codeAttribute()) {
                out.u1(b);
            }
        }

        
        out.u2(1);
        {
            ByteBuf attr = new ByteBuf();
            attr.u2(utf8("SourceFile"));
            attr.u4(2);
            attr.u2(utf8(sourceFile));
            byte[] bytes = attr.copy();
            for (byte b : bytes) {
                out.u1(b);
            }
        }
        return out.copy();
    }

    
    static byte[] codeAttribute(Cp cp, int maxStack, int maxLocals,
                                byte[] code, byte[] stackMapTableBytes) {
        ByteBuf attr = new ByteBuf();
        attr.u2(cp.utf8("Code"));
        
        
        
        int nestedLen = stackMapTableBytes == null ? 0 : stackMapTableBytes.length;
        int attrLen = 8 + code.length + 2 + 2 + nestedLen;
        attr.u4(attrLen);
        attr.u2(maxStack);
        attr.u2(maxLocals);
        attr.u4(code.length);
        for (byte b : code) {
            attr.u1(b);
        }
        attr.u2(0);          
        if (nestedLen == 0) {
            attr.u2(0);      
        } else {
            attr.u2(1);
            for (byte b : stackMapTableBytes) {
                attr.u1(b);
            }
        }
        return attr.copy();
    }

    







    static byte[] stackMapTable(Cp cp, List<Frame> frames) {
        ByteBuf attr = new ByteBuf();
        attr.u2(cp.utf8("StackMapTable"));
        ByteBuf body = new ByteBuf();
        body.u2(frames.size());
        int prev = -1;
        for (Frame f : frames) {
            body.u1(255);                                    
            int delta = f.pc - prev - 1;
            body.u2(delta);
            body.u2(f.locals.size());
            for (String kind : f.locals) {
                writeTypeInfo(cp, body, kind);
            }
            body.u2(f.stack.size());
            for (String kind : f.stack) {
                writeTypeInfo(cp, body, kind);
            }
            prev = f.pc;
        }
        byte[] bodyBytes = body.copy();
        
        
        attr.u4(bodyBytes.length);
        for (byte b : bodyBytes) {
            attr.u1(b);
        }
        return attr.copy();
    }

    private static void writeTypeInfo(Cp cp, ByteBuf body, String kind) {
        if ("I".equals(kind)) {
            body.u1(1);              
        } else {
            body.u1(7);              
            body.u2(cp.classRef(internalOf(kind)));
        }
    }

    
    private static String internalOf(String desc) {
        if (desc.startsWith("L") && desc.endsWith(";")) {
            return desc.substring(1, desc.length() - 1);
        }
        return desc;
    }

    record Frame(int pc, List<String> locals, List<String> stack) {
    }

    
    private static byte[] modifiedUtf8(String s) {
        byte[] utf8 = s.getBytes(StandardCharsets.UTF_8);
        boolean asciiOnly = true;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) != 0 && s.charAt(i) > 127) {
                asciiOnly = false;
                break;
            }
        }
        if (asciiOnly && s.indexOf('\u0000') < 0) {
            return utf8;
        }
        
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            int c = s.charAt(i);
            if (c != 0 && c <= 0x7F) {
                bos.write(c);
            } else if (c <= 0x7FF) {
                bos.write(0xC0 | (c >> 6));
                bos.write(0x80 | (c & 0x3F));
            } else {
                bos.write(0xE0 | (c >> 12));
                bos.write(0x80 | ((c >> 6) & 0x3F));
                bos.write(0x80 | (c & 0x3F));
            }
        }
        return bos.toByteArray();
    }
}
