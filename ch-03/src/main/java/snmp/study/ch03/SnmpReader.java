package snmp.study.ch03;

import org.snmp4j.CommunityTarget;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.Target;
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class SnmpReader implements AutoCloseable {
    private final DefaultUdpTransportMapping transport;
    private final Snmp snmp;

    public SnmpReader() throws IOException {
        // 一个 transport 就是一个 UDP socket；一个 Snmp 管所有 target。
        this.transport = new DefaultUdpTransportMapping();
        this.snmp = new Snmp(transport);
        // Snmp 构造器不会替你 listen。少了这一句，收包线程不存在，症状和超时一模一样。
        this.snmp.listen();
    }

    /** 建 v2c 目标：构造器默认 v1，必须显式改版本。 */
    public static CommunityTarget<UdpAddress> v2cTarget(String hostPort, String community,
                                                        long timeoutMillis, int retries) {
        CommunityTarget<UdpAddress> target =
                new CommunityTarget<>(new UdpAddress(hostPort), new OctetString(community));
        target.setVersion(SnmpConstants.version2c);
        target.setTimeout(timeoutMillis);
        target.setRetries(retries);
        return target;
    }

    /** GET：一条请求可带多个 varbind，别一个 OID 发一次。 */
    public List<VariableBinding> get(Target<UdpAddress> target, OID... oids) throws IOException {
        PDU pdu = new PDU();
        for (OID oid : oids) {
            pdu.add(new VariableBinding(oid));
        }
        PDU response = requireResponse(snmp.get(pdu, target), target, "GET");
        checkStatus(response);
        return new ArrayList<>(response.getVariableBindings());
    }

    /** GETNEXT 遍历：终止条件是三选一，缺一个就会多转一圈或死循环。 */
    public List<VariableBinding> walk(Target<UdpAddress> target, OID root) throws IOException {
        List<VariableBinding> rows = new ArrayList<>();
        OID cursor = new OID(root);
        int roundTrips = 0;
        while (true) {
            PDU pdu = new PDU();
            pdu.add(new VariableBinding(cursor));
            PDU response = requireResponse(snmp.getNext(pdu, target), target, "GETNEXT " + cursor);
            // v1 设备在表尾回 noSuchName，这是正常结束，不是故障。
            if (response.getErrorStatus() == PDU.noSuchName) {
                break;
            }
            checkStatus(response);
            VariableBinding vb = response.get(0);
            roundTrips++;
            if (vb.isException()) {
                break;
            }
            if (!vb.getOid().startsWith(root)) {
                break;
            }
            if (vb.getOid().compareTo(cursor) <= 0) {
                break;
            }
            rows.add(vb);
            cursor = vb.getOid();
            if (roundTrips > 10000) {
                throw new IOException("walk 超过 10000 步仍未结束，中止");
            }
        }
        System.out.println("  (GETNEXT 往返次数 = " + roundTrips + "，返回行数 = " + rows.size() + ")");
        return rows;
    }

    /** 第一关：先确认收到回执，再谈回执说什么。 */
    private static PDU requireResponse(ResponseEvent<UdpAddress> event,
                                       Target<UdpAddress> target, String op) throws IOException {
        if (event == null) {
            throw new IOException(op + ": 没有拿到 ResponseEvent");
        }
        if (event.getResponse() == null) {
            long budget = target.getTimeout() * (target.getRetries() + 1L);
            throw new SnmpTimeoutException(op + ": 超时，无响应（timeout=" + target.getTimeout()
                    + "ms × (retries=" + target.getRetries() + " + 1) = " + budget + "ms 预算内没等到回执）");
        }
        return event.getResponse();
    }

    /** 第二关：有回执但 errorStatus 非 0，说明设备拒绝了。 */
    private static void checkStatus(PDU response) throws IOException {
        if (response.getErrorStatus() != PDU.noError) {
            throw new IOException("设备返回 error-status=" + response.getErrorStatus()
                    + " (" + response.getErrorStatusText() + "), error-index="
                    + response.getErrorIndex());
        }
    }

    /** 给演示输出用：带类型前缀，如 "OCTET STRING:sw-lab-01"。 */
    public static String render(Variable v) {
        if (v == null) {
            return "null";
        }
        return v.getSyntaxString() + ":" + v.toString();
    }

    /** 第三关：异常值必须第一个拦下。 */
    public static String describe(VariableBinding vb) {
        if (vb.isException()) {
            return "缺失(" + vb.getVariable().getSyntaxString() + ")";
        }
        Variable v = vb.getVariable();
        if (v instanceof OctetString) {
            return v.toString();
        }
        if (v instanceof Counter64) {
            return String.valueOf(((Counter64) v).toLong());
        }
        if (v instanceof TimeTicks) {
            return String.valueOf(((TimeTicks) v).toMilliseconds());
        }
        return v.toString();
    }

    @Override
    public void close() throws IOException {
        snmp.close();
        transport.close();
    }

    /** 超时单独一个类型，调用方才能把"没回执"和"回了但拒绝"分开。 */
    public static class SnmpTimeoutException extends IOException {
        public SnmpTimeoutException(String message) {
            super(message);
        }
    }
}
