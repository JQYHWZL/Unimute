package net.fabricmc.fabric.api.transfer.v1.storage.base;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code ResourceAmount<T>}：一对「资源 + 数量」。
 *
 * <p>依据：上游字节码（{@code javap -p}）——{@code extends java.lang.Record}，两个分量
 * {@code resource}、{@code amount}，构造器 {@code (T, long)} 与两个访问器；
 * {@code equals}/{@code hashCode}/{@code toString} 是 record 隐式语义。这里按 record 原样声明，
 * 四个隐式成员与上游同形。
 */
public record ResourceAmount<T>(T resource, long amount) {
}
