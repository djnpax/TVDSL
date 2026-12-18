package jvm;





final class ByteBuf {
    private byte[] data = new byte[256];
    private int len;

    int size() {
        return len;
    }

    private void ensure(int extra) {
        if (len + extra > data.length) {
            int cap = data.length;
            while (cap < len + extra) {
                cap *= 2;
            }
            byte[] grown = new byte[cap];
            System.arraycopy(data, 0, grown, 0, len);
            data = grown;
        }
    }

    void u1(int v) {
        ensure(1);
        data[len++] = (byte) v;
    }

    void u2(int v) {
        ensure(2);
        data[len++] = (byte) (v >>> 8);
        data[len++] = (byte) v;
    }

    void u4(long v) {
        ensure(4);
        data[len++] = (byte) (v >>> 24);
        data[len++] = (byte) (v >>> 16);
        data[len++] = (byte) (v >>> 8);
        data[len++] = (byte) v;
    }

    
    void patchU2(int at, int v) {
        data[at] = (byte) (v >>> 8);
        data[at + 1] = (byte) v;
    }

    byte[] copy() {
        byte[] out = new byte[len];
        System.arraycopy(data, 0, out, 0, len);
        return out;
    }
}
