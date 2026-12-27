package net.minecraftforge.binarypatcher;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * binarypatcher 内部使用的二进制差分编码/解码（上游把这件事交给 {@code com.nothome.delta}，
 * 本仓没有该依赖，于是自带一份等价实现：16 字节块索引 + 复制/插入指令流）。
 *
 * <p>格式：指令流由若干指令组成，每条指令的首字节是类型：
 * {@code 0} = 复制（从源里取：4 字节源偏移 + 4 字节长度）、{@code 1} = 插入字面量（4 字节长度 + 字节）、
 * {@code 2} = 结束。两端只由本类成对使用，不声称与上游 GDIFF 字节兼容。
 */
final class DeltaSupport {
    private static final int BLOCK = 16;

    private DeltaSupport() {}

    static byte[] compute(byte[] source, byte[] target) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        if (source.length >= BLOCK) {
            java.util.Map<ByteKey, java.util.List<Integer>> index = new java.util.HashMap<>();
            for (int i = 0; i + BLOCK <= source.length; i++) {
                index.computeIfAbsent(new ByteKey(source, i), k -> new java.util.ArrayList<>()).add(i);
            }
            int pos = 0;
            int literalStart = 0;
            while (pos < target.length) {
                if (pos + BLOCK <= target.length) {
                    java.util.List<Integer> candidates = index.get(new ByteKey(target, pos));
                    if (candidates != null) {
                        int bestSource = -1;
                        int bestLength = 0;
                        for (int candidate : candidates) {
                            int length = 0;
                            while (pos + length < target.length && candidate + length < source.length
                                    && target[pos + length] == source[candidate + length]) {
                                length++;
                            }
                            if (length > bestLength) {
                                bestLength = length;
                                bestSource = candidate;
                            }
                        }
                        if (bestLength >= BLOCK) {
                            if (pos > literalStart) {
                                writeLiteral(out, target, literalStart, pos - literalStart);
                            }
                            out.writeByte(0);
                            out.writeInt(bestSource);
                            out.writeInt(bestLength);
                            pos += bestLength;
                            literalStart = pos;
                            continue;
                        }
                    }
                }
                pos++;
            }
            if (literalStart < target.length) {
                writeLiteral(out, target, literalStart, target.length - literalStart);
            }
        } else {
            writeLiteral(out, target, 0, target.length);
        }
        out.writeByte(2);
        out.flush();
        return bytes.toByteArray();
    }

    private static void writeLiteral(DataOutputStream out, byte[] data, int offset, int length) throws IOException {
        out.writeByte(1);
        out.writeInt(length);
        out.write(data, offset, length);
    }

    static byte[] patch(byte[] source, byte[] patch) throws IOException {
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(patch));
        ByteArrayOutputStream out = new ByteArrayOutputStream(source.length + 64);
        while (true) {
            int op = in.read();
            if (op == 2) {
                return out.toByteArray();
            }
            if (op == 0) {
                int offset = in.readInt();
                int length = in.readInt();
                if (offset < 0 || length < 0 || offset + length > source.length) {
                    throw new IOException("补丁引用了源数据之外的范围: offset=" + offset + " length=" + length);
                }
                out.write(source, offset, length);
            } else if (op == 1) {
                int length = in.readInt();
                byte[] literal = new byte[length];
                in.readFully(literal);
                out.write(literal);
            } else {
                throw new IOException("补丁指令流损坏，未知指令: " + op);
            }
        }
    }

    private static final class ByteKey {
        private final byte[] data;

        ByteKey(byte[] source, int offset) {
            this.data = Arrays.copyOfRange(source, offset, offset + BLOCK);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ByteKey key && Arrays.equals(this.data, key.data);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(this.data);
        }
    }
}
