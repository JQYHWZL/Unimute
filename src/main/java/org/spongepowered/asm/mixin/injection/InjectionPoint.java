package org.spongepowered.asm.mixin.injection;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import org.objectweb.asm.tree.AnnotationNode;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.InjectionPoint} 声明面：
 * 一种「注入点种类」（{@code HEAD}、{@code INVOKE}、{@code FIELD}…）的基类，模组可以注册自己的。
 *
 * <p>语料 23 个制品引用它，其中 19 个制品调用无参构造器（自定义注入点），3 个调用
 * {@code register(Class, String)} 登记自己的码。
 *
 * <p><b>已实现</b>：无参构造器与 {@link #getSlice()}／{@link #getId()} 的取值（只是字段承载）；
 * 嵌套 {@link AtCode} 注解（上游的「注入点码」标记，成员与保留期逐字一致）。
 * <b>未实现、调用即抛</b>：带上下文的两参/三参构造器与静态 {@code register}——
 * 注入点的匹配语义在 {@code dev.unimute.inject/**}，登记表也在那边，垫片里再造一份会分叉。
 */
public abstract class InjectionPoint {

    /** 上游: 注入点的码命名空间。 */
    private final String slice;

    /** 上游: 注入点 id。 */
    private final String id;

    protected InjectionPoint() {
        this("", Specifier.DEFAULT, "");
    }

    /**
     * Mixin <b>0.8.7</b> 的形制：`javap -p -s` 原文
     * {@code public InjectionPoint(java.lang.String, org.spongepowered.asm.mixin.injection.InjectionPoint$Specifier, java.lang.String)}
     * （同一份里还有四参与五参重载）。
     *
     * <p>0.8.5 的对应形制是 {@code (String, InjectionPoint$Selector, String)}，两者**必须都在**：
     * 0.8.7 编的模组按 {@code Specifier} 链接（语料里真有），0.8.5 编的按 {@code Selector} 链接。
     * 只答一个，另一版编出来的自定义注入点会在运行期 {@code NoSuchMethodError}——所以这一条在
     * {@code libs/shim-surface/shim-surface-gaps.tsv} 里登记为 {@code intentional-dual}（上游有两个形制、我们都答），
     * 不是「多写的成员」。
     */
    protected InjectionPoint(String slice, Specifier specifier, String id) {
        this.slice = slice;
        this.id = id;
    }

    /** 上游: 注册自定义注入点。未实现：见类注释。 */
    public static void register(Class<? extends InjectionPoint> pointClass, String code) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 InjectionPoint.register(Class, String)："
                + "注入点登记表与匹配语义属注入引擎（dev.unimute.inject/**）");
    }

    /** 上游: 注册自定义注入点（带注解句柄的重载）。未实现：见类注释。 */
    public static void register(Class<? extends InjectionPoint> pointClass, String code, AnnotationNode annotation) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 InjectionPoint.register(Class, String, AnnotationNode)："
                + "注入点登记表与匹配语义属注入引擎（dev.unimute.inject/**）");
    }

    /** 上游: 这条注入点所属的切片 id。 */
    public String getSlice() {
        return this.slice;
    }

    /** 上游: 注入点 id。 */
    public String getId() {
        return this.id;
    }

    /** 上游: 注入点种类（旧版 API 的判据；模组仍按它分支）。 */
    public enum Specifier {

        ALL,

        FIRST,

        LAST,

        ONE,

        DEFAULT
    }

    /**
     * 机械移植自 Mixin 0.8.5 的 {@code InjectionPoint.AtCode}：打在自定义注入点类上的「码」标记。
     *
     * <p>上游成员：{@code namespace()}（缺省用所属配置的命名空间）、{@code value()}（注入点码）。
     * 保留期上游是 {@code RUNTIME}——注入器在运行期按它登记，写成 CLASS 就注册不上。
     */
    @Retention(RetentionPolicy.RUNTIME)
    public @interface AtCode {

        /** 上游: 码的命名空间（空表示沿用所属配置的）。 */
        String namespace() default "";

        /** 上游: 注入点码。 */
        String value();
    }

    /** 上游: 解析 {@code @At} 得到选择器；未实现（见类注释）。 */
    public static InjectionPoint parse(InjectionPointDataHolder data) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 InjectionPoint.parse："
                + "选择器解析属注入引擎（dev.unimute.inject/**）");
    }

    /**
     * 上游: 由 {@code @At} 注解逐字段解析出一条注入点（{@code IInjectionPointContext}, at, shift, by, selectors,
     * target, slice, ordinal, opcode, id）。
     *
     * <p>未实现（见类注释）：选择器解析属注入引擎（{@code dev.unimute.inject/**}），这里带码抛而不是猜一个选择器。
     */
    public static InjectionPoint parse(IInjectionPointContext context, String at, At.Shift shift, int by,
            java.util.List<?> selectors, String target, String slice, int ordinal, int opcode, String id) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 InjectionPoint.parse(IInjectionPointContext, String, At$Shift, int, List, String, String, int, int, String)："
                + "选择器解析属注入引擎（dev.unimute.inject/**）");
    }

    /** 解析入参的占位类型（上游这里收 {@code InjectionPointData}，见 {@code parse} 的未实现说明）。 */
    public interface InjectionPointDataHolder {

        /** 目标选择器原文。 */
        String getTarget();

        /** 要解析出的注入点种类列表。 */
        List<String> getAtCodes();
    }

    /**
     * 上游带注入点数据的构造器。
     *
     * <p>注入点匹配语义属注入引擎（{@code dev.unimute.inject/**}），空实现会让自定义注入点永远匹配不到目标。
     */
    protected InjectionPoint(org.spongepowered.asm.mixin.injection.struct.InjectionPointData data) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 InjectionPoint#<init>(InjectionPointData)：注入点匹配语义属注入引擎（dev.unimute.inject/**），用空实现代替会让自定义注入点永远匹配不到目标");
    }
    // region generated by tools/shim-gen from org.spongepowered:mixin:0.8.5 sha256=ca15a907e4d1f6b38cefed51d7df96a83347dcfb0bc8ced53111519e991d887d；不要手改，改请改生成器
    public static final int DEFAULT_ALLOWED_SHIFT_BY = 0;
    public static final int MAX_ALLOWED_SHIFT_BY = 5;
    public static org.spongepowered.asm.mixin.injection.InjectionPoint after(org.spongepowered.asm.mixin.injection.InjectionPoint a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint#after(Lorg/spongepowered/asm/mixin/injection/InjectionPoint;)Lorg/spongepowered/asm/mixin/injection/InjectionPoint;");
    }
    public static org.spongepowered.asm.mixin.injection.InjectionPoint and(org.spongepowered.asm.mixin.injection.InjectionPoint[] a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint#and([Lorg/spongepowered/asm/mixin/injection/InjectionPoint;)Lorg/spongepowered/asm/mixin/injection/InjectionPoint;");
    }
    public static org.spongepowered.asm.mixin.injection.InjectionPoint before(org.spongepowered.asm.mixin.injection.InjectionPoint a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint#before(Lorg/spongepowered/asm/mixin/injection/InjectionPoint;)Lorg/spongepowered/asm/mixin/injection/InjectionPoint;");
    }
    public abstract boolean find(java.lang.String a0, org.objectweb.asm.tree.InsnList a1, java.util.Collection a2);
    protected java.lang.String getAtCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint#getAtCode()Ljava/lang/String;");
    }
    public static org.spongepowered.asm.mixin.injection.InjectionPoint or(org.spongepowered.asm.mixin.injection.InjectionPoint[] a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint#or([Lorg/spongepowered/asm/mixin/injection/InjectionPoint;)Lorg/spongepowered/asm/mixin/injection/InjectionPoint;");
    }
    public static org.spongepowered.asm.mixin.injection.InjectionPoint shift(org.spongepowered.asm.mixin.injection.InjectionPoint a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint#shift(Lorg/spongepowered/asm/mixin/injection/InjectionPoint;I)Lorg/spongepowered/asm/mixin/injection/InjectionPoint;");
    }
    public static abstract class CompositeInjectionPoint extends org.spongepowered.asm.mixin.injection.InjectionPoint {
        protected CompositeInjectionPoint(org.spongepowered.asm.mixin.injection.InjectionPoint[] a0) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint.CompositeInjectionPoint#<init>([Lorg/spongepowered/asm/mixin/injection/InjectionPoint;)V");
        }
    }
    public static final class Intersection extends org.spongepowered.asm.mixin.injection.InjectionPoint.CompositeInjectionPoint {
        public boolean find(java.lang.String a0, org.objectweb.asm.tree.InsnList a1, java.util.Collection a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint.Intersection#find(Ljava/lang/String;Lorg/objectweb/asm/tree/InsnList;Ljava/util/Collection;)Z");
        }
        public Intersection(org.spongepowered.asm.mixin.injection.InjectionPoint[] a0) {
            super((org.spongepowered.asm.mixin.injection.InjectionPoint[]) null);
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint.Intersection#<init>([Lorg/spongepowered/asm/mixin/injection/InjectionPoint;)V");
        }
    }
    public static enum RestrictTargetLevel {
        ALLOW_ALL, CONSTRUCTORS_AFTER_DELEGATE, METHODS_ONLY;
        private RestrictTargetLevel() {
        }
    }
    public static enum Selector {
        FIRST, LAST, ONE;
        private Selector() {
        }
        public static final org.spongepowered.asm.mixin.injection.InjectionPoint.Selector DEFAULT = null;
    }
    public static final class Shift extends org.spongepowered.asm.mixin.injection.InjectionPoint {
        public boolean find(java.lang.String a0, org.objectweb.asm.tree.InsnList a1, java.util.Collection a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint.Shift#find(Ljava/lang/String;Lorg/objectweb/asm/tree/InsnList;Ljava/util/Collection;)Z");
        }
        public Shift(org.spongepowered.asm.mixin.injection.InjectionPoint a0, int a1) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint.Shift#<init>(Lorg/spongepowered/asm/mixin/injection/InjectionPoint;I)V");
        }
    }
    public static enum ShiftByViolationBehaviour {
        ERROR, IGNORE, WARN;
        private ShiftByViolationBehaviour() {
        }
    }
    public static final class Union extends org.spongepowered.asm.mixin.injection.InjectionPoint.CompositeInjectionPoint {
        public boolean find(java.lang.String a0, org.objectweb.asm.tree.InsnList a1, java.util.Collection a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint.Union#find(Ljava/lang/String;Lorg/objectweb/asm/tree/InsnList;Ljava/util/Collection;)Z");
        }
        public Union(org.spongepowered.asm.mixin.injection.InjectionPoint[] a0) {
            super((org.spongepowered.asm.mixin.injection.InjectionPoint[]) null);
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.InjectionPoint.Union#<init>([Lorg/spongepowered/asm/mixin/injection/InjectionPoint;)V");
        }
    }
    // endregion generated by tools/shim-gen
}
