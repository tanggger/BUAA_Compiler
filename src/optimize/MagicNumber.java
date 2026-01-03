package optimize;

/**
 * 除法优化：Magic Number (魔数) 算法
 * 核心目的：将高开销的除法指令 (div) 替换为低开销的乘法 (mul) 和位移 (sra) 指令。
 * 适用场景：除数为编译期常量的整数除法。
 */
public class MagicNumber {
    public long m; // 魔数 (Multiplier)
    public int s; // 位移量 (Shift amount)
    public int a; // 修正标志 (Add indicator, 用于处理某些魔数溢出 31 位的情况)

    /**
     * 构造函数：根据除数 d 计算对应的魔数、位移和修正位。
     * 实现依据：参考经典论文 "Division by Invariant Integers using Multiplication" (Granlund &
     * Montgomery)。
     * 
     * @param d 除数 (divisor)
     */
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
            if (q1 > delta || (q1 == delta && r1 == 0)) {
                break;
            }
        }
        this.m = q2 + 1;
        this.s = p - 32;
        // 如果魔数超过了 31 位有符号数的范围，需要设置 a=1 并在 MIPS 生成时进行额外的加法修正
        if (this.m >= (1L << 31)) {
            this.a = 1;
            this.m -= (1L << 32);
        } else {
            this.a = 0;
        }
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：常数除法优化 (Magic Number) 实现原理与流程
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 整数除法转换。对于常数除数 d，可以找到对应的乘数 m 和位移量 s，使得 n / d
 * 近似等价于 (n * m) >> s。这样做是因为位移和乘法在 CPU 上的时钟周期远小于除法指令。
 *
 * 【实现流程】：
 * 1. 查找魔数：
 * - 核心是一个迭代搜索过程。通过不断增大精度 p，计算对应的商 q1, q2 和余数 r1, r2。
 * - 当满足特定的误差区间条件时（即搜索到的乘数精度足以支撑在该除数下的正确取整），停止迭代。
 *
 * 2. 导出参数：
 * - m (Magic Multiplier)：用于乘法指令的操作数。
 * - s (Post-shift)：乘法结果之后需要进行的位移量。
 * - a (Add indicator)：如果计算出的魔数 m 过大（超过 2^31-1），直接乘会溢出，此时
 * a=1，提示生成端在乘法后执行一次加法补偿再位移。
 *
 * 3. MIPS 生成协作：
 * - 后端在遇到 `DIV n, const` 时，调用此类获取参数。
 * - 生成 `mult`, `mfhi` (获取高 32 位，相当于右移 32 位)，再辅以必要的 `addu`
 * 和 `sra` 来完成最终的商计算。
 *
 * 4. 注意事项：
 * - 本类仅负责计算参数，对于除数为 1, -1, 2 的幂次等特殊情况，通常在后端直接使用
 * 移位操作处理，不经过复杂的魔数计算。
 * -----------------------------------------------------------------------------
 * -------------
 */
