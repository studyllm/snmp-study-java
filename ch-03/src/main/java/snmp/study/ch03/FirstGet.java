package snmp.study.ch03;

import org.snmp4j.CommunityTarget;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.VariableBinding;

import java.util.List;

/**
 * 一次 GET 三个标量、缺失、walk、超时、拒绝。输出对齐文章第 3.3 节。
 */
public class FirstGet {
    private static final String COMMUNITY = "public";

    public static void main(String[] args) throws Exception {
        try (SnmpReader reader = new SnmpReader()) {
            CommunityTarget<UdpAddress> target = SnmpReader.v2cTarget(
                    "127.0.0.1/" + MiniAgent.NORMAL_PORT, COMMUNITY, 2000, 1);
            stepGetThree(reader, target);
            System.out.println();
            stepMissing(reader, target);
            System.out.println();
            stepWalk(reader, target);
            System.out.println();
            stepTimeout(reader);
            System.out.println();
            stepRejected(reader);
        }
    }

    private static void stepGetThree(SnmpReader reader, CommunityTarget<UdpAddress> target) throws Exception {
        System.out.println("=== 步骤 1：一次 GET 取三个标量 ===");
        List<VariableBinding> values = reader.get(target,
                new OID("1.3.6.1.2.1.1.1.0"),
                new OID("1.3.6.1.2.1.1.3.0"),
                new OID("1.3.6.1.2.1.1.5.0"));
        for (VariableBinding vb : values) {
            System.out.println("  " + vb.getOid() + " = " + SnmpReader.render(vb.getVariable()));
        }
        System.out.println("  返回条数 = " + values.size() + "（一条请求带三个 varbind，一次往返）");
        if (values.size() != 3) {
            throw new IllegalStateException("应一次取回 3 个标量");
        }
        expect(values.get(0), "1.3.6.1.2.1.1.1.0", "OCTET STRING:Mock Switch 24PT, SNMP4J core responder");
        expect(values.get(1), "1.3.6.1.2.1.1.3.0", "TimeTicks:3:25:45.67");
        expect(values.get(2), "1.3.6.1.2.1.1.5.0", "OCTET STRING:sw-lab-01");
        if (!"sw-lab-01".equals(SnmpReader.describe(values.get(2)))) {
            throw new IllegalStateException("describe 应去掉类型前缀");
        }
    }

    private static void stepMissing(SnmpReader reader, CommunityTarget<UdpAddress> target) throws Exception {
        System.out.println("=== 步骤 2：GET 一个不存在的 OID，看值位 ===");
        List<VariableBinding> values = reader.get(target, new OID("1.3.6.1.2.1.1.99.0"));
        VariableBinding vb = values.get(0);
        System.out.println("  " + vb.getOid() + " = " + SnmpReader.render(vb.getVariable()));
        System.out.println("  isException() = " + vb.isException() + "，error-status 仍是 0（缺失写在 value 位，不是错误码）");
        if (!vb.isException()) {
            throw new IllegalStateException("不存在的 OID 应落在 value 位，而不是 error-status");
        }
        if (!"缺失(NoSuchObject)".equals(SnmpReader.describe(vb))) {
            throw new IllegalStateException("第三关应标成缺失，实际 " + SnmpReader.describe(vb));
        }
    }

    private static void stepWalk(SnmpReader reader, CommunityTarget<UdpAddress> target) throws Exception {
        System.out.println("=== 步骤 3：GETNEXT 走一列 ifDescr ===");
        List<VariableBinding> rows = reader.walk(target, new OID("1.3.6.1.2.1.2.2.1.2"));
        for (VariableBinding vb : rows) {
            System.out.println("  " + vb.getOid() + " = " + SnmpReader.render(vb.getVariable()));
        }
        if (rows.size() != 3) {
            throw new IllegalStateException("ifDescr 应走完 3 行，实际 " + rows.size());
        }
        expect(rows.get(0), "1.3.6.1.2.1.2.2.1.2.1", "OCTET STRING:GigabitEthernet0/0/1");
        expect(rows.get(1), "1.3.6.1.2.1.2.2.1.2.2", "OCTET STRING:GigabitEthernet0/0/2");
        expect(rows.get(2), "1.3.6.1.2.1.2.2.1.2.3", "OCTET STRING:GigabitEthernet0/0/3");
    }

    private static void stepTimeout(SnmpReader reader) throws Exception {
        System.out.println("=== 步骤 4：对着没人监听的端口发 GET，看超时 ===");
        CommunityTarget<UdpAddress> closed = SnmpReader.v2cTarget(
                "127.0.0.1/" + MiniAgent.CLOSED_PORT, COMMUNITY, 300, 0);
        try {
            reader.get(closed, new OID("1.3.6.1.2.1.1.5.0"));
            throw new IllegalStateException("没人监听时不该拿到值");
        } catch (SnmpReader.SnmpTimeoutException e) {
            System.out.println("  捕获 SnmpTimeoutException");
            System.out.println("  " + e.getMessage());
        }
    }

    private static void stepRejected(SnmpReader reader) throws Exception {
        System.out.println("=== 步骤 5：设备回了包但拒绝服务 ===");
        CommunityTarget<UdpAddress> rejected = SnmpReader.v2cTarget(
                "127.0.0.1/" + MiniAgent.ERROR_PORT, COMMUNITY, 2000, 1);
        try {
            reader.get(rejected, new OID("1.3.6.1.2.1.1.5.0"));
            throw new IllegalStateException("拒绝应答不该被当成成功");
        } catch (SnmpReader.SnmpTimeoutException e) {
            throw e;
        } catch (java.io.IOException e) {
            System.out.println("  " + e.getMessage());
            if (!"设备返回 error-status=2 (No such name), error-index=1".equals(e.getMessage())) {
                throw new IllegalStateException("拒绝回执不符: " + e.getMessage());
            }
        }
    }

    private static void expect(VariableBinding vb, String oid, String rendered) {
        if (!oid.equals(vb.getOid().toString()) || !rendered.equals(SnmpReader.render(vb.getVariable()))) {
            throw new IllegalStateException("期望 " + oid + " = " + rendered
                    + "，实际 " + vb.getOid() + " = " + SnmpReader.render(vb.getVariable()));
        }
    }
}
