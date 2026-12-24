package org.spongepowered.asm.mixin.injection.struct;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Collection;
import java.util.Set;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.refmap.IMixinContext;
import org.spongepowered.asm.mixin.transformer.MixinTargetContext;
import org.spongepowered.asm.mixin.transformer.TargetClassContext;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.struct.InjectionInfo} 声明面
 * （上游源码 {@code Mixin-0.8.5/src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java}，约 800 行）。
 *
 * <p>为什么必须存在：自定义注入器（{@code @Inject} 之外的注入类型）由模组写一个 {@code InjectionInfo}
 * 子类并 {@code InjectionInfo.register(...)} 登记；mixin 配置插件的回调里也会拿到它。语料里 31 个制品
 * 引用这个类型、1025 处引用点，是引擎类里的第一优先级。
 *
 * <p><b>已声明（逐条对上游）</b>：两个构造器（{@code MixinTargetContext, MethodNode, AnnotationNode}
 * 与多一个 {@code String} 的重载）、{@code parse}:静态工厂、{@code inject}/{@code preInject}/{@code postInject}/
 * {@code prepare}、{@code getInjectorAnnotation}、{@code addCallbackInvocation}、{@code register}:静态、
 * {@code getMethod}/{@code getClassNode}/{@code getAnnotation}/{@code getAnnotationNode}、
 * {@code getContext}/{@code getMixin}（返回 {@link IMixinContext}）、{@code getOrder}、
 * {@code getRegisteredAnnotations}、{@code getTargets}、{@code isValid}，并实现 {@link IMixinContext} 的五个成员。
 *
 * <p><b>语义未实现</b>：所有成员调用即抛 {@link UnsupportedOperationException}。原因是这些成员的语义
 * 就是「按注解算写入点并改字节码」，我们那一层在 {@code dev.unimute.inject/**} 里用 IR 做；在这个垫片里
 * 复刻一套会算出第二份结果，静默分叉。抛而不是返回空集合/null：空集合会让「注入器一次都没匹配到」
 * 与「我们根本没算」看起来一样。
 */
public abstract class InjectionInfo extends org.spongepowered.asm.mixin.struct.SpecialMethodInfo
        implements org.spongepowered.asm.mixin.injection.code.ISliceContext {

    protected InjectionInfo(MixinTargetContext context, MethodNode method, AnnotationNode annotation) {
        super(context, method, annotation);
        throw unimplemented("InjectionInfo(MixinTargetContext, MethodNode, AnnotationNode)", "注入器的构造");
    }

    protected InjectionInfo(
            MixinTargetContext context, MethodNode method, AnnotationNode annotation, String injectorType) {
        this(context, method, annotation);
        throw unimplemented("InjectionInfo(MixinTargetContext, MethodNode, AnnotationNode, String)", "注入器的构造");
    }

    private static UnsupportedOperationException unimplemented(String member, String what) {
        return new UnsupportedOperationException(
                "unimute 垫片未实现 InjectionInfo#" + member + "：" + what
                        + "属注入引擎（dev.unimute.inject/**），本垫片只作答声明面");
    }

    /** 上游: {@code parse} —— 按处理器方法上的注解造一个注入器实例。 */
    public static InjectionInfo parse(MixinTargetContext mixin, MethodNode method) {
        throw unimplemented("parse(MixinTargetContext, MethodNode)", "按注解解析注入器");
    }

    /**
     * 上游: {@code IMessageSink#addMessage} —— 收一条诊断。
     *
     * <p>实现由父类 {@code AnnotatedMethodInfo} 给（那一层就有这张 {@code messages} 表）；
     * 这里重新声明是为了让「{@code InjectionInfo} 自己也有这个成员」在成员面上成立——
     * 上游的 {@code InjectionInfo} 在字节码里就是自己声明它的（父类那份是另一条记录）。
     */
    @Override
    public void addMessage(String format, Object... args) {
        super.addMessage(format, args);
    }

    /** 上游: 收下的诊断拼成一段。父类给的实现就是答案，这里同样重新声明。 */
    @Override
    protected String getMessages() {
        return super.getMessages();
    }

    /**
     * 上游: {@code ISliceContext#getSlice} —— 按 {@code @Slice(id=…)} 取一段。
     *
     * <p>上游读的是注入器自己那张 {@code MethodSlices} 表，缺 id 给 {@code null}。我们的注入器不复刻那张表
     * （切片解析在注入引擎里），所以恒 {@code null}——按「这张表是空的」回答，而不是编一个空切片。
     */
    @Override
    public org.spongepowered.asm.mixin.injection.code.MethodSlice getSlice(String id) {
        return null;
    }

    /** 上游: 登记一个自定义注入器类型。 */
    public static void register(Class<? extends InjectionInfo> infoClass) {
        throw unimplemented("register(Class)", "注入器登记表");
    }

    /** 上游: 执行注入。 */
    public void inject() {
        throw unimplemented("inject()", "写入点计算与字节码改写");
    }

    /** 上游: 注入前的一次性准备。 */
    public void prepare() {
        throw unimplemented("prepare()", "写入点计算");
    }

    /** 上游: 注入前的回调。 */
    public void preInject() {
        throw unimplemented("preInject()", "写入点计算");
    }

    /** 上游: 注入后的回调。 */
    public void postInject() {
        throw unimplemented("postInject()", "写入点计算");
    }

    /** 上游: 取处理器方法上那条注入注解的原始结构。 */
    public static AnnotationNode getInjectorAnnotation(IMixinInfo mixin, MethodNode method) {
        throw unimplemented("getInjectorAnnotation(IMixinInfo, MethodNode)", "注解结构解析");
    }

    /** 上游: 往处理器所在类里追加回调调用。 */
    public void addCallbackInvocation(MethodNode handler) {
        throw unimplemented("addCallbackInvocation(MethodNode)", "回调调用合成");
    }

    /** 上游: 与 {@link #getMixin()} 同一个对象（上游 getContext 也返回那个上下文）。 */
    public IMixinContext getContext() {
        return getMixin();
    }

    /** 上游: 注入顺序（同优先级下按它排序）。 */
    public int getOrder() {
        throw unimplemented("getOrder()", "注入顺序计算");
    }

    /** 上游: 已登记的注入注解类型集合。 */
    public static Set<Class<? extends Annotation>> getRegisteredAnnotations() {
        throw unimplemented("getRegisteredAnnotations()", "注入器登记表");
    }

    /** 上游: 这一次要写入的目标方法集合。 */
    public Collection<Target> getTargets() {
        throw unimplemented("getTargets()", "写入点计算");
    }

    /** 上游: 这条注入信息是否可用。 */
    public boolean isValid() {
        throw unimplemented("isValid()", "注解校验");
    }

    /** 上游: 处理器类的内部名。 */
    public String getClassRef() {
        throw unimplemented("getClassRef()", "处理器类名解析");
    }

    /** 上游: 目标类的内部名。 */
    public String getTargetClassRef() {
        throw unimplemented("getTargetClassRef()", "目标类名解析");
    }

    /** 上游: 目标类上下文。 */
    public TargetClassContext getTarget() {
        throw unimplemented("getTarget()", "目标类上下文");
    }

    /**
     * 机械移植自 Mixin 0.8.5 的 {@code InjectionInfo.AnnotationType}：打在自定义注入器类上，
     * 声明「这个注入器对应哪条注入注解」（{@code @Inject} / {@code @Redirect} / 模组自己的）。
     *
     * <p>语料 25 个制品引用 {@code value()}——自定义注入器注册时它就是键。保留期上游是 {@code RUNTIME}：
     * 注入器在运行期按注解读登记表，写成 CLASS 就注册不上。
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface AnnotationType {

        /** 上游: 这个注入器处理的注解类型。 */
        Class<? extends Annotation> value();
    }
    /**
     * 上游 Mixin 0.8.5 的 {@code InjectionInfo$HandlerPrefix}：处理器方法名前缀（{@code on} / {@code redirect} /
     * {@code modify} 一类）的标记。
     *
     * <p>语料里 {@code asm/mixin/injection/struct/InjectionInfo$HandlerPrefix} 是类型引用；上游保留期
     * {@code RUNTIME}（注入期按前缀找处理器方法与注入点的配对），写成 CLASS 就让配对在运行期消失。
     *
     * <p><b>实现了</b>：{@code value()} 一个元素 + 运行期保留。<b>没实现</b>：无。
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    @interface HandlerPrefix {

        /** 上游: 这个注入点接受的方法名前缀。 */
        String value();
    }

    // region generated by tools/shim-gen from org.spongepowered:mixin:0.8.5 sha256=ca15a907e4d1f6b38cefed51d7df96a83347dcfb0bc8ced53111519e991d887d；不要手改，改请改生成器
    public static final java.lang.String DEFAULT_PREFIX = "handler";
    protected java.lang.String atKey;
    protected org.spongepowered.asm.mixin.injection.struct.InjectorGroupInfo group;
    protected java.util.List injectionPoints;
    protected org.spongepowered.asm.mixin.injection.code.Injector injector;
    protected boolean isStatic;
    protected java.util.Set selectors;
    protected org.spongepowered.asm.mixin.injection.code.MethodSlices slices;
    protected int targetCount;
    protected java.util.Map targetNodes;
    protected java.util.List targets;
    protected void checkTarget(org.objectweb.asm.tree.MethodNode a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#checkTarget(Lorg/objectweb/asm/tree/MethodNode;)V");
    }
    protected void findTargets() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#findTargets()V");
    }
    protected java.lang.String getDescription() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#getDescription()Ljava/lang/String;");
    }
    protected java.lang.String getDynamicInfo() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#getDynamicInfo()Ljava/lang/String;");
    }
    public int getInjectedCallbackCount() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#getInjectedCallbackCount()I");
    }
    public java.lang.String getSliceId(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#getSliceId(Ljava/lang/String;)Ljava/lang/String;");
    }
    public int getTargetCount() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#getTargetCount()I");
    }
    public void notifyInjected(org.spongepowered.asm.mixin.injection.struct.Target a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#notifyInjected(Lorg/spongepowered/asm/mixin/injection/struct/Target;)V");
    }
    protected void parseInjectionPoints(java.util.List a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#parseInjectionPoints(Ljava/util/List;)V");
    }
    protected abstract org.spongepowered.asm.mixin.injection.code.Injector parseInjector(org.objectweb.asm.tree.AnnotationNode a0);
    protected void parseRequirements() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#parseRequirements()V");
    }
    protected void parseSelectors() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#parseSelectors()V");
    }
    protected void readAnnotation() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#readAnnotation()V");
    }
    protected void validateTargets() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.struct.InjectionInfo#validateTargets()V");
    }
    public static class InjectorEntry {
    }
    public static class SelectedTarget {
    }
    // endregion generated by tools/shim-gen
}
