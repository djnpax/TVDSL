





















public final class ImmutableIntArray {

    private final int[] data;

    private ImmutableIntArray(int[] data) {
        this.data = data;
    }

    
    public int length() {
        return data.length;
    }

    
    public int get(int idx) {
        if (idx < 0 || idx >= data.length) {
            throw new ArrayIndexOutOfBoundsException(
                    "index " + idx + " out of bounds for length " + data.length);
        }
        return data[idx];
    }

    




    public ImmutableIntArray with(int idx, int value) {
        if (idx < 0) {
            throw new ArrayIndexOutOfBoundsException("negative index: " + idx);
        }
        int grown = Math.max(data.length, idx + 1);
        int[] copy = java.util.Arrays.copyOf(data, grown);
        copy[idx] = value;
        return new ImmutableIntArray(copy);
    }

    
    public static ImmutableIntArray of(int... elems) {
        return new ImmutableIntArray(elems.clone());
    }

    
    public static ImmutableIntArray copyOf(int[] src) {
        return new ImmutableIntArray(src.clone());
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ImmutableIntArray)) {
            return false;
        }
        ImmutableIntArray arr = (ImmutableIntArray) other;
        return java.util.Arrays.equals(data, arr.data);
    }

    @Override
    public int hashCode() {
        return java.util.Arrays.hashCode(data);
    }

    
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < data.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(data[i]);
        }
        return sb.append(']').toString();
    }
}
