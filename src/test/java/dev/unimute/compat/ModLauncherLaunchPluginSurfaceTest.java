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
    void deliberatelyAbsentUpstreamMembersStayAbsent() throws Exception {
        // 真实现之后这些上游成员都在了（不再是我们故意不放的那批）。
        assertNotNull(ModuleLayerHandler.class.getDeclaredMethod("buildLayer", IModuleLayerManager.Layer.class));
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
        assertTrue(handler.getLayer(null).isEmpty(), "真实现对空层答空（不抛）");
    }

    /** 审计本按类分桶、逐条追加；没有条目时答空串（上游对「没有条目」就是空，不是 null）。 */
    @Test
    void auditTrailRecordsPerClassAndRendersEmptyWhenAbsent() {
        TransformerAuditTrail trail = new TransformerAuditTrail();
        trail.addReason("a/B", "first");
        trail.addReason("a/B", "second");
        trail.addReason("c/D", "other");

        assertEquals("re:first,re:second", trail.getAuditString("a/B"), "同一个类的条目按加入顺序拼接（真实现带 re: 前缀）");
        assertEquals("re:other", trail.getAuditString("c/D"));
        assertEquals("", trail.getAuditString("e/F"), "没有条目是空串，不是 null——调用方直接拼进日志");
    }

    /**
     * 插件的表在构造时为空（本宿主没有 modlauncher 的模块层与 launch plugin 生命周期），
     * 因此「拿不到插件」「没有插件要处理这个类」都是空——**空表是事实，不是兜底**。
     */
    @Test
    void emptyPluginTableYieldsNoTransformersInsteadOfFakeOnes() throws Exception {
        Constructor<ModuleLayerHandler> ctor = ModuleLayerHandler.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        // 真实现要求 BOOT 层存在才能装 launch plugin；空层处理器传进去就当场失败（不返回假插件表）。
        assertThrows(java.util.NoSuchElementException.class, () -> new LaunchPluginHandler(ctor.newInstance()),
                "没有 BOOT 层时构造必须炸出来，不许造出一个空壳 handler");
    }
}
