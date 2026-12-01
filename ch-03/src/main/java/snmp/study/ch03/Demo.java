package snmp.study.ch03;

import org.snmp4j.Snmp;

/**
 * 一条命令跑通：正常设备、拒绝设备，然后做第一次 GET 和单位探针。
 */
public class Demo {
    public static void main(String[] args) throws Exception {
        Snmp normal = MiniAgent.start(MiniAgent.NORMAL_PORT, false, false);
        Snmp rejecting = MiniAgent.start(MiniAgent.ERROR_PORT, true, false);
        try {
            FirstGet.main(args);
            System.out.println();
            ValueProbe.main(args);
        } finally {
            rejecting.close();
            normal.close();
        }
    }
}
