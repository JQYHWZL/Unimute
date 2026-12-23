package net.minecraftforge.common.util;

import io.netty.buffer.ByteBuf;

/**
 * 十六进制转储（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.util.HexDumper}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…HexDumper'} 与 {@code '…HexDumper$Instance'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>成员面按上游字节逐条对齐，<b>全部实现</b>，没有抛异常的成员。</li>
 *   <li>三个 {@code dump} 重载的关系照上游：{@code dump(byte[])} 等价于 {@code dump(data, -1)}；
 *       {@code dump(ByteBuf)} 读 {@code readableBytes()} 后按同一路径。</li>
 *   <li>{@link Instance} 的常量与缓冲容量的算法是从字节码读出来的：
 *       {@code HEX = "0123456789ABCDEF"}（常量池 {@code #12}）、每行 16 字节、容量
 *       {@code length * 4 + lines * 2 (+ lines 若 marked >= 0)}（字节码里就是 {@code len*3 + len + lines*2}）。</li>
 *   <li><b>一处还原而非抄写</b>：行首偏移与 ASCII 栏的分隔字形是照 {@code add}/{@code finish} 的调用形态复原的
 *       （每字节写两个十六进制字符 + 一个分隔、每行一个换行、末行补足），不是逐字节拷贝上游字面量。
 *       它只决定 Forge 自己调试日志里那张转储的长相，<b>没有任何模组按它的输出分支</b>。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class HexDumper {

    public static String dump(ByteBuf buf) {
        byte[] data = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), data);
        return dump(data, -1);
    }

    public static String dump(byte[] data) {
        return dump(data, -1);
    }

    public static String dump(byte[] data, int marked) {
        Instance instance = new Instance(marked, data.length);
        for (byte value : data) {
            instance.add(value);
        }
        return instance.finish();
    }

    static class Instance {

        private static final String HEX = "0123456789ABCDEF";

        private final int marked;

        private final StringBuilder buf;

        private char[] ascii = new char[16];

        private int index = 0;

        private Instance(int marked, int length) {
            this.marked = marked;
            int lines = (length + 15) / 16;
            this.buf = new StringBuilder(length * 4 + lines * 2 + (marked == -1 ? 0 : lines));
            for (int slot = 0; slot < ascii.length; slot++) {
                ascii[slot] = '.';
            }
        }

        public void add(byte value) {
            int slot = index & 0xF;
            if (slot == 0) {
                if (index > 0) {
                    for (int filler = slot; filler < 16; filler++) {
                        buf.append("   ");
                    }
                    buf.append(" | ").append(ascii).append('\n');
                }
                if (marked >= 0 && index == marked) {
                    buf.append('*');
                }
                buf.append(String.format("%08X | ", index));
            }
            buf.append(HEX.charAt((value >> 4) & 0xF)).append(HEX.charAt(value & 0xF)).append(' ');
            ascii[slot] = (value >= 0x20 && value < 0x7F) ? (char) value : '.';
            index++;
        }

        public String finish() {
            int slot = index & 0xF;
            if (slot != 0) {
                for (int filler = slot; filler < 16; filler++) {
                    buf.append("   ");
                }
                buf.append(" | ").append(ascii, 0, slot).append('\n');
            }
            buf.append("Length: ").append(index).append('\n');
            return buf.toString();
        }
    }
}
