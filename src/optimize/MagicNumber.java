package optimize;

public class MagicNumber {
    public long m;
    public int s;
    public int a;

    public MagicNumber(int d) {
        long ad = Math.abs((long) d);
        int p = 31;
        long t = 1L << 31;
        long anc = t - 1 - (t % ad);
        long q1 = t / anc;
        long r1 = t % anc;
        long q2 = t / ad;
        long r2 = t % ad;
        while (true) {
            p++;
            q1 = 2 * q1;
            r1 = 2 * r1;
            if (r1 >= anc) {
                q1++;
                r1 -= anc;
            }
            q2 = 2 * q2;
            r2 = 2 * r2;
            if (r2 >= ad) {
                q2++;
                r2 -= ad;
            }
            long delta = ad - r2;
            if (q1 > delta || (q1 == delta && r1 == 0)) break;
        }
        this.m = q2 + 1;
        this.s = p - 32;
        if (this.m >= (1L << 31)) {
            this.a = 1;
            this.m -= (1L << 32);
        } else {
            this.a = 0;
        }
    }
}