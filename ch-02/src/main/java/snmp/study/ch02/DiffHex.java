package snmp.study.ch02;

import java.util.ArrayList;
import java.util.List;

/**
 * 逐字节比对 v1 与 v2c。文章里的结果是只有第 5 字节从 00 变成 01。
 */
public class DiffHex {
    public static void main(String[] args) throws Exception {
        String text = render(Messages.v1(), Messages.v2c());
        System.out.println(text);
        if (!text.equals(expected())) {
            throw new IllegalStateException("逐字节比对与文章不一致:\n" + text);
        }
    }

    static String render(byte[] v1, byte[] v2c) {
        int limit = Math.max(v1.length, v2c.length);
        List<String> diffs = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            int left = i < v1.length ? v1[i] & 0xFF : -1;
            int right = i < v2c.length ? v2c[i] & 0xFF : -1;
            if (left != right) {
                diffs.add("(%d, '%02X', '%02X')".formatted(i + 1, left, right));
            }
        }
        if (diffs.size() != 1) {
            throw new IllegalStateException("应只有 1 个字节不同，实际 " + diffs.size());
        }
        return """
                v1 字节数 = %d / v2c 字节数 = %d
                不同字节 = [%s]
                差异字节数 = %d""".formatted(v1.length, v2c.length, diffs.get(0), diffs.size());
    }

    private static String expected() {
        return """
                v1 字节数 = 43 / v2c 字节数 = 43
                不同字节 = [(5, '00', '01')]
                差异字节数 = 1""";
    }
}
