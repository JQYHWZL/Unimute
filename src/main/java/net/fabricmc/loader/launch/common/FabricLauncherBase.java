package net.fabricmc.loader.launch.common;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.launch.common.FabricLauncherBase}。
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p -s}——一个私有字段
 * {@code parent}、一个公开无参构造器、静态 {@code getClass(String)} 与 {@code getLauncher()}、
 * 以及实现 {@link FabricLauncher} 的八个方法；共 11 个成员。
 *
 * <p><b>上游的一条关键事实</b>（源码 {@code FabricLauncherBase.java}）：
 * {@code getLauncher()} **每次返回一个新实例**，它自己不是单例，所有能力来自它内部的
 * {@code parent} 与 {@code FabricLoader.getInstance()}。所以这里照抄「每次新实例」而不是做一个静态单例——
 * 模组若拿两次 {@code getLauncher()} 做 {@code ==} 比较，单例会让它走另一条分支。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@link #getClass(String)}：实现，等价于上游（{@code Class.forName} 走目标加载器、初始化）。</li>
 *   <li>{@link #getLauncher()}：实现，返回新实例。</li>
 *   <li>{@link #getTargetClassLoader()}：实现。答案分三步取，每一步都是可命名的事实：
 *       宿主加载器已登记就用它（{@code HostLoaderHandle}，即定义模组与游戏类的那个）；
 *       否则用线程上下文加载器（宿主跑入口点时设的就是它）；
 *       否则用本类所属加载器。<b>不返回 null</b>：{@code Class.forName} 拿到 null 会走 bootstrap，
 *       结果是「任何模组类都找不到」，而症状看起来像模组缺类。</li>
 *   <li>{@link #getEnvironmentType()}、{@link #isDevelopment()}：实现，转发
 *       {@link FabricLoader#getInstance()} 的同一答案（侧别与开发标志只能有一处来源）。</li>
 *   <li>{@link #getResourceAsStream(String)}：实现，走目标加载器——与上游「转发 parent」同一个语义。</li>
 *   <li>{@link #propose(URL)}：实现——目标是我们自己的宿主加载器时转发
 *       {@link dev.unimute.host.HostClassLoader#propose}（它本来就是 {@code URLClassLoader}，
 *       {@code addURL} 是 {@code protected}，只能在自己的类里开这个口）。目标不是它时仍抛缺口码：
 *       别人家的加载器没有公开入口能加，装作加了会让模组以为依赖已经在类路径上。</li>
 *   <li>{@link #getLoadTimeDependencies()}：实现——同上，取目标加载器自己的 URL 列表；
 *       不是 {@code URLClassLoader} 时抛缺口码，不许返回空表（空表会被读成「没有依赖」）。</li>
 *   <li>{@link #isClassLoaded(String)}：实现——转发 {@link dev.unimute.host.HostClassLoader#isDefined}
 *       （{@code ClassLoader#findLoadedClass}，两条定义路径都算在内）。目标不是我们的加载器时抛缺口码。</li>
 *   <li>{@link #getClassByteArray(String, boolean)}：实现——转发
 *       {@link dev.unimute.host.HostClassLoader#classBytes}：{@code runTransformers=false} 给原字节、
 *       {@code true} 给「现在定义会进 JVM 的那份」，与真正定义走同一条补丁+注入链。取不到折成
 *       {@link java.io.IOException}（上游这个签名报的就是 IO 形态）。</li>
 * </ul>
 */
@Deprecated
public class FabricLauncherBase implements FabricLauncher {

    /** 上游同样是无参公开构造器：模组会 {@code new FabricLauncherBase()} 后再调成员。 */
    public FabricLauncherBase() {
    }

    /** 按名取类并初始化，走目标加载器（上游：{@code Class.forName(name, true, getLauncher().getTargetClassLoader())}）。 */
    public static Class<?> getClass(String className) throws ClassNotFoundException {
        return Class.forName(className, true, getLauncher().getTargetClassLoader());
    }

    /** 取启动器视图；上游每次返回**新实例**，这里保持一致。 */
    public static FabricLauncher getLauncher() {
        return new FabricLauncherBase();
    }

    @Override
    public void propose(URL url) {
        ClassLoader target = getTargetClassLoader();

        if (target instanceof dev.unimute.host.HostClassLoader host) {
            // 我们自己的宿主加载器就是一个 URLClassLoader，addURL 是 protected，只能在它自己身上开公开口。
            host.propose(url);

            return;
        }

        throw unimplemented("propose(URL)", "运行期把 URL 加进类路径",
                "把 URL 加进加载器只有 URLClassLoader#addURL 这一条路，而它是 protected——"
                        + "从外部调不到，反射又要 --add-opens；目标加载器是 "
                        + target.getClass().getName() + "，不是我们的宿主加载器（url=" + url + "）");
    }

    @Override
    public EnvType getEnvironmentType() {
        return FabricLoader.getInstance().getEnvironmentType();
    }

    @Override
    public boolean isClassLoaded(String name) {
        ClassLoader target = getTargetClassLoader();

        if (target instanceof dev.unimute.host.HostClassLoader host) {
            // 「已经定义过吗」由加载器自己答（ClassLoader#findLoadedClass）：我们主动 define 与 findClass
            // 定义的两条路都在它里面，自建一张表只记得到前一条。
            return host.isDefined(name);
        }

        throw unimplemented("isClassLoaded(String)", "一张「哪些类由启动器加载过」的登记表",
                "目标加载器是 " + target.getClass().getName() + "，它不回答「这个类定义了没有」，"
                        + "我们也不该替它猜（name=" + name + "）");
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        return getTargetClassLoader().getResourceAsStream(name);
    }

    @Override
    public ClassLoader getTargetClassLoader() {
        if (dev.unimute.host.HostLoaderHandle.present()) {
            return dev.unimute.host.HostLoaderHandle.get();
        }

        ClassLoader context = Thread.currentThread().getContextClassLoader();

        if (context != null) {
            return context;
        }

        return FabricLauncherBase.class.getClassLoader();
    }

    /**
     * 上游语义：{@code runTransformers=true} 给「变换之后」的字节，{@code false} 给 jar 里的原字节。
     *
     * <p>两条答案都来自宿主加载器同一条链（{@link dev.unimute.host.HostClassLoader#classBytes}）：
     * 「变换后的字节」只能是「如果现在定义它，JVM 会拿到的那份」，另造一条路就会与真正定义的那份分叉。
     * 取不到时抛 {@link IOException}——上游这个签名报的就是 IO 形态（{@code Could not find class}）。
     */
    @Override
    public byte[] getClassByteArray(String name, boolean runTransformers) throws IOException {
        ClassLoader target = getTargetClassLoader();

        if (target instanceof dev.unimute.host.HostClassLoader host) {
            try {
                return host.classBytes(name, runTransformers);
            } catch (ClassNotFoundException absent) {
                throw new IOException(absent.getMessage(), absent);
            }
        }

        throw unimplemented("getClassByteArray(String, boolean)", "按名取字节（含是否过注入变换器的语义）",
                "目标加载器是 " + target.getClass().getName() + "，它的字节只有它自己拿得出来（name="
                        + name + ", runTransformers=" + runTransformers + "）");
    }

    @Override
    public boolean isDevelopment() {
        return FabricLoader.getInstance().isDevelopmentEnvironment();
    }

    @Override
    public Collection<URL> getLoadTimeDependencies() {
        ClassLoader target = getTargetClassLoader();

        if (target instanceof URLClassLoader) {
            List<URL> urls = new ArrayList<>();
            java.util.Collections.addAll(urls, ((URLClassLoader) target).getURLs());
            return urls;
        }

        throw unimplemented("getLoadTimeDependencies()", "加载期依赖清单",
                "目标加载器不是 URLClassLoader（" + target.getClass().getName() + "），空表会被读成「没有依赖」");
    }

    /** 唯一的缺口出口：带码 + 说清是哪一件没做、为什么。 */
    private static UnsupportedOperationException unimplemented(String member, String capability, String why) {
        String subject = "FabricLauncherBase#" + member;
        dev.unimute.host.RegistryBridge.shimMemberUnimplemented("fabric-loader", subject, capability);
        return new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                        + " " + subject + " 需要" + capability + "，宿主还没有这一块：" + why + "。");
    }
}
