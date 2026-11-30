package snmp.study.ch02;

/**
 * 一条命令跑通：生成 v1 / v2c / v3 报文，拆信封，并核对 v1 与 v2c 只差一个字节。
 */
public class Demo {
    public static void main(String[] args) throws Exception {
        DumpMsg.main(args);
        System.out.println();
        DumpV3.main(args);
        System.out.println();
        DiffHex.main(args);
    }
}
