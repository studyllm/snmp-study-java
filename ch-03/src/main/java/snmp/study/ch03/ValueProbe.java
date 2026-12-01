package snmp.study.ch03;

import org.snmp4j.smi.OID;
import org.snmp4j.smi.TimeTicks;

/**
 * TimeTicks 的单位是 1/100 秒。360000 tick 是 1 小时，当成秒就是 100 小时。
 * 子树判断必须逐段比，不能用字符串前缀。
 */
public class ValueProbe {
    public static void main(String[] args) {
        long ticks = 360000L;
        TimeTicks uptime = new TimeTicks(ticks);
        long seconds = uptime.toMilliseconds() / 1000;
        long mistakenHours = ticks / 3600;
        System.out.println("=== ValueProbe：TimeTicks " + ticks + " ===");
        System.out.println("  render = " + SnmpReader.render(uptime));
        System.out.println("  describe 用的毫秒数 = " + uptime.toMilliseconds() + "（" + seconds + " 秒，1 小时）");
        System.out.println("  若把 " + ticks + " 当成秒 = " + mistakenHours + " 小时（4.2 天）");
        if (seconds != 3600 || uptime.toMilliseconds() != 3_600_000L || mistakenHours != 100) {
            throw new IllegalStateException("360000 tick 应等于 3600 秒，误当成秒则是 100 小时");
        }

        System.out.println();
        OID prefix = new OID("1.2");
        OID child = new OID("1.2.3");
        OID cousin = new OID("1.20.1");
        boolean childMatches = child.startsWith(prefix);
        boolean cousinMatches = cousin.startsWith(prefix);
        System.out.println("=== 子树判断：OID.startsWith 逐段比较 ===");
        System.out.println("  " + child + " startsWith " + prefix + " = " + childMatches);
        System.out.println("  " + cousin + " startsWith " + prefix + " = " + cousinMatches);
        if (!childMatches || cousinMatches) {
            throw new IllegalStateException("1.2.3 属于 1.2，1.20.1 不属于");
        }
    }
}
