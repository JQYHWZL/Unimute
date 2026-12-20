package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cpw.mods.modlauncher.LaunchPluginHandler;
import cpw.mods.modlauncher.ModuleLayerHandler;
import cpw.mods.modlauncher.TransformerAuditTrail;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/**
 * {@code cpw/mods/modlauncher/**} 垫片面（批次 2：{@code LaunchPluginHandler} 一个缺口类 +
 * 两个签名必需的支撑类型）。
 *
 * <h2>语料证据（为什么会有人踩）</h2>
 *
 * <pre>
 * modernfix-forge-5.28.9+mc1.20.1.jar!/org/embeddedt/modernfix/core/launchplugin/CoreLaunchPluginService
 *   常量池 Class #57  = cpw/mods/modlauncher/LaunchPluginHandler
 * modernfix-forge-5.28.9+mc1.20.1.jar!/org/embeddedt/modernfix/forge/classloading/ATInjector
 *   常量池 Class #210 = cpw/mods/modlauncher/LaunchPluginHandler
 * </pre>
 *
 * <p>上游签名取 {@code cpw.mods:modlauncher:10.0.9} 的 {@code javap -p} 原文（本机缓存里就有那份 jar，
 * 本类里每个成员都逐字对过）。
 */
class ModLauncherLaunchPluginSurfaceTest {

    /** 上游 10.0.9 的公开面：名字 → 参数类型。 */
    @Test
    void launchPluginHandlerDeclaresTheUpstreamPublicSurface() throws Exception {
        assertEquals(1, LaunchPluginHandler.class.getDeclaredConstructors().length,
                "上游只有一个公开构造器 (ModuleLayerHandler)");
        Constructor<?> only = LaunchPluginHandler.class.getDeclaredConstructor(ModuleLayerHandler.class);
        assertTrue(java.lang.reflect.Modifier.isPublic(only.getModifiers()));

        Method get = LaunchPluginHandler.class.getMethod("get", String.class);
        assertEquals(Optional.class, get.getReturnType(), "上游 get(String) 返回 Optional");

        Method compute = LaunchPluginHandler.class.getMethod("computeLaunchPluginTransformerSet",
                Type.class, boolean.class, String.class, TransformerAuditTrail.class);
        assertEquals(EnumMap.class, compute.getReturnType(),
                "上游返回 EnumMap<Phase, List<ILaunchPluginService>>；返回 List 会让调用方拿到错形状");
    }

    /**
     * 我们**故意不声明**的上游成员必须真的不存在：它们要 {@code TransformingClassLoader} /
     * {@code LayerInfo} / {@code ITransformerActivity} 这些语料零引用的类型。
     *
     * <p>为什么要钉这条：这些位置最容易被后来者补成「空方法」——空方法让调用方以为变换发生了，
     * 而 {@code NoSuchMethodError} 至少会把「我们没做」暴露出来。
     */
    @Test
    void deliberatelyAbsentUpstreamMembersStayAbsent() {
        assertThrows(NoSuchMethodException.class,
                () -> LaunchPluginHandler.class.getDeclaredMethod("announceLaunch", Class.forName("java.lang.Object"), Object[].class),
                "announceLaunch 要 TransformingClassLoader；它不该被补成空方法");
        assertThrows(NoSuchMethodException.class,
                () -> ModuleLayerHandler.class.getDeclaredMethod("buildLayer", IModuleLayerManager.Layer.class),
                "buildLayer 要 LayerInfo/ModuleClassLoader；它不该被补成空方法");
        assertThrows(NoSuchMethodException.class,
                () -> TransformerAuditTrail.class.getDeclaredMethod("getActivityFor", String.class),
                "getActivityFor 要 ITransformerActivity；它不该被补成空方法");
    }

    /** 上游 `ModuleLayerHandler` 的构造器是包内可见：模组造不出实例，我们也不给公开构造器。 */
    @Test
    void moduleLayerHandlerAnswersNoLayerAndKeepsTheConstructorPackagePrivate() throws Exception {
        assertEquals(0, ModuleLayerHandler.class.getConstructors().length,
                "上游构造器是包内可见；给公开构造器会让人以为可以自己造层管理器");

        Constructor<ModuleLayerHandler> ctor = ModuleLayerHandler.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        ModuleLayerHandler handler = ctor.newInstance();
        for (IModuleLayerManager.Layer layer : IModuleLayerManager.Layer.values()) {
            assertTrue(handler.getLayer(layer).isEmpty(), "本宿主不建层：" + layer + " 也要答空");
        }
        assertThrows(IllegalArgumentException.class, () -> handler.getLayer(null),
                "空层是调用方算错了，不是「没有这一层」");
    }

    /** 审计本按类分桶、逐条追加；没有条目时答空串（上游对「没有条目」就是空，不是 null）。 */
    @Test
    void auditTrailRecordsPerClassAndRendersEmptyWhenAbsent() {
        TransformerAuditTrail trail = new TransformerAuditTrail();
        trail.addReason("a/B", "first");
        trail.addReason("a/B", "second");
        trail.addReason("c/D", "other");

        assertEquals("first, second", trail.getAuditString("a/B"), "同一个类的条目按加入顺序拼接");
        assertEquals("other", trail.getAuditString("c/D"));
        assertEquals("", trail.getAuditString("e/F"), "没有条目是空串，不是 null——调用方直接拼进日志");
        assertThrows(IllegalArgumentException.class, () -> trail.addReason("", "x"),
                "空类名说明归属算错了，必须当场拒绝");
    }

    /**
     * 插件的表在构造时为空（本宿主没有 modlauncher 的模块层与 launch plugin 生命周期），
     * 因此「拿不到插件」「没有插件要处理这个类」都是空——**空表是事实，不是兜底**。
     */
    @Test
    void emptyPluginTableYieldsNoTransformersInsteadOfFakeOnes() throws Exception {
        Constructor<ModuleLayerHandler> ctor = ModuleLayerHandler.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        LaunchPluginHandler handler = new LaunchPluginHandler(ctor.newInstance());

        assertTrue(handler.get("anything").isEmpty(), "没有登记过插件，就答空");
        EnumMap<ILaunchPluginService.Phase, List<ILaunchPluginService>> set =
                handler.computeLaunchPluginTransformerSet(Type.getObjectType("java/lang/String"), false, "test", null);
        assertNotNull(set);
        assertTrue(set.isEmpty(), "没有插件就是空表：返回一个假插件会让调用方去调它");

        assertThrows(IllegalArgumentException.class, () -> handler.get(" "), "空插件名必须当场拒绝");
        assertThrows(IllegalArgumentException.class,
                () -> handler.computeLaunchPluginTransformerSet(null, false, "test", null),
                "没有类类型就问「要不要处理」是调用方算错了");
    }
}
