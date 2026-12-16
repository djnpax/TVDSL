import java.util.Random;


public final class HoareChecker {

    private static int totalChecks = 0;
    private static int failures = 0;

    private HoareChecker() {}


    static int max3(int a, int b, int c) {
        if (a >= b) {
            if (a >= c) return a;
            else        return c;
        } else {
            if (b >= c) return b;
            else        return c;
        }
    }

    static boolean max3Post(int a, int b, int c, int m) {
        return m >= a && m >= b && m >= c && (m == a || m == b || m == c);
    }


    static int sumTo(int n) {
        int s = 0, k = 0;
        while (k != n) {
            k = k + 1;
            s = s + k;
        }
        return s;
    }

    static boolean sumToPost(int n, int s) {
        return s == n * (n + 1) / 2;
    }


    static int gcdIter(int a, int b) {
        int x = a, y = b;
        while (x != y) {
            if (x > y) x = x - y;
            else       y = y - x;
        }
        return x;
    }


    static int gcdRef(int a, int b) {
        while (b != 0) {
            int t = b;
            b = a % b;
            a = t;
        }
        return a;
    }

    static boolean gcdIterPost(int a, int b, int g) {
        return g == gcdRef(a, b);
    }


    static int sumArr(int[] xs) {
        int s = 0, i = 0;
        while (i != xs.length) {
            s = s + xs[i];
            i = i + 1;
        }
        return s;
    }

    static int sumRef(int[] xs) {
        int t = 0;
        for (int x : xs) t += x;
        return t;
    }

    static boolean sumArrPost(int[] xs, int s) {
        return s == sumRef(xs);
    }


    public static void main(String[] args) {
        Random rnd = new Random(2025L);
        int N = 2000;


        for (int t = 0; t < N; t++) {
            int a = rnd.nextInt(101) - 50;
            int b = rnd.nextInt(101) - 50;
            int c = rnd.nextInt(101) - 50;
            check("max3", max3Post(a, b, c, max3(a, b, c)),
                  () -> String.format("a=%d b=%d c=%d", a, b, c));
        }


        for (int t = 0; t < N; t++) {
            int n = rnd.nextInt(41);
            check("sumTo", sumToPost(n, sumTo(n)),
                  () -> String.format("n=%d", n));
        }


        for (int t = 0; t < N; t++) {
            int a = 1 + rnd.nextInt(200);
            int b = 1 + rnd.nextInt(200);
            check("gcdIter", gcdIterPost(a, b, gcdIter(a, b)),
                  () -> String.format("a=%d b=%d", a, b));
        }


        for (int t = 0; t < N; t++) {
            int len = rnd.nextInt(31);
            int[] xs = new int[len];
            for (int i = 0; i < len; i++) xs[i] = rnd.nextInt(41) - 20;
            check("sumArr", sumArrPost(xs, sumArr(xs)),
                  () -> String.format("xs=%s", java.util.Arrays.toString(xs)));
        }

        System.out.printf("HoareChecker: %d проверок, %d нарушений постусловия.%n",
                          totalChecks, failures);
        if (failures > 0) {
            System.err.println("FAIL: доказанные спецификации не подтвердились на примерах.");
            System.exit(1);
        } else {
            System.out.println("OK: все постусловия выполнены на всех сгенерированных входах.");
        }
    }

    private static void check(String proc, boolean postHolds,
                              java.util.function.Supplier<String> inputDesc) {
        totalChecks++;
        if (!postHolds) {
            failures++;
            System.err.printf("[%s] нарушение Q на входе: %s%n", proc, inputDesc.get());
        }
    }
}
