package snmp.study.ch01;

import org.snmp4j.Snmp;

/**
 * 一条命令跑通：先起 mock agent，再做一次 GET，最后做三处现场核对。
 */
public class Demo {
    public static void main(String[] args) throws Exception {
        Snmp agent = MockAgent.start();
        try {
            System.out.println();
            System.out.println("=== 一次 GET：值连类型一起回来 ===");
            GetOnce.main(new String[0]);
            System.out.println();
            Verify.main(new String[0]);
        } finally {
            agent.close();
        }
    }
}
