package runner;

import jvm.Emitter;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;




















public final class Runner {

    public static final int EXIT_OK = 0;
    public static final int EXIT_ERROR = 1;
    public static final int EXIT_EXCEPTION = 2;

    
    private static final class ByteClassLoader extends ClassLoader {
        private final Map<String, byte[]> classes;

        ByteClassLoader(ClassLoader parent, Map<String, byte[]> classes) {
            super(parent);
            this.classes = classes;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = classes.get(name);
            if (bytes == null) {
                throw new ClassNotFoundException(name);
            }
            return defineClass(name, bytes, 0, bytes.length);
        }
    }

    public static String findRuntimeJar(String explicit) {
        if (explicit != null) {
            return explicit;
        }
        String env = System.getenv("FUNNY_RUNTIME_JAR");
        if (env != null) {
            return env;
        }
        List<String> candidates = new ArrayList<>(List.of(
                "funny-runtime.jar", "libs/funny-runtime.jar"));
        try {
            Path self = Paths.get(Runner.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            candidates.add(self.resolveSibling("funny-runtime.jar").toString());
            candidates.add(self.resolveSibling("libs/funny-runtime.jar").toString());
        } catch (Exception ignored) {
            
        }
        for (String candidate : candidates) {
            if (Files.exists(Paths.get(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    








    public static int run(String className, Map<String, byte[]> classes,
                          List<Emitter.MethodSummary> summaries,
                          String funcName, List<String> argStrings,
                          String runtimeJar) {
        Emitter.MethodSummary summary = null;
        for (Emitter.MethodSummary m : summaries) {
            if (m.name().equals(funcName)) {
                summary = m;
                break;
            }
        }
        if (summary == null) {
            System.err.println("run: функция '" + funcName + "' не найдена; функции модуля:");
            for (Emitter.MethodSummary m : summaries) {
                System.err.println("  " + m.name() + m.descriptor());
            }
            return EXIT_ERROR;
        }
        if (argStrings.size() != summary.paramDescs().size()) {
            System.err.println("run: функция '" + funcName + "' принимает "
                    + summary.paramDescs().size() + " аргументов, передано " + argStrings.size()
                    + " (int: 42; массив: [1,2,3])");
            return EXIT_ERROR;
        }

        String jar = findRuntimeJar(runtimeJar);
        try {
            URLClassLoader runtime;
            if (jar != null) {
                runtime = new URLClassLoader(
                        new URL[]{Paths.get(jar).toUri().toURL()}, Runner.class.getClassLoader());
            } else {
                runtime = new URLClassLoader(new URL[0], Runner.class.getClassLoader());
            }
            ByteClassLoader loader = new ByteClassLoader(runtime, classes);
            Class<?> module = loader.loadClass(className);
            Class<?> arrayCls = Class.forName("ImmutableIntArray", false, runtime);

            
            Object[] argv = new Object[argStrings.size()];
            Class<?>[] argTypes = new Class[argStrings.size()];
            for (int i = 0; i < argStrings.size(); i++) {
                String desc = summary.paramDescs().get(i);
                String text = argStrings.get(i);
                if ("I".equals(desc)) {
                    argv[i] = Integer.parseInt(text);
                    argTypes[i] = int.class;
                } else {
                    int[] values = parseIntArray(text);
                    Method of = arrayCls.getMethod("of", int[].class);
                    argv[i] = of.invoke(null, (Object) values);
                    argTypes[i] = arrayCls;
                }
            }

            Method method = module.getMethod(funcName, argTypes);
            Object result;
            try {
                result = method.invoke(null, argv);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                System.err.println("EXCEPTION " + cause.getClass().getName() + ": " + cause.getMessage());
                return EXIT_EXCEPTION;
            }

            printResult(summary, result, arrayCls);
            return EXIT_OK;
        } catch (Throwable t) {
            System.err.println("run: ошибка вызова: " + t);
            return EXIT_ERROR;
        }
    }

    private static int[] parseIntArray(String text) {
        String inner = text.trim();
        if (!inner.startsWith("[") || !inner.endsWith("]")) {
            throw new IllegalArgumentException("массив задаётся как [1,2,3], получено: " + text);
        }
        inner = inner.substring(1, inner.length() - 1).trim();
        if (inner.isEmpty()) {
            return new int[0];
        }
        String[] parts = inner.split(",");
        int[] values = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            values[i] = Integer.parseInt(parts[i].trim());
        }
        return values;
    }

    private static void printResult(Emitter.MethodSummary summary, Object result,
                                    Class<?> arrayCls) throws Exception {
        if (summary.results() == 1) {
            if ("int".equals(summary.resultKind())) {
                System.out.println(result);
            } else {
                System.out.println(renderArray(result, arrayCls));
            }
            return;
        }
        if ("POJO".equals(summary.resultKind())) {
            List<String> parts = new ArrayList<>();
            for (String name : summary.resultNames()) {
                Object value = result.getClass().getMethod(name).invoke(result);
                parts.add(name + " = " + value);
            }
            System.out.println(String.join(", ", parts));
            return;
        }
        
        Object tuple = result;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < summary.resultNames().size(); i++) {
            int value = java.lang.reflect.Array.getInt(tuple, i);
            parts.add(summary.resultNames().get(i) + " = " + value);
        }
        System.out.println(String.join(", ", parts));
    }

    
    public static String renderArray(Object array, Class<?> arrayCls) throws Exception {
        Method length = arrayCls.getMethod("length");
        Method get = arrayCls.getMethod("get", int.class);
        int n = (Integer) length.invoke(array);
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(get.invoke(array, i));
        }
        return sb.append(']').toString();
    }

    
    public static int runInMemory(String className, Map<String, byte[]> classes,
                                  List<Emitter.MethodSummary> summaries,
                                  String func, List<String> args, String runtimeJar) {
        return run(className, classes, summaries, func, args, runtimeJar);
    }

    private Runner() {
    }
}
