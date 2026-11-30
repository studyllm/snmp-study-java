package snmp.study.ch02;

/**
 * 拆开 v3 信封的四个顶层字段。noAuthNoPriv 时 msgData 仍是明文 ScopedPDU（tag 0x30）。
 */
public class DumpV3 {
    public static void main(String[] args) throws Exception {
        String text = render(Messages.v3());
        System.out.println(text);
        if (!text.equals(expected())) {
            throw new IllegalStateException("DumpV3 输出与文章不一致:\n" + text);
        }
    }

    static String render(byte[] message) {
        Ber messageBer = new Ber(message);
        Ber.Tlv top = messageBer.read();
        Ber body = new Ber(message);
        body.offset = top.valueAt;
        Ber.Tlv version = body.read();
        Ber.Tlv globalData = body.read();
        Ber.Tlv securityParameters = body.read();
        Ber.Tlv msgData = body.read();
        if (top.tag != 0x30 || body.integer(version) != 3) {
            throw new IllegalStateException("不是 SNMPv3 报文");
        }
        if (msgData.tag != 0x30) {
            throw new IllegalStateException("noAuthNoPriv 的 msgData 应为明文 ScopedPDU 0x30，实际 " + msgData.tag);
        }
        return """
                === SNMPv3 noAuthNoPriv 报文（真实生成）===
                依据 RFC 3412 §6：SNMPv3Message ::= SEQUENCE { msgVersion, msgGlobalData, msgSecurityParameters, msgData }

                报文总字节数 = %d
                完整报文 hex =
                %s

                  [顶层] tag=0x%02X (SEQUENCE), len=%d
                  字段1 msgVersion           : tag=0x%02X len=%d value=%d
                  字段2 msgGlobalData        : tag=0x%02X (SEQUENCE) len=%d
                  字段3 msgSecurityParameters: tag=0x%02X (OCTET STRING) len=%d
                                              内容(USM securityParams) hex = %s
                  字段4 msgData              : tag=0x%02X (0x30=plaintext ScopedPDU / 0x04=encrypted) len=%d""".formatted(
                message.length,
                Ber.hex(message),
                top.tag,
                top.length,
                version.tag,
                version.length,
                body.integer(version),
                globalData.tag,
                globalData.length,
                securityParameters.tag,
                securityParameters.length,
                Ber.hex(message, securityParameters.valueAt, securityParameters.length),
                msgData.tag,
                msgData.length);
    }

    private static String expected() {
        return """
                === SNMPv3 noAuthNoPriv 报文（真实生成）===
                依据 RFC 3412 §6：SNMPv3Message ::= SEQUENCE { msgVersion, msgGlobalData, msgSecurityParameters, msgData }

                报文总字节数 = 71
                完整报文 hex =
                30 45 02 01 03 30 0F 02 02 49 66 02 03 00 FF FF 04 01 04 02 01 03 04 10 30 0E 04 00 02 01 00 02 01 00 04 00 04 00 04 00 30 1D 04 0C 00 00 00 00 00 00 00 00 00 00 00 01 04 00 A0 0B 02 01 00 02 01 00 02 01 00 30 00

                  [顶层] tag=0x30 (SEQUENCE), len=69
                  字段1 msgVersion           : tag=0x02 len=1 value=3
                  字段2 msgGlobalData        : tag=0x30 (SEQUENCE) len=15
                  字段3 msgSecurityParameters: tag=0x04 (OCTET STRING) len=16
                                              内容(USM securityParams) hex = 30 0E 04 00 02 01 00 02 01 00 04 00 04 00 04 00
                  字段4 msgData              : tag=0x30 (0x30=plaintext ScopedPDU / 0x04=encrypted) len=29""";
    }
}
