package cpw.mods.modlauncher;

import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.objectweb.asm.Type;

/**
 * 上游 {@code modlauncher} 10.0.9 的 {@code cpw.mods.modlauncher.LaunchPluginHandler}：
 * 「按名字拿出 launch plugin」与「这个类要过哪些 plugin 的哪几个阶段」。
 *
 * <h2>语料证据（这是本批唯一的缺口类）</h2>
 *
 * <pre>
 * modernfix-forge-5.28.9+mc1.20.1.jar!/org/embeddedt/modernfix/core/launchplugin/CoreLaunchPluginService
 *   常量池 Class #57  = cpw/mods/modlauncher/LaunchPluginHandler
 * modernfix-forge-5.28.9+mc1.20.1.jar!/org/embeddedt/modernfix/forge/classloading/ATInjector
 *   常量池 Class #210 = cpw/mods/modlauncher/LaunchPluginHandler
 * </pre>
 *
 * <p>两处都只是**类型引用**（没有成员调用），所以按名字缺席时是真缺口：类型不在，
 * {@code CoreLaunchPluginService} 的父类/描述符链就断在那里。
 *
 * <h2>对齐情况（{@code javap -p} 原文，modlauncher 10.0.9）</h2>
 *
 * <pre>
 * public class cpw.mods.modlauncher.LaunchPluginHandler {
 *   public cpw.mods.modlauncher.LaunchPluginHandler(cpw.mods.modlauncher.ModuleLayerHandler);
 *   public java.util.Optional&lt;cpw.mods.modlauncher.serviceapi.ILaunchPluginService&gt; get(java.lang.String);
 *   public java.util.EnumMap&lt;cpw.mods.modlauncher.serviceapi.ILaunchPluginService$Phase,
 *       java.util.List&lt;cpw.mods.modlauncher.serviceapi.ILaunchPluginService&gt;&gt;
 *       computeLaunchPluginTransformerSet(org.objectweb.asm.Type, boolean, java.lang.String,
 *           cpw.mods.modlauncher.TransformerAuditTrail);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #get}、{@link #computeLaunchPluginTransformerSet}。两者都建立在同一张真表上：
 * 表里没有登记的 plugin 就是没有——{@link #get} 答 {@link Optional#empty()}，{@link
 * #computeLaunchPluginTransformerSet} 给出空的 {@code EnumMap}。这不是「返回假值」：
 * 本宿主的 plugin 表在构造时就是空的（见下），「没有插件要处理这个类」与「没有插件」是同一个事实。
 *
 * <p><b>与上游的差别，写在明处</b>：上游的构造器用 {@code ServiceLoader} 从
 * {@code SERVICE} 模块层收 {@code ILaunchPluginService} 的实现。本宿主**没有 modlauncher 的模块层**
 * （{@link ModuleLayerHandler#getLayer} 恒答空），也没有 launch plugin 生命周期——因此这里不扫描、不装载，
 * 表在构造时为空。宿主侧把「制品声明了本服务」记成能力缺口并印进启动摘要（见
 * {@code cpw.mods.modlauncher.serviceapi.ILaunchPluginService} 的类注释），不静默。
 *
 * <p><b>没实现</b>（上游有、这里不声明）：{@code offerScanResultsToPlugins(List<SecureJar>)}、
 * {@code offerClassNodeToPlugins(...)}、{@code announceLaunch(TransformingClassLoader, NamedPath[])}。
 * 前两条在上游是包内可见，本就不进公开面；{@code announceLaunch} 要
 * {@code cpw.mods.modlauncher.TransformingClassLoader}，语料零引用，补它等于给一个我们不会走到的
 * 生命周期造壳。
 */
public class LaunchPluginHandler {

    /** 名字 → 插件。上游是同一个语义：注册进来的按 {@link ILaunchPluginService#name()} 归档。 */
    private final Map<String, ILaunchPluginService> plugins = new LinkedHashMap<>();

    public LaunchPluginHandler(ModuleLayerHandler layers) {
        if (layers == null) {
            throw new IllegalArgumentException(
                    "ModuleLayerHandler 不得为空：上游在这个参数上取 SERVICE 层来收插件（本宿主不建层，但签名照旧）");
        }
    }

    public Optional<ILaunchPluginService> get(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("插件名不得为空：空名字查表只会永远落空");
        }
        return Optional.ofNullable(plugins.get(name));
    }

    /**
     * 上游语义：先问每个插件 {@code handlesClass(type, isEmpty, reason)}，返回的阶段非空才进结果；
     * 顺便把「哪个插件看了哪个类」记进审计本。
     *
     * <p>本宿主的表是空的，所以结果是空 {@code EnumMap}——**空表是事实，不是兜底**。
     */
    public EnumMap<ILaunchPluginService.Phase, List<ILaunchPluginService>> computeLaunchPluginTransformerSet(
            Type classType, boolean isEmpty, String reason, TransformerAuditTrail auditTrail) {
        if (classType == null) {
            throw new IllegalArgumentException("classType 不得为空：上游用它问插件要不要处理这个类");
        }
        EnumMap<ILaunchPluginService.Phase, List<ILaunchPluginService>> result =
                new EnumMap<>(ILaunchPluginService.Phase.class);
        for (ILaunchPluginService plugin : plugins.values()) {
            for (ILaunchPluginService.Phase phase : plugin.handlesClass(classType, isEmpty, reason)) {
                result.computeIfAbsent(phase, key -> new ArrayList<>()).add(plugin);
            }
            if (auditTrail != null) {
                auditTrail.addReason(classType.getClassName(), "HANDLES " + plugin.name());
            }
        }
        for (Map.Entry<ILaunchPluginService.Phase, List<ILaunchPluginService>> entry : result.entrySet()) {
            entry.setValue(List.copyOf(entry.getValue()));
        }
        return result;
    }
}
