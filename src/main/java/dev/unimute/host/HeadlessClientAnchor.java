package dev.unimute.host;

import dev.unimute.boot.HeadlessClientAnchors;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Objects;
import sun.misc.Unsafe;

/**
 * 无头 {@code --run} 路径的**最小客户端锚点**：让 {@code Minecraft.getInstance()} 在入口点执行期不再返回
 * {@code null}，但只填「构造出来就是真对象」的那几格，不伪造窗口、世界或渲染器。
 *
 * <h2>为什么要有它</h2>
 * <p>{@code --run} 没有 GLFW/Display，不能调 {@code Minecraft} 的真构造器（它要建窗口、初始化 GL/渲染管线）。
 * 但客户端模组在入口点里调 {@code Minecraft.getInstance().options} 注册键位是常规写法：
 * 真机证据是 entityculling 的 {@code ModLoaderUtil.registerKeybind} 读 {@code class_310.field_1690}
 * （{@code options}），以及 fabric-api 的 {@code KeyBindingRegistryImpl} 同样读 {@code getInstance().options}。
 * 此前 {@code getInstance()} 返回 {@code null}，这些入口点直接 NPE，并被记成
 * {@code MOD_DEFECT / ENTRYPOINT_INVOCATION_FAILED}——把「无头运行缺客户端实例」错记成模组写坏了。
 *
 * <h2>边界（写死在这里，不许后来者放宽）</h2>
 * <ol>
 *   <li><b>只在无头 {@code --run} 路径安装</b>：只在 {@link HostRunner} 的命令行执行路径、且宿主加载器确实提供
 *       {@code class_310} 时安装；游戏内路径（{@code HostLauncher}）与夹具测试不走这里。</li>
 *   <li><b>只装真实对象</b>：{@code options} 优先走真构造器构造出来的 {@code class_315}（它自己会填好
 *       {@code keyMappings} 数组）；真构造器被链接错误打断时（见第 6 条）回落到最小实例——
 *       {@code minecraft}/{@code optionsFile} 两格仍是真实引用，{@code keyMappings} 填不出就留 {@code null}
 *       并在缺口行点名。<b>不用</b>「空数组/空壳顶替」已填的格子。</li>
 *   <li><b>资源重载监听面是真的</b>：{@code resourceManager} 填的是**真构造器**构造出来的
 *       {@code class_3304}（它只建监听表与空 {@code MultiPackResourceManager}，无头路径构造得出来）；
 *       模组在入口点里 {@code registerReloadListener} 是真注册（落进真实的监听表）。无头路径不触发重载——
 *       注册过的监听器没有重载点，这一事实在缺口行里如实说明。</li>
 *   <li><b>故意留空的格子如实留空</b>：{@code window}、{@code level}、{@code player}、{@code screen} 保持
 *       {@code null}——无头路径本来就没有窗口/世界；最小实例下 {@code keyMappings} 也留空并点名。
 *       谁在这上面不做 null 检查而崩，那是它在真实客户端上同阶段也会崩的写法，不在这里用假对象掩盖。</li>
 *   <li><b>装不上就明说</b>：没有宿主类、没有启动目录、反射/构造失败都落一行可审计日志、不发布半成品实例；
 *       此后入口点若仍撞 {@code getInstance()} 为 null，{@link EntrypointInvoker} 按加载器缺口归因，不再记模组缺陷。</li>
 *   <li><b>真构造器被链接错误打断时回落最小实例，且归因到我方</b>：实机证据（run45-r8 create-1.20.1-6.0.8）
 *       是 {@code Options.<init>} 尾部调 {@code load()}，而合并进 {@code load()} 的模组 mixin 回调体里还留着
 *       **未翻译的 mojmap 名**（flywheel {@code OptionsMixin} 的 {@code checkcast net/minecraft/client/Options}）——
 *       宿主命名空间是 intermediary，这个名字永远解析不了。这个失败是合并/投影层的债（归我方），不是
 *       「缺客户端实例」；此时用 {@code Unsafe.allocateInstance} + 真实引用兜底，让入口点继续跑，
 *       缺口行点名缺失类与其写法形态，真正的修法在合并/投影层。</li>
 *   <li><b>可还原</b>：静态单例原本的值被保存，一次运行结束（{@link HostRunner#close()}）时写回，
 *       不让合成实例泄漏到同 JVM 的下一次运行或测试。</li>
 * </ol>
 */
final class HeadlessClientAnchor {

    private static final Unsafe UNSAFE = unsafe();

    /** 当前发布出去的合成实例；{@code null} 表示没有安装。 */
    private static Object syntheticInstance;

    /** 被写入静态字段的那个类；还原时用。 */
    private static Class<?> minecraftType;

    /** 安装前静态字段里的原值（正常为 {@code null}）：还原时写回。 */
    private static Object previousInstance;

    /** 已发布到实例上的 options（暂停期间从字段里取下来，入口点结束后原样写回）。 */
    private static Object installedOptions;
    private static Field installedOptionsField;

    /** options 当前是否处于「暂存为 null」的入口点窗口里（幂等切换判据）。 */
    private static boolean optionsSuspended;

    /**
     * 按模组的加载器线切换 options 可见性：**Fabric 线暂存为 null、Forge 线恢复**。
     *
     * <p>两条上游时序本身冲突，同一个全局字段无法同时满足，所以按线分时（不是二选一）：
     * <ul>
     *   <li>Fabric 的 client 入口点在 Options 构造**之前**跑，fabric-key-binding-api 的
     *       {@code KeyBindingRegistryImpl.registerKeyBinding} 见 options 非空就抛
     *       {@code GameOptions has already been initialised}（jei/modmenu 实测）；</li>
     *   <li>Forge 线模组构造器里读 {@code Minecraft.getInstance().options.keyMappings}
     *       （entityculling 实测：options 为 null 时 NPE {@code field_1839}）。</li>
     * </ul>
     * 逐条入口点调用前切一次：Fabric → 暂存 null；Forge/NeoForge → 写回真实 options。
     * 全部入口点跑完由 {@code HostRunner} 再 {@link #resumeOptionsAfterEntrypoints()} 兜底写回。
     */
    static void applyOptionsVisibilityForLoader(String sourceLoader) {
        if ("fabric".equalsIgnoreCase(sourceLoader)) {
            suspendOptionsForEntrypoints();
        } else {
            resumeOptionsAfterEntrypoints();
        }
    }

    /** 入口点期间暂停 options：fabric-key-binding-api 要求 registerKeyBinding 时 options 仍为 null（上游时序）。 */
    static void suspendOptionsForEntrypoints() {
        if (optionsSuspended || syntheticInstance == null || installedOptions == null || installedOptionsField == null) {
            HostJournal.out().println("headless-client options state=skip"
                    + " reason=already-deferred-or-no-installed-options");
            return;
        }
        try {
            UNSAFE.putObject(syntheticInstance, UNSAFE.objectFieldOffset(installedOptionsField), null);
            optionsSuspended = true;
            HostJournal.out().println("headless-client options state=deferred-during-entrypoints"
                    + " reason=fabric-keybinding-requires-null-before-options-init");
        } catch (RuntimeException e) {
            recordGap("无头客户端 options 入口点期间暂存失败：" + EntrypointInvoker.describe(e));
        }
    }

    /** 入口点全部执行完后，把先前造好的真实 options 写回 Minecraft 实例。 */
    static void resumeOptionsAfterEntrypoints() {
        if (!optionsSuspended || syntheticInstance == null || installedOptions == null || installedOptionsField == null) {
            HostJournal.out().println("headless-client options state=skip"
                    + " reason=not-suspended-or-no-installed-options");
            return;
        }
        try {
            UNSAFE.putObject(syntheticInstance, UNSAFE.objectFieldOffset(installedOptionsField), installedOptions);
            optionsSuspended = false;
            HostJournal.out().println("headless-client options state=resumed-after-entrypoints");
        } catch (RuntimeException e) {
            recordGap("无头客户端 options 入口点结束后写回失败：" + EntrypointInvoker.describe(e));
        }
    }

    private HeadlessClientAnchor() {}

    /**
     * 安装最小客户端实例。一次运行只调一次。
     *
     * <p>失败不抛给调用方：入口点仍要继续跑，由后续的失败归因（或这行日志）说清楚缺了什么，而不是
     * 把一个可选能力装不上升级成整场启动失败。
     *
     * @param loader  宿主加载器（只有 {@link HostClassLoader} 才可能持有游戏类）
     * @param gameDir 本次运行的工作目录；构造 {@code options} 与填 {@code gameDirectory} 都用它
     */
    static void install(ClassLoader loader, Path gameDir) {
        if (syntheticInstance != null) {
            throw new IllegalStateException("无头客户端锚点已经安装过：一次运行只允许安装一次");
        }
        if (!(loader instanceof HostClassLoader host)) {
            // 夹具/非游戏类路径：没有宿主加载器也没有原版类，静默跳过（不往被测输出里加行）。
            return;
        }
        if (!host.supplies(HeadlessClientAnchors.MINECRAFT_CLASS)) {
            recordGap("宿主加载器里没有 " + HeadlessClientAnchors.MINECRAFT_CLASS
                    + "：这次不是游戏类路径，不安装无头客户端实例");
            return;
        }
        if (gameDir == null) {
            recordGap("本次运行没有启动目录：无法构造 options，不安装无头客户端实例");
            return;
        }
        try {
            Class<?> minecraft = Class.forName(HeadlessClientAnchors.MINECRAFT_CLASS, true, loader);
            Class<?> optionsType = Class.forName(HeadlessClientAnchors.OPTIONS_CLASS, true, loader);
            Object instance = UNSAFE.allocateInstance(minecraft);
            // is64Bit 要在构造 Options 之前填：class_315 的构造器会调 class_310.method_1540() 读它挑默认值。
            Field is64Bit = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_IS_64_BIT_FIELD);
            if (is64Bit.getType() != boolean.class) {
                throw new IllegalStateException("字段 " + is64Bit + " 不是 boolean：锚点字段布局与这版不符");
            }
            UNSAFE.putBoolean(instance, UNSAFE.objectFieldOffset(is64Bit), is64BitJvm());
            boolean minimal = false;
            Object options;
            try {
                options = constructRealOptions(minecraft, optionsType, instance, gameDir);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError constructionFailed) {
                // 真构造器被链接错误打断：实机证据（run45-r8 create + flywheel）是合并进 class_315.load() 的
                // mixin 回调体里还留着未翻译的 mojmap 名（checkcast net/minecraft/client/Options）。这是
                // 合并/投影层的债，归我方——不是「缺客户端实例」，更不是模组的错。缺口行点名后走最小实例兜底，
                // 让入口点继续跑；不是链接错误（真构造器抛的是游戏逻辑异常）时不兜底：那说明运行状态本身坏了，
                // 装一个空壳只会把失败藏进更远的地方。
                MissingName missing = missingLinkageName(constructionFailed);
                if (missing == null) {
                    throw constructionFailed;
                }
                recordGap("真构造 Options 被链接错误打断，改走最小实例：missing=" + missing.name()
                        + " form=" + (missing.mojmapForm() ? "mojmap（合并进游戏类的字节还带着未翻译的名字——"
                                + "合并/投影层的债，归加载器侧；真正的修法在那两层）" : "非 intermediary（宿主类覆盖缺口，归加载器侧）")
                        + " detail=" + EntrypointInvoker.describe(constructionFailed));
                options = minimalOptions(optionsType, minecraft, instance, gameDir);
                if (options == null) {
                    // 最小实例也没造出来：不装锚点、如实留痕（静默 return 会让 getInstance() 维持 null
                    // 而日志里一片安静——那正是要堵的形态）。
                    recordGap("最小客户端 Options 实例构造失败（minimalOptions 返回空），本次不装无头客户端"
                            + "实例：getInstance() 维持 null，依赖它的入口点会按各自行为失败");
                    return;
                }
                minimal = true;
            }
            Field optionsField = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD);
            Field gameDirectory = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_GAME_DIRECTORY_FIELD);
            Field instanceField = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD);
            if (!optionsField.getType().isInstance(options)
                    || !gameDirectory.getType().isInstance(gameDir.toFile())
                    || !instanceField.getType().isInstance(instance)) {
                throw new IllegalStateException("Minecraft 字段类型与这版不符："
                        + HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD + "=" + optionsField.getType()
                        + "，" + HeadlessClientAnchors.MINECRAFT_GAME_DIRECTORY_FIELD
                        + "=" + gameDirectory.getType()
                        + "，" + HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD + "=" + instanceField.getType());
            }
            UNSAFE.putObject(instance, UNSAFE.objectFieldOffset(optionsField), options);
            UNSAFE.putObject(instance, UNSAFE.objectFieldOffset(gameDirectory), gameDir.toFile());
            boolean resourceManagerFilled = fillResourceManager(host, loader, minecraft, instance);
            boolean userFilled = fillUser(host, loader, minecraft, instance);
            Object staticBase = UNSAFE.staticFieldBase(instanceField);
            long staticOffset = UNSAFE.staticFieldOffset(instanceField);
            Object existing = UNSAFE.getObject(staticBase, staticOffset);
            if (existing != null) {
                recordGap("静态实例字段 " + HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD
                        + " 已经有值（真实客户端实例已存在）：不覆盖，保持原实例");
                return;
            }
            // 最后发布静态单例：实例字段全部填好之后别人才看得见它。
            UNSAFE.putObject(staticBase, staticOffset, instance);
            previousInstance = existing;
            minecraftType = minecraft;
            syntheticInstance = instance;
            installedOptions = options;
            installedOptionsField = optionsField;
            HostJournal.out().println("headless-client state=installed"
                    + (minimal ? " mode=minimal" : "")
                    + " class=" + HeadlessClientAnchors.MINECRAFT_CLASS
                    + " fields=" + HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD
                    + "," + HeadlessClientAnchors.MINECRAFT_GAME_DIRECTORY_FIELD
                    + "," + HeadlessClientAnchors.MINECRAFT_IS_64_BIT_FIELD
                    + (resourceManagerFilled ? "," + HeadlessClientAnchors.MINECRAFT_RESOURCE_MANAGER_FIELD : "")
                    + " leftNull=" + (minimal
                            ? HeadlessClientAnchors.OPTIONS_KEY_MAPPINGS_FIELD + "(minimal),window,level,player,screen"
                            : "window,level,player,screen")
                    + (minimal ? " note=keyMappings 留 null：真构造器才建它，入口点读它会拿到 null——缺口在上面那行点名"
                            : ""));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError broken) {
            recordGap("安装无头客户端实例失败：" + EntrypointInvoker.describe(broken));
        }
    }

    /**
     * 真构造 {@code Options}：真构造器自己填 {@code keyMappings}、读 options.txt（不存在就保持默认值）。
     * 失败原样抛给调用方分类——这里不做任何兜底。
     */
    private static Object constructRealOptions(Class<?> minecraft, Class<?> optionsType, Object instance, Path gameDir)
            throws ReflectiveOperationException {
        Constructor<?> optionsConstructor = optionsType.getDeclaredConstructor(minecraft, File.class);
        if (!optionsConstructor.trySetAccessible()) {
            throw new IllegalStateException("options 构造器 " + HeadlessClientAnchors.OPTIONS_CLASS
                    + HeadlessClientAnchors.MINECRAFT_CLASS + "/java.io.File 不可访问（模块或可见性限制）");
        }
        // 上游 Minecraft 构造器传的是 options.txt 文件本身（gameDirectory.resolve("options.txt").toFile()），
        // 不是游戏目录：Options(Minecraft, File) 把这个实参直接存进 optionsFile 并用它读写配置。
        // 传目录会让真构造器读出/写错路径（Options.optionsFile 断言为 …/options.txt）。
        return optionsConstructor.newInstance(instance, new File(gameDir.toFile(), "options.txt"));
    }

    /**
     * 最小 {@code Options} 实例（真构造器被链接错误打断时的兜底）：{@code Unsafe.allocateInstance} 后只填
     * 两格**如实填得出的**——{@code minecraft}（这次运行的真实合成实例引用）与 {@code optionsFile}
     * （真实的 options.txt 路径，真构造器读的就是它）。{@code keyMappings} 只能由真构造器建，这里填不出，
     * **留 null**，调用方在缺口行点名。
     *
     * @return 装好的最小实例；装不上（字段布局与这版不符等）返回 {@code null}——调用方不再发布半成品
     */
    private static Object minimalOptions(Class<?> optionsType, Class<?> minecraft, Object instance, Path gameDir) {
        try {
            Object options = UNSAFE.allocateInstance(optionsType);
            Field minecraftField = optionsType.getDeclaredField(HeadlessClientAnchors.OPTIONS_MINECRAFT_FIELD);
            Field optionsFileField = optionsType.getDeclaredField(HeadlessClientAnchors.OPTIONS_FILE_FIELD);
            if (!minecraftField.getType().isInstance(instance) || optionsFileField.getType() != File.class) {
                throw new IllegalStateException("Options 字段类型与这版不符："
                        + HeadlessClientAnchors.OPTIONS_MINECRAFT_FIELD + "=" + minecraftField.getType()
                        + "，" + HeadlessClientAnchors.OPTIONS_FILE_FIELD + "=" + optionsFileField.getType());
            }
            UNSAFE.putObject(options, UNSAFE.objectFieldOffset(minecraftField), instance);
            // optionsFile 与真构造器同一形状：new File(gameDirectory, "options.txt")。真实路径，不是占位串。
            UNSAFE.putObject(options, UNSAFE.objectFieldOffset(optionsFileField),
                    new File(gameDir.toFile(), "options.txt"));
            return options;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError broken) {
            recordGap("最小 Options 实例也装不上（不发布半成品）：missing-fields="
                    + HeadlessClientAnchors.OPTIONS_MINECRAFT_FIELD + "," + HeadlessClientAnchors.OPTIONS_FILE_FIELD
                    + " detail=" + EntrypointInvoker.describe(broken));
            return null;
        }
    }

    /**
     * 装资源重载监听面：{@code Minecraft.resourceManager} 填**真构造器**构造出来的 {@code class_3304}
     * （{@code new ReloadableResourceManager(PackType.CLIENT_RESOURCES)}——它只建监听表与空
     * {@code MultiPackResourceManager}，无头路径构造得出来）。模组构造期（geckolib 实证）的守卫判的就是
     * 「resourceManager 是不是 ReloadableResourceManager」，这里给的是真实例，守卫因此为**真**成立，
     * 不是被绕掉；{@code registerReloadListener} 落进真实的监听表。
     *
     * <p>无头路径没有资源装载阶段：注册过的监听器没有重载点。这一事实写进缺口行，不许静默。
     *
     * @return {@code true} 表示已真实装配；{@code false} 表示这一版/这条路装不出（缺口行已点名，字段留 null）
     */
    private static boolean fillResourceManager(
            HostClassLoader host, ClassLoader loader, Class<?> minecraft, Object instance) {
        if (!host.supplies(HeadlessClientAnchors.RELOADABLE_RESOURCE_MANAGER_CLASS)
                || !host.supplies(HeadlessClientAnchors.PACK_TYPE_CLASS)) {
            recordGap("宿主加载器里没有 " + HeadlessClientAnchors.RELOADABLE_RESOURCE_MANAGER_CLASS
                    + " 或 " + HeadlessClientAnchors.PACK_TYPE_CLASS + "：resourceManager 留 null（缺口已点名）");
            return false;
        }
        try {
            Class<?> managerType = Class.forName(
                    HeadlessClientAnchors.RELOADABLE_RESOURCE_MANAGER_CLASS, true, loader);
            Class<?> packType = Class.forName(HeadlessClientAnchors.PACK_TYPE_CLASS, true, loader);
            Field clientResources = packType.getDeclaredField(
                    HeadlessClientAnchors.PACK_TYPE_CLIENT_RESOURCES_FIELD);
            Object clientResourcesValue = clientResources.get(null);
            if (clientResourcesValue == null) {
                recordGap("PackType 常量 " + HeadlessClientAnchors.PACK_TYPE_CLIENT_RESOURCES_FIELD
                        + " 是 null：resourceManager 留 null（缺口已点名）");
                return false;
            }
            Constructor<?> constructor = managerType.getDeclaredConstructor(packType);
            if (!constructor.trySetAccessible()) {
                recordGap("ReloadableResourceManager 构造器不可访问（模块或可见性限制）：resourceManager 留 null");
                return false;
            }
            // 真实构造：监听表由构造器建（Lists.newArrayList），空包表也是真构造（new MultiPackResourceManager(type, List.of())）。
            Object manager = constructor.newInstance(clientResourcesValue);
            Field field = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_RESOURCE_MANAGER_FIELD);
            if (!field.getType().isInstance(manager)) {
                throw new IllegalStateException("resourceManager 字段类型与这版不符："
                        + HeadlessClientAnchors.MINECRAFT_RESOURCE_MANAGER_FIELD + "=" + field.getType());
            }
            UNSAFE.putObject(instance, UNSAFE.objectFieldOffset(field), manager);
            HostJournal.out().println("headless-client resource-manager state=installed class="
                    + HeadlessClientAnchors.RELOADABLE_RESOURCE_MANAGER_CLASS
                    + " constructor=real note=模组可真注册重载监听器；无头路径没有重载点，注册过的监听器不会被执行");
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError broken) {
            recordGap("装配资源重载监听面失败：resourceManager 留 null（缺口已点名） detail="
                    + EntrypointInvoker.describe(broken));
            return false;
        }
    }

    /**
     * 填 {@code Minecraft} 的 {@code user}（{@code field_1726}）：上游客户端一定有登录用户，
     * 入口点里读 {@code Minecraft.getInstance().getUser().getProfileId()} 的模组（jei 配置目录按 UUID 分）
     * 在无头路径此前拿 null 直接 NPE。用客户端类自己的公开构造器造一个离线用户（全零 UUID、空令牌），
     * 构造不出来时留 null 并记缺口，不阻断启动。
     */
    private static boolean fillUser(HostClassLoader host, ClassLoader loader, Class<?> minecraft, Object instance) {
        if (!host.supplies(HeadlessClientAnchors.USER_CLASS)) {
            return false;
        }
        try {
            Class<?> userType = Class.forName(HeadlessClientAnchors.USER_CLASS, true, loader);
            Class<?> userKind = Class.forName(HeadlessClientAnchors.USER_TYPE_CLASS, true, loader);
            Object[] kinds = userKind.getEnumConstants();
            Object kind = kinds != null && kinds.length > 0 ? kinds[0] : null;
            Constructor<?> ctor = userType.getDeclaredConstructor(
                    String.class, String.class, String.class,
                    java.util.Optional.class, java.util.Optional.class, userKind);
            if (!ctor.trySetAccessible()) {
                return false;
            }
            Object user = ctor.newInstance("Player", "00000000-0000-0000-0000-000000000000", "0",
                    java.util.Optional.empty(), java.util.Optional.empty(), kind);
            Field userField = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_USER_FIELD);
            UNSAFE.putObject(instance, UNSAFE.objectFieldOffset(userField), user);
            HostJournal.out().println("headless-client user state=installed class=" + HeadlessClientAnchors.USER_CLASS
                    + " profileId=00000000-0000-0000-0000-000000000000");
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError broken) {
            recordGap("装配无头客户端 user 失败：user 留 null（读 getUser() 的入口点会拿到 null） detail="
                    + EntrypointInvoker.describe(broken));
            return false;
        }
    }

    /** 异常链里第一处链接失败的缺类名：{@code NoClassDefFoundError} 的 message 就是那个内部名。 */
    private record MissingName(String name, boolean mojmapForm) {}

    /**
     * 从失败链里找 {@code NoClassDefFoundError}/{@code ClassNotFoundException}：找到了返回缺类名与写法形态
     * （mojmap 形态 = 合并字节没翻译；intermediary 形态 = 宿主覆盖缺口）；链接失败之外的失败返回 {@code null}
     * ——那种失败不兜底。
     */
    private static MissingName missingLinkageName(Throwable thrown) {
        for (Throwable current = thrown; current != null; current = current.getCause()) {
            String missing = current instanceof NoClassDefFoundError || current instanceof ClassNotFoundException
                    ? current.getMessage()
                    : null;
            if (missing != null) {
                String internal = missing.replace('.', '/');
                return new MissingName(internal, isMojmapForm(internal));
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return null;
    }

    /**
     * 缺类名是不是 **mojmap（或官方明文）形态**：宿主命名空间是 intermediary——
     * {@code net.minecraft.class_310} 这种 {@code class_NNNN} 拼写才是宿主能答的名字；
     * {@code net.minecraft.client.Options} 这类明文包路径在宿主命名空间里永远解析不了。
     */
    private static boolean isMojmapForm(String internal) {
        if (!internal.startsWith("net/minecraft/") && !internal.startsWith("com/mojang/")) {
            return false;
        }
        return !internal.matches("net/minecraft/class_\\d+(\\$\\S+)?");
    }

    /** 还原静态单例：把安装前保存的值写回去，清掉合成实例标记。没有安装时什么都不做。 */
    static void reset() {
        if (syntheticInstance != null) {
            try {
                Field instanceField = minecraftType.getDeclaredField(HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD);
                UNSAFE.putObject(
                        UNSAFE.staticFieldBase(instanceField),
                        UNSAFE.staticFieldOffset(instanceField),
                        previousInstance);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError broken) {
                recordGap("还原无头客户端静态实例失败：" + EntrypointInvoker.describe(broken));
            } finally {
                syntheticInstance = null;
                minecraftType = null;
                previousInstance = null;
                installedOptions = null;
                installedOptionsField = null;
                optionsSuspended = false;
            }
        }
    }

    /** 这个对象是不是我们装出来的无头客户端实例：崩溃页据此判定「没有窗口」，不冒充真实客户端。 */
    static boolean isSynthetic(Object candidate) {
        return candidate != null && candidate == syntheticInstance;
    }

    /**
     * 异常链里是不是「{@code Minecraft.getInstance()} 返回 null 导致 NPE」。
     *
     * <p>只认 JDK 帮助性 NPE 消息里由 {@code class_310.method_1551()} 返回 null 的那一种；
     * 认它是因为这条失败在无头路径里属于**加载器的运行时能力缺口**，不是模组写错。
     */
    static boolean isMissingClientInstance(Throwable thrown) {
        String needle = needle();
        int depth = 0;
        for (Throwable current = thrown; current != null && depth < 8; current = current.getCause(), depth++) {
            if (current instanceof NullPointerException) {
                String message = current.getMessage();
                if (message != null && message.contains(needle)) {
                    return true;
                }
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }

    /** NPE 消息里点名的那个调用：{@code net.minecraft.class_310.method_1551()}。 */
    private static String needle() {
        return HeadlessClientAnchors.MINECRAFT_CLASS.replace('/', '.') + "."
                + HeadlessClientAnchors.MINECRAFT_GET_INSTANCE_METHOD + "()";
    }

    private static boolean is64BitJvm() {
        return System.getProperty("sun.arch.data.model", "").contains("64");
    }

    private static Unsafe unsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException unavailable) {
            throw new IllegalStateException("运行环境不提供 sun.misc.Unsafe（jdk.unsupported 缺失）", unavailable);
        }
    }

    /** 记一条可审计的「没装/装不上」事实：只打一行日志，不抛（安装是可选能力，失败由入口点归因兜底）。 */
    private static void recordGap(String detail) {
        HostJournal.out().println("headless-client state=unavailable detail=" + Objects.requireNonNull(detail, "detail"));
    }
}
