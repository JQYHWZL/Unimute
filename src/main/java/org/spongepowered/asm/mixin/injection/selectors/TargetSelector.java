package org.spongepowered.asm.mixin.injection.selectors;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.selectors.TargetSelector}：
 * 动态选择器的注册表 + 解析入口。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public final class TargetSelector {
 *   public static void register(Class&lt;? extends ITargetSelectorDynamic&gt;, String);
 *   public static ITargetSelector parseAndValidate(IAnnotationHandle, ISelectorContext)
 *       throws InvalidSelectorException;
 *   public static ITargetSelector parseAndValidate(String, ISelectorContext) throws InvalidSelectorException;
 *  *     public static class Result {

 *         public java.lang.Object getSingleResult(boolean a0) {
 *             throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.selectors.TargetSelector$Result member=getSingleResult(Z)Ljava/lang/Object; capability=needs_human");
 *         }

 *         Result(org.spongepowered.asm.mixin.injection.selectors.ElementNode a0, java.util.List a1) {
 *             throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.selectors.TargetSelector$Result member=<init>(Lorg/spongepowered/asm/mixin/injection/selectors/ElementNode;Ljava/util/List;)V capability=upstream_ctor");
 *         }
 *     }
}
 * </pre>
 *
 * <p><b>实现了</b>：{@link #register}（真注册表：同 namespace 下同名后写覆盖，上游亦然）。
 *
 * <p><b>没实现</b>：两条 {@code parseAndValidate(...)} 与 {@code parse(Iterable, …)}。
 * 选择器解析在我们自己的注入层（{@code dev.unimute.preflight} 的 {@code SelectorResolver}），
 * 这里**抛 {@link UnsupportedOperationException}** 并点名：返回 {@code null} 会被调用方当成
 * 「没有选择器」，返回一个空选择器会被当成「匹配了 0 个」——两种都比明说更糟。
 */
public final class TargetSelector {

    private static final Map<String, Class<? extends ITargetSelectorDynamic>> REGISTRY = new LinkedHashMap<>();

    private TargetSelector() {
    }

    /** 上游语义：按 {@code namespace} 归档，同名后写覆盖。 */
    public static void register(Class<? extends ITargetSelectorDynamic> selectorClass, String namespace) {
        if (selectorClass == null || namespace == null || namespace.isBlank()) {
            throw new IllegalArgumentException("注册动态选择器必须给出类与 namespace：空名会让它永远查不到");
        }
        REGISTRY.put(namespace, selectorClass);
    }

    /** 当前注册表（只读用途：宿主/用例回答「某个 namespace 有没有注册」）。 */
    public static Map<String, Class<? extends ITargetSelectorDynamic>> registered() {
        return Map.copyOf(REGISTRY);
    }

    /**
     * @throws UnsupportedOperationException 恒抛：选择器解析在注入层，不在这里（见类注释）
     */
    public static ITargetSelector parseAndValidate(String selector, ISelectorContext context)
            throws InvalidSelectorException {
        throw unsupported();
    }

    /**
     * @throws UnsupportedOperationException 恒抛：选择器解析在注入层，不在这里（见类注释）
     */
    public static ITargetSelector parseAndValidate(
            org.spongepowered.asm.util.asm.IAnnotationHandle annotation, ISelectorContext context)
            throws InvalidSelectorException {
        throw unsupported();
    }

    private static UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException(
                "org.spongepowered.asm.mixin.injection.selectors.TargetSelector: 选择器解析在本加载器的注入层"
                        + "（dev.unimute.preflight.SelectorResolver），parseAndValidate(...) 在此不可用");
    }
}
