package snmp.study.ch02;

/**
 * 拆开 v1 / v2c 信封：同一条 GET，只有 version 那一个字节不同。
 */
public class DumpMsg {
    public static void main(String[] args) throws Exception {
        String text = render(Messages.v1(), Messages.v2c());
        System.out.println(text);
        if (!text.equals(expected())) {
            throw new IllegalStateException("DumpMsg 输出与文章不一致:\n" + text);
        }
    }

    static String render(byte[] v1, byte[] v2c) {
        return """
                SNMP4J 版本实测：v1 与 v2c 报文字段布局
                依据 RFC 1157 §4 / RFC 1901 §3：Message = SEQUENCE { version INTEGER, community OCTET STRING, data ANY }

                %s

                %s""".formatted(section("SNMPv1", v1), section("SNMPv2c", v2c));
    }

    private static String section(String versionName, byte[] message) {
        Ber messageBer = new Ber(message);
        Ber.Tlv top = messageBer.read();
        Ber body = new Ber(message);
        body.offset = top.valueAt;
        Ber.Tlv version = body.read();
        Ber.Tlv community = body.read();
        Ber.Tlv pdu = body.read();
        Ber pduBody = new Ber(message);
        pduBody.offset = pdu.valueAt;
        Ber.Tlv requestId = pduBody.read();
        Ber.Tlv errorStatus = pduBody.read();
        Ber.Tlv errorIndex = pduBody.read();
        Ber.Tlv varbinds = pduBody.read();
        if (top.tag != 0x30 || version.tag != 0x02 || community.tag != 0x04 || pdu.tag != 0xA0) {
            throw new IllegalStateException(versionName + " 信封结构不符");
        }
        String lengthField = String.format("%02X", message[top.start + 1]);
        return """
                === %s (version 字段整数值=%d, community="%s") ===
                报文总字节数 = %d
                完整报文 hex = %s
                  [顶层] 0x30 SEQUENCE
                         长度字段 %s = 内容 %d 字节
                  字段1 version   : tag=0x%02X(INTEGER) len=%d value=%d
                  字段2 community : tag=0x%02X(OCTET STRING) len=%d value="%s" (hex=%s)
                  字段3 data(PDU) : tag=0x%02X([0] GetRequest-PDU (context-specific)) len=%d
                     request-id     : tag=0x%02X len=%d value=%d
                     error-status   : tag=0x%02X len=%d value=%d
                     error-index    : tag=0x%02X len=%d value=%d
                     varbind-list   : tag=0x%02X(SEQUENCE)""".formatted(
                versionName,
                body.integer(version),
                body.ascii(community),
                message.length,
                Ber.hex(message),
                lengthField,
                top.length,
                version.tag,
                version.length,
                body.integer(version),
                community.tag,
                community.length,
                body.ascii(community),
                Ber.hex(message, community.valueAt, community.length),
                pdu.tag,
                pdu.length,
                requestId.tag,
                requestId.length,
                pduBody.integer(requestId),
                errorStatus.tag,
                errorStatus.length,
                pduBody.integer(errorStatus),
                errorIndex.tag,
                errorIndex.length,
                pduBody.integer(errorIndex),
                varbinds.tag);
    }

    private static String expected() {
        return """
                SNMP4J 版本实测：v1 与 v2c 报文字段布局
                依据 RFC 1157 §4 / RFC 1901 §3：Message = SEQUENCE { version INTEGER, community OCTET STRING, data ANY }

                === SNMPv1 (version 字段整数值=0, community="public") ===
                报文总字节数 = 43
                完整报文 hex = 30 29 02 01 00 04 06 70 75 62 6C 69 63 A0 1C 02 04 07 5B CD 15 02 01 00 02 01 00 30 0E 30 0C 06 08 2B 06 01 02 01 01 03 00 05 00
                  [顶层] 0x30 SEQUENCE
                         长度字段 29 = 内容 41 字节
                  字段1 version   : tag=0x02(INTEGER) len=1 value=0
                  字段2 community : tag=0x04(OCTET STRING) len=6 value="public" (hex=70 75 62 6C 69 63)
                  字段3 data(PDU) : tag=0xA0([0] GetRequest-PDU (context-specific)) len=28
                     request-id     : tag=0x02 len=4 value=123456789
                     error-status   : tag=0x02 len=1 value=0
                     error-index    : tag=0x02 len=1 value=0
                     varbind-list   : tag=0x30(SEQUENCE)

                === SNMPv2c (version 字段整数值=1, community="public") ===
                报文总字节数 = 43
                完整报文 hex = 30 29 02 01 01 04 06 70 75 62 6C 69 63 A0 1C 02 04 07 5B CD 15 02 01 00 02 01 00 30 0E 30 0C 06 08 2B 06 01 02 01 01 03 00 05 00
                  [顶层] 0x30 SEQUENCE
                         长度字段 29 = 内容 41 字节
                  字段1 version   : tag=0x02(INTEGER) len=1 value=1
                  字段2 community : tag=0x04(OCTET STRING) len=6 value="public" (hex=70 75 62 6C 69 63)
                  字段3 data(PDU) : tag=0xA0([0] GetRequest-PDU (context-specific)) len=28
                     request-id     : tag=0x02 len=4 value=123456789
                     error-status   : tag=0x02 len=1 value=0
                     error-index    : tag=0x02 len=1 value=0
                     varbind-list   : tag=0x30(SEQUENCE)""";
    }
}
