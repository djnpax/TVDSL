package types;





















public sealed interface Type permits IntType, IntArrayType, PredType, ErrorType, TypeVar {

    
    String pretty();

    
    boolean isError();
}
