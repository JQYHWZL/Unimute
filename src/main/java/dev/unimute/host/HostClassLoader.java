package dev.unimute.host;

import dev.unimute.host.patch.HostPatchDump;
import dev.unimute.failure.HostCodes;
import dev.unimute.inject.MemberNameSyntax;
import dev.unimute.preflight.host.HostClassView;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import java.io.InputStream;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * 宿主类加载器：从宿主 jar 里定义游戏类，并优先使用注入层返回的**变换后字节**。
 *
 * <p>为什么需要它：注入改的是宿主类（{@code net.minecraft.*}），这些类不能从 JVM 的 classpath 上先被
 * 加载掉——一旦先加载，变换后的字节就永远没机会上场。所以宿主类只由本加载器定义，模组类由各自的
 * {@link ModClassLoader} 定义，它们的父是本加载器。
 *
 * <p><b>两个工厂的父加载器不同，差别是实打实的</b>（早先这里写「父加载器是平台加载器」，
 * 与下面第三域的「第三方库唯一主人是 app 加载器」自相矛盾）：
 * <ul>
 *   <li>{@link #open}：父 = **平台加载器**。{@code java.*} 正常，但 netty / gson / slf4j 这些在 app 加载器上的
 *       第三方库**一条都解析不到**——需要第三方库的调用方不许走这条；</li>
 *   <li>{@link #openRemapped}：父 = 本类所属的 **app 加载器**（{@code OUR_CLASSES}），第三方库可解析，
 *       这也是类头第三域所指的那条路。</li>
 * </ul>
 * 两条路都在构造前打一行 {@code host-loader parent=… path=…}，让「本次走的是哪条路」在日志里可见，
 * 不靠读代码推。
 *
 * <p><b>可见性是双向的</b>（2026-11-30 修，起因是 Sodium 的真崩溃）：注入会把模组的代码合进宿主类
 * （{@code @Overwrite} 进 {@code class_8251}），那段字节在运行期由**本加载器**解析它的引用，所以
 * 「模组看得见宿主类」不够——宿主类里的注入代码引用模组自己的类时，也必须解析得到。做法是
 * {@link #exposeModClasses(Map)}：本加载器在按名解析时，非独占、非平台、非我们自己的类交给模组加载器，
 * 拿到的是**模组加载器定义的那个 {@code Class} 实例**（不是复制字节、不是第二份定义）——
 * 复制字节会让同一个类有两个类型身份，{@code instanceof}/强转会静默失败，比现在的失败难查得多。
 * 类查找入口只有 {@link #loadClass(String, boolean)} 一个，不存在第二条同样拼名字的路。
 *
 * <p><b>三个解析域，判据写死在这里</b>（真启动实测：{@code class "net.minecraft.client.main.Main$2"'s
 * signer information does not match}——同一 package 里一半的类来自签名 jar、一半来自我们的定义，
 * JVM 的 {@code checkCerts} 直接拒绝）：
 *
 * <ol>
 *   <li><b>宿主独占包</b>（{@link #EXCLUSIVE_PREFIXES} = {@link #IDENTITY_PREFIXES} ∪
 *        {@link #MOD_FIRST_PREFIXES}）：{@code net.minecraft.**}、{@code com.mojang.**}
 *       与我们的垫片包，字节只由本加载器给出，<b>永不委派父加载器</b>。找不到字节就带码失败
 *       （{@link HostCodes#HOST_CLASS_ABSENT}），不回落——回落正是混源的来源：同一包里一部分类带 signer、一部分不带。
 *       其中**模组优先族**（{@code net/fabricmc/fabric/**} 这类上游当模组发的 API 面）先问模组装载器，
 *       模组里没有这个类才由我们出字节；身份族（{@code net/fabricmc/api/**}、事件总线、mixin 引擎）
 *       即使模组自带同名类也仍由我们作答。</li>
 *   <li><b>平台包</b>（{@link #PLATFORM_PREFIXES}）：{@code java.**}、{@code javax.**}、{@code jdk.**}、
 *       {@code sun.**}、{@code com.sun.**} 一律委派父加载器。<b>这是正确路径，不是回落</b>：那是 JDK，
 *       我们既没有也不该有它们的字节；把 {@code java.*} 也做成 child-first，第一个 {@code String} 就会
 *       因为「本该由我们提供却找不到」被拒，等于从混源问题变成什么都加载不了。带码失败只用于
 *       「本该由我们提供字节却找不到」的类。</li>
 *   <li><b>其余第三方库</b>（netty、gson、log4j…）：<b>只有一个主人</b>——父加载器，也就是 JVM 的 app
 *       加载器（启动 classpath 上那批库 jar）。本加载器不为它们另建加载器：同一批 jar 在两条链上各有一份，
 *       同一个名字就有两个 Class（真机 {@code org/slf4j/MarkerFactory}）。父层给不出才失败。</li>
 * </ol>
 *
 * <p>另有一条不变量让 signer 问题在源头消失：本加载器<b>只定义自己读出来的字节</b>，一次都不让
 * {@code URLClassLoader} 从 jar URL 自己 define——那条路会把类挂到 jar 位置上，签名 jar 上那份
 * {@code CodeSource} 就是证书。我们自己 define 时挂的是一份**有位置、无证书**的域
 * （{@code new CodeSource(位置, (Certificate[]) null)}）：证书集恒为 {@code null}，
 * {@code getSigners()} 与 {@code getCertificates()} 都是 {@code null}，于是 {@code ClassLoader.checkCerts}
 * 没有可比对的东西，那个 {@code SecurityException} 无从产生。
 *
 * <p><b>为什么必须给位置</b>：位置为 null 时，模组读
 * {@code Minecraft.class.getProtectionDomain().getCodeSource().getLocation()} 会在自己的入口点里
 * 撞 {@code NullPointerException}（与 {@link ModClassLoader} 里那段同一个病）。位置取的是本加载器
 * 服务的那份 jar（重映射路径下就是原版客户端 jar，宿主 jar 路径下就是宿主 jar）。
 *
 * <p>能力边界（写出来而不是藏着）：变换后的宿主字节码里若有对**模组侧 handler 类**的引用，
 * 本加载器看不见那些类——那是下一层的联合加载问题，不在本轮的字节使用路径上。
 *
 * <p>读取宿主 jar 时跳过 {@code META-INF/}（签名 {@code *.SF/*.RSA/*.DSA/*.EC}、multi-release 变体），
 * 我们不做签名校验，也不把签名条目当类字节；同时跳过 {@code META-INF/versions/} 下的类条目，
 * 与 {@code HostClassIndex} 的边界一致：制品的体积限制不因为这里换了读者而放宽。
 */
public final class HostClassLoader extends URLClassLoader implements ClassDefiner {

    /** 读入宿主 jar 的字节总量上限：宿主 jar 是可信输入，但没有理由不设上限。 */
    static final long MAX_HOST_BYTES = 256L * 1024 * 1024;

    /** 我们自己的类所在的包前缀：这些类只由应用加载器定义，本加载器只做转发。 */
    private static final String OUR_PACKAGE = "dev/unimute/";

    /** 垫片包前缀：这些类要解析 MC 类型，因此必须由本加载器定义（应用加载器会把它们接到签名 jar 上）。 */
    private static final String BUILTIN_PACKAGE = "dev/unimute/host/builtin/";

    /**
     * 垫片实现包：这些类实现的是 {@code net/minecraftforge/**} 等上游类型，必须由**同一个**加载器定义，
     * 否则「它实现的接口」与「模组看到的接口」是两个不同的 {@code Class}，跨模组登记就是一个
     * {@code IllegalAccessError}。所以它和上游包前缀一起进独占表。
     */
    private static final String SHIM_IMPL_PACKAGE = "dev/unimute/host/shims/";

    /**
     * **我们真的持有字节**的垫片前缀：字节取自我们自己的编译产物，并且只由本加载器 define。
     *
     * <p>为什么这张表必须独立于 {@link #EXCLUSIVE_PREFIXES}：那张表回答「谁定义」，这张回答「字节从哪儿来」。
     * 两者混成一张，就会出现「宣布了独占、却取不到字节」的空洞——真实事故里 {@code org/spongepowered/}
     * 在独占表里、字节源却只认 {@code dev/unimute/host/builtin/}，于是 {@code CallbackInfo} 五条来源全空，
     * 注入进原版方法的代码第一次链接就 {@code NoClassDefFoundError}。
     *
     * <p>约束由 {@code HostShimSourceTest} 守：这张表必须是 {@link #EXCLUSIVE_PREFIXES} 的子集，
     * 且每一个前缀下真的有类文件。
     */
    /** 版本 → 垫片前缀的唯一配置（运行期与编译期 build.gradle 同读一份，见 docs/compile-line-split.md）。 */
    private static final String SHIM_LINES_RESOURCE = "/dev/unimute/host/shim-lines.properties";

    private static final java.util.Properties SHIM_LINES = loadShimLines();

    private static final List<String> SHIM_BASE_PREFIXES = shimPrefixesFrom("base");

    private static java.util.Properties loadShimLines() {
        java.util.Properties lines = new java.util.Properties();
        try (InputStream input = HostClassLoader.class.getResourceAsStream(SHIM_LINES_RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("缺少垫片版本线配置资源 " + SHIM_LINES_RESOURCE);
            }
            lines.load(input);
            return lines;
        } catch (IOException failure) {
            throw new IllegalStateException("读不了垫片版本线配置 " + SHIM_LINES_RESOURCE, failure);
        }
    }

    private static List<String> shimPrefixesFrom(String key) {
        String raw = SHIM_LINES.getProperty(key);
        if (raw == null) {
            throw new IllegalStateException("垫片版本线配置缺键 " + key + "（" + SHIM_LINES_RESOURCE + "）");
        }
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String token : raw.split(",")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if ("@base".equals(trimmed)) {
                out.addAll(SHIM_BASE_PREFIXES);
            } else {
                out.add(trimmed);
            }
        }
        return List.copyOf(out);
    }

    /** 1.20.1 线的基础垫片前缀表：字节来源判据与 {@code HostShimSourceTest} 都按它核对。 */
    static final List<String> SHIM_PREFIXES = SHIM_BASE_PREFIXES;

    /**
     * 目标 MC 版本 → 垫片前缀表：读 {@code shim-lines.properties} 里该版本线的那一行。
     *
     * <p>按目标版本取，而不是把 {@code net/neoforged/} 直接塞进 {@link #SHIM_PREFIXES}：那张基准表是
     * 1.20.1 的类加载路径——{@code net/neoforged/} 进去之后，1.20.1 目标解析这个命名空间会拿到我们的
     * 1.21.1 垫片，把「这条线根本没有 NeoForge 命名空间」伪装成「装上了」。
     */
    static List<String> shimPrefixesFor(String targetMcVersion) {
        String key = "line." + targetMcVersion;
        if (SHIM_LINES.containsKey(key)) {
            return shimPrefixesFrom(key);
        }
        // 未单列的版本线给什么前缀由配置的 fallback 键决定，不在 Java 里写死回退分支（R5 单一来源）。
        // fallback 键也缺时 shimPrefixesFrom 抛 IllegalStateException 拒绝（不静默按基准表放行）。
        return shimPrefixesFrom("fallback");
    }

    /**
     * 身份族：**垫片独占**的包前缀（内部名形态）。这一族回答「谁在加载你」——模组入口接口
     * （{@code net/fabricmc/api/}）、加载器自称（{@code net/fabricmc/loader/}）、事件总线与 FML 生命周期
     * （{@code net/minecraftforge/eventbus/}、{@code net/minecraftforge/fml/}）、版本身份
     * （{@code net/minecraftforge/versions/}）、mixin 引擎（{@code org/spongepowered/}）、
     * 游戏本体与 Mojang 侧运行期库，以及我们自己的垫片实现。
     *
     * <p>为什么这些**即使模组自带同名类也必须由我们作答**：模组按这些类型分支
     * （{@code instanceof ModInitializer}、{@code IEventBus} 的类型身份、{@code CallbackInfo} 的描述符）。
     * 被模组自带的那一份顶掉，等于把「谁在加载」交回上游，违反唯一主导原则。
     *
     * <p>广义的两项 {@code net/fabricmc/} 与 {@code net/minecraftforge/} 留在表里当**未定子树的兜底**：
     * 判据写不出的前缀（{@code net/minecraftforge/network} 这类）按现状独占。{@link #MOD_FIRST_PREFIXES}
     * 里那几项是从这两项里**开出来的口子**，判定时先判那一张。
     */
    static final List<String> IDENTITY_PREFIXES = List.of(
            "net/minecraft/", "com/mojang/", "net/neoforged/",
            "net/fabricmc/", "net/minecraftforge/",
            "org/spongepowered/", BUILTIN_PACKAGE, SHIM_IMPL_PACKAGE);

    /**
     * 模组优先族：**模组自带时以模组为准**，垫片只作兜底。
     *
     * <p>判据是「上游把这一面当模组发」：Fabric API 本身是一个独立模组（{@code net/fabricmc/fabric/**}
     * 自带事件 API 与 mixin），Forge 的 {@code common/capabilities/items/fluids/registries} 是发给模组用的
     * API 面——模组自带的那一份就是同一份契约的模组侧实现，比我们的桩新。
     *
     * <p>这一族**必须先于** {@link #IDENTITY_PREFIXES} 判定：它们的父前缀在身份族里是兜底项，
     * 先判身份族会让这里的口子永远打不开（装 fabric-api 之后模组从 {@code net.fabricmc.fabric.**}
     * 拿到我们带 {@code SHIM_MEMBER_UNIMPLEMENTED} 的桩，正是这么来的）。
     */
    static final List<String> MOD_FIRST_PREFIXES = List.of(
            "net/fabricmc/fabric/",
            "net/minecraftforge/common/",
            "net/minecraftforge/capabilities/",
            "net/minecraftforge/items/",
            "net/minecraftforge/fluids/",
            "net/minecraftforge/registries/");

    /**
     * 由本加载器独占定义的包前缀（内部名形态）= {@link #IDENTITY_PREFIXES} ∪ {@link #MOD_FIRST_PREFIXES}。
     *
     * <p>判据是「这个包里的类一定由我们提供字节」：游戏本体、Mojang 侧的运行时库、以及全部兼容垫片。
     * 交集为空才谈得上「同一 package 两种来源」，这里把交集直接排成空集。
     * 「模组优先族先问模组装载器」这件事只发生在 {@link #loadClass}，不是把表拆散：这张表仍然是
     * 「由谁定义」的唯一答案来源，{@link #SHIM_PREFIXES} 的子集关系也仍然靠它守。
     */
    static final List<String> EXCLUSIVE_PREFIXES = concat(IDENTITY_PREFIXES, MOD_FIRST_PREFIXES);

    /**
     * **由应用加载器定义、本加载器只转发**的垫片族：一个名字一个定义者。
     *
     * <p>为什么必须这样：这几族是「会被模组侧强转的对象类型」（{@code ModContainer}、{@code ModMetadata}、
     * {@code ObjectShare}、{@code SemanticVersion}…），而我们自己的实现类
     * （{@code dev.unimute.host.FabricModIndex} 这类）由应用加载器定义。宿主再 define 一份，
     * 同一个名字就有两个 {@code Class}：模组按自己那份强转、我们按自己那份实现，运行期是
     * {@code ClassCastException: dev.unimute.host.FabricModIndex$Container cannot be cast to
     * net.fabricmc.loader.api.ModContainer}——**报错里两个名字一模一样**，那正是两份定义的指纹
     * （真机 head {@code 57c46bb2}，172 的 `fabric-api` 单件与三件组合全部 REFUSED）。
     *
     * <p>**只收闭包 MC-free、且不引用宿主侧实现包的族**（两条都由
     * {@code ShimDefinedByOneLoaderTest#delegatedFamiliesReferenceOnlyApplicationVisibleTypes} 机械check）：
     * <ul>
     *   <li>{@code net/fabricmc/api/} 必须与 {@code loader/} 同时进来——后者的
     *       {@code ModEnvironment}/{@code FabricLoader#getEnvironmentType} 返回前者定义的 {@code EnvType} 枚举，
     *       分开定义会让模组的 {@code == EnvType.CLIENT} 静默变假；</li>
     *   <li>{@code net/minecraftforge/eventbus/} **不能**进来：它的 {@code EventBus} 垫片引用
     *       {@code dev/unimute/host/shims/ForgeEventBus}（宿主定义、持有订阅表），搬进应用加载器就是第二份事件总线状态；</li>
     *   <li>{@code net/minecraftforge/fml/} 与 {@code versions/} 不能进来：经
     *       {@code fml/common/Mod.java:59} 的 {@code MinecraftForge.EVENT_BUS} 传递到 MC 密集的 {@code common/**}。</li>
     * </ul>
     *
     * <p>这两个前缀仍被 {@link #EXCLUSIVE_PREFIXES} 的广义项覆盖——表没拆，
     * 只是「谁 define」换成应用加载器（见 {@link #defineByApplicationLoader}）。
     */
    static final List<String> APP_DEFINED_SHIM_PREFIXES = List.of(
            "net/fabricmc/api/",
            "net/fabricmc/loader/");

    /**
     * 由原版 jar 提供的命名空间：这里的类**必须**过改写器，字节从别处来就是绕过了它。
     *
     * <p>与 {@link #EXCLUSIVE_PREFIXES} 的区别是「谁定义」与「字节从哪来」的区别：垫片包
     * （{@code net/fabricmc/**} 等）也由本加载器独占定义，但它们是我们自己写的字节，不含混淆名，
     * 因此不在这一族里。库 jar 的 {@code com.mojang.brigadier} 等同样不算——它们名字本来就是明文，
     * 也不会引用游戏内部的混淆类型；分了这一族才能只在真正该改写的地方要求改写。
     */
    static final List<String> GAME_NAMESPACE_PREFIXES = List.of("net/minecraft/", "com/mojang/");

    /**
     * 明确不支持的垫片子树：{@code org/spongepowered/asm/launch/**}（{@code MixinTweaker}、
     * {@code MixinPlatformAgentFMLLegacy} 等）来自第三方 mixin 包，它们引用
     * {@code net/minecraft/launchwrapper/**}——那是 1.12 时代的入口，1.20.1 根本没有这些类。
     *
     * <p>这类类**永远不可能链接成功**，把它们端上桌只是把一个必然失败的入口伪装成「支持」。
     * 所以从独占包字节里剔掉：真有模组来要，得到的是 {@code HOST_CLASS_ABSENT} 并点名类名——
     * 那是**正确的失败形态**（不是我们崩，也不是模组错了，是这个入口在 1.20.1 不存在），
     * 而不是一个注定在链接期炸掉的定义。
     */
    static final List<String> UNSUPPORTED_SHIM_PREFIXES = List.of("org/spongepowered/asm/launch/");

    /**
     * 不支持的子树里仍由我们垫着的那一格：{@code org/spongepowered/asm/launch/platform/container/**}
     * （{@code IContainerHandle} 及其容器实现，源码在 {@code src/main/java/org/spongepowered/...}，带
     * {@code upstream:} 凭据）。
     *
     * <p>与 {@link #UNSUPPORTED_SHIM_PREFIXES} 的判据分开：整棵 {@code launch/} 仍不进
     * {@code readExclusiveLibraryClasses}（{@code MixinTweaker} 这类入口引用 1.12 的 launchwrapper，
     * 端上去必然链接失败，冻结用例 {@code UnsupportedShimBoundaryTest} 也钉着这一条）；但
     * {@code container/} 这一格本身不引用 launchwrapper，BadOptimizations 的 mixin 插件引用了
     * {@code IContainerHandle}，把它当成不支持只会制造一条假缺类。字节只从我们自己的垫片产物取。
     */
    static final List<String> SUPPORTED_LAUNCH_CONTAINER_PREFIXES =
            List.of("org/spongepowered/asm/launch/platform/container/");

    /**
     * 只存在于库 jar 的 {@code com.mojang} 前缀（内部名形态）：启动摘要里逐条报出「归宿主命名空间」的那四个。
     *
     * <p>为什么单独列出来而不是只留 {@code com/mojang/}：客户端 jar 自带 {@code com.mojang.blaze3d}、
     * {@code com.mojang.realmsclient}，而 brigadier、datafixerupper（serialization + datafixers）、authlib
     * 只在 {@code libraries/} 里。同一个 package 前缀下两种来源正是「同包混源」的形状，因此它们同样由本加载器
     * 读字节、自己 define。这份清单是摘要行的唯一来源，人手抄一份到日志格式里就是第二份真值。
     */
    static final List<String> HOST_NAMESPACE_LIBRARY_PREFIXES = List.of(
            "com/mojang/brigadier/",
            "com/mojang/serialization/",
            "com/mojang/datafixers/",
            "com/mojang/authlib/");

    /** 归属行的 {@code owner=} 取值：这些前缀的定义权在宿主加载器，不在父层。 */
    static final String HOST_NAMESPACE_OWNER = "HOST";

    /** 归属行的 {@code reason=} 取值：一句话说清为什么必须独占。 */
    static final String HOST_NAMESPACE_REASON = "单一定义避免同包混源";

    /**
     * 桥接包：接口与它的实现必须由**同一只加载器**回答，否则 {@code ServiceLoader} 的
     * {@code isAssignableFrom} 失败，报 {@code ServiceConfigurationError: … not a subtype}
     * （真机：{@code org.slf4j.spi.SLF4JServiceProvider} 由两只加载器各答一份，{@code LogUtils} 的
     * {@code <clinit>} 因此 {@code ExceptionInInitializerError}，之后所有线程 {@code NoClassDefFoundError}）。
     *
     * <p>所以这一族**只走父加载器（app）那一级**：不进 bundled（入口 jar），也不进模组。
     * 这是「一个名字一只加载器」的判据，不是版本偏好。
     */
    static final List<String> BRIDGE_PREFIXES = List.of(
            "org/slf4j/", "org/apache/logging/", "org/apache/log4j/");

    /**
     * 随本加载器源码一起编译进入口 jar 的上游库包前缀（不是外置第三方坐标 jar）：`org/apache/maven/` 下的
     * maven-artifact 3.8.5 是垫片公开签名的一部分（{@code IModInfo.ModVersion#getVersionRange} 返回
     * {@code org.apache.maven.artifact.versioning.VersionRange}），由应用加载器（入口 jar）定义。
     *
     * <p>同样进来的还有 {@code com/electronwill/}：night-config 3.6.4 整族源码在
     * {@code src/main/java/com/electronwill/nightconfig/**}，由入口 jar 提供唯一一份实现。它必须在**所有**
     * 加载器上父优先——模组（create-fabric / createaddition）自己的 jar-in-jar 里也带着一份
     * {@code com_electronwill_night-config_core}、{@code _toml} 嵌套件；若由模组装载器 child-first 定义，
     * 宿主垫片（{@code ForgeConfigSpec}）与模组代码拿到的就是两个同名 {@code Class}，
     * {@code instanceof}/{@code isInstance} 与静态状态（{@code TomlFormat} 的单例表）当场分裂。
     *
     * <p>为什么单列一条而不是靠父加载器：{@link #open} 的父是平台加载器，它答不上入口 jar 里的类。
     * 不把这条说清，宿主垫片（{@code ModVersionView}）的链接就会在无映射路径上撞
     * {@code HOST_CLASS_ABSENT: org.apache.maven.artifact.versioning.ArtifactVersion}；这里的判据是
     * 「这些类由 OUR_CLASSES 独占定义」，与 {@code dev/unimute/**} 同一条规矩，不产生第二份定义。
     */
    static final List<String> VENDORED_LIBRARY_PREFIXES = List.of("org/apache/maven/", "com/electronwill/");

    /** 平台包：JDK 自己的类，必须委派父加载器，不参与「须由我们定义」那一栏。 */
    static final List<String> PLATFORM_PREFIXES = List.of("java/", "javax/", "jdk/", "sun/", "com/sun/");

    /** 读类字节时一律跳过的目录：签名条目、multi-release 变体、清单都不算类。 */
    private static final String META_INF = "META-INF/";

    /** 创建本加载器的那个加载器：注入处理器在运行期引用的 {@code dev.unimute.**} 由它提供。 */
    private static final ClassLoader OUR_CLASSES = Objects.requireNonNull(
            HostClassLoader.class.getClassLoader(), "HostClassLoader 必须由应用加载器定义，否则没有可转发的目标");

    /**
     * 当前生效的宿主类加载器（最近构造且尚未关闭的那一只）；没有时为 {@code null}。
     *
     * <p><b>为什么要有这张只读登记</b>：Mixin 配置插件的装载发生在注入阶段，早于本加载器被创建
     * （注入要先产出变换后的宿主字节，{@code openRemapped} 才拿得到输入），所以插件加载器的父层只能挂
     * {@code app}。可插件加载器定义的那些类（以及运行期交给它定义的整只模组）要到运行期才链接，它们
     * 解析 {@code net.minecraft.**}/{@code com.mojang.**} 时若仍走父层 {@code app}，拿到的是启动 classpath 上
     * 那一份（或干脆是另一个加载器定义的），而运行期模组加载器（父 = 本类）拿到的是本类定义的这一份——
     * 同一个名字两个 {@code Class}，JVM 直接以 {@code loader constraint violation … have different Class
     * objects for the type com/mojang/serialization/Codec} 拒掉整条调用（真机 moonlight/supplementaries）。
     * 所以插件加载器在<b>解析时</b>问这里要当前宿主，而不是在构造时写死父层。
     *
     * <p>写用 volatile：装载线程构造完才发布，读线程（类加载期）要么读到完整构造的那一只，要么读到
     * {@code null} 走旧路；关闭时只清自己那一只（{@code CURRENT == this}），不误清后来者。
     */
    private static volatile HostClassLoader CURRENT;

    /** 当前生效的宿主类加载器；插件加载器等运行期解析宿主/游戏类时以它为准，没有时为 {@code null}。 */
    public static HostClassLoader current() {
        return CURRENT;
    }

    private final Map<String, byte[]> transformed;

    /**
     * 官方 → intermediary 的类名对照；{@code null} 表示这一路没有映射（普通 {@link #open}）。
     *
     * <p>有它才能回答「按资源路径问一个改名过的类」（{@code getResource("net/minecraft/client/Main.class")}）——
     * 上游 Knot 覆写资源查询后以重映射字节作答，我们不覆写的话模组的类扫描会得出「类不存在」。
     */
    private final IntermediaryNames names;
    /** 本次加载目标版本决定的垫片前缀表（1.21.1 线才含 {@code net/neoforged/**}，见 {@link #shimPrefixesFor}）。 */
    private final List<String> shimPrefixes;
    /** 原版 jar 的运行期途径：{@code null} 表示这次加载的宿主 jar 本身就是 intermediary 命名的。 */
    private final RemappedGameClasses game;
    /** 独占包里那些只存在于库 jar 的类的字节（{@code com.mojang.brigadier} 这类），由我们自己读、自己定义。 */
    private final Map<String, byte[]> libraryClasses;
    private final Path jarPath;

    /** 本加载器定义的所有类共用的域：位置是本加载器服务的 jar，证书恒为 {@code null}。见类头那条不变量。 */
    private final ProtectionDomain protectionDomain;
    /**
     * 宿主类视图（一份条目答三套写法）：用来把「同一份类以另一个名字被问到」接成同一个 Class。
     *
     * <p>为空表示这条加载路径没有视图（证据探针、单元夹具）：那时不做别名，宁可报缺席，
     * 也不拿一张自己拼的表去猜——猜出来的名字会把加载器缺陷伪装成「宿主里没有这个类」。
     */
    private HostClassView hostView;
    /** 宿主 jar 的全部类字节：懒读一次，之后从内存取——绝不让 {@code URLClassLoader} 自己去 jar 里 define。 */
    private Map<String, byte[]> hostJarClasses;

    /**
     * 装配期就放宽过的宿主类字节：{@code ownBytes} 先查它，再走原始来源。
     *
     * <p>为什么要有这一份：只在定义时惰性放宽，等于把「这条声明能不能生效」交给运行期**恰好**加载了哪些类。
     * 装载面（{@code HostLauncher.assemble}）不定义那些原版类，于是读数恒为 {@code applied=0}——
     * 一个看起来像「没实现」的数。装配期落地之后，运行期定义拿到的仍是同一份字节（它是第一来源）。
     */
    private final Map<String, byte[]> widenedView = new java.util.concurrent.ConcurrentHashMap<>();
    /**
     * 模组类加载器（模组 id → 加载器）。宿主类里的注入代码引用模组类时，由它们在 {@link #loadClass} 里被问到，
     * 拿回来的是模组加载器定义的那个实例，因此类型身份只有一个。
     */
    private final Map<String, ModClassLoader> modLoaders = new java.util.LinkedHashMap<>();
    /** 桥接包已经打过「谁定义它」的类（内部名）：一行一次，不刷屏。 */
    private final java.util.Set<String> bridgeReported = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private HostClassLoader(
            Path hostJar,
            Map<String, byte[]> transformed,
            RemappedGameClasses game,
            Map<String, byte[]> libraryClasses,
            ClassLoader parent,
            IntermediaryNames names,
            String targetMcVersion)
            throws IOException {
        super("host:" + hostJar.getFileName(), new java.net.URL[] {hostJar.toUri().toURL()}, parent);
        this.game = game;
        this.names = names;
        this.shimPrefixes = shimPrefixesFor(targetMcVersion);
        Map<String, byte[]> copy = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : transformed.entrySet()) {
            copy.put(entry.getKey().replace('.', '/'), entry.getValue().clone());
        }
        this.transformed = copy;
        this.libraryClasses = new TreeMap<>(libraryClasses);
        this.jarPath = hostJar;
        this.protectionDomain = new ProtectionDomain(
                new CodeSource(hostJar.toUri().toURL(), (Certificate[]) null), null);
        reportHeldBridgeNames(hostJar);
        // 装配自证：无条件打印，`files=0` 也打。没有这一行时「AT 读了 0 个文件」与「装配根本没被调用」
        // 在日志里长得一模一样，而两者的修法完全不同（前者是数据没发出去，后者是接线漏了）。
        HostJournal.out().println(dev.unimute.inject.at.AccessTransformerEngine.summary());
        // access widener 的自证行同样无条件打印：`declared=0` 与「装了但只命中 0 条」是两个事实，
        // 而两者的修法完全不同（前者是制品没声明，后者是我们的目标名/命名空间对不上）。
        HostJournal.out().println(AccessWidenerEngine.summary());
        // 接口注入的自证行同样无条件打印：`table=absent` 与「表装了但一条没命中」必须能分开。
        HostJournal.out().println(InterfaceInjection.line("loading"));
        // 能力存档的已知边界：进启动摘要，不只写在 javadoc 里——数据不落盘是玩家会遇到的事，
        // 而 javadoc 只有改代码的人看。方向必须写清：不是「格式不同」这种中性话，是「根本没有写出点」。
        HostJournal.out().println("capability-storage format=none keyed-by=attach-key"
                + " write=none read=none upstream-read=not-supported"
                + " note=能力数据不落盘（加载器没有 serializeCaps/deserializeCaps 的调用点，入口已删），"
                + "表现为静默少功能、不崩"
                + " trigger=任何一次存档重载——世界保存再载入后挂在物品/方块实体上的能力全部消失"
                + "（不是上游格式兼容问题，是加载器没有写出点）；载入已有 Forge 存档读不回是同一件事的附带后果"
                + " code=" + HostLauncher.CAPABILITY_PERSISTENCE_GAP + " mod=host");
        // 静态成员补丁那一条不在这里报：报「装不上」是装配点（HostPatches.install）的决定，
        // 而装载器的构造发生在装配之前——在这里报会把「后来装上了」也印成缺口。
        // 构造末尾发布为「当前宿主」：插件加载器运行时按 {@link #current()} 解析宿主/游戏类，取到的
        // 必须是本加载器定义的那一份（见 CURRENT 的说明）。放在最后写，保证读到它的线程看到的是完整构造的对象。
        CURRENT = this;
    }

    /**
     * 宿主手里握着、但**不许由宿主作答**的桥接类有多少个：真机一行 {@code bridge-split … holds-class=yes
     * same-owner=no} 说明宿主 jar 里也有 {@code org/slf4j/**} 的字节（索引为了注入类表把库并了进去）。
     *
     * <p>现在 {@link #BRIDGE_PREFIXES} 让父层独答，所以不会炸；但「宿主持有而不答」这件事本身要能数出来，
     * 否则哪天有路径让宿主 child-first 定义这些名字，「实现不是子类型」会原样回来，而且没人知道有多少个。
     * 只数条目名，不读字节——这条只在建加载器时印一次。
     */
    private static void reportHeldBridgeNames(Path hostJar) {
        java.util.List<String> held = new java.util.ArrayList<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(hostJar.toFile())) {
            java.util.Enumeration<? extends java.util.zip.ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (!name.endsWith(".class")) {
                    continue;
                }
                for (String prefix : BRIDGE_PREFIXES) {
                    if (name.startsWith(prefix)) {
                        held.add(name);
                        break;
                    }
                }
            }
        } catch (IOException unreadable) {
            reportDefect("host-held-bridge count=unreadable jar=" + hostJar.getFileName()
                    + " reason=" + unreadable + "（这条只影响观测；宿主类解析自身有各自的码）");
        }
        if (!held.isEmpty()) {
            java.util.Collections.sort(held);
            HostJournal.out().println("host-held-bridge names=" + held.size()
                    + " rule=parent-only jar=" + hostJar.getFileName()
                    + " first=" + held.get(0));
        }
    }

    /**
     * @param hostJar     宿主 jar
     * @param transformed 注入层返回的变换后字节：键可以是内部名（{@code net/minecraft/...}）或点分名；
     *                    只允许出现真正的宿主类，模组类不走这条路
     */
    public static HostClassLoader open(Path hostJar, Map<String, byte[]> transformed) throws IOException {
        Objects.requireNonNull(hostJar, "hostJar");
        Objects.requireNonNull(transformed, "transformed");
        if (!Files.isRegularFile(hostJar)) {
            throw new IOException("宿主 jar 不存在或不是普通文件: " + hostJar.getFileName());
        }
        ClassLoader platform = ClassLoader.getPlatformClassLoader();
        // 父加载器写进启动摘要：这条路的第三方库解析不了（见类头第三域与 open/openRemapped 的差异说明）。
        // 打印而不是只在 javadoc 里写，是因为「本次走的是哪条路」属于运行期事实，读者不该靠读代码猜。
        HostJournal.out().println("host-loader parent=platform path=open"
                + " third-party-libs=unresolvable"
                + "（netty/gson/slf4j 这类库在 app 加载器上，本路父是平台加载器，故一条都解析不到；"
                + "需要第三方库时走 openRemapped）");
        return new HostClassLoader(hostJar, transformed, null, Map.of(), platform, null,
                dev.unimute.versions.Versions.minecraft());
    }

    /**
     * 原版 jar 作为运行期宿主：jar 里是混淆名，装载时改写成 intermediary 名。
     *
     * <p>这正是 Fabric 的 Knot 承担的那一步，我们自己做——因为运行时主导权必须在加载器手里，
     * 而且「先改写、再注入、再定义」的顺序只有在同一个装载器里才成立。
     *
     * @param vanillaJar  原版客户端 jar（混淆名）；注入目标与模组字节码引用的是 intermediary 名
     * @param transformed 注入层返回的变换后字节（intermediary 命名），优先于改写结果上场
     * @param names       official → intermediary 对照与继承解析
     */
    public static HostClassLoader openRemapped(
            Path vanillaJar, Map<String, byte[]> transformed, IntermediaryNames names, List<Path> libraryJars)
            throws IOException {
        Objects.requireNonNull(vanillaJar, "vanillaJar");
        Objects.requireNonNull(transformed, "transformed");
        Objects.requireNonNull(names, "names");
        if (!Files.isRegularFile(vanillaJar)) {
            throw new IOException("原版 jar 不存在或不是普通文件: " + vanillaJar.getFileName());
        }
        List<Path> jars = libraryJars == null ? List.of() : libraryJars;
        RemappedGameClasses game = RemappedGameClasses.prepare(readClasses(vanillaJar), names, jars);
        // 库类只有一个主人：JVM 的 app 加载器（启动 classpath 上那 64 个 jar）。这里**不再自建库加载器**——
        // 同一批 jar 在 -cp 上已有一份，再建一只就有两个同名 Class：真机 org/slf4j/MarkerFactory 两个身份
        // → SLF4JServiceProvider not a subtype → ClassCircularityError → HOST_LOADER_UNRESOLVED。
        // 这不是 slf4j 一家的事，netty/brigadier/guava 全在那一批里，只是还没撞到 instanceof。
        ClassLoader parent = OUR_CLASSES;
        HostJournal.out().println("host-loader parent=app path=openRemapped"
                + " third-party-libs=resolvable"
                + "（父是本类所属的 app 加载器；这也是类头第三域「第三方库唯一主人」所指的那条）");
        return new HostClassLoader(
                vanillaJar, transformed, game, readExclusiveLibraryClasses(jars), parent, names,
                dev.unimute.versions.Versions.minecraft());
    }

    /**
     * 夹具入口：把父加载器换成记录代理，验「宿主独占包一次都没问父加载器」。
     *
     * <p>生产路径只走 {@link #open}/{@link #openRemapped}；父加载器在生产里只有两种形态（平台加载器、
     * app 加载器），没有第三种可选，因此不把这个参数暴露给公开 API。包内可见与
     * {@code HostLauncher.seamedRun} 同一个理由：夹具要能不起游戏就验事实。
     */
    static HostClassLoader openWithParent(
            Path hostJar, Map<String, byte[]> transformed, Map<String, byte[]> libraryClasses, ClassLoader parent)
            throws IOException {
        return openWithParent(hostJar, transformed, libraryClasses, parent, dev.unimute.versions.Versions.minecraft());
    }

    /**
     * 夹具入口：显式指定目标 MC 版本线（{@link #shimPrefixesFor} 用它选垫片前缀表）。
     *
     * <p>生产路径没有第二个版本可给（{@code Versions.minecraft()} 是唯一来源），所以带版本的入口只给夹具：
     * 「1.20.1 目标解析不到 {@code net/neoforged/**}、1.21.1 目标能解析到」这条判据要能不起游戏就验。
     */
    static HostClassLoader openWithParent(
            Path hostJar, Map<String, byte[]> transformed, Map<String, byte[]> libraryClasses, ClassLoader parent,
            String targetMcVersion)
            throws IOException {
        Objects.requireNonNull(hostJar, "hostJar");
        Objects.requireNonNull(transformed, "transformed");
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(targetMcVersion, "targetMcVersion");
        if (!Files.isRegularFile(hostJar)) {
            throw new IOException("宿主 jar 不存在或不是普通文件: " + hostJar.getFileName());
        }
        return new HostClassLoader(
                hostJar, transformed, null, libraryClasses == null ? Map.of() : libraryClasses, parent, null,
                targetMcVersion);
    }

    /**
     * 入口 jar 的位置（本类自己的码源）；取不到就返回 {@code null}——那种情况下我们连自己从哪儿加载都说不清，
     * 但这不是失败：{@link #asmProbe(ClassLoader)} 会把结果显式印出来。
     */
    private static Path entryJar() {
        return entryJarPath().orElse(null);
    }

    /**
     * 入口 jar 的位置，取不到时是空——**用 Optional 表达「说不清」而不是用 null 分支**。
     *
     * <p>码源缺失（用 {@code java -cp} 起、或从内存加载）是合法形态，不是失败；所以这里不写
     * {@code source == null} 这种守卫，而是让「没有码源」自然落成空值，由 {@link #asmProbe(ClassLoader)}
     * 把「查过但没有」显式印出来。
     */
    private static java.util.Optional<Path> entryJarPath() {
        try {
            return java.util.Optional.ofNullable(HostClassLoader.class.getProtectionDomain().getCodeSource())
                    .map(java.security.CodeSource::getLocation)
                    .map(url -> {
                        try {
                            return Path.of(url.toURI());
                        } catch (java.net.URISyntaxException unresolvable) {
                            throw new IllegalStateException(
                                    "入口 jar 的位置解析不了（加载器自己从哪儿加载都说不清）: " + unresolvable,
                                    unresolvable);
                        }
                    })
                    .filter(Files::isRegularFile);
        } catch (IllegalArgumentException unresolvable) {
            throw new IllegalStateException("入口 jar 的位置解析不了（加载器自己从哪儿加载都说不清）: " + unresolvable,
                    unresolvable);
        }
    }

    /** 失败的可读汇（只印一行，不抛）：闸门认这个名字，是因为它保证「查过但没有」不会静默。 */
    private static void reportDefect(String detail) {
        HostJournal.out().println(detail);
    }

    /**
     * 宿主加载器能不能取到 ASM 的自证行。
     *
     * <p>为什么要印：这条能力过去是靠「JVM 没报错」默认推断的，而真实的失败形态是点击时
     * {@code NoClassDefFoundError}。判断可以错，证据行不许假装查过——所以这里真去 {@code Class.forName}。
     */
    public static String asmProbe(ClassLoader host) {
        try {
            Class<?> writer = Class.forName("org.objectweb.asm.ClassWriter", false, host);
            return "host-asm ClassWriter=loaded via=" + writer.getClassLoader().getName()
                    + " path=" + writer.getProtectionDomain().getCodeSource().getLocation();
        } catch (ClassNotFoundException | LinkageError absent) {
            String text = "host-asm ClassWriter=ABSENT reason=" + absent
                    + "（预编译屏幕不需要它；任何还要在本加载器里生成字节的路径都必须先修这一条）";
            reportDefect(text);
            return text;
        }
    }

    /**
     * 这个加载器能否给出某个类（不触发装载）。
     *
     * <p>父层查询 {@code getResource("net/minecraft/class_1.class")} 对原版 jar 恒为假——
     * 里面的条目是混淆名。所以「宿主有没有这个类」必须问这里，否则一个真存在的游戏类会被判成缺口。
     */
    public boolean supplies(String binaryName) {
        String internal = binaryName.replace('.', '/');
        if (transformed.containsKey(internal) || libraryClasses.containsKey(internal)) {
            return true;
        }
        if (game != null && game.covers(internal)) {
            return true;
        }
        if (internal.startsWith(BUILTIN_PACKAGE) && OUR_CLASSES.getResource(internal + ".class") != null) {
            return true;
        }
        // 应用加载器定义的那几个族同样「我们提供」：那条路的字节也从 OUR_CLASSES 读，
        // 不认这一栏会让链接失败被归成「宿主没有这个类」——把我们的构建缺件记到模组头上。
        if (startsWith(internal, APP_DEFINED_SHIM_PREFIXES) && OUR_CLASSES.getResource(internal + ".class") != null) {
            return true;
        }
        return findResource(internal + ".class") != null;
    }

    /**
     * 命名空间归属行：{@code prefixes=… owner=HOST reason=…}，前缀与理由都取自上面那几个常量。
     *
     * <p>为什么这条事实要进启动摘要：{@code com.mojang.brigadier} 这类类在真实启动里曾经由库加载器定义，
     * 而 {@code com.mojang.blaze3d} 由我们定义——同一个 package 两种来源的后果是 JVM 的
     * {@code signer information does not match}。把「这些前缀归谁」打成一行，后面看到同一个类有第二份定义时，
     * 日志里已经有对照面，不必回放加载过程。两个入口（{@code LoaderMain.runHost} 与 {@code HostLauncher.launch}）
     * 打同一行：两条启动路径的摘要要能被同一个解析器读。
     */
    /**
     * 资源查询：按 {@code .class} 资源路径问一个**被重命名过的类**时，把 intermediary 名字投影回官方名再找。
     *
     * <p>模组的字节码用的是 intermediary 名，它按资源路径做类扫描时问的是 {@code class_310.class}；
     * 而原版 jar 里的条目是官方名 {@code net/minecraft/client/main/Main.class} —— 直接查恒 {@code null}，
     * 模组就会得出「类不存在」。上游 Knot 覆写后以重映射字节作答，这里做同一件事的最小一半。
     * 只对 {@code .class} 投影；普通资源原样找（找不到就是没有）。
     */
    @Override
    public java.net.URL findResource(String name) {
        java.net.URL found = super.findResource(name);
        if (found != null || names == null || !name.endsWith(".class")) {
            return found;
        }
        String internal = name.substring(0, name.length() - ".class".length());
        String official = names.officialName(internal);
        return official == null ? null : super.findResource(official + ".class");
    }

    static String namespaceOwnedLine() {
        StringBuilder prefixes = new StringBuilder();
        for (String prefix : HOST_NAMESPACE_LIBRARY_PREFIXES) {
            if (prefixes.length() > 0) {
                prefixes.append(',');
            }
            prefixes.append(prefix.substring(0, prefix.length() - 1).replace('/', '.'));
        }
        return "host-namespace-owned prefixes=" + prefixes + " owner=" + HOST_NAMESPACE_OWNER
                + " reason=" + HOST_NAMESPACE_REASON;
    }

    /** 把归属行写到报告落点：生产是 {@code System.out}，夹具收进列表。 */
    static void reportNamespaceOwnership(Consumer<String> out) {
        out.accept(namespaceOwnedLine());
    }

    /** 我们亲手 define 过的类名 → 字节摘要，用来分辨「同一份」与「同名不同字节」。 */
    private final Map<String, String> definedDigests = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 在宿主加载器里定义一个由我们生成的类（例如 Forge 侧兼容垫片）。
     *
     * <p><b>同名不等于同一份</b>：早先这里是「已经加载过就直接返回」，于是**第二份不同字节的同名类被无声丢掉**——
     * 那是最不能留的形态（跑起来的是哪一份谁都说不清，症状还会以别人的名义出现）。现在分三种结局：
     * <ul>
     *   <li>字节摘要相同：这是同一次定义的重复请求，返回已加载的类，语义不变；</li>
     *   <li>字节摘要不同：<b>抛</b> {@link IllegalStateException}，两个摘要都写进消息——重复定义是执行器自己的缺陷，
     *       让它响亮失败，而不是悄悄用先到的那一份；</li>
     *   <li>类已存在但我们没记过它的字节（由别的路径装进来的）：同样抛，消息里说明「无法判断是不是同一份」。</li>
     * </ul>
     *
     * <p><b>边界（未处理，别误判成设计如此）</b>：若「同名不同字节」来自**两个不同制品**（两个模组各自 shade
     * 了同一个库的不同版本），那在语义上是**模组间冲突**，按项目口径应当「显式拒绝 + 给出两个来源 + 停」，
     * 而不是走这里的内部不变量抛成 {@code EXIT=3}。今天语料里没见到这种形态，所以暂按执行器不变量抛；
     * 真见到时应改成带码的制品级拒绝（需要拿到两个来源）。
     */
    public Class<?> define(String binaryName, byte[] bytecode) {
        Objects.requireNonNull(binaryName, "binaryName");
        Objects.requireNonNull(bytecode, "bytecode");
        synchronized (getClassLoadingLock(binaryName)) {
            Class<?> already = findLoadedClass(binaryName);
            if (already != null) {
                String incoming = digestOf(bytecode);
                String recorded = definedDigests.get(binaryName);
                if (incoming.equals(recorded)) {
                    return already;
                }
                if (recorded == null) {
                    throw new IllegalStateException(
                            "同名类已存在但本加载器没记过它的字节，无法判断是否同一份: " + binaryName
                                    + " incoming=" + incoming + "（先到的那一份可能来自 findClass 那条路）");
                }
                throw new IllegalStateException(
                        "同名类被两份不同字节定义: " + binaryName
                                + " defined=" + recorded + " incoming=" + incoming
                                + "（重复定义是执行器自己的缺陷，不许静默取先到的那一份）");
            }
            // 这条入口同样是我们写字节、我们定义：与 findClass 那条一样先过写回校验。
            WrittenBytecodeVerification.requireValid(binaryName, bytecode);
            Class<?> defined = defineClass(binaryName, bytecode, 0, bytecode.length, protectionDomain);
            definedDigests.put(binaryName, digestOf(bytecode));
            return defined;
        }
    }

    /**
     * 字节的稳定摘要（SHA-256 十六进制）。只用于分辨「同一份」与「同名不同字节」，
     * 不进任何报告或日志的判定口径，所以不需要按内容寻址那套更重的机制。
     */
    private static String digestOf(byte[] bytecode) {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(bytecode);
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 没有 SHA-256", missing);
        }
    }

    /** 关掉自身句柄。关不掉就是环境故障，抛给调用方折成诊断，不做「关了一半就当成功」的降级。 */
    @Override
    public void close() throws IOException {
        // 只清自己那一只：后建的宿主已经接管「当前」，关旧的不能把新的登记抹掉。
        if (CURRENT == this) {
            CURRENT = null;
        }
        super.close();
        // 本次装载结束：清掉「接口补过」的进程级集合，下一个独立加载器（或下一个用例）重新变换同一份
        // 原版字节是正常重新装载，不是「同一类被补两次」。
        InterfaceInjection.forgetAppliedAfterClose();
    }

    /** 本次用上了多少条变换后的字节。 */
    public int transformedCount() {
        return transformed.size();
    }

    /**
     * 把模组类加载器暴露给本加载器：此后本加载器按名解析到模组类时，返回的是**模组加载器定义的那个实例**。
     *
     * <p>为什么需要双向：注入把模组代码合进宿主类（Sodium 的 {@code @Overwrite} 进 {@code class_8251}），
     * 那段字节在运行期由本加载器解析引用；只有「模组看得见宿主类」时，注入体里 `new` 一个模组自己的类
     * 就是链接期 {@code NoClassDefFoundError}（真机：{@code class_8251.<clinit>} →
     * {@code ExceptionInInitializerError} → {@code NoClassDefFoundError: .../VertexSorters}）。
     *
     * <p>为什么不复制字节：同一个类两份定义会让 {@code instanceof} 与强转静默失败，而失败点离注入点很远。
     * 这里只转发「谁定义了它」，类型身份因此始终只有一个。
     *
     * <p>可以调用多次（分阶段打开加载器的路径），每次都是并入；同一份名单重复并入不会产生第二份状态。
     */
    public void exposeModClasses(Map<String, ModClassLoader> loaders) {
        Objects.requireNonNull(loaders, "loaders");
        synchronized (modLoaders) {
            for (Map.Entry<String, ModClassLoader> entry : loaders.entrySet()) {
                modLoaders.putIfAbsent(entry.getKey(), entry.getValue());
            }
        }
    }

    /**
     * 桥接包第一次解析就把「谁定义它」打出来，并且**同一次打印里**说明链上还有谁握着这份字节。
     *
     * <p>为什么要提前打：等到 {@code not a subtype} 再查时，日志里只剩「实现自己的 {@code <clinit>} 失败」，
     * 真正的因（两份同名类）已经被淹没。
     *
     * <p><b>观测不许有加载副作用</b>：这里只用 {@code getResource} 问「那边有没有这份字节」，
     * <b>绝不</b> {@code Class.forName}。真机上 {@code LogUtils.<clinit>} 正要这个类时我们进来报告，
     * 若在同一个名字上再发一次加载，JVM 判为 {@code ClassCircularityError}——观测把游戏弄崩了，
     * 而栈指向 {@code LogUtils}，看起来像游戏的问题。而这个类此刻已经解析完了：
     * 「谁定义它」由传进来的 {@code resolved} 直接给出，不需要再加载任何东西。
     */
    private void reportBridgeOnce(String binaryName, String internal, Class<?> resolved) {
        if (!bridgeReported.add(internal)) {
            return;
        }
        ClassLoader definer = resolved.getClassLoader();
        HostJournal.out().println("bridge-api name=" + internal
                + " answered-by=" + label(definer)
                + " creator-copy=" + (holdsClass(OUR_CLASSES, internal) ? "yes" : "no")
                + " rule=parent-only");
        // 同一个名字只要被两只加载器各握一份字节，ServiceLoader 的 isAssignableFrom 就会失败，
        // 而报错写的是「实现不是子类型」——那行不指向真正的因。所以这里把**链上每一只加载器**
        // 是否握着这份字节并排打出来：一眼能看出是漏了某个前缀还是有人绕过了 findClass。
        java.util.Set<ClassLoader> candidates = new java.util.LinkedHashSet<>(
                java.util.Arrays.asList(getParent(), OUR_CLASSES, this));
        for (ClassLoader candidate : candidates) {
            HostJournal.out().println("bridge-split iface=" + internal + " iface-loader=" + label(definer)
                    + " candidate=" + label(candidate)
                    + " holds-class=" + (holdsClass(candidate, internal) ? "yes" : "no")
                    + " same-owner=" + (candidate == definer ? "yes" : "no"));
        }
    }

    /** 二进制名 ↔ 内部名只差分隔符；两处都出现，写一次。 */
    private static String internalOf(String binaryName) {
        return binaryName.replace('.', '/');
    }

    /** 字节的前 8 位 sha256：诊断行里要能分辨「同一份」与「不同份」，又不必贴整段十六进制。 */
    private static String sha8(byte[] bytes) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder text = new StringBuilder(8);
            for (int index = 0; index < 4; index++) {
                text.append(String.format("%02x", digest[index]));
            }
            return text.toString();
        } catch (java.security.NoSuchAlgorithmException absent) {
            throw new IllegalStateException("JDK 没有 SHA-256，无法给出字节指纹", absent);
        }
    }

    /** 某只加载器握不握着这份字节：只看资源表，不装类——装类就有副作用，而这里只做观测。 */
    private static boolean holdsClass(ClassLoader loader, String internal) {
        return loader != null && loader.getResource(internal + ".class") != null;
    }

    /** 加载器名@身份哈希：两只同名加载器只能靠身份哈希区分，名字本身会完全一样。 */
    private static String label(ClassLoader loader) {
        return loader == null ? "bootstrap" : loader.getName() + "@" + Integer.toHexString(System.identityHashCode(loader));
    }

    /** 开放期设一次，之后只读：给的是「实际用于校验的那一份」视图，不是另建一份。 */
    public void hostView(HostClassView view) {
        this.hostView = view;
    }

    /** 当前全部模组加载器（资源跨模组查找用，顺序同并入顺序）。 */
    java.util.List<ModClassLoader> modClassLoaders() {
        synchronized (modLoaders) {
            return List.copyOf(modLoaders.values());
        }
    }

    /** 目前暴露给本加载器的模组 id，按并入顺序：摘要行与诊断行都读这一处。 */
    public List<String> exposedModIds() {
        synchronized (modLoaders) {
            return List.copyOf(modLoaders.keySet());
        }
    }

    /**
     * 按名在模组加载器里找这个类，同名出现在多个制品时按**来源格式与字节**三分。
     *
     * <p>三种结局，缺一条都会把一种真实情形当成另一种：
     * <ol>
     *   <li><b>同一来源格式的两件都声明同名类</b> → 拒绝。这是模组之间打架，先到者胜会让另一个模组的
     *       {@code instanceof} 静默失效。</li>
     *   <li><b>不同来源格式、字节逐字节相同</b> → 合并。那是同一份库被打进两个制品（自带的
     *       {@code kotlin-stdlib}、{@code joml} 这类），两份字节是同一个类，只装一份，类型身份只有一个。</li>
     *   <li><b>不同来源格式、字节不同</b> → 拒绝，并点名两侧制品与各自字节的 sha。同名的两份不同字节
     *       是两个不同的类，挑哪一份都会让另一侧的调用拿到错的方法表。</li>
     * </ol>
     *
     * <p>合并选哪一份必须**确定性**：按模组 id 字典序取第一个，否则两次启动可能装进不同的那一份。
     */
    private Class<?> modClass(String binaryName) {
        List<ModClassLoader> owners = modOwners(binaryName);
        if (owners.isEmpty()) {
            return null;
        }
        // 用 loadOwn 而不是 load：load 会先委托父加载器（就是本加载器），本加载器又回头问模组，
        // 同一个名字来回委托直到栈耗尽。这里直接由那只加载器定义自己的字节，单向。
        if (owners.size() == 1) {
            return owners.get(0).loadOwn(binaryName);
        }
        return sharedOwner(binaryName, owners).loadOwn(binaryName);
    }

    /**
     * 模组自己的加载器正要定义这个类，而另一个模组也带着同名类：按与 {@link #modClass} 同一套规则
     * 决定由谁定义（嵌套 jar 的库按 sha256 最小复用；顶层自有类冲突照旧硬拒）。
     *
     * <p>为什么这条入口也要查：此前只有宿主按名解析（{@code modClass}）会合并，模组加载器自己
     * {@code defineClass} 时各装一份。后果是两个 {@code Class} 对象——{@code instanceof} 与强转在跨模组时
     * 静默失败，而上游单一定义者只有一个 Class。
     *
     * @return 另一个加载器已经定义好的那个类；{@code null} 表示「就由 requester 自己定义」
     */
    Class<?> sharedModClass(String binaryName, ClassLoader requester) {
        List<ModClassLoader> owners = modOwners(binaryName);
        if (owners.size() <= 1) {
            return null;
        }
        ModClassLoader chosen = sharedOwner(binaryName, owners);
        return chosen == requester ? null : chosen.loadOwn(binaryName);
    }

    /** 带着这个类的模组加载器（按并入顺序）。 */
    private List<ModClassLoader> modOwners(String binaryName) {
        List<ModClassLoader> owners = new java.util.ArrayList<>(2);
        synchronized (modLoaders) {
            for (ModClassLoader loader : modLoaders.values()) {
                if (loader.contains(binaryName)) {
                    owners.add(loader);
                }
            }
        }
        return owners;
    }

    /** 同名类出现在多只模组加载器里时的唯一决定者；真冲突直接抛出，不降级。 */
    private static ModClassLoader sharedOwner(String binaryName, List<ModClassLoader> owners) {
        owners.sort(java.util.Comparator.comparing(ModClassLoader::modId));
        java.util.Set<String> families = new java.util.LinkedHashSet<>();
        for (ModClassLoader owner : owners) {
            families.add(owner.sourceLoader());
        }
        String described = owners.stream()
                .map(owner -> owner.modId() + "(" + owner.sourceLoader() + ", " + owner.jar().getFileName() + ")")
                .collect(java.util.stream.Collectors.joining(" 与 "));
        // 全部重复都出自**嵌套 jar** ⇒ 这是同一份库的两种打包（MixinExtras 被 9 个模组各带一份、共 11 种字节；
        // Create 0.4.1 + Steam_Rails 0.5.3 就是这组合），按第一定义者复用并留一行可见日志；**不抛**。
        // 判据按来源、不按名字：只要有一件把它当自己顶层自有类，就落到下面那两道硬拒（那才是真冲突）。
        boolean allFromNestedJars = owners.stream().allMatch(owner -> owner.classFromNestedJar(internalOf(binaryName)));
        if (allFromNestedJars) {
            // 复用的选择必须**确定性**：按 sha256 字典序取最小（这一层读不到库版本），
            // 并把「为什么是这一份」写进日志——同一个整合包在两台机器上必须得到同一份实现。
            java.util.List<ModClassLoader> ordered = new java.util.ArrayList<>(owners);
            ordered.sort(java.util.Comparator.comparing(owner -> sha8(owner.classBytesOf(internalOf(binaryName)))));
            ModClassLoader chosen = ordered.get(0);
            HostJournal.out().println("modclass-merge-lib name=" + binaryName
                    + " mods=" + owners.stream().map(ModClassLoader::modId).toList()
                    + " families=" + families
                    + " sha=" + owners.stream()
                            .map(owner -> owner.modId() + ":" + sha8(owner.classBytesOf(internalOf(binaryName))))
                            .toList()
                    + " 决定=取 " + chosen.modId()
                    + " 规则=全部重复都出自嵌套 jar（随包携带的库），按 sha256 字典序取最小");
            return chosen;
        }
        // 同一个 jar 里声明了两个 modId（Forge 的 `[[mods]]` 多入口，embeddium + rubidium 就是这样一份制品）：
        // 两件模组共用同一份字节，它不是「两个模组带着同名类」，是同一个类被同一件制品声明了两次。
        // 按 jar 路径判同一件制品，不按 modId 判：不同 jar 的同名类仍走下面的硬拒。
        java.util.Set<java.nio.file.Path> jars = new java.util.LinkedHashSet<>();
        for (ModClassLoader owner : owners) {
            jars.add(owner.jar().toAbsolutePath().normalize());
        }
        if (jars.size() == 1) {
            HostJournal.out().println("modclass-merge name=" + binaryName + " mods="
                    + owners.stream().map(ModClassLoader::modId).toList() + " families=" + families
                    + " 决定=同一制品 jar 内多 modId 共用一份字节（" + jars.iterator().next().getFileName() + "）");
            return owners.get(0);
        }
        if (families.size() < owners.size()) {
            throw new IllegalStateException("类名冲突：" + binaryName + " 同时出现在 " + described
                    + " 的制品里，且其中两件是同一来源格式；冲突不降级——先到者胜会让另一个模组的 instanceof 静默失效");
        }
        ModClassLoader first = owners.get(0);
        byte[] reference = first.classBytesOf(internalOf(binaryName));
        for (ModClassLoader other : owners.subList(1, owners.size())) {
            byte[] bytes = other.classBytesOf(internalOf(binaryName));
            if (!java.util.Arrays.equals(reference, bytes)) {
                throw new IllegalStateException("类名冲突：" + binaryName + " 在 " + described
                        + " 里字节不同（" + sha8(reference) + " vs " + sha8(bytes)
                        + "）；跨来源格式的同名类只允许逐字节相同（同一份库被打进两个制品），"
                        + "不同就是两个类，装哪一份都会让另一侧拿到错的方法表");
            }
        }
        // 合并：只装一份，但必须说出来——「两个制品里都有这个类、我们用了一份」是观测，不许静默。
        HostJournal.out().println("modclass-merge name=" + binaryName + " mods=" + owners.stream()
                .map(ModClassLoader::modId).toList() + " families=" + families
                + " bytes.sha256=" + sha8(reference) + " 决定=取 " + first.modId());
        return first;
    }

    /**
     * 三个解析域的分流点（判据见类注释，改这里等于改「谁定义了这个类」）。
     *
     * <ol>
     *   <li>垫片包（{@code dev.unimute.host.builtin.**}）先于 {@code dev.unimute.**} 判定：它们要解析 MC 类型，
     *       必须由本加载器定义；剩下的 {@code dev.unimute.**} 一律转发给创建本加载器的那个加载器。</li>
     *   <li>宿主独占包 child-first：<b>先问自己，且不问父层</b>。这一族里**应用定义族**交给应用加载器
     *       （见 {@link #defineByApplicationLoader}，一个名字一个定义者），**模组优先族先问模组装载器**
     *       （见 {@link #defineModFirst}），其余身份族直接由我们定义。</li>
     *   <li>平台包与其余第三方库父层优先。</li>
     * </ol>
     */
    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        String internal = name.replace('.', '/');
        if (startsWith(internal, APP_DEFINED_SHIM_PREFIXES)) {
            // 先于独占表与模组优先族：这一族只允许应用加载器定义（见 APP_DEFINED_SHIM_PREFIXES 的说明）。
            return defineByApplicationLoader(name, internal);
        }
        if (startsWith(internal, MOD_FIRST_PREFIXES)) {
            // 模组优先族的分流必须先于独占表：这些前缀的父前缀（`net/fabricmc/`、`net/minecraftforge/`）
            // 就在独占表里，先判那一张则这里永远进不来。
            return defineModFirst(name, internal, resolve);
        }
        if (startsWith(internal, EXCLUSIVE_PREFIXES)) {
            return defineExclusive(name, resolve);
        }
        if (internal.startsWith(OUR_PACKAGE)) {
            // 我们自己的类（登记簿、记录表、转换器…）一律交给创建本加载器的那个加载器解析。
            // 为什么必须这样：注入处理器由 MixinMerge 合进宿主类，运行期就在本加载器里解析它的引用。
            // 如果这里自己再 define 一份 dev.unimute.host.*，静态状态会分裂成两份——宿主钩子看到的登记表
            // 与加载器写进去的那份不是同一个对象，「入口点已登记 / 引导已发生」这些进程级事实当场失效。
            return OUR_CLASSES.loadClass(name);
        }
        if (startsWith(internal, VENDORED_LIBRARY_PREFIXES)) {
            return loadVendoredLibrary(name, internal);
        }
        if (startsWith(internal, PLATFORM_PREFIXES)) {
            return getParent().loadClass(name);
        }
        if (startsWith(internal, BRIDGE_PREFIXES)) {
            // 桥接包只有一条路：父加载器（app，即启动 classpath 上的那批库）。不走 bundled、不走模组——
            // 否则同一个接口会被两只加载器各答一份，ServiceLoader 的 instanceof 当场失败，
            // 而报错指向的是「实现不是子类型」。
            Class<?> resolved = super.loadClass(name, resolve);
            reportBridgeOnce(name, internal, resolved);
            return resolved;
        }
        // 宿主/游戏类加载器的查找链，次序写死在这里：**自己的 jar → 父层（app 的库）→ 模组装载器最后**。
        //   · 自己那一级由上面三个分支（独占包 / 我们自己的类 / 平台包）负责，`net/minecraft/**` 永远由本加载器答，
        //     不会被模组抢走——类归属不许换手；
        //   · 第三方库（netty、brigadier、log4j…）只有一个主人：父层那只 app 加载器。库**不再**由本加载器另建
        //     一只 URLClassLoader 去答——同一批 jar 在 -cp 上已有一份，两只加载器答同一个名字就有两个 Class；
        //   · 模组装载器**最后**：宿主类里的注入调用点指向模组自己的类时（Sodium 的 VertexSorters）才轮到这里，
        //     而它只回答「谁定义了它」，不复制字节。
        try {
            return super.loadClass(name, resolve);
        } catch (ClassNotFoundException absent) {
            return requirePresent(name, absent);
        }
    }

    /**
     * 最后一级来源：模组装载器。父加载器就是 app（库的唯一主人），所以这里只剩这一级；
     * 答不上时把父加载器那条未找到异常原样抛回，不新造一个「我们也没找到」的说法。
     *
     * <p>模组放在最后，是因为「类归属不许换手」：一个名字只要父层（app，即库与入口 jar 的真库）能答，
     * 就不该由模组的字节回答；反之宿主类里注入代码引用模组自己的类时，父层答不上，自然落到这里。
     */
    private Class<?> requirePresent(String binaryName, ClassNotFoundException absent)
            throws ClassNotFoundException {
        Class<?> fromMod = modClass(binaryName);
        if (fromMod != null) {
            return fromMod;
        }
        throw absent;
    }

    /**
     * 宿主独占包的 child-first 解析：锁内先看已定义、再由自己定义；字节缺失即带码失败。
     *
     * <p>这里没有「父加载器兜底」那一步：兜底会把同一 package 的一半类换成父层（签名 jar）给的，
     * JVM 随即以 {@code signer information does not match} 拒掉整个加载。
     */
    private Class<?> defineExclusive(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> loaded = findLoadedClass(name);
            if (loaded == null) {
                try {
                    loaded = findClass(name);
                } catch (NoClassDefFoundError absent) {
                    throw classAbsent(name, absent);
                }
            }
            if (resolve) {
                try {
                    resolveClass(loaded);
                } catch (NoClassDefFoundError absent) {
                    throw classAbsent(name, absent);
                }
            }
            return loaded;
        }
    }

    /**
     * 随加载器源码编译进入口 jar 的上游库（{@link #VENDORED_LIBRARY_PREFIXES}）：与 {@code dev/unimute/**} 同一条规矩，
     * 一律交给 {@code OUR_CLASSES}（入口 jar 的加载器）定义；答不上来是构建缺件，带码点名。
     */
    private Class<?> loadVendoredLibrary(String name, String internal) throws ClassNotFoundException {
        try {
            return OUR_CLASSES.loadClass(name);
        } catch (ClassNotFoundException absent) {
            throw new ClassNotFoundException(HostCodes.HOST_CLASS_ABSENT + ": " + name
                    + " 属于随加载器源码编译进入口 jar 的上游库（" + String.join(", ", VENDORED_LIBRARY_PREFIXES)
                    + "），但应用加载器答不上来（requester=" + requesterOf() + "）；这一份由入口 jar 提供，"
                    + "缺它是构建缺件，不是模组或游戏的问题", absent);
        }
    }

    /**
     * 应用加载器独自定义这几个族：**一个名字一个定义者**，本加载器不 define 第二份。
     *
     * <p>三条结局，只有一条是成功：
     * <ul>
     *   <li>应用加载器答得上 → 用它的那份（与 {@code dev.unimute.**} 的实现类同一个 {@code Class}，
     *       模组侧强转因此成立）；</li>
     *   <li>应用加载器答不上 → **带码失败**（{@link HostCodes#HOST_CLASS_ABSENT}）：同一批字节由
     *       {@link #shimBytes} 从同一个应用加载器读，它答不上来只可能是构建缺件。
     *       **不落到模组装载器**（那会把「垫片独占」换手给模组），**也不回落到本加载器的 define**
     *       （那正是本条要消除的第二份定义）；</li>
     *   <li>不 resolve：类一旦由别人的加载器定义，链接期缺什么由那条链负责，这里替它解析只会把
     *       模组字节的记录记到宿主头上。</li>
     * </ul>
     */
    private Class<?> defineByApplicationLoader(String name, String internal) throws ClassNotFoundException {
        try {
            return OUR_CLASSES.loadClass(name);
        } catch (ClassNotFoundException absent) {
            HostJournal.out().println("shim-app-loader-absent name=" + internal + " requester=" + requesterOf());
            throw new ClassNotFoundException(HostCodes.HOST_CLASS_ABSENT + ": " + name
                    + " 属于由应用加载器独占定义的垫片族，但应用加载器答不上来（requester=" + requesterOf()
                    + "）；这一族必须与 dev.unimute.** 由同一只加载器定义——两边各一份同名 Class 时，"
                    + "模组侧对它的强转会抛名字一模一样的 ClassCastException", absent);
        }
    }

    /**
     * 模组优先族的分流：**先问模组装载器**，模组里没有这个类才轮到垫片兜底。
     *
     * <p>三种结局，而且**两条路径必须是两个结果**——折成一条，「我们读坏了」就被写成「模组没有它」：
     * <ul>
     *   <li>模组里有这个类 → 拿模组装载器定义的那个实例（不复制字节，类型身份只有一个）；</li>
     *   <li>模组里没有 → 走 {@link #defineExclusive}，即既有的 {@link #ownBytes} 链（垫片兜底）；</li>
     *   <li>模组说有、字节读不出来 → {@link ModClassLoader#loadOwn} 带着
     *       {@code MOD_CLASS_BYTES_UNREADABLE} 抛出去。这里**不捕、不落垫片**：静默落到垫片会让
     *       「我们读坏了」以「模组没有它」的样子继续加载，玩家拿到的是我们的桩而日志里一片安静。</li>
     * </ul>
     *
     * <p>胜者每次都要说出来一行：装 fabric-api 之后这一类是 1307 个，玩家要能看出「这批类是谁给的」。
     */
    private Class<?> defineModFirst(String name, String internal, boolean resolve) throws ClassNotFoundException {
        Class<?> fromMod = modClass(name);
        if (fromMod == null) {
            HostJournal.out().println("shim-vs-mod name=" + internal + " family=MOD_FIRST winner=shim"
                    + " shim.bytes=" + (hasShimBytesFor(internal) ? "present" : "absent")
                    + " mods=" + String.join(",", exposedModIds())
                    + " rule=模组里没有这个类，走垫片兜底");
            return defineExclusive(name, resolve);
        }
        // 模组那一份由模组装载器定义，本加载器不替它 resolveClass：链接期缺什么属于模组字节的记录，
        // 在那里解析出来的原因才点得回模组（与 findClass 里那条既有兜底同一口径）。
        HostJournal.out().println("shim-vs-mod name=" + internal + " family=MOD_FIRST winner=mod"
                + " definedBy=" + fromMod.getClassLoader().getName()
                + " shim.bytes=" + (hasShimBytesFor(internal) ? "present(被模组顶掉)" : "absent")
                + " rule=模组自带即用模组，垫片只作兜底");
        return fromMod;
    }

    /**
     * 缺类是「我们视野里没有这个类」这一档，不许以 {@code NoClassDefFoundError} 的形态离开加载器。
     *
     * <p>为什么必须在这里收：{@code defineClass} 本身不解析超类，超类缺了要到 {@code resolveClass}
     * 或第一次链接才炸，那时抛的是 {@code NoClassDefFoundError}——它一路穿到进程边界，被读成
     * 「加载器崩了」（退出码 3），而真相是「我们没提供这个类」。两者的处置完全不同：
     * 前者是 {@code EXIT=1} 的带码拒绝，后者是不该发生的内伤。
     *
     * <p>形态选 {@code ClassNotFoundException} 而不是我们自己的失败类型：{@code loadClass} 的契约就是它，
     * JVM 在模组字节链接期也只会把这一种当作「这个类没有」，其余异常会变成另一层语义。码与证据写进消息，
     * 原文挂在 cause 上——{@code NoClassDefFoundError} 的 cause 链一眼能看到是谁要的。
     */
    private ClassNotFoundException classAbsent(String name, NoClassDefFoundError absent) {
        String missing = absent.getMessage() == null ? name : absent.getMessage();
        String internal = missing.replace('.', '/');
        HostJournal.out().println("class-absent name=" + internal + " requester=" + requesterOf()
                + " via=" + name.replace('.', '/'));
        // cause 必须由构造器一并给出：{@code ClassNotFoundException(String)} 内部走的是
        // {@code super(s, null)}，cause 已经被「初始化成 null」，之后再 {@code initCause} 会抛
        // {@code IllegalStateException: Can't overwrite cause}——于是「缺超类」这条路离开加载器的不是
        // 带码的 CNFE，而是一句与缺类无关的 ISE，读的人无从知道缺的是哪一环。
        return new ClassNotFoundException(HostCodes.HOST_CLASS_ABSENT + ": " + missing
                + " 解析 " + name + " 的过程中缺这一环，取不到字节；请求方 " + requesterOf()
                + "；逐条查过：" + absenceReport(internal)
                + dev.unimute.boot.PinnedLibraries.attributionFor(internal)
                        .map(line -> "；" + line + " requester=" + requesterOf())
                        .orElse(""),
                absent);
    }

    /**
     * 表要把某个原版类的超类换成别的类时，那一侧必须真的取得到。
     *
     * <p>写死一个取不到的超类不会在定义期报错（JVM 延迟解析），要到第一次 {@code new} 才炸，
     * 而那时栈在构造器上——读的人看不出这是「我们换错了父类」。所以在这里问一句。
     */
    private boolean resolvableSuper(String internal) {
        try {
            Class.forName(internal.replace('/', '.'), false, this);
            return true;
        } catch (ClassNotFoundException absent) {
            // 「取不到」不是默认值，是一条带码的判决：返回 false 会让调用方那句 throw 看起来是
            // 唯一出口，实际吞掉的是这个异常自己的类型与消息（它是延迟解析失败的唯一现场）。
            throw new IllegalStateException(HostCodes.INTERFACE_INJECTION_SUPER_UNRESOLVED
                    + ": 宿主加载器里取不到 " + internal + "（换上去只会在第一次实例化时炸）", absent);
        }
    }

    /**
     * 「往原版类里补静态成员」这条路这次没装上：记一条门面缺口，进启动摘要「本次加载我们放弃了什么」。
     *
     * <p><b>判据已经从「机制没接」改成「表里有几行、donor 在不在」</b>：机制与装配点都已就位
     * （{@code host/patch/HostPatches} → {@code ForgePatchMembers} → 补丁表），剩下的缺口是
     * **donor 产物没随分发发布**，所以这次一个成员也补不上。报的是这个事实，不是「代码没写」。
     *
     * <p>为什么每次启动都记：判据是机制层的事实（表里有 N 行要补），不是「这个模组恰好需要它」。
     * 按需才报会漏掉最坏的那种——模组撞 {@code NoSuchMethodError} 时报错指向它自己，
     * 而我们的日志里什么都没有。
     */
    public static void reportStaticMemberPatchUnavailable() {
        int tableRows = dev.unimute.inject.patch.ForgeVanillaPatchTable.entries().size();
        HostBridge.recordGap(HostLauncher.STATIC_MEMBER_PATCH_UNAVAILABLE, "static-member-patch",
                "往原版类里补静态成员：补丁表里有 " + tableRows + " 行要补，但本次分发没带 donor 产物"
                        + "（META-INF/unimute-patch-donors.properties 不在），装配点因此什么都没装。"
                        + "上游补在原版类上的成员（class_4696#getRenderLayers 这类）一个都不会长出来，"
                        + "需要它们的模组会在链接期撞 NoSuchMethodError，而报错指向模组自己",
                HostBridge.ATTRIBUTION_OURS);
    }

    /**
     * 装配期把**类级改写**落到我们自己的宿主类视图上，返回真的被改写过的类数。
     *
     * <p>两件事走同一条通道（与 {@link #findClass} 里那几步是同一批改写器，不另写一套）：
     *
     * <ol>
     *   <li>放宽（AT ∪ AW 的同一份计划，{@code WideningChain}）；</li>
     *   <li>接口注入与超类替换（{@link InterfaceInjection}）。</li>
     * </ol>
     *
     * <p><b>为什么必须在这里做，而不是等类被定义</b>：只在定义时应用等于把「这条声明能不能生效」交给运行期
     * 恰好定义了哪些类。装载面（{@code HostLauncher.assemble}）不定义这些原版类，于是读数恒为
     * {@code applied=0} / {@code interface-injection=0/78}——两个看起来像「没实现」的数。落地之后
     * {@link #ownBytes} 的第一来源就是这份视图，运行期定义拿到的与装配期改过的是同一份字节。
     *
     * <p>必须在**任何类被定义之前**调用：类一旦定义，字节就定死。
     */
    /**
     * 流水线要的两条可解析判据：换超类取不到**带码抛**（那是硬失败），补接口取不到**跳过并留痕**
     * （那是我们少一个垫片实现）。两条判据各有各的处置，合成一条会把前者降级成后者。
     */
    /**
     * 这个类型在运行期**能不能被定义**：与 {@link #ownBytes} 同一条取字节路径，外加模组侧的那一份。
     *
     * <p>与 {@link #supplies} 的区别是判据：{@code supplies} 回答「视野里有没有」（含索引兜底），
     * 这一个回答「拿不拿得出字节」。写进 {@code interfaces} 表、换超类、给收窄转换补 {@code CHECKCAST}
     * 都必须用后者——前者的索引兜底在「桩里有、字节没有」时会把一个链接期错误写进原版类。
     */
    boolean definable(String binaryName) {
        String internal = binaryName.replace('.', '/');
        if (ownBytes(internal).isPresent()) {
            return true;
        }
        Class<?> fromMod = modClass(binaryName);
        return fromMod != null;
    }

    /**
     * 静态版：不建加载器也能回答「垫片字节在不在」。给装配期（注入层建计划之前）用。
     *
     * <p>只回答垫片那一侧：模组侧要问模组装载器，那个实例在装配期还没有。
     */
    static boolean hasShimBytes(String internalName) {
        return shimBytes(internalName.replace('.', '/')).isPresent();
    }

    ViewPatches.Resolution resolution() {
        return new ViewPatches.Resolution() {
            @Override
            public boolean resolvable(String internalName) {
                return resolvableSuper(internalName);
            }

            /**
             * 接口注入的判据：**只看这个类型在运行期能不能被定义**，不看索引里有没有同名条目。
             *
             * <p>真机事故（{@code Registries.<clinit>} → {@code NoClassDefFoundError: class_3611}，
             * 证据行 {@code shim-vs-mod … IForgeFluid shim.bytes=absent}）：判据走的是 {@link #supplies}，
             * 而它有一条「视野里能找到这个资源就算有」的兜底——索引/库桩里有 {@code IForgeFluid} 这个条目，
             * 于是接口被写进了原版类的 {@code interfaces}，而真正定义时我们拿不出字节，链接期炸在模组看不见的地方。
             *
             * <p>所以这一档改问 {@link #ownBytes}（与定义走同一条取字节路径）加模组侧：能取出字节才是「有」。
             */
            @Override
            public boolean resolvableInterface(String internalName) {
                // 模组垫片接口仍走「运行期拿得出字节」的 ownBytes/modClass 判据；
                // 唯独 JDK 平台接口（java.* / javax.*）不在 ownBytes 视野里、而由 bootstrap 提供字节，
                // 若只查 ownBytes 会把原版补丁声明的 java/lang/Comparable 误拒成 interface-shim-absent。
                return definable(internalName.replace('/', '.')) || platformInterface(internalName);
            }

            /**
             * 判定 JDK 平台接口是否存在且确为接口：只放行 {@code java/} 与 {@code javax/} 前缀，按字节里的
             * ACC_INTERFACE 标志确认（防止把 java/lang/String 这类平台类误写进 interfaces 表）。
             * 读取失败抛 UncheckedIOException 如实上抛，不静默降级；不引入吞异常 catch（守 SC001/SC002）。
             *
             * <p>关于 {@code input == null} 那条提前返回：bootstrap 里没有这个名字的类时，返回 false 就是
             * 「这个接口不可解析」的准确答案——调用方据此记 {@code interface-shim-absent}，不是静默降级。
             */
            @dev.unimute.check.ExplicitAbstain(clause = "CLS-003",
                    reason = "java.*/javax.* 名字在 bootstrap 里不存在时，false 是该接口不可解析的准确答案；"
                            + "调用方会据此记 interface-shim-absent，不会把不存在的接口写进原版类的 interfaces")
            private boolean platformInterface(String internalName) {
                if (!internalName.startsWith("java/") && !internalName.startsWith("javax/")) {
                    return false;
                }
                try (java.io.InputStream input = ClassLoader.getSystemResourceAsStream(internalName + ".class")) {
                    if (input == null) {
                        return false;
                    }
                    org.objectweb.asm.ClassReader reader =
                            new org.objectweb.asm.ClassReader(input.readAllBytes());
                    return (reader.getAccess() & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0;
                } catch (java.io.IOException unreadable) {
                    throw new java.io.UncheckedIOException(unreadable);
                }
            }
        };
    }

    int prepareHostView() {
        ViewPatches.reportOrder();
        java.util.Set<String> planned = new java.util.TreeSet<>();
        planned.addAll(dev.unimute.inject.widen.WideningChain.plannedClasses());
        planned.addAll(ClassTransforms.plannedClasses());
        planned.addAll(InterfaceInjection.plannedClasses());
        // 上游补丁层与它带的按需 AT：装配期就要把这些类过一遍，别等到 define——那时字节已经定死。
        planned.addAll(dev.unimute.host.patch.UpstreamPatchLayer.plannedClasses());
        int widened = 0;
        for (String internal : planned) {
            // 幂等闸：本加载器实例已经把该类的视图补丁产物落进 widenedView 时，直接复用，不拿
            // widenedView 里已改过的字节再过一遍 ViewPatches.apply（prepareHostView 在 HostLauncher
            // 与 LoaderMain 两条入口都有调用点；对已补过成员/已注入接口的字节再跑一次 StaticMemberPatch
            // 会撞「被补丁了第二次」，再跑一次 UpstreamPatchLayer.applyBehavior 会重复插 hook）。
            if (widenedView.containsKey(internal)) {
                continue;
            }
            Optional<byte[]> bytes = ownBytes(internal);
            if (bytes.isEmpty()) {
                AccessWidenerEngine.reportAbsentOwner(internal);
                InterfaceInjection.reportAbsentTarget(internal);
                continue;
            }
            byte[] before = bytes.get();
            byte[] after = ViewPatches.apply(internal, before, resolution());
            if (after != before) {
                widenedView.put(internal, after);
                widened++;
            }
        }
        AccessWidenerEngine.reportPrepared(widened);
        return widened;
    }

    /**
     * 宿主类字节上那条补丁+注入链：**唯一一份**，{@link #findClass} 与 {@link #classBytes} 都走它。
     *
     * <p>为什么抽出来：Fabric 的 {@code getClassByteArray(name, runTransformers)} 要答「同一份字节」，
     * 而「同一份」的定义只能是这条链本身。再造一条「取字节」的路，两条迟早分叉——那时模组拿到的字节
     * 与 JVM 真正定义的那份不一样，症状是反射出来的成员表和它自己编译时看到的不一致。
     *
     * <p>AT 只作用在**宿主侧原版类**上。位置在写回校验之前：校验器看到的就是最终会进 JVM 的那份字节。
     * 与 ClassTransforms 是同一条类变换链上的相邻两步，不是第二套 classloader。
     * 类补丁流水线只有一条（{@link ViewPatches}）：放宽（AT ∪ AW 的同一份计划）→ 类级 access 白名单
     * （Ingredient 的 final / EnchantmentCategory 的 abstract）→ 静态成员补丁 → 接口注入。
     * 编译视图调的是同一份次序，所以「同一批类在两边落出同一组 access 位与成员集合」是定义，不是巧合。
     */
    private byte[] patchedBytes(String internal, byte[] raw) {
        // 只跳过「引用上就是装配期已加工产物」的那份字节：ownBytes(internal) 的第一来源是 widenedView，
        // 而 widenedView 里的值正是 prepareHostView 执行完整 ViewPatches.apply 后的输出（after != before）。
        // 若把这份 after 当成「原始字节」再交回 ViewPatches.apply，同一条流水线会跑第二遍：
        // StaticMemberPatch 按类名判重直接抛 IllegalStateException（45 件基线前 4 件 100% 因此 INTERNAL_DEFECT），
        // UpstreamPatchLayer.applyBehavior 会把构造器 hook 再插一遍。
        // 引用不等（不在 widenedView，或调用方显式给了另一份原始字节）时照常完整执行 ViewPatches.apply。
        // EarlyTransforms 不在 prepareHostView 里跑，故这里仍对每个进 JVM 的类恰好执行一次。
        byte[] bytes = (widenedView.get(internal) == raw) ? raw : ViewPatches.apply(internal, raw, resolution());
        // 最早介入的那条链：上游把 coremod 变压器放在类定义之前就地改写字节（FMLServiceProvider:80-83
        // 交出变压器、modlauncher 的 ITransformer 在 define 前跑）。位置在整条补丁流水线**之后**、
        // 写回校验之前：变压器看到的是补完的宿主类，校验器看到的是最终进 JVM 的那份字节。
        return dev.unimute.host.early.EarlyTransforms.apply(internal, bytes);
    }

    /**
     * Fabric 的 {@code FabricLauncherBase#getClassByteArray(name, runTransformers)} 要的那个答案。
     *
     * <p>{@code transformed=false} 是**上游 jar 里的原字节**（没经过 AT/AW/静态成员/接口注入）；
     * {@code transformed=true} 是「如果现在定义它，JVM 会拿到的那份」，即 {@link #patchedBytes}。
     * 两个答案必须真的不同才有意义，所以这里不把 {@code transformed} 忽略掉。
     *
     * <p>模组自己的类不走宿主补丁链（补丁只作用于原版类），它的「变换后」就是它自己的字节——
     * 这一点与 {@link #findClass} 一致：那条路也只对宿主侧类调 {@link ViewPatches}。
     *
     * @throws ClassNotFoundException 这个名字哪一路都取不到字节（带码，不进 {@code NoClassDefFoundError}）
     */
    public byte[] classBytes(String binaryName, boolean transformed) throws ClassNotFoundException {
        Objects.requireNonNull(binaryName, "binaryName");
        String internal = binaryName.replace('.', '/');
        // 两档必须是**两条不同的来源链**，否则总有一档在撒谎：
        //   false → shippedBytes（发出去的原件：原版 jar 改写 / 宿主 jar / 垫片资源 / 库字节，跳过我们自己写的两份）
        //   true  → ownBytes（与 findClass 同一个入口：注入变换字节与装配期改写视图优先）
        // 早先两档共用 shippedBytes，`true` 就漏掉了注入改写——那正是这个成员存在的意义。
        Optional<byte[]> source = transformed ? ownBytes(internal) : shippedBytes(internal);
        if (source.isPresent()) {
            return transformed ? patchedBytes(internal, source.get()) : source.get();
        }
        ModClassLoader owner = modClassOwner(binaryName);
        if (owner != null) {
            return owner.classBytesOf(internal);
        }
        throw new ClassNotFoundException(HostCodes.HOST_CLASS_ABSENT + ": " + binaryName
                + " 取不到字节，逐条查过：" + absenceReport(internal));
    }

    /**
     * 这个类名落在哪只模组装载器里（没有就 {@code null}）。{@link #classBytes} 用它与 {@link #modClass}
     * 同一个判据（{@link ModClassLoader#contains(String)}），不另立一套「谁拥有这个名字」。
     */
    private ModClassLoader modClassOwner(String binaryName) {
        synchronized (modLoaders) {
            for (ModClassLoader loader : modLoaders.values()) {
                if (loader.contains(binaryName)) {
                    return loader;
                }
            }
        }
        return null;
    }

    /**
     * 这个类是不是**由本加载器**定义过（Fabric {@code isClassLoaded} 的语义）。
     *
     * <p>用 {@link ClassLoader#findLoadedClass} 而不是自建一张表：那张表只能记我们主动 {@code define}
     * 的那几条路，{@link #findClass} 定义的那一大批不在其中，答出来的就是半张事实。
     * 与 {@link #supplies} 的分工：{@code supplies} 答「视野里有没有」（可能还没定义），
     * 这一个答「已经定义了吗」。
     */
    public boolean isDefined(String binaryName) {
        Objects.requireNonNull(binaryName, "binaryName");
        return findLoadedClass(binaryName) != null;
    }

    /**
     * 往本加载器的类路径上再加一条（Fabric {@code FabricLauncherBase#propose(URL)} 的语义）。
     *
     * <p>上游是「启动器往自己的加载器里加 URL」。我们能做同一件事只因为本加载器**就是**一个
     * {@link URLClassLoader}：{@code addURL} 是 protected，外部调不到，所以在自己身上开这个公开口。
     * 已经定义过的同名类不受影响（JVM 不会再问一次），这条只影响此后第一次解析——与上游一致。
     */
    public void propose(java.net.URL url) {
        Objects.requireNonNull(url, "url");
        // 先置位再加：反过来的话，两个线程之间有一个窗口「URL 已经在表里、标志还没置」，那窗口里
        // 提出的 URL 会被静默跳过（正是这个成员要消灭的那种失败）。置位早于 addURL 只会多问一次空表。
        proposed.set(true);
        addURL(url);
        int total = proposedCount.incrementAndGet();
        HostJournal.out().println("classloader-propose url=" + url + " count=" + total
                + "（FabricLauncherBase.propose：加进宿主类加载器的类路径，只影响此后第一次解析；"
                + "这条 URL 由 findClass 的最后一条来源消费，见 proposedFromUrl。"
                + "注意这条路的字节不经过加载器的写回校验 MemberNameSyntax/WrittenBytecodeVerification——"
                + "它本来就不是加载器生成的字节）");
    }

    /**
     * 有人 {@code propose} 过 URL 吗。{@code addURL} 只把 URL 放进 {@link URLClassLoader} 的搜索路径，
     * 而本加载器的字节来自自己的那几张表——不显式去问，这条 URL 就只是「列在 getURLs() 里」而已。
     */
    private final java.util.concurrent.atomic.AtomicBoolean proposed = new java.util.concurrent.atomic.AtomicBoolean();

    /** 主动 {@code propose} 的条数（{@code getURLs()} 里还含着宿主 jar 那一类，不能拿它当证据）。 */
    private final java.util.concurrent.atomic.AtomicInteger proposedCount = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * 从 {@code propose} 加进来的 URL 里定义这个类（最后一条来源，找不到就带码说明连它也查过了）。
     *
     * <p>为什么必须真的去问：`addURL` 成功后 `getURLs()` 会列出它、`getResource` 也能看见它，**但
     * {@code loadClass} 不会**——本加载器的 {@code findClass} 只问自己那几张表。只加不查就是
     * 「装作加了」：模组以为依赖已经在类路径上，链接期才炸在看不见的地方。
     *
     * <p>顺序放在最后：先问我们自己的字节来源（垫片、宿主 jar、索引、模组），都没有才轮到外面塞进来的 URL。
     *
     * <p><b>这条路不经过我们那两道闸</b>：{@code MemberNameSyntax}/{@code WrittenBytecodeVerification} 只
     * 校验我们自己写出来的字节（这里不是），而 {@code game.requireNoResidue} 也只管主路径。所以
     * 「原版 jar 里没有这个类 + 有人 propose 了同名类」时，游戏命名空间的字节会从这里进来。
     * 记在这里是因为它听起来像漏洞，实际是 {@code propose} 的语义本身（上游也是「把外面那条 URL 加进
     * 启动器类路径」）；要收紧就得先裁定「propose 是否允许提供 net/minecraft/**」。
     */
    private Class<?> proposedFromUrl(String name, String internal, String absence) throws ClassNotFoundException {
        try {
            Class<?> fromUrl = super.findClass(name);
            HostJournal.out().println("classload-from-proposed name=" + internal
                    + "（这个类来自 propose(URL) 加进类路径的那一条，不是加载器自己的字节来源）");
            return fromUrl;
        } catch (ClassNotFoundException alsoAbsent) {
            // 不是吞：把「连 propose 的那几条 URL 也查过了」并进带码的拒绝，调用方拿到的仍是同一种事实。
            throw new ClassNotFoundException(absence + "；另行查过 propose(URL) 加进来的 "
                    + proposedCount.get() + " 条 URL，也没有这个名字", alsoAbsent);
        }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        String internal = name.replace('.', '/');
        if (startsWith(internal, UNSUPPORTED_SHIM_PREFIXES)
                && !startsWith(internal, SUPPORTED_LAUNCH_CONTAINER_PREFIXES)) {
            // 这一子树引用的类型在 1.20.1 根本不存在（1.12 的 launchwrapper），端上来必然在链接期炸。
            // 判据必须写在**字节的唯一入口**上：上一版只写进 readExclusiveLibraryClasses，于是另一条来源
            // 照旧供字节，模组得到的不是「点名类名的拒绝」，而是 resolveClass 时一句
            // NoClassDefFoundError——读的人只看到「链接失败」，看不出这是我们有意不支持。
            throw new ClassNotFoundException(HostCodes.HOST_CLASS_ABSENT + ": " + name
                    + " 属于加载器明确不支持的垫片子树（它引用 1.12 时代已不存在的类型），本加载器不提供它的字节");
        }
        Optional<byte[]> own = ownBytes(internal);
        if (own.isPresent()) {
            byte[] bytes = patchedBytes(internal, own.get());
            // 注入输出的取证：`-Dunimute.dumpHostPatches` 此前只落静态成员补丁那 9 个类，注入改写（合入成员、
            // 接口采纳、conform 副本）写出去的字节在 dump 目录里看不见——于是「class_2378 的 supers 里有没有
            // FabricRegistry」这类判据只能靠日志推断，不能靠字节。这里补上，前缀与 `host-patch` 分开（见
            // HostPatchDump#recordInjection 的说明），零模组时 transformed 为空、目录仍为空。
            if (transformed.containsKey(internal)) {
                HostPatchDump.recordInjection(internal, jarBytes(internal).orElseGet(() -> new byte[0]), bytes);
            }
            // 写回校验：变换字节与重映射字节都是我们自己写出来的，坏了必须在这里带码拒绝，
            // 而不是等 JVM 在链接期抛一个指不回「谁写坏了」的 VerifyError。
            // 名字语法（{@code MemberNameSyntax}）属于**每一份**字节，不随下面那两个条件分叉：不经注入改写
            // 直接写出的宿主类同样会在 {@code defineClass} 撞 {@code ClassFormatError}，而那时栈里只剩加载器。
            Optional<String> illegalName = MemberNameSyntax.illegalMember(bytes);
            if (illegalName.isPresent()) {
                throw new WrittenBytecodeVerification.WrittenBytecodeInvalid(name, illegalName.get());
            }
            if (transformed.containsKey(internal) || (game != null && game.covers(internal))) {
                WrittenBytecodeVerification.requireValid(name, bytes);
            } else if (game != null && startsWith(internal, GAME_NAMESPACE_PREFIXES)) {
                // 游戏命名空间里的类却来自「非改写」的那几条路：它就是绕过了改写器的那一份字节。
                // 名字上看不出异常（{@code com/mojang/blaze3d/**} 本来就叫这个名），但描述符里的混淆名
                // 会在运行期变成一句指回模组的 NoSuchMethodError，所以在这里带码拒绝。
                game.requireNoResidue(name, bytes);
            }
            return defineClass(name, bytes, 0, bytes.length, protectionDomain);
        }
        // 别名：视图说这个名字以另一套写法存在时，把那一份类**同一个对象**交回去。
        // 不许按请求名再定义一份——两份 Class 身份会让 instanceof、注入身份与反射三处静默分叉。
        if (hostView != null) {
            HostClassView.Lookup lookup = hostView.resolve(internal);
            if (lookup instanceof HostClassView.Lookup.Hit hit && !hit.internalName().equals(internal)) {
                try {
                    return loadClass(hit.internalName().replace('/', '.'), false);
                } catch (ClassNotFoundException aliasedAbsent) {
                    throw new ClassNotFoundException(HostCodes.HOST_CLASS_ABSENT + ": " + name + " 在视图里是 "
                            + hit.internalName() + "（" + hit.namespace() + "），但那个内部名也取不到："
                            + aliasedAbsent.getMessage(), aliasedAbsent);
                }
            }
            if (lookup instanceof HostClassView.Lookup.Uncovered uncovered) {
                // 「我们答不了」不许变成一次成功的加载，也不许悄悄折成「不存在」。
                // 但「我们答不了」与「有人把它塞进类路径了」是两件事：后者是真字节，先问它再决定要不要拒——
                // 否则索引没建起来的那次加载里，每一个 propose 进来的类都会撞在这句上（列着却永远加载不到）。
                String unanswered = HostCodes.HOST_CLASS_ABSENT + ": " + name + " 加载器答不了（"
                        + uncovered.reason() + "）——未覆盖不等于不存在，requester=" + requesterOf();
                if (proposed.get()) {
                    return proposedFromUrl(name, internal, unanswered);
                }
                throw new ClassNotFoundException(unanswered);
            }
        }
        // 诊断行（只印不改行为）：缺类时把「谁在要它、那个类是谁定义的」打出来。
        // 这条的存在理由很具体：一次真实启动里 Forge 模组引用 mojmap 名而宿主是 intermediary 空间，
        // 报出来的只有一句 NoClassDefFoundError——分不清「投影没跑」与「投影跑了但没换掉」。
        // 判据是「请求方由哪个加载器定义」：ModClassLoader ⇒ 投影该跑而过；HostClassLoader/父层 ⇒ 投影根本没跑。
        // 独占前缀（`net/fabricmc/**` 这类我们自己的垫片包）里，**模组也可以带同名包**：
        // fabric-api 这个模组自己就带 `net/fabricmc/fabric/impl/**` 与 `net/fabricmc/fabric/api/**`。
        // 独占规则只排除「父加载器兜底」（同一 package 两种来源会让 JVM 以 signer mismatch 拒整个加载），
        // **不排除模组装载器**——模组类必须由它自己的加载器定义，否则宿主类里的注入调用点指向它时
        // 就只剩一句 HOST_CLASS_ABSENT，而那个类其实就在某个嵌套模块里。
        if (startsWith(internal, EXCLUSIVE_PREFIXES)) {
            Class<?> fromMod = modClass(name);
            if (fromMod != null) {
                HostJournal.out().println("exclusive-prefix-from-mod name=" + internal + " definedBy="
                        + fromMod.getClassLoader().getName());
                return fromMod;
            }
        }
        String requester = requesterOf();
        HostJournal.out().println("class-absent name=" + internal + " requester=" + requester);
        // 请求方必须同时进异常消息，不能只打在 stdout：判决行与拒绝记录是从异常消息里取的，
        // 玩家/开发者拿到的那一行如果只有类名，就只能靠猜是谁在要它。
        String absence = HostCodes.HOST_CLASS_ABSENT + ": " + name + " 取不到字节，requester=" + requester
                + "；逐条查过：" + absenceReport(internal)
                + (startsWith(internal, EXCLUSIVE_PREFIXES)
                        ? "；该包由本加载器独占定义，不回落父加载器——同一 package 两种来源会让 JVM 以"
                                + " signer information does not match 拒绝整个加载"
                        : "");
        // 最后一条来源：`propose(URL)` 加进来的 URL（只在真有人加过时才查，零成本保持原行为）。
        if (proposed.get()) {
            return proposedFromUrl(name, internal, absence);
        }
        throw new ClassNotFoundException(absence);
    }

    /**
     * 「这几个来源各自返回什么」的逐条结果。
     *
     * <p>为什么不能只写一句固定文案：上一版括号里列着「变换字节 / 原版 jar / 宿主 jar / 独占包的库字节」，
     * 读起来像「我查过了」，实际一个字都没查——它只是把来源清单抄了一遍。真实代价是排查时被这句话带偏：
     * {@code org.objectweb.asm.ClassWriter} 明明打在入口 jar 里，读到「父加载器也没有提供」只能靠猜。
     * 判断可以错，证据行不许假装查过。
     */
    private String absenceReport(String internal) {
        StringBuilder text = new StringBuilder();
        probe(text, "变换字节", transformed.containsKey(internal));
        probe(text, "原版jar改写", game == null ? null : game.bytes(internal) != null);
        probe(text, "宿主jar", jarBytes(internal).isPresent());
        probe(text, "垫片包", builtinBytes(internal).isPresent());
        probe(text, "独占库字节", libraryClasses.containsKey(internal));
        String mods = String.join(",", exposedModIds());
        append(text, "模组类", mods.isEmpty()
                ? "没有（本加载器还没接模组加载器）"
                : "查过模组 " + mods + "，都不含这个条目");
        ClassLoader parent = getParent();
        if (parent == null) {
            append(text, "父加载器", "无（platform 之上）");
        } else {
            java.net.URL found = parent.getResource(internal + ".class");
            append(text, "父加载器[" + parent.getName() + "]", found == null ? "没有" : "有 " + found);
        }
        return text.toString();
    }

    /**
     * 缺类时的请求方：第一个不属于本加载器的栈帧，附上「那个类实际由哪个加载器定义」。
     *
     * <p>只用于诊断，不进任何判决。取不到时给 {@code <unknown>}，而不是编一个名字。
     */
    private static String requesterOf() {
        return java.lang.StackWalker.getInstance(java.lang.StackWalker.Option.RETAIN_CLASS_REFERENCE)
                .walk(frames -> frames
                .filter(frame -> !frame.getClassName().startsWith("dev.unimute.host.HostClassLoader"))
                // 跳过类加载的「管道帧」：它们不是请求方，只是把 loadClass 一层层转发下来的 JDK 自己的代码。
                // 不跳的话，findClass 那条路上的第一帧永远是 {@code java.lang.ClassLoader}，
                // 于是「请求方」这一栏永远是同一句没有信息量的答案——而这一栏的用途恰恰是点名是谁在要它。
                .filter(frame -> !isClassLoadingPlumbing(frame.getClassName()))
                .findFirst()
                .map(frame -> {
                    String cls = frame.getClassName();
                    Class<?> owner = frame.getDeclaringClass();
                    ClassLoader definedBy = owner == null ? null : owner.getClassLoader();
                    return cls + " definedBy="
                            + (definedBy == null ? "<bootstrap>" : definedBy.getClass().getSimpleName());
                })
                .orElse("<unknown>"));
    }

    /** 类加载自身的管道帧：{@code ClassLoader.loadClass/findClass}、{@code Class} 的反射入口、JDK 内部转发。 */
    private static boolean isClassLoadingPlumbing(String className) {
        return className.equals("java.lang.ClassLoader")
                || className.startsWith("java.lang.ClassLoader$")
                || className.equals("java.lang.Class")
                || className.startsWith("jdk.internal.loader.")
                || className.startsWith("jdk.internal.reflect.");
    }

    private static void probe(StringBuilder text, String source, boolean present) {
        append(text, source, present ? "有" : "没有");
    }

    private static void probe(StringBuilder text, String source, Boolean present) {
        append(text, source, present == null ? "没有（改写器未接）" : present ? "有" : "没有");
    }

    private static void append(StringBuilder text, String source, String result) {
        if (text.length() > 0) {
            text.append(", ");
        }
        text.append(source).append('=').append(result);
    }

    /**
     * 一个类的**发出去的那份**字节（跳过我们自己写的那两条：装配期改写视图、注入变换字节）。
     *
     * <p>只给「要原字节」的调用方用（Fabric 的 {@code getClassByteArray(name, false)}）：
     * {@link #ownBytes} 的第一来源是 {@code widenedView}，拿它当「原字节」等于把改过的当原件交出去。
     * 顺序与原版 jar 那一条一致：原版 jar 改写 → 宿主 jar 条目 → 垫片包资源 → 独占包的库字节。
     */
    private Optional<byte[]> shippedBytes(String internal) {
        return Optional.ofNullable(game == null ? null : game.bytes(internal))
                .or(() -> jarBytes(internal))
                .or(() -> builtinBytes(internal))
                .or(() -> Optional.ofNullable(libraryClasses.get(internal)));
    }

    /**
     * 一个类的字节，按固定优先序取：变换字节 → 原版 jar 改写 → 宿主 jar 自身的条目 → 垫片包资源 →
     * 独占包的库字节。
     *
     * <p>前两条是本加载器存在的理由（注入后的字节必须上场）；后三条都<b>由我们读、交给
     * {@code defineClass} 定义</b>，因此永远不带 {@code CodeSource}（证书数为 0、signer 为 null），
     * 也就永远不参与 {@code checkCerts} 的比对。
     */
    private Optional<byte[]> ownBytes(String internal) {
        return Optional.ofNullable(widenedView.get(internal))
                .or(() -> Optional.ofNullable(transformed.get(internal)))
                .or(() -> Optional.ofNullable(game == null ? null : game.bytes(internal)))
                .or(() -> jarBytes(internal))
                .or(() -> builtinBytes(internal))
                .or(() -> Optional.ofNullable(libraryClasses.get(internal)));
    }

    /**
     * 宿主 jar 里某个条目的字节：我们自己把 jar 读进内存（{@link #readClasses}，跳过 {@code META-INF/}），
     * 再 {@code defineClass} 原始字节。
     *
     * <p>为什么不直接把 jar 的 URL 交给 {@code URLClassLoader} 的 define 路径：那条路会给类挂上
     * {@code CodeSource}，而签名 jar 上的 {@code CodeSource} 就是那份证书——同一 package 里一半带证书一半不带，
     * JVM 随即以 {@code signer information does not match} 拒绝。自己读字节则永远不带。
     */
    private Optional<byte[]> jarBytes(String internal) {
        return Optional.ofNullable(hostJarClasses().get(internal));
    }

    /** 懒读宿主 jar 的类字节：一次读齐，之后从内存取，不留任何打开的 jar 句柄（句柄会让 tempDir 删不掉）。 */
    private synchronized Map<String, byte[]> hostJarClasses() {
        if (hostJarClasses == null) {
            try {
                hostJarClasses = readClasses(jarPath);
            } catch (IOException unreadable) {
                throw new IllegalStateException(
                        "宿主 jar 的类条目读不出来: " + jarPath.getFileName() + "（" + unreadable + "）——"
                                + "这不是缺字节，是字节坏了",
                        unreadable);
            }
        }
        return hostJarClasses;
    }

    /**
     * 垫片字节：按 {@link #SHIM_PREFIXES} 判前缀，字节取自我们自己的编译产物。
     *
     * <p>前缀命中却取不到字节时**返回空**，让 {@link #findClass} 走 {@code HOST_CLASS_ABSENT} 并点名这个类——
     * 那是「我们宣布了这个包由自己提供，却没给字节」的唯一正确结局：带码拒绝、可归因、不静默。
     * 这里不抛 {@code IllegalStateException}：缺垫片类与「字节坏了」是两件事，混成同一句诊断会让下一个人
     * 去查构建而不是查缺哪个类。
     */
    private Optional<byte[]> builtinBytes(String internal) {
        if (!startsWith(internal, shimPrefixes)) {
            return Optional.empty();
        }
        return Optional.ofNullable(OUR_CLASSES.getResource(internal + ".class"))
                .map(HostClassLoader::readShimBytes);
    }

    /** 本加载器目标版本下的垫片字节判定（诊断行用）：与 {@link #builtinBytes} 同一张前缀表。 */
    private boolean hasShimBytesFor(String internal) {
        return builtinBytes(internal).isPresent();
    }

    /**
     * 一份垫片类的字节：只认我们自己的编译产物，不认应用加载器那条 classpath 上的同名类。
     *
     * <p>为什么不走应用加载器：同一个类名两份定义，{@code instanceof} 当场失效，而模组正是按
     * {@code instanceof} 与接口实现分叉的。前缀判据也只在这里——放在调用方就会长出第二份前缀表。
     */
    static Optional<byte[]> shimBytes(String internal) {
        if (!startsWith(internal, SHIM_PREFIXES)) {
            return Optional.empty();
        }
        // 取不到就是空，交给 findClass 走 HOST_CLASS_ABSENT 并点名这个类——这里不自己造诊断，
        // 一份前缀表配两处「缺字节」的措辞，下一次就会出现两种互相矛盾的证据。
        return Optional.ofNullable(OUR_CLASSES.getResource(internal + ".class"))
                .map(HostClassLoader::readShimBytes);
    }

    /** 读一份垫片类的字节；读不动是构建/磁盘问题，抛而不是降级（降级会变成「类不存在」的假证据）。 */
    private static byte[] readShimBytes(java.net.URL entry) {
        try (InputStream input = entry.openStream()) {
            return readAll(input);
        } catch (IOException unreadable) {
            throw new IllegalStateException("垫片类字节读不出来: " + entry + "（" + unreadable + "）", unreadable);
        }
    }

    /**
     * 读一个 jar 里全部类的字节：内部名 → 字节。跳过 {@code META-INF/}，累计字节超上限即失败。
     *
     * <p>给注入层当宿主类输入用；顺序无关（返回排序后的映射），同一 jar 两次读取结果相等。
     *
     * <p>跳过整个 {@code META-INF/} 同时覆盖签名条目（{@code *.SF}、{@code *.RSA}、{@code *.DSA}、
     * {@code *.EC}）与 multi-release 变体：我们不做签名校验，签名条目也不是类字节。把它们读进来当类，
     * 只会让「哪些字节来自我们」这件事变得说不清。
     *
     * <p>读不动（不是 zip 容器、条目被截断）时抛 {@link UnusableJarException}，由入口折算成带码拒绝
     * {@link UnusableJarException#CODE}。分桶判据写死在这里：**只有我们自己代码里的不变量被破坏才配记
     * {@code INTERNAL_DEFECT}；输入字节坏（jar、清单、映射、版本 json）永远是带码拒绝并点名那一项**——
     * 把「输入坏」记成「加载器内部缺陷」等于把玩家的环境问题伪装成我们的崩溃，两边都查不到真因。
     */
    public static Map<String, byte[]> readClasses(Path jar) throws IOException {
        Objects.requireNonNull(jar, "jar");
        if (HostJarBytes.enabled()) {
            return readClassesShared(jar);
        }
        return readClassesStreaming(jar);
    }

    /**
     * 装配段的共用字节路径：同一个 jar 的类字节按内容 sha256 只解压一次，索引与装配两段共用。
     *
     * <p>与 {@link #readClassesStreaming} 的差别只有一处：字节从 {@link HostJarBytes} 取，可能命中。
     * **判据一个字没改**——上限仍在解压途中逐条生效（{@code HostJarBytes.of} 里），
     * {@code META-INF/} 仍整体跳过，坏 jar 仍折成 {@link UnusableJarException}。
     * 退路：{@code -Dunimute.perf.shareHostBytes=0} 走流式那一条。
     */
    private static Map<String, byte[]> readClassesShared(Path jar) throws IOException {
        HostJarBytes.Contents contents;
        try {
            contents = HostJarBytes.of(jar, MAX_HOST_BYTES);
        } catch (ZipException | EOFException unusable) {
            throw new UnusableJarException(jar, reasonOf(unusable), unusable);
        }
        Map<String, byte[]> classes = new TreeMap<>(contents.classes());
        // 命中时 bytes 是 0（这一遍没解压、没读盘），未命中时是这一份的类字节总量。
        long decompressed = contents.readFromDisk() ? contents.classBytes() : 0L;
        dev.unimute.host.timings.PhaseTimings.noteIo(1, decompressed);
        dev.unimute.host.timings.PhaseTimings.noteClasses(classes.size());
        return new LinkedHashMap<>(classes);
    }

    /** 改动前那段流式实现（逐条 inflate、逐条计上限）：{@link HostJarBytes} 关掉时的唯一退路。 */
    private static Map<String, byte[]> readClassesStreaming(Path jar) throws IOException {
        Map<String, byte[]> classes = new TreeMap<>();
        long total = 0;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith(META_INF)) {
                    continue;
                }
                byte[] bytes = readAll(zip.getInputStream(entry));
                total += bytes.length;
                if (total > MAX_HOST_BYTES) {
                    throw new IOException("宿主 jar 的类字节总量超过上限 " + MAX_HOST_BYTES + " 字节: " + jar.getFileName());
                }
                classes.put(name.substring(0, name.length() - ".class".length()), bytes);
            }
        } catch (ZipException | EOFException unusable) {
            throw new UnusableJarException(jar, reasonOf(unusable), unusable);
        }
        // 分段计时的读取量：这里每读一个 jar 就记「一个文件、这么多个类、这么多字节」。
        // 计在解压之后（失败的那份抛在上面，不会被记成「读过」）。
        dev.unimute.host.timings.PhaseTimings.noteIo(1, total);
        dev.unimute.host.timings.PhaseTimings.noteClasses(classes.size());
        return new LinkedHashMap<>(classes);
    }

    /**
     * 只验输入 jar 可读：打开 zip、完整读出一条类字节，其余不保留。
     *
     * <p>为什么单独一个入口：不给 {@code --run} 时我们只建索引、不读字节，坏 jar 会让索引为空而判决仍然是
     * {@code PASS}——那是一条把「我们读不动」伪装成「一切正常」的假通过。判据与 {@link #readClasses}
     * 同一句：输入坏是带码拒绝，不是内部缺陷；跳过哪些条目的判据也同一句（{@code META-INF/} 下的签名条目与
     * multi-release 变体都不算可验的类字节，只有它们时这个 jar 就是「没有类」而不是「读不动」）。
     */
    public static void verifyReadable(Path jar) throws IOException {
        Objects.requireNonNull(jar, "jar");
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.endsWith(".class") && !name.startsWith(META_INF)) {
                    readAll(zip.getInputStream(entry));
                    return;
                }
            }
        } catch (ZipException | EOFException unusable) {
            throw new UnusableJarException(jar, reasonOf(unusable), unusable);
        }
    }

    /**
     * 独占包里只存在于库 jar 的类（{@code com.mojang.brigadier}、{@code com.mojang.serialization}…）：
     * 由我们自己读、自己定义，因此它们与 {@code com.mojang.blaze3d} 这类客户端 jar 里的类落在同一个
     * 加载器和同一个 package 上，signer 集合恒为空。
     *
     * <p>只取独占包前缀的条目：其余库类（netty、gson…）照旧由库加载器定义，不在这里复制一份，
     * 否则同一个类会存在两份静态状态。
     *
     * <p>{@link #UNSUPPORTED_SHIM_PREFIXES} 那一族被剔掉：它们引用的类型在 1.20.1 不存在，
     * 端上去必然链接失败。剔掉之后，模组要它们会得到点名类名的 {@code HOST_CLASS_ABSENT}。
     */
    static Map<String, byte[]> readExclusiveLibraryClasses(List<Path> libraryJars) throws IOException {
        if (HostJarBytes.enabled()) {
            return readExclusiveLibraryClassesShared(libraryJars);
        }
        Map<String, byte[]> classes = new TreeMap<>();
        long total = 0;
        for (Path jar : libraryJars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                var entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (!name.endsWith(".class") || name.startsWith(META_INF)) {
                        continue;
                    }
                    String internal = name.substring(0, name.length() - ".class".length());
                    if (!startsWith(internal, EXCLUSIVE_PREFIXES) || startsWith(internal, UNSUPPORTED_SHIM_PREFIXES)) {
                        continue;
                    }
                    byte[] bytes = readAll(zip.getInputStream(entry));
                    total += bytes.length;
                    if (total > MAX_HOST_BYTES) {
                        throw new IOException("独占包的库类字节总量超过上限 " + MAX_HOST_BYTES + " 字节: "
                                + jar.getFileName());
                    }
                    classes.putIfAbsent(internal, bytes);
                }
            } catch (ZipException | EOFException unusable) {
                throw new UnusableJarException(jar, reasonOf(unusable), unusable);
            }
        }
        return classes;
    }

    /**
     * 库 jar 的共用字节路径：宿主 jar 在装配段已经用 {@link HostJarBytes} 读过一次的那份字节，
     * 这里若还要某些 jar（同一批库可能既是宿主又是独占包来源），只解压一次。
     *
     * <p>判据与流式版本同一句：只取独占包前缀、剔掉 {@link #UNSUPPORTED_SHIM_PREFIXES}、
     * {@code META-INF/} 整体跳过、上限 {@link #MAX_HOST_BYTES}（由 {@code HostJarBytes.of} 在解压途中生效）。
     * 差别只有「同名字段先到者胜」这一条保持 {@code putIfAbsent}——命中与未命中都必须先到者胜。
     */
    private static Map<String, byte[]> readExclusiveLibraryClassesShared(List<Path> libraryJars) throws IOException {
        Map<String, byte[]> classes = new TreeMap<>();
        // 上限与流式版本同一个口径：**跨全部库 jar 累计**，不是每个 jar 各一份。命中时这一份的字节
        // 已在上次解压时验过上限，累计口径仍按它的类字节总量继续加，账才不会因为命中而变小。
        long total = 0;
        for (Path jar : libraryJars) {
            HostJarBytes.Contents contents;
            try {
                contents = HostJarBytes.of(jar, MAX_HOST_BYTES);
            } catch (ZipException | EOFException unusable) {
                throw new UnusableJarException(jar, reasonOf(unusable), unusable);
            }
            for (String internal : contents.classes().keySet()) {
                if (!startsWith(internal, EXCLUSIVE_PREFIXES) || startsWith(internal, UNSUPPORTED_SHIM_PREFIXES)) {
                    continue;
                }
                byte[] bytes = contents.classes().get(internal);
                // 与流式版本同一个口径：**只数会被收下的那一族类**的字节，命中时也照数。
                total += bytes.length;
                if (total > MAX_HOST_BYTES) {
                    throw new IOException("独占包的库类字节总量超过上限 " + MAX_HOST_BYTES + " 字节: "
                            + jar.getFileName());
                }
                classes.putIfAbsent(internal, bytes);
            }
        }
        return classes;
    }

    private static boolean startsWith(String internal, List<String> prefixes) {
        for (String prefix : prefixes) {
            if (internal.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /** 两张前缀表拼成 {@link #EXCLUSIVE_PREFIXES}：拼起来而不是手抄一份，第二份真值迟早会漂。 */
    private static List<String> concat(List<String> first, List<String> second) {
        List<String> all = new java.util.ArrayList<>(first.size() + second.size());
        all.addAll(first);
        all.addAll(second);
        return List.copyOf(all);
    }

    /**
     * 「这个类名归我们独占，模组自带也不算」的唯一判据——{@link ModClassLoader} 也读这一处。
     *
     * <p><b>为什么必须共用一份</b>：判据在两处各写一次，就会出现「宿主认为模组不许覆盖、模组加载器却让它
     * child-first 定义」——两处都自洽、结果却分叉，而症状是模组侧一句名字一模一样的
     * {@code ClassCastException}（真机 head {@code 57c46bb2} 与随后那条 `ModInitializer` 都是这么来的）。
     *
     * <p>次序与 {@link #loadClass} 一致：{@link #MOD_FIRST_PREFIXES} 是**从身份族里开出来的口子**，
     * 模组自带时要赢（{@code net/fabricmc/fabric/**} 的 fabric-api 那份就是较新实现），所以先排除它们。
     */
    public static boolean identityOwned(String internal) {
        if (startsWith(internal, VENDORED_LIBRARY_PREFIXES)) {
            // 随入口 jar 编译的上游库（maven-artifact、night-config）：唯一的定义者是应用加载器。
            // 模组自带同名嵌套件（create 的 night-config jar-in-jar）时也必须父优先，否则两边各 define
            // 一份同名 Class，isInstance 与静态状态分裂——与身份族是同一条不变量。
            return true;
        }
        return startsWith(internal, IDENTITY_PREFIXES) && !startsWith(internal, MOD_FIRST_PREFIXES);
    }

    private static String reasonOf(Exception unusable) {
        String message = unusable.getMessage();
        return message == null || message.isBlank()
                ? unusable.getClass().getSimpleName()
                : unusable.getClass().getSimpleName() + ": " + message;
    }

    /**
     * 输入 jar 的字节不可用：不是 zip 容器、中央目录损坏、条目被截断。
     *
     * <p>它不是内部缺陷，因此不落 {@code INTERNAL_DEFECT}，而是带着 {@link #CODE} 与出事文件名走带码拒绝：
     * 玩家要看到的是「哪个文件坏了、为什么」，不是我们的首三帧。
     */
    public static final class UnusableJarException extends IOException {

        /** 拒绝码：库/宿主 jar 的字节本身不可用。 */
        // 码串的唯一声明点在 `BootCode`：这里抄第二份，改码表时就会漂移。
        public static final String CODE = dev.unimute.boot.BootCode.LIBRARY_JAR_UNUSABLE.name();

        private final transient Path jar;
        private final String reason;
        private static final long serialVersionUID = 1L;

        UnusableJarException(Path jar, String reason, Throwable cause) {
            super(CODE + " jar=" + jar + " reason=" + reason, cause);
            this.jar = jar;
            this.reason = reason;
        }

        public Path jar() {
            return jar;
        }

        public String reason() {
            return reason;
        }
    }

    private static byte[] readAll(InputStream stream) throws IOException {
        try (InputStream input = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            input.transferTo(buffer);
            return buffer.toByteArray();
        }
    }
}
