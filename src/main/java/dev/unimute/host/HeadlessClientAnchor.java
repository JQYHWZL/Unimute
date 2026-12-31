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
 *   <li><b>只装真实对象</b>：{@code options} 是走真构造器构造出来的 {@code class_315}（它自己会填好
 *       {@code keyMappings} 数组），{@code gameDirectory} 是本次运行真实的工作目录；<b>不用</b>「空数组/空壳顶替」。</li>
 *   <li><b>故意留空的格子如实留空</b>：{@code window}、{@code level}、{@code player}、{@code screen} 保持
 *       {@code null}——无头路径本来就没有窗口/世界。谁在这上面不做 null 检查而崩，那是它在真实客户端上
 *       同阶段也会崩的写法，不在这里用假对象掩盖。</li>
 *   <li><b>装不上就明说</b>：没有宿主类、没有启动目录、反射/构造失败都落一行可审计日志、不发布半成品实例；
 *       此后入口点若仍撞 {@code getInstance()} 为 null，{@link EntrypointInvoker} 按加载器缺口归因，不再记模组缺陷。</li>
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
            Constructor<?> optionsConstructor = optionsType.getDeclaredConstructor(minecraft, File.class);
            if (!optionsConstructor.trySetAccessible()) {
                recordGap("options 构造器 " + HeadlessClientAnchors.OPTIONS_CLASS
                        + HeadlessClientAnchors.MINECRAFT_CLASS + "/java.io.File 不可访问（模块或可见性限制）："
                        + "不安装无头客户端实例");
                return;
            }
            // 真实构造：Options 构造器自己会填 keyMappings 数组、读 options.txt（文件不存在就保持默认值）。
            File gameDirFile = gameDir.toFile();
            Object options = optionsConstructor.newInstance(instance, gameDirFile);
            Field optionsField = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD);
            Field gameDirectory = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_GAME_DIRECTORY_FIELD);
            Field instanceField = minecraft.getDeclaredField(HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD);
            if (!optionsField.getType().isInstance(options)
                    || !gameDirectory.getType().isInstance(gameDirFile)
                    || !instanceField.getType().isInstance(instance)) {
                throw new IllegalStateException("Minecraft 字段类型与这版不符："
                        + HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD + "=" + optionsField.getType()
                        + "，" + HeadlessClientAnchors.MINECRAFT_GAME_DIRECTORY_FIELD
                        + "=" + gameDirectory.getType()
                        + "，" + HeadlessClientAnchors.MINECRAFT_INSTANCE_FIELD + "=" + instanceField.getType());
            }
            UNSAFE.putObject(instance, UNSAFE.objectFieldOffset(optionsField), options);
            UNSAFE.putObject(instance, UNSAFE.objectFieldOffset(gameDirectory), gameDirFile);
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
            HostJournal.out().println("headless-client state=installed class="
                    + HeadlessClientAnchors.MINECRAFT_CLASS
                    + " fields=" + HeadlessClientAnchors.MINECRAFT_OPTIONS_FIELD
                    + "," + HeadlessClientAnchors.MINECRAFT_GAME_DIRECTORY_FIELD
                    + "," + HeadlessClientAnchors.MINECRAFT_IS_64_BIT_FIELD
                    + " leftNull=window,level,player,screen");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError broken) {
            recordGap("安装无头客户端实例失败：" + EntrypointInvoker.describe(broken));
        }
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
