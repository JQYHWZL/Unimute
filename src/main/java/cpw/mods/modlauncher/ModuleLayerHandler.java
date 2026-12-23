package cpw.mods.modlauncher;

import cpw.mods.modlauncher.api.IModuleLayerManager;
import java.lang.ModuleLayer;
import java.util.Optional;

/**
 * 上游 {@code modlauncher} 10.0.9 的 {@code cpw.mods.modlauncher.ModuleLayerHandler}：modlauncher 自己的
 * 四层模块体系（BOOT / SERVICE / PLUGIN / GAME）的装配者。
 *
 * <h2>谁会踩到它</h2>
 *
 * <p>语料证据：{@code modernfix-forge-5.28.9+mc1.20.1.jar} 的
 * {@code org/embeddedt/modernfix/core/launchplugin/CoreLaunchPluginService} 与
 * {@code org/embeddedt/modernfix/forge/classloading/ATInjector} 的常量池里点着
 * {@code cpw/mods/modlauncher/LaunchPluginHandler}（{@code Class #57}、{@code Class #210}），
 * 而 {@code LaunchPluginHandler} 的构造器描述符带着本类型：
 * {@code (Lcpw/mods/modlauncher/ModuleLayerHandler;)V}。缺了它，那个构造器签名根本写不出来。
 *
 * <h2>对齐情况（{@code javap -p} 原文，modlauncher 10.0.9）</h2>
 *
 * <pre>
 * public final class cpw.mods.modlauncher.ModuleLayerHandler implements cpw.mods.modlauncher.api.IModuleLayerManager {
 *   cpw.mods.modlauncher.ModuleLayerHandler();                 // 包内可见，不是公开面
 *   public cpw.mods.modlauncher.ModuleLayerHandler$LayerInfo buildLayer(
 *       cpw.mods.modlauncher.api.IModuleLayerManager$Layer,
 *       java.util.function.BiFunction&lt;java.lang.module.Configuration, java.util.List&lt;java.lang.ModuleLayer&gt;,
 *           cpw.mods.cl.ModuleClassLoader&gt;);
 *   public cpw.mods.modlauncher.ModuleLayerHandler$LayerInfo buildLayer(cpw.mods.modlauncher.api.IModuleLayerManager$Layer);
 *   public java.util.Optional&lt;java.lang.ModuleLayer&gt; getLayer(cpw.mods.modlauncher.api.IModuleLayerManager$Layer);
 *   public void updateLayer(cpw.mods.modlauncher.api.IModuleLayerManager$Layer,
 *       java.util.function.Consumer&lt;cpw.mods.modlauncher.ModuleLayerHandler$LayerInfo&gt;);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：{@link #getLayer}。本宿主没有 modlauncher 的四层模块体系——整个游戏跑在一个宿主
 * 类加载器下——所以每个层都答空。**「没有这一层」是事实，不是缺省值**：上游对「该层还没建好」的答案
 * 同样是 {@link Optional#empty()}，两者在这里是同一个答案，因为我们确实不建层。
 *
 * <p><b>没实现</b>（上游有、这里不声明）：
 * <ul>
 *   <li>{@code buildLayer(...)} 两条与 {@code updateLayer(...)}：它们的返回值与参数是
 *       {@code ModuleLayerHandler$LayerInfo}，而 {@code LayerInfo#cl()} 返回
 *       {@code cpw.mods.cl.ModuleClassLoader}——那是 modlauncher 自己的模块类加载器。语料里没有任何类
 *       引用这一族，把整条链补进来只会得到一串「能实例化但什么也不做」的壳；</li>
 *   <li>构造器保持上游的**包内可见**：模组拿不到本类的实例（上游也一样），所以这里不给公开构造器——
 *       给了反而会让人以为可以自己造一个层管理器。</li>
 * </ul>
 *
 * <p>结论：**类型与「没有这一层」的答案是真的；建层这件事我们不做，也不假装做过。**
 */
public final class ModuleLayerHandler implements IModuleLayerManager {

    ModuleLayerHandler() {
    }

    @Override
    public Optional<ModuleLayer> getLayer(Layer layer) {
        if (layer == null) {
            throw new IllegalArgumentException("layer 不得为空：上游按枚举查表，空值说明调用方算错了层");
        }
        return Optional.empty();
    }

    /**
     * 上游公开成员：建一层（由 {@code builder} 决定 Configuration 与父层）。
     *
     * <p>upstream: cpw.mods.modlauncher.ModuleLayerHandler#buildLayer(L…$Layer;Ljava/util/function/BiFunction;)L…$LayerInfo;
     *
     * <p>未实现：抛 {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。
     * 本宿主不建 modlauncher 的层，返回一个 {@code LayerInfo} 就等于谎报"层已建好"。
     */
    public LayerInfo buildLayer(Layer layer, java.util.function.BiFunction<java.lang.module.Configuration,
            java.util.List<ModuleLayer>, cpw.mods.cl.ModuleClassLoader> builder) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.ModuleLayerHandler#buildLayer(Lcpw/mods/modlauncher/api/IModuleLayerManager$Layer;Ljava/util/function/BiFunction;)Lcpw/mods/modlauncher/ModuleLayerHandler$LayerInfo;");
    }

    /** 上游公开成员：{@code buildLayer(Layer)} 的省略 builder 版本。未实现，同上。 */
    public LayerInfo buildLayer(Layer layer) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.ModuleLayerHandler#buildLayer(Lcpw/mods/modlauncher/api/IModuleLayerManager$Layer;)Lcpw/mods/modlauncher/ModuleLayerHandler$LayerInfo;");
    }

    /**
     * 上游公开成员：往已建好的层里补内容。
     *
     * <p>upstream: cpw.mods.modlauncher.ModuleLayerHandler#updateLayer(L…$Layer;Ljava/util/function/Consumer;)V
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。层不存在，静默不更新会让调用方以为补进去了。
     */
    public void updateLayer(Layer layer, java.util.function.Consumer<LayerInfo> update) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.ModuleLayerHandler#updateLayer(Lcpw/mods/modlauncher/api/IModuleLayerManager$Layer;Ljava/util/function/Consumer;)V");
    }

    /** 上游 {@code ModuleLayerHandler$LayerInfo}：建好的一层 + 它的类加载器。 */
    record LayerInfo(ModuleLayer layer, cpw.mods.cl.ModuleClassLoader cl) {
    }

    /**
     * 上游 {@code ModuleLayerHandler$PathOrJar}：一个模块来源，要么是路径、要么已经是 jar。
     *
     * <p>已实现：record 分量与访问器；{@code from(...)} 两个工厂与 {@code build()} 未实现（抛
     * {@code SHIM_MEMBER_UNIMPLEMENTED}），因为 {@code build()} 要真去打开 {@code SecureJar}。
     */
    record PathOrJar(cpw.mods.modlauncher.api.NamedPath path, cpw.mods.jarhandling.SecureJar jar) {

        static PathOrJar from(cpw.mods.jarhandling.SecureJar jar) {
            return new PathOrJar(null, jar);
        }

        static PathOrJar from(cpw.mods.modlauncher.api.NamedPath path) {
            return new PathOrJar(path, null);
        }

        cpw.mods.jarhandling.SecureJar build() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.ModuleLayerHandler.PathOrJar#build()Lcpw/mods/jarhandling/SecureJar;");
        }
    }
}
