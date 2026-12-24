// postpass UNIM-404: generated missing upstream type org/spongepowered/asm/mixin/transformer/PluginHandle (B3)
package org.spongepowered.asm.mixin.transformer;

public class PluginHandle {
    public PluginHandle(java.lang.Object a0, java.lang.Object a1, java.lang.Object a2) {
    }
    public static enum CompatibilityMode {

    NORMAL,
    COMPATIBLE,
    FAILED;

        /**
         * 上游枚举常量的构造实参原样丢弃，不伪造数值：常量身份、{@code values()} 顺序、
         * {@code valueOf} 与上游一致；读取枚举自身字段的访问器一律抛拒绝，不返回假值。
         */
        private CompatibilityMode(Object... ignored) {
        }
    }
}
