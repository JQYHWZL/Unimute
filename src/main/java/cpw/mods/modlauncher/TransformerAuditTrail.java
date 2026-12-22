package cpw.mods.modlauncher;

import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 上游 {@code modlauncher} 10.0.9 的 {@code cpw.mods.modlauncher.TransformerAuditTrail}：
 * 「谁在哪个类上做了什么变换」的记账本。
 *
 * <h2>谁会踩到它</h2>
 *
 * <p>它是 {@code LaunchPluginHandler#computeLaunchPluginTransformerSet(Type, boolean, String,
 * TransformerAuditTrail)} 的第四个参数类型（{@code javap -p} 原文），语料里
 * {@code modernfix} 的常量池点着 {@code LaunchPluginHandler}（见 {@link LaunchPluginHandler}），
 * 所以本类型必须存在，否则那个签名声明不出来。
 *
 * <h2>对齐情况（{@code javap -p} 原文，modlauncher 10.0.9）</h2>
 *
 * <pre>
 * public class cpw.mods.modlauncher.TransformerAuditTrail
 *     implements cpw.mods.modlauncher.api.ITransformerAuditTrail {
 *   public cpw.mods.modlauncher.TransformerAuditTrail();
 *   public java.util.List&lt;cpw.mods.modlauncher.api.ITransformerActivity&gt; getActivityFor(java.lang.String);
 *   public void addReason(java.lang.String, java.lang.String);
 *   public void addPluginCustomAuditTrail(java.lang.String, cpw.mods.modlauncher.serviceapi.ILaunchPluginService,
 *       java.lang.String...);
 *   public void addPluginAuditTrail(java.lang.String, cpw.mods.modlauncher.serviceapi.ILaunchPluginService,
 *       cpw.mods.modlauncher.serviceapi.ILaunchPluginService$Phase);
 *   public void addTransformerAuditTrail(java.lang.String,
 *       cpw.mods.modlauncher.api.ITransformationService, cpw.mods.modlauncher.api.ITransformer&lt;?&gt;);
 *   public java.lang.String getAuditString(java.lang.String);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #addReason}、{@link #addPluginAuditTrail}、{@link #addPluginCustomAuditTrail}、
 * {@link #getAuditString}。语义按上游的观察结果：按**类名**分桶，每次 {@code addReason} 追加一条；
 * {@code getAuditString} 把该类的全部条目用 {@code ", "} 连起来（上游是把 activity 拼成一行给人读）。
 * 没有任何条目时 {@code getAuditString} 返回空串——上游对「这个类没有审计条目」的答案就是空，不是
 * {@code null}；这里照抄，调用方 {@code String.join} 不会炸。
 *
 * <p><b>没实现</b>（上游有、这里不声明）：
 * <ul>
 *   <li>{@code getActivityFor(String)} 与接口 {@code api.ITransformerAuditTrail}：返回元素的类型是
 *       {@code api.ITransformerActivity}，语料里零引用；补这一族要把 {@code ITransformerActivity} 的
 *       整条形状一起造出来；</li>
 *   <li>{@code addTransformerAuditTrail(String, ITransformationService, ITransformer)}：要
 *       {@code ITransformationService} 与 {@code ITransformer}，同属语料零引用的一族。</li>
 * </ul>
 *
 * <p>一句话：**「哪个类被谁改过」这一层的记账是真的；模组拿不到 element 级的 activity 对象，
 * 因为那一族的类型在语料里没人要。**
 */
public class TransformerAuditTrail {

    private final Map<String, List<String>> reasons = new LinkedHashMap<>();

    public void addReason(String className, String reason) {
        reasons.computeIfAbsent(requireName(className), key -> new ArrayList<>()).add(reason);
    }

    public void addPluginAuditTrail(String className, ILaunchPluginService plugin, ILaunchPluginService.Phase phase) {
        if (plugin == null) {
            throw new IllegalArgumentException("plugin 不得为空：审计条目的主语就是它");
        }
        addReason(className, "LAUNCH_PLUGIN " + plugin.name() + " " + phase);
    }

    public void addPluginCustomAuditTrail(String className, ILaunchPluginService plugin, String... reasons) {
        if (plugin == null) {
            throw new IllegalArgumentException("plugin 不得为空：审计条目的主语就是它");
        }
        StringBuilder text = new StringBuilder("CUSTOM ").append(plugin.name());
        for (String reason : reasons) {
            text.append(' ').append(reason);
        }
        addReason(className, text.toString());
    }

    /**
     * 上游 {@code public List<ITransformerActivity> getActivityFor(String)}（modlauncher 10.0.9，access=1）。
     *
     * <p>返回类型在字节码里擦除成 {@code java.util.List}，所以声明得出来；但元素类型
     * {@code cpw.mods.modlauncher.api.ITransformerActivity} 我们 deliberately 不建（{@code TransformerAuditTrail}
     * 的类注释写着那一族在语料里没有任何引用，建出来只会是一串什么也不做的壳）。
     * 返回空表会被读成「这个类没被任何变换碰过」——而事实是「我们答不出」。
     *
     * @throws UnsupportedOperationException 恒抛：{@code SHIM_MEMBER_UNIMPLEMENTED} + 理由
     */
    public List getActivityFor(String className) {
        throw new UnsupportedOperationException(
                dev.unimute.failure.CapabilityGapCodes.Code.SHIM_MEMBER_UNIMPLEMENTED.code()
                        + ": 本宿主不提供 ITransformerActivity（有的只是「类 → 理由」的文字账，见 getAuditString），"
                        + "getActivityFor(" + requireName(className) + ") 无处可答；返回空表会被读成「没人改过这个类」");
    }

    /** 上游对「这个类没有审计条目」的答案就是空串（不是 {@code null}）：调用方直接拼进日志即可。 */
    public String getAuditString(String className) {
        return String.join(", ", reasons.getOrDefault(requireName(className), List.of()));
    }

    private static String requireName(String className) {
        if (className == null || className.isBlank()) {
            throw new IllegalArgumentException("审计条目必须点名类：空类名说明调用方算错了归属");
        }
        return className;
    }
}
