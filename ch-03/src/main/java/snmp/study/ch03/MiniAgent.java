package snmp.study.ch03;

import org.snmp4j.CommandResponder;
import org.snmp4j.CommandResponderEvent;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.mp.StatusInformation;
import org.snmp4j.smi.Null;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.TimeTicks;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.Variable;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.io.IOException;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * 本地 mock。正常口回答标量和 ifDescr；--error 一律回 noSuchName；--silent 收包不回。
 */
public class MiniAgent {
    public static final int NORMAL_PORT = 1161;
    public static final int CLOSED_PORT = 1162;
    public static final int ERROR_PORT = 1163;
    public static final int SILENT_PORT = 1164;

    private static final NavigableMap<OID, Variable> TABLE = new TreeMap<>();

    static {
        TABLE.put(new OID("1.3.6.1.2.1.1.1.0"),
                new OctetString("Mock Switch 24PT, SNMP4J core responder"));
        TABLE.put(new OID("1.3.6.1.2.1.1.3.0"), new TimeTicks(1234567));
        TABLE.put(new OID("1.3.6.1.2.1.1.5.0"), new OctetString("sw-lab-01"));
        TABLE.put(new OID("1.3.6.1.2.1.2.2.1.2.1"), new OctetString("GigabitEthernet0/0/1"));
        TABLE.put(new OID("1.3.6.1.2.1.2.2.1.2.2"), new OctetString("GigabitEthernet0/0/2"));
        TABLE.put(new OID("1.3.6.1.2.1.2.2.1.2.3"), new OctetString("GigabitEthernet0/0/3"));
    }

    public static void main(String[] args) throws Exception {
        int port = NORMAL_PORT;
        boolean error = false;
        boolean silent = false;
        for (String arg : args) {
            if (arg.startsWith("--port=")) {
                port = Integer.parseInt(arg.substring("--port=".length()));
            } else if (arg.equals("--error")) {
                error = true;
            } else if (arg.equals("--silent")) {
                silent = true;
            } else {
                throw new IllegalArgumentException("未知参数: " + arg);
            }
        }
        Snmp agent = start(port, error, silent);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                agent.close();
            } catch (IOException ignored) {
                // 进程退出时关闭套接字即可
            }
        }));
        String mode = silent ? "silent" : (error ? "error" : "normal");
        System.out.println("mini agent 已启动，UDP " + port + "，模式 " + mode);
        Thread.currentThread().join();
    }

    public static Snmp start(int port, boolean error, boolean silent) throws IOException {
        Snmp agent = new Snmp(new DefaultUdpTransportMapping(new UdpAddress("0.0.0.0/" + port)));
        agent.addCommandResponder(new CommandResponder() {
            @Override
            public <A extends org.snmp4j.smi.Address> void processPdu(CommandResponderEvent<A> event) {
                if (silent || event.getPDU() == null) {
                    return;
                }
                PDU response = answer(event.getPDU(), error);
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
        return agent;
    }

    private static PDU answer(PDU request, boolean error) {
        PDU response = new PDU();
        response.setType(PDU.RESPONSE);
        response.setRequestID(request.getRequestID());
        if (error) {
            response.setErrorStatus(PDU.noSuchName);
            response.setErrorIndex(1);
            for (VariableBinding vb : request.getVariableBindings()) {
                response.add(vb);
            }
            return response;
        }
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
                if (value == null) {
                    response.add(new VariableBinding(vb.getOid(), Null.noSuchObject));
                } else {
                    response.add(new VariableBinding(vb.getOid(), value));
                }
            }
        }
        return response;
    }
}
