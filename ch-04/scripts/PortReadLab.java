import org.snmp4j.CommandResponder;
import org.snmp4j.CommandResponderEvent;
import org.snmp4j.CommunityTarget;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.mp.StatusInformation;
import org.snmp4j.smi.Counter64;
import org.snmp4j.smi.Null;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.Variable;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * 本地端口认行实验。命令在 ch-04 目录执行：
 * java --class-path ./lib/snmp4j-3.13.2.jar ./scripts/PortReadLab.java serve
 * java --class-path ./lib/snmp4j-3.13.2.jar ./scripts/PortReadLab.java names
 * java --class-path ./lib/snmp4j-3.13.2.jar ./scripts/PortReadLab.java get <oid>
 */
public class PortReadLab {
    static final String READY = "127.0.0.1/11624";
    static final String COMMUNITY = "lab-read";
    static final OID IF_NAME = new OID("1.3.6.1.2.1.31.1.1.1.1");
    static final OID IF_HC_IN_OCTETS = new OID("1.3.6.1.2.1.31.1.1.1.6");

    private static final NavigableMap<OID, Variable> TABLE = new TreeMap<>();
    private static final OID[] COLUMNS = {IF_NAME, IF_HC_IN_OCTETS};

    static {
        put(IF_NAME, 24, new OctetString("Gi1/0/7"));
        put(IF_NAME, 117, new OctetString("Gi1/0/24"));
        put(IF_HC_IN_OCTETS, 24, new Counter64(7400));
        put(IF_HC_IN_OCTETS, 117, new Counter64(123456789));
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            usage();
            return;
        }
        switch (args[0]) {
            case "serve" -> serve();
            case "names" -> names();
            case "get" -> {
                if (args.length != 2) {
                    usage();
                    return;
                }
                get(args[1]);
            }
            default -> usage();
        }
    }

    private static void serve() throws Exception {
        byte[] expected = COMMUNITY.getBytes(StandardCharsets.UTF_8);
        Snmp agent = new Snmp(new DefaultUdpTransportMapping(new UdpAddress("0.0.0.0/11624")));
        agent.addCommandResponder(new CommandResponder() {
            @Override
            public <A extends org.snmp4j.smi.Address> void processPdu(CommandResponderEvent<A> event) {
                PDU request = event.getPDU();
                if (request == null || !Arrays.equals(expected, event.getSecurityName())) {
                    return;
                }
                PDU response = answer(request);
                event.setPDU(response);
                try {
                    event.getMessageDispatcher().returnResponsePdu(
                            event.getMessageProcessingModel(),
                            event.getSecurityModel(),
                            event.getSecurityName(),
                            event.getSecurityLevel(),
                            response,
                            event.getMaxSizeResponsePDU(),
                            event.getStateReference(),
                            new StatusInformation());
                    event.setProcessed(true);
                } catch (Exception e) {
                    System.out.println("回包失败: " + e);
                }
            }
        });
        agent.listen();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                agent.close();
            } catch (IOException ignored) {
                // 进程退出时关闭套接字即可
            }
        }));
        System.out.println("READY " + READY);
        Thread.currentThread().join();
    }

    private static void names() throws Exception {
        walk(IF_NAME);
    }

    private static void get(String oidText) throws Exception {
        query(new PDU(), new OID(oidText), false);
    }

    private static void walk(OID root) throws Exception {
        OID cursor = new OID(root);
        while (true) {
            VariableBinding vb = query(new PDU(), cursor, true);
            if (vb == null) {
                return;
            }
            if (vb.isException() || !vb.getOid().startsWith(root) || vb.getOid().compareTo(cursor) <= 0) {
                return;
            }
            printValue(vb);
            cursor = vb.getOid();
        }
    }

    /** @return 回执里的第一格；没有回执时已打印 No response，返回 null */
    private static VariableBinding query(PDU pdu, OID oid, boolean next) throws Exception {
        String targetText = System.getenv("SNMP_LAB_TARGET");
        String community = System.getenv("SNMP_LAB_COMMUNITY");
        if (targetText == null || targetText.isBlank() || community == null || community.isBlank()) {
            System.out.println("请设置 SNMP_LAB_TARGET 与 SNMP_LAB_COMMUNITY");
            System.exit(2);
        }
        pdu.add(new VariableBinding(oid));
        try (DefaultUdpTransportMapping transport = new DefaultUdpTransportMapping();
             Snmp snmp = new Snmp(transport)) {
            snmp.listen();
            CommunityTarget<UdpAddress> target = new CommunityTarget<>(
                    new UdpAddress(targetText), new OctetString(community));
            target.setVersion(SnmpConstants.version2c);
            target.setTimeout(1500);
            target.setRetries(0);
            ResponseEvent<UdpAddress> event = next ? snmp.getNext(pdu, target) : snmp.get(pdu, target);
            if (event == null || event.getResponse() == null) {
                System.out.println("No response");
                return null;
            }
            PDU response = event.getResponse();
            if (response.getErrorStatus() != PDU.noError) {
                System.out.println("error-status=" + response.getErrorStatus()
                        + " (" + response.getErrorStatusText() + "), error-index="
                        + response.getErrorIndex());
                return null;
            }
            VariableBinding vb = response.get(0);
            if (!next) {
                printValue(vb);
            }
            return vb;
        }
    }

    private static void printValue(VariableBinding vb) {
        Variable value = vb.getVariable();
        if (value.isException()) {
            System.out.println(vb.getOid() + " = " + value);
            return;
        }
        System.out.println(vb.getOid() + " = " + value.getSyntaxString() + ": " + value);
    }

    private static PDU answer(PDU request) {
        PDU response = new PDU();
        response.setType(PDU.RESPONSE);
        response.setRequestID(request.getRequestID());
        response.setErrorStatus(PDU.noError);
        response.setErrorIndex(0);
        boolean next = request.getType() == PDU.GETNEXT || request.getType() == PDU.GETBULK;
        for (VariableBinding vb : request.getVariableBindings()) {
            if (next) {
                Map.Entry<OID, Variable> successor = TABLE.higherEntry(vb.getOid());
                if (successor == null) {
                    response.add(new VariableBinding(vb.getOid(), Null.endOfMibView));
                } else {
                    response.add(new VariableBinding(successor.getKey(), successor.getValue()));
                }
            } else {
                Variable value = TABLE.get(vb.getOid());
                if (value != null) {
                    response.add(new VariableBinding(vb.getOid(), value));
                } else if (implementedColumn(vb.getOid())) {
                    response.add(new VariableBinding(vb.getOid(), Null.noSuchInstance));
                } else {
                    response.add(new VariableBinding(vb.getOid(), Null.noSuchObject));
                }
            }
        }
        return response;
    }

    private static boolean implementedColumn(OID oid) {
        for (OID column : COLUMNS) {
            if (oid.startsWith(column)) {
                return true;
            }
        }
        return false;
    }

    private static void put(OID column, int ifIndex, Variable value) {
        OID instance = new OID(column);
        instance.append(ifIndex);
        TABLE.put(instance, value);
    }

    private static void usage() {
        System.out.println("用法: PortReadLab.java serve | names | get <oid>");
    }
}
