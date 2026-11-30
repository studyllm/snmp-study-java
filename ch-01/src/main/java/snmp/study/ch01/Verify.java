package snmp.study.ch01;

import org.snmp4j.CommunityTarget;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.smi.Counter64;
import org.snmp4j.smi.Null;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.Variable;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.net.InetAddress;

/**
 * 文中三个现场核对：不 listen 会超时、不存在的实例不是 0、PDU 常量是负数。
 * 额外问一次包计数器，确认它和字节计数器是同一个数。
 */
public class Verify {
    public static void main(String[] args) throws Exception {
        printPduConstants();
        checkMissingInstance();
        checkSameNumberDifferentMeaning();
        checkTimeoutWithoutListen();
        System.out.println("三处现场核对通过。");
    }

    static void printPduConstants() {
        System.out.println("--- PDU 常量（BER 标签在 Java 里是有符号 byte）---");
        System.out.printf("GET=%d  GETNEXT=%d  GETBULK=%d  SET=%d%n",
                PDU.GET, PDU.GETNEXT, PDU.GETBULK, PDU.SET);
        expect("GET", -96, PDU.GET);
        expect("GETNEXT", -95, PDU.GETNEXT);
        expect("GETBULK", -91, PDU.GETBULK);
        expect("SET", -93, PDU.SET);
    }

    static void checkMissingInstance() throws Exception {
        System.out.println("--- 问一个不存在的实例 1.3.6.1.2.1.1.5.99 ---");
        try (Snmp snmp = listen()) {
            PDU pdu = new PDU();
            pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.5.99")));
            PDU response = send(snmp, pdu, 2000, 1);
            VariableBinding vb = response.get(0);
            Variable value = vb.getVariable();
            System.out.printf("error-status=%d (%s)  value=%s  [类型 %s / syntax=%d / %s]%n",
                    response.getErrorStatus(), response.getErrorStatusText(),
                    vb.toValueString(), value.getClass().getSimpleName(),
                    value.getSyntax(), value.getSyntaxString());
            if (response.getErrorStatus() != PDU.noError) {
                throw new IllegalStateException("实例不存在时 error-status 仍应为 0");
            }
            if (!(value instanceof Null) || value.getSyntax() != 129) {
                throw new IllegalStateException("应为 noSuchInstance / Null / syntax=129，实际 " + value);
            }
            if (value.equals(Null.instance) || "0".equals(vb.toValueString())) {
                throw new IllegalStateException("noSuchInstance 不能当成 0 或空值");
            }
        }
    }

    static void checkSameNumberDifferentMeaning() throws Exception {
        System.out.println("--- 同一个数：出向字节 vs 入向包 ---");
        try (Snmp snmp = listen()) {
            PDU pdu = new PDU();
            pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.31.1.1.1.10.3")));
            pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.31.1.1.1.7.3")));
            PDU response = send(snmp, pdu, 2000, 1);
            VariableBinding octets = response.get(0);
            VariableBinding packets = response.get(1);
            System.out.printf("ifHCOutOctets.3    = %s [%s]%n", octets.toValueString(), octets.getVariable().getSyntaxString());
            System.out.printf("ifHCInUcastPkts.3  = %s [%s]%n", packets.toValueString(), packets.getVariable().getSyntaxString());
            long octetValue = ((Counter64) octets.getVariable()).getValue();
            long packetValue = ((Counter64) packets.getVariable()).getValue();
            if (octetValue != MockAgent.SAME || packetValue != MockAgent.SAME) {
                throw new IllegalStateException("两个计数器都应返回 " + MockAgent.SAME);
            }
            System.out.println("报文合法、error-status=0，但协议没有告诉你哪个是字节、哪个是包。");
        }
    }

    static void checkTimeoutWithoutListen() throws Exception {
        System.out.println("--- 不调用 snmp.listen() ---");
        Snmp snmp = new Snmp(new DefaultUdpTransportMapping());
        try {
            PDU pdu = new PDU();
            pdu.add(new VariableBinding(new OID("1.3.6.1.2.1.1.5.0")));
            CommunityTarget<UdpAddress> target = target(800, 0);
            ResponseEvent<UdpAddress> event = snmp.send(pdu, target);
            // 请求发得出去，但没人收响应：getResponse() 为 null，通常也不抛异常
            System.out.println("超时/无响应: " + event.getError());
            if (event.getResponse() != null) {
                throw new IllegalStateException("未 listen 却收到了响应");
            }
        } finally {
            snmp.close();
        }
    }

    private static Snmp listen() throws Exception {
        Snmp snmp = new Snmp(new DefaultUdpTransportMapping());
        snmp.listen();
        return snmp;
    }

    private static PDU send(Snmp snmp, PDU pdu, long timeoutMs, int retries) throws Exception {
        ResponseEvent<UdpAddress> event = snmp.send(pdu, target(timeoutMs, retries));
        if (event.getResponse() == null) {
            throw new IllegalStateException("超时/无响应: " + event.getError());
        }
        return event.getResponse();
    }

    private static CommunityTarget<UdpAddress> target(long timeoutMs, int retries) throws Exception {
        CommunityTarget<UdpAddress> target = new CommunityTarget<>(
                new UdpAddress(InetAddress.getByName("127.0.0.1"), MockAgent.PORT),
                new OctetString("public"));
        target.setVersion(SnmpConstants.version2c);
        target.setTimeout(timeoutMs);
        target.setRetries(retries);
        return target;
    }

    private static void expect(String name, int expected, int actual) {
        if (expected != actual) {
            throw new IllegalStateException(name + " 应为 " + expected + "，实际 " + actual);
        }
    }
}
