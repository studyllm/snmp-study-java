package snmp.study.ch01;

import org.snmp4j.CommandResponder;
import org.snmp4j.CommandResponderEvent;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.mp.StatusInformation;
import org.snmp4j.smi.Counter64;
import org.snmp4j.smi.Null;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.TimeTicks;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.io.IOException;

/**
 * 本地 mock agent。不需要真交换机，只回答文中那几个 OID。
 */
public class MockAgent {
    static final int PORT = 16100;
    /** 字节计数器和包计数器故意返回同一个数，用来说明协议不带单位。 */
    static final long SAME = 1234567890123L;

    public static void main(String[] args) throws Exception {
        Snmp agent = start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                agent.close();
            } catch (IOException ignored) {
                // 进程退出时关闭套接字即可
            }
        }));
        Thread.currentThread().join();
    }

    public static Snmp start() throws IOException {
        // 绑定写成 "0.0.0.0/端口"。写成 new UdpAddress(16100) 时，
        // 多网卡环境可能绑到主 IP 并抛 BindException。
        Snmp agentSnmp = new Snmp(new DefaultUdpTransportMapping(
                new UdpAddress("0.0.0.0/" + PORT)));
        agentSnmp.addCommandResponder(new CommandResponder() {
            @Override
            public <A extends org.snmp4j.smi.Address> void processPdu(CommandResponderEvent<A> ev) {
                PDU req = ev.getPDU();
                if (req == null) {
                    return;
                }
                PDU resp = new PDU();
                resp.setType(PDU.RESPONSE);
                resp.setRequestID(req.getRequestID());
                resp.setErrorStatus(PDU.noError);
                resp.setErrorIndex(0);
                for (VariableBinding vb : req.getVariableBindings()) {
                    String oid = vb.getOid().toString();
                    if (oid.equals("1.3.6.1.2.1.1.5.0")) {
                        resp.add(new VariableBinding(vb.getOid(), new OctetString("Core-Switch-01")));
                    } else if (oid.equals("1.3.6.1.2.1.1.3.0")) {
                        resp.add(new VariableBinding(vb.getOid(), new TimeTicks(1234567L)));
                    } else if (oid.equals("1.3.6.1.2.1.31.1.1.1.10.3")) {
                        resp.add(new VariableBinding(vb.getOid(), new Counter64(SAME)));
                    } else if (oid.equals("1.3.6.1.2.1.31.1.1.1.7.3")) {
                        resp.add(new VariableBinding(vb.getOid(), new Counter64(SAME)));
                    } else {
                        // 对象类型存在但实例不存在 → noSuchInstance，error-status 仍是 noError
                        resp.add(new VariableBinding(vb.getOid(), Null.noSuchInstance));
                    }
                }
                // 只 setPDU() 不会自动回包，必须显式 returnResponsePdu
                ev.setPDU(resp);
                try {
                    ev.getMessageDispatcher().returnResponsePdu(
                            ev.getMessageProcessingModel(),
                            ev.getSecurityModel(),
                            ev.getSecurityName(),
                            ev.getSecurityLevel(),
                            resp,
                            ev.getMaxSizeResponsePDU(),
                            ev.getStateReference(),
                            new StatusInformation());
                    ev.setProcessed(true);
                } catch (Exception e) {
                    System.out.println("回包失败: " + e);
                }
            }
        });
        agentSnmp.listen();
        System.out.println("mock agent 已启动，监听 UDP " + PORT);
        return agentSnmp;
    }
}
