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

    /**
     * 上游公开成员：取某个类的 element 级 activity 列表。
     *
     * <p>upstream: cpw.mods.modlauncher.TransformerAuditTrail#getActivityFor(Ljava/lang/String;)Ljava/util/List;
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）——本类只存"一行一句"的 reason 文本，
     * 没有 element 级 activity 对象；返回空表会被读成"这个类没有任何变换"。
     */
    public java.util.List<cpw.mods.modlauncher.api.ITransformerActivity> getActivityFor(String className) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformerAuditTrail#getActivityFor(Ljava/lang/String;)Ljava/util/List;");
    }

    /**
     * 上游公开成员：登记"某服务的某个变换器改了这个类"。
     *
     * <p>upstream: cpw.mods.modlauncher.TransformerAuditTrail#addTransformerAuditTrail(Ljava/lang/String;Lcpw/mods/modlauncher/api/ITransformationService;Lcpw/mods/modlauncher/api/ITransformer;)V
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要落这一条得先有 element 级 activity 的形状。
     */
    public void addTransformerAuditTrail(String className,
            cpw.mods.modlauncher.api.ITransformationService service,
            cpw.mods.modlauncher.api.ITransformer<?> transformer) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformerAuditTrail#addTransformerAuditTrail(Ljava/lang/String;Lcpw/mods/modlauncher/api/ITransformationService;Lcpw/mods/modlauncher/api/ITransformer;)V");
    }

    /**
     * 上游 {@code TransformerAuditTrail$TransformerActivity}：element 级的一条审计活动。
     *
     * <p>upstream: cpw.mods.modlauncher.TransformerAuditTrail$TransformerActivity
     * （{@code (ITransformerActivity$Type, String...)} → {@code getContext()}/{@code getType()}/{@code getActivityString()}）
     *
     * <p>已实现：无。
     * 未实现：构造器与三个访问器 —— 抛 {@code UnsupportedOperationException}
     * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。本类的 reason 文本记账是真的，但 element 级对象没有承载。
     */
    static final class TransformerActivity implements cpw.mods.modlauncher.api.ITransformerActivity {

        TransformerActivity(cpw.mods.modlauncher.api.ITransformerActivity.Type type, String... context) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformerAuditTrail.TransformerActivity#<init>(Lcpw/mods/modlauncher/api/ITransformerActivity$Type;[Ljava/lang/String;)V");
        }

        @Override
        public String[] getContext() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformerAuditTrail.TransformerActivity#getContext()[Ljava/lang/String;");
        }

        @Override
        public cpw.mods.modlauncher.api.ITransformerActivity.Type getType() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformerAuditTrail.TransformerActivity#getType()Lcpw/mods/modlauncher/api/ITransformerActivity$Type;");
        }

        @Override
        public String getActivityString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformerAuditTrail.TransformerActivity#getActivityString()Ljava/lang/String;");
        }
    }
    // region generated by tools/shim-gen from cpw.mods:modlauncher:10.0.9 sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81；不要手改，改请改生成器
    public TransformerAuditTrail() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.TransformerAuditTrail#<init>()V");
    }
    // endregion generated by tools/shim-gen
}
