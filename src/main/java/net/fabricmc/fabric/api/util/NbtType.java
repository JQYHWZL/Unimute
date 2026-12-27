package net.fabricmc.fabric.api.util;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code NbtType}：NBT 标签类型的数值常量表。
 *
 * <p>依据：上游字节码（{@code javap -p -constants}）——14 个 {@code public static final int} 常量，
 * 每个都带 {@code ConstantValue}（{@code END=0 … LONG_ARRAY=12}、{@code NUMBER=99}），私有构造器。
 * 这里按上游原文逐条声明。
 */
public final class NbtType {

    public static final int END = 0;
    public static final int BYTE = 1;
    public static final int SHORT = 2;
    public static final int INT = 3;
    public static final int LONG = 4;
    public static final int FLOAT = 5;
    public static final int DOUBLE = 6;
    public static final int BYTE_ARRAY = 7;
    public static final int STRING = 8;
    public static final int LIST = 9;
    public static final int COMPOUND = 10;
    public static final int INT_ARRAY = 11;
    public static final int LONG_ARRAY = 12;
    public static final int NUMBER = 99;

    private NbtType() {
    }
}
