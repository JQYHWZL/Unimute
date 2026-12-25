package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.IExtensionRegistry;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;
import org.spongepowered.asm.service.IGlobalPropertyService;
import org.spongepowered.asm.service.IMixinService;
import org.spongepowered.asm.service.IPropertyKey;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.ReEntranceLock;

/**
 * 内部私有 API 面：模组的真实调用形态 → 我们的行为，一条一条对上。
 *
 * <p>每条用例都是一次「如果我们是上游，模组会看到什么」。判据不写「不为 null」就完事：
 * 键必须是同一个对象、日志适配器必须稳定、字节必须是那个类的字节、扩展必须在表里能被按类查到。
 */
class MixinInternalSurfaceTest {

    // ── 服务入口：从「抛」变成「答」 ──────────────────────────────────

    @Test
    void serviceEntryPointsAnswerWithRealImplementations() {
        IMixinService service = MixinService.getService();
        assertNotNull(service, "上游 getService() 恒非 null，最多是「服务不可用」（isValid()=false）");
        assertEquals("Unimute", service.getName(), "服务名自报本宿主，不冒用上游宿主名");
        assertTrue(service.isValid());

        IGlobalPropertyService properties = MixinService.getGlobalPropertyService();
        assertNotNull(properties, "上游 getGlobalPropertyService() 恒非 null");
        assertSame(service, MixinService.getService(), "同一次运行里服务是同一个实例（上游也是单例）");
    }

    @Test
    void bytecodeProviderReadsThisRuntimeRealClassBytes() throws Exception {
        ClassNode node = MixinService.getService().getBytecodeProvider()
                .getClassNode("org.spongepowered.asm.service.MixinService");
        assertEquals("org/spongepowered/asm/service/MixinService", node.name,
                "读到的必须是这个类自己的字节，不是空壳节点");
        assertFalse(node.methods.isEmpty(), "字节里得有方法表，否则这个「类」是假的");
    }

    @Test
    void bytecodeProviderNamesWhatItCouldNotFind() {
        ClassNotFoundException absent = assertThrows(ClassNotFoundException.class,
                () -> MixinService.getService().getBytecodeProvider()
                        .getClassNode("dev.unimute.absent.NoSuchClassAtAll"));
        assertTrue(absent.getMessage().contains("dev.unimute.absent.NoSuchClassAtAll"),
                "找不到时必须点名那一个类：静默返回空节点会让调用方以为类存在");
    }

    @Test
    void classProviderAnswersWhetherAClassIsLoaded() throws Exception {
        assertEquals(MixinInternalSurfaceTest.class,
                MixinService.getService().getClassProvider().findClass(MixinInternalSurfaceTest.class.getName()));
        assertFalse(MixinService.getService().getClassTracker().isClassLoaded("dev.unimute.absent.NoSuchClassAtAll"),
                "没加载的类必须答 false（这是模组判「这条路走不走」的依据）");
    }

    // ── 日志面 ────────────────────────────────────────────────────

    @Test
    void loggerIsStablePerNameAndReportsItsAdapter() {
        IMixinService service = MixinService.getService();
        ILogger first = service.getLogger("mymod");
        assertSame(first, service.getLogger("mymod"), "同一个名字必须拿到同一个适配器（上游缓存）");
        assertFalse(first.getType().isBlank(), "logger 适配器必须自报类型：" + first.getType());
        assertNotNull(first.getId());
        IllegalStateException boom = new IllegalStateException("x");
        first.throwing(boom); // 真实现里它只记录一行（返回 void），不抛也不返回原异常
    }

    // ── 全局属性袋：键对象语义 ─────────────────────────────────────

    @Test
    void propertyKeysAreIdentityStableAndPropertiesRoundTrip() {
        IGlobalPropertyService properties = MixinService.getGlobalPropertyService();
        IPropertyKey first = properties.resolveKey("unim315.sample");
        IPropertyKey again = properties.resolveKey("unim315.sample");
        assertSame(first, again, "同一个名字必须拿到同一个键对象：模组用 == 比键是合法写法");

        properties.setProperty(first, "value");
        assertEquals("value", properties.getProperty(first));
        assertEquals("value", properties.getPropertyString(first, "fallback"));
        assertEquals("fallback", properties.getProperty(properties.resolveKey("unim315.unset"), "fallback"),
                "没设过就给默认值，且不把默认值写回去");
        assertNull(properties.getProperty(properties.resolveKey("unim315.unset")), "没设过就是 null（不是空串）");
    }

    @Test
    void propertyWriteIsSetOnceLikeUpstreamBlackboard() {
        IGlobalPropertyService properties = MixinService.getGlobalPropertyService();
        IPropertyKey key = properties.resolveKey("unim315.set-once");
        properties.setProperty(key, "first");
        properties.setProperty(key, "second");
        assertEquals("first", properties.getProperty(key),
                "上游 Blackboard.setProperty 是 computeIfAbsent：第二次写入不覆盖第一次");
    }

    // ── 环境 + 变换器 + 扩展登记表 ─────────────────────────────────

    @Test
    void activeTransformerIsOurOwnAndExposesRealExtensionRegistry() {
        // 上游真实现里 activeTransformer 由 MixinTransformer 构造时设置；本宿主没有它，装自己的。
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(
                org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer.get());
        Object active = MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
        assertNotNull(active, "模组拿它判「mixin 在不在跑」；本运行时确实在装配期做注入，答 null 是假事实");
        assertTrue(active instanceof IMixinTransformer);

        IExtensionRegistry registry = ((IMixinTransformer) active).getExtensions();
        assertNotNull(registry);

        IExtension extension = new ProbeExtension();
        org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer own =
                (org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer) active;
        own.registry().add(extension);

        assertTrue(registry.getExtensions().contains(extension), "挂进去的扩展必须出现在登记表里");
        assertSame(extension, registry.getExtension(ProbeExtension.class), "按类查必须查到同一个实例");

        own.audit(MixinEnvironment.getCurrentEnvironment());
        assertTrue(registry.getActiveExtensions().contains(extension), "checkActive 为真的扩展必须进 active 子集");
    }

    @Test
    void transformWithoutAPipelineSaysSoInsteadOfReturningInputUnchanged() {
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(
                org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer.get());
        IMixinTransformer transformer = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment()
                .getActiveTransformer();
        UnsupportedOperationException refused = assertThrows(UnsupportedOperationException.class,
                () -> transformer.transformClassBytes("a/B", "a/B", new byte[] {1, 2, 3}));
        assertTrue(refused.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "没接上管线时必须带码拒绝：原样返回入参会让模组以为注入生效了");
        assertTrue(refused.getMessage().contains("transformClassBytes"), "拒绝行里要点名是哪个成员");
    }

    // ── 兼容级：数值按上游枚举常量逐级对齐 ─────────────────────────

    @Test
    void compatibilityLevelReportsUpstreamClassVersions() {
        assertEquals(61, MixinEnvironment.CompatibilityLevel.JAVA_17.getClassMajorVersion(),
                "Java 17 = class 文件主版本 61");
        assertEquals(61, MixinEnvironment.CompatibilityLevel.JAVA_17.getClassVersion(),
                "上游 getClassVersion 就是 class 文件主版本（语言特性另有 getLanguageFeatures）");
        assertSame(MixinEnvironment.CompatibilityLevel.JAVA_6, MixinEnvironment.CompatibilityLevel.DEFAULT);
        assertSame(MixinEnvironment.CompatibilityLevel.JAVA_13, MixinEnvironment.CompatibilityLevel.MAX_SUPPORTED);
        assertTrue(MixinEnvironment.CompatibilityLevel.JAVA_8.supportsMethodsInInterfaces());
        assertFalse(MixinEnvironment.CompatibilityLevel.JAVA_7.supportsMethodsInInterfaces());
    }

    // ── 重入锁：上游那条 pop 在 0 深度抛 ───────────────────────────

    @Test
    void reEntranceLockMatchesUpstreamDepthSemantics() {
        ReEntranceLock lock = new ReEntranceLock(1);
        assertFalse(lock.check());
        lock.push();
        assertFalse(lock.check(), "深度 1 = 正好在上限，不算越界（上游是 > 而不是 >=）");
        lock.push();
        assertTrue(lock.check());
        assertTrue(lock.checkAndSet());
        assertTrue(lock.isSet());
        lock.pop();
        lock.pop();
        assertThrows(IllegalStateException.class, lock::pop, "上游在 0 深度上 pop 就是抛");
        lock.clear();
        assertFalse(lock.isSet());
    }

    // ── 签名保真：这一面按上游描述符，不按我们的方便 ─────────────

    @Test
    void internalInterfacesDeclareUpstreamDescriptors() throws Exception {
        assertEquals(Set.of("resolveKey", "getProperty", "setProperty", "getPropertyString"),
                publicNames(IGlobalPropertyService.class),
                "IGlobalPropertyService 上游是键对象版 5 条（getProperty 两处重载同名）");
        assertTrue(publicMethods(IGlobalPropertyService.class).stream().anyMatch(m ->
                        m.getName().equals("getProperty")
                                && m.getParameterTypes()[0].equals(IPropertyKey.class)),
                "以 IPropertyKey 为第一参数的那条必须在：字符串键版在上游不存在");
        assertTrue(publicNames(IPropertyKey.class).isEmpty(), "上游 IPropertyKey 是空标记接口");

        assertEquals(22, publicMethods(IMixinService.class).size(), "IMixinService 上游 22 条成员（javap -p 逐条数过）");
        assertEquals(4, publicMethods(IExtensionRegistry.class).size(), "IExtensionRegistry 上游 4 条成员");
        assertEquals(19, publicMethods(ILogger.class).size(), "ILogger 上游 19 条成员");
        assertEquals(9, publicMethods(IMixinTransformer.class).size(), "IMixinTransformer 上游 9 条成员");
    }

    private static Set<String> publicNames(Class<?> type) {
        Set<String> names = new TreeSet<>();
        for (Method method : publicMethods(type)) {
            names.add(method.getName());
        }
        return names;
    }

    private static List<Method> publicMethods(Class<?> type) {
        // 上游这两族都是接口，成员全部是 public abstract；抽象类 MixinServiceAbstract 不在本用例里
        return java.util.Arrays.stream(type.getDeclaredMethods())
                .filter(m -> !m.isSynthetic())
                .toList();
    }

    /** 只用于派发用例的扩展：与 {@link ProbeExtension} 不同的类，避免「同一类只留第一个」的登记规则挡住它。 */
    static final class DispatchedExtension implements IExtension {

        int preApplyCalls;

        @Override
        public boolean checkActive(MixinEnvironment environment) {
            return true;
        }

        @Override
        public void preApply(ITargetClassContext context) {
            this.preApplyCalls++;
        }

        @Override
        public void postApply(ITargetClassContext context) {
        }

        @Override
        public void export(MixinEnvironment environment, String name, boolean force, ClassNode classNode) {
        }
    }

    /** 一个最小的扩展实现：active 恒真，三个钩子只记账。 */
    static final class ProbeExtension implements IExtension {

        int preApplyCalls;

        @Override
        public boolean checkActive(MixinEnvironment environment) {
            return true;
        }

        @Override
        public void preApply(ITargetClassContext context) {
            this.preApplyCalls++;
        }

        @Override
        public void postApply(ITargetClassContext context) {
        }

        @Override
        public void export(MixinEnvironment environment, String name, boolean force, ClassNode classNode) {
        }
    }

    @Test
    void extensionDispatchReachesRegisteredExtensions() {
        org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer transformer =
                org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer.get();
        DispatchedExtension probe = new DispatchedExtension();
        transformer.registry().add(probe);
        transformer.audit(MixinEnvironment.getCurrentEnvironment());
        transformer.registry().preApply(null);
        assertTrue(probe.preApplyCalls >= 1, "派发真的走到扩展上，而不是只把它记进表里");
    }
}
