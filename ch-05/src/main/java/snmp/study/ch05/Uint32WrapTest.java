package snmp.study.ch05;

public class Uint32WrapTest {
    private static final long MOD = 1L << 32;

    public static void main(String[] args) {
        // 用例1：正常增长，无回绕
        long prev1 = 1000;
        long curr1 = 5000;

        // 用例2：uint32 正常回绕（计数器满了滚动）
        long prev2 = 4294967290L;
        long curr2 = 5;

        // 用例3：设备重启，计数器清零，不是正常回绕！
        long prev3 = 10000;
        long curr3 = 0;

        runCase("【用例1】正常增长，无回绕", prev1, curr1);
        runCase("【用例2】正常回绕（计数器滚动）", prev2, curr2);
        runCase("【用例3】设备重启清零（危险！不能直接取结果）", prev3, curr3);
    }

    private static void runCase(String title, long prev, long curr) {
        System.out.println("\n===== " + title + " =====");
        long naive = curr - prev;
        long wrapSafe = (curr - prev + MOD) % MOD;
        System.out.printf("prev=%d, curr=%d%n", prev, curr);
        System.out.printf("天真减法：%d%n", naive);
        System.out.printf("模运算结果：%d%n", wrapSafe);
    }
}

