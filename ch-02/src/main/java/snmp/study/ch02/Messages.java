package snmp.study.ch02;

import org.snmp4j.PDU;
import org.snmp4j.ScopedPDU;
import org.snmp4j.TransportStateReference;
import org.snmp4j.UserTarget;
import org.snmp4j.asn1.BEROutputStream;
import org.snmp4j.mp.MPv1;
import org.snmp4j.mp.MPv2c;
import org.snmp4j.mp.MPv3;
import org.snmp4j.mp.PduHandle;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.security.SecurityLevel;
import org.snmp4j.security.SecurityModel;
import org.snmp4j.security.SecurityModels;
import org.snmp4j.security.SecurityProtocols;
import org.snmp4j.security.USM;
import org.snmp4j.smi.Integer32;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * 用 SNMP4J 3.13.2 生成文章里那三条真实报文。
 * v1 / v2c 是同一条 GET sysUpTime.0；v3 在还不知道权威引擎时，库会先编出发现报文。
 */
final class Messages {
    static final String SYS_UP_TIME = "1.3.6.1.2.1.1.3.0";
    static final int REQUEST_ID = 123456789;
    /** 文章实测报文里的 msgID，固定后整包才能逐字节对齐。 */
    static final int V3_MSG_ID = 0x4966;
    /** 文章实测 ScopedPDU 里的 contextEngineID。 */
    static final byte[] V3_CONTEXT_ENGINE_ID = {
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1
    };

    private Messages() {
    }

    static byte[] v1() throws IOException {
        return community(SnmpConstants.version1);
    }

    static byte[] v2c() throws IOException {
        return community(SnmpConstants.version2c);
    }

    static byte[] v3() throws IOException {
        byte[] engineId = V3_CONTEXT_ENGINE_ID.clone();
        MPv3 mpv3 = new MPv3(engineId);
        USM usm = new USM(SecurityProtocols.getInstance(), new OctetString(engineId), 0);
        mpv3.setSecurityModels(SecurityModels.getCollection(new SecurityModel[]{usm}));
        mpv3.setCurrentMsgID(V3_MSG_ID);

        ScopedPDU pdu = new ScopedPDU();
        pdu.setType(PDU.GET);
        pdu.setRequestID(new Integer32(0));
        pdu.setContextEngineID(new OctetString(engineId));
        pdu.add(new VariableBinding(new OID(SYS_UP_TIME)));

        UdpAddress address = new UdpAddress("127.0.0.1/161");
        UserTarget<UdpAddress> target = new UserTarget<>();
        target.setAddress(address);
        target.setVersion(SnmpConstants.version3);
        target.setSecurityModel(SecurityModel.SECURITY_MODEL_USM);
        target.setSecurityLevel(SecurityLevel.NOAUTH_NOPRIV);
        target.setSecurityName(new OctetString());

        DefaultUdpTransportMapping transport = new DefaultUdpTransportMapping();
        try {
            TransportStateReference state = new TransportStateReference(
                    transport,
                    address,
                    new OctetString(),
                    SecurityLevel.noAuthNoPriv,
                    SecurityLevel.undefined,
                    false,
                    null,
                    target);
            BEROutputStream out = new BEROutputStream();
            // 权威引擎未知，USM 会把这条确认式 PDU 编成发现报文：VarBind 被清空，contextEngineID 保留。
            int status = mpv3.prepareOutgoingMessage(
                    address,
                    65535,
                    SnmpConstants.version3,
                    SecurityModel.SECURITY_MODEL_USM,
                    new byte[0],
                    SecurityLevel.NOAUTH_NOPRIV,
                    pdu,
                    true,
                    new PduHandle(0),
                    out,
                    state);
            if (status != SnmpConstants.SNMP_MP_OK) {
                throw new IOException("v3 prepareOutgoingMessage status=" + status);
            }
            return toBytes(out);
        } finally {
            transport.close();
        }
    }

    private static byte[] community(int version) throws IOException {
        PDU pdu = new PDU();
        pdu.setType(PDU.GET);
        pdu.setRequestID(new Integer32(REQUEST_ID));
        pdu.add(new VariableBinding(new OID(SYS_UP_TIME)));

        int securityModel = version == SnmpConstants.version1
                ? SecurityModel.SECURITY_MODEL_SNMPv1
                : SecurityModel.SECURITY_MODEL_SNMPv2c;
        var mp = version == SnmpConstants.version1 ? new MPv1() : new MPv2c();
        BEROutputStream out = new BEROutputStream();
        int status = mp.prepareOutgoingMessage(
                new UdpAddress("127.0.0.1/161"),
                65535,
                version,
                securityModel,
                new OctetString("public").getValue(),
                SecurityLevel.NOAUTH_NOPRIV,
                pdu,
                true,
                new PduHandle(REQUEST_ID),
                out,
                null);
        if (status != SnmpConstants.SNMP_MP_OK) {
            throw new IOException("prepareOutgoingMessage status=" + status);
        }
        return toBytes(out);
    }

    private static byte[] toBytes(BEROutputStream out) {
        ByteBuffer buf = out.getBuffer();
        byte[] data = new byte[buf.position()];
        System.arraycopy(buf.array(), 0, data, 0, data.length);
        return data;
    }
}
