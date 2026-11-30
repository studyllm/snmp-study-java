package snmp.study.ch02;

final class Ber {
    final byte[] data;
    int offset;

    Ber(byte[] data) {
        this.data = data;
    }

    Tlv read() {
        int start = offset;
        int tag = data[offset++] & 0xFF;
        int lenByte = data[offset++] & 0xFF;
        int length;
        if (lenByte < 0x80) {
            length = lenByte;
        } else {
            int octets = lenByte & 0x7F;
            length = 0;
            for (int i = 0; i < octets; i++) {
                length = (length << 8) | (data[offset++] & 0xFF);
            }
        }
        int valueAt = offset;
        offset += length;
        return new Tlv(tag, length, start, valueAt);
    }

    long integer(Tlv tlv) {
        long value = 0;
        for (int i = 0; i < tlv.length; i++) {
            value = (value << 8) | (data[tlv.valueAt + i] & 0xFFL);
        }
        return value;
    }

    String ascii(Tlv tlv) {
        return new String(data, tlv.valueAt, tlv.length, java.nio.charset.StandardCharsets.US_ASCII);
    }

    static String hex(byte[] data) {
        return hex(data, 0, data.length);
    }

    static String hex(byte[] data, int from, int length) {
        StringBuilder sb = new StringBuilder(length * 3);
        for (int i = 0; i < length; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(String.format("%02X", data[from + i]));
        }
        return sb.toString();
    }

    static final class Tlv {
        final int tag;
        final int length;
        final int start;
        final int valueAt;

        Tlv(int tag, int length, int start, int valueAt) {
            this.tag = tag;
            this.length = length;
            this.start = start;
            this.valueAt = valueAt;
        }
    }
}
