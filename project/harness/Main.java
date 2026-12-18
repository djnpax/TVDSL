















public class Main {

    public static void main(String[] args) {
        
        System.out.println("arith() = " + arith.arith());

        
        int[] qr = divide.divide(17, 5);
        System.out.println("divide(17, 5) = q=" + qr[0] + ", r=" + qr[1]);

        
        int[] m3 = minmax3.minmax3(7, 2, 9);
        System.out.println("minmax3(7,2,9) = lo=" + m3[0] + ", hi=" + m3[1] + ", sum=" + m3[2]);

        
        
        ImmutableIntArray xs = ImmutableIntArray.of(1, 2, 3);
        ImmutableIntArray updated = aliasing.aliasing(xs);
        System.out.println("xs after call = " + xs);              
        System.out.println("aliasing(xs)   = " + updated);        

        
        System.out.println("sumArr([1,2,3,4]) = " + sumArr.sumArr(ImmutableIntArray.of(1, 2, 3, 4)));

        
        System.out.println("fact(6) = " + fact.fact(6));

        
        try {
            int boom = exceptions.divzero(5, 0);
            System.out.println("unreachable " + boom);
        } catch (ArithmeticException e) {
            System.out.println("divzero(5, 0) -> " + e);
        }
    }
}
