package snmp.study.ch01;

import org.snmp4j.CommunityTarget;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.smi.Counter64;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.TimeTicks;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.Variable;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.net.InetAddress;

/**
 * 一次 GET 三个值：设备名、运行时长、3 号口出向字节数。
 */
public class GetOnce {
    public static void main(String[] args) throws Exception {
        Snmp snmp = new Snmp(new DefaultUdpTransportMapping());
        snmp.listen(); // 不调用它，响应没人收，表现是超时
        try {
            PDU response = getOnce(snmp);
            print(response);
            check(response);
        } finally {
            snmp.close();
        }
    }

    static PDU getOnce(Snmp snmp) throws Exception {
        // CommunityTarget 构造后默认是 v1，必须显式设成 v2c
        CommunityTarget<UdpAddress> target = new CommunityTarget<>(
                new UdpAddress(InetAddress.getByName("127.0.0.1"), MockAgent.PORT),
                new OctetString("public"));
        target.setVersion(SnmpConstants.version2c);
        target.setTimeout(2000);
        target.setRetries(1);

        PDU pdu = new PDU();
        pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.5.0")));
        pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.3.0")));
        pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.31.1.1.1.10.3")));

        ResponseEvent<UdpAddress> event = snmp.send(pdu, target);
        if (event.getResponse() == null) {
            throw new IllegalStateException("超时/无响应: " + event.getError());
        }
        return event.getResponse();
    }

    static void print(PDU response) {
        for (VariableBinding vb : response.getVariableBindings()) {
            Variable v = vb.getVariable();
            System.out.printf("%-26s = %-18s [类型 %s / syntax=%d / %s]%n",
                    vb.getOid(), vb.toValueString(),
                    v.getClass().getSimpleName(), v.getSyntax(), v.getSyntaxString());
        }
    }

    static void check(PDU response) {
        if (response.getErrorStatus() != PDU.noError) {
            throw new IllegalStateException("error-status 应为 0，实际 " + response.getErrorStatus());
        }
        if (response.getVariableBindings().size() != 3) {
            throw new IllegalStateException("应返回 3 个 VarBind，实际 " + response.size());
        }
        VariableBinding name = response.get(0);
        VariableBinding uptime = response.get(1);
        VariableBinding octets = response.get(2);

        expectOid(name, "1.3.6.1.2.1.1.5.0");
        if (!(name.getVariable() instanceof OctetString) || name.getVariable().getSyntax() != 4) {
            throw new IllegalStateException("sysName 应为 OCTET STRING / syntax=4");
        }
        if (!"Core-Switch-01".equals(name.toValueString())) {
            throw new IllegalStateException("sysName 值不符: " + name.toValueString());
        }

        expectOid(uptime, "1.3.6.1.2.1.1.3.0");
        if (!(uptime.getVariable() instanceof TimeTicks) || uptime.getVariable().getSyntax() != 67) {
            throw new IllegalStateException("sysUpTime 应为 TimeTicks / syntax=67");
        }
        if (!"3:25:45.67".equals(uptime.toValueString())) {
            throw new IllegalStateException("sysUpTime 渲染不符: " + uptime.toValueString());
        }

        expectOid(octets, "1.3.6.1.2.1.31.1.1.1.10.3");
        if (!(octets.getVariable() instanceof Counter64) || octets.getVariable().getSyntax() != 70) {
            throw new IllegalStateException("ifHCOutOctets 应为 Counter64 / syntax=70");
        }
        if (((Counter64) octets.getVariable()).getValue() != MockAgent.SAME) {
            throw new IllegalStateException("ifHCOutOctets 值不符: " + octets.toValueString());
        }
    }

    private static void expectOid(VariableBinding vb, String oid) {
        if (!oid.equals(vb.getOid().toString())) {
            throw new IllegalStateException("OID 不符，期望 " + oid + "，实际 " + vb.getOid());
        }
    }
}
