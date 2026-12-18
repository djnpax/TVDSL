package ir;

















public sealed interface Operand permits Temp, Var, Const {
    
    @Override
    String toString();

    
    boolean isConst();

    
    boolean isRegister();
}
