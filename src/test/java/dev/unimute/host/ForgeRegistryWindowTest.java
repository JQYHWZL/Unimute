package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Forge 线「注册表解冻窗口」的回归用例：Create 6（create-1.20.1-6.0.8）的入口点 {@code Create.<init>}
 * 在静态初始化链里经 {@code BuiltInRegistriesAccessor} 往根注册表登记 {@code create:arm_interaction_point_type}
 * 等新表 key，此前撞 {@code IllegalStateException: Registry is already frozen} 被误判成 {@code MOD_CLASS_INIT_FAILED}。
 *
 * <p>根因与修法：原版 {@code Bootstrap.bootStrap()} 引导即冻结全部 {@code MappedRegistry}，而上游 Forge 在
 * CONSTRUCT（模组构造/入口点）到 COMPLETE（{@code GameData.freezeData()}）之间有一段解冻期
 * （{@code GameData.unfreezeData()}）。{@link ForgeRegistryWindow} 把这一格时钟补出来。本文件钉住四件事：
 *
 * <ol>
 *   <li><b>窗口未开</b>：模组登记新表 key 仍被原版冻结判据拒绝，且消息就是验收日志里那一句
 *       （{@code Registry is already frozen (trying to add key ResourceKey[minecraft:root / create:arm_interaction_point_type])}）——
 *       证明修的不是「放宽判据」；</li>
 *   <li><b>窗口打开</b>：根注册表与子注册表都能登记（{@code method_10272}/{@code method_46744} 两条原版入口）；</li>
 *   <li><b>窗口关闭</b>（落地完成）：根表、子表以及<b>窗口期间新建并登记的表</b>全部重新冻结，之后再写照旧被拒，
 *       关窗是幂等的；</li>
 *   <li><b>接点</b>：入口点开跑前钩子（{@link PendingEntrypoints#onBeforeEntrypoints}）在第一条入口点之前只跑一次；
 *       落地（{@link RegistryBridge#land}）的 finally 负责关窗；非宿主加载器（夹具）不开窗。</li>
 * </ol>
 *
 * <p>夹具只装窗口链反射到的那几个原版类型（{@code class_7923} 的 {@code field_41167} 根表、{@code class_2370} 的
 * 冻结位 {@code field_36463}、{@code method_40276()}、{@code iterator()} 与登记入口 {@code method_10272}/{@code method_46744}），
 * 由 {@link FixtureLoader} 现场装入，不进测试源的类路径。
 */
class ForgeRegistryWindowTest {

    /** Create 6 在入口点里登记的那条 key：验收日志里的原话（{@code ResourceKey.toString()} 的形态）。 */
    private static final String CREATE_ARM = "ResourceKey[minecraft:root / create:arm_interaction_point_type]";

    private static final String MOD_ID = "probemod";
    private static final String PROBE = "com.example.window.WindowProbe";
    private static final String PROBE_ENTRY = "com/example/window/WindowProbe.class";

    @AfterEach
    void clearProcessState() {
        PendingEntrypoints.reset();
        ForgeRegistryWindow.reset();
        Order.events.clear();
    }

    /**
     * 冻结 → 开窗 → 登记成功 → 关窗 → 再登记被拒。一条用例走完上游那一格时钟的全程。
     */
    @Test
    void entrypointRegistrationIsAllowedInsideTheWindowAndRejectedAgainAfterClose() {
        FixtureLoader fixture = new FixtureLoader(getClass().getClassLoader());
        Object root = fixture.root();
        Object items = fixture.items();
        assertTrue(fixture.probeFrozen(root), "夹具前提：引导（bootStrap）之后根注册表是冻结的");
        assertTrue(fixture.probeFrozen(items), "夹具前提：引导之后子注册表也是冻结的");

        // 窗口未开：这就是验收日志里 Create 入口点撞上的那一条，消息逐字相同。
        IllegalStateException frozen = assertThrows(
                IllegalStateException.class,
                () -> fixture.register(root, CREATE_ARM, fixture.newRegistry()),
                "窗口未开时登记新表 key 必须仍被原版冻结判据拒绝（判据不许放宽）");
        assertEquals("Registry is already frozen (trying to add key " + CREATE_ARM + ")", frozen.getMessage(),
                "拒绝文案必须与原版一致，读日志的人才认得出这是同一道闸");

        // 窗口打开（对应 ForgeStatesProvider 的 UNFREEZE_DATA / GameData.unfreezeData）。
        assertTrue(ForgeRegistryWindow.open(fixture, "test-construct"), "第一次开窗必须成功");
        Object armType = fixture.newRegistry();
        fixture.register(root, CREATE_ARM, armType);
        // 子表同样可写：RegisterEvent / DeferredRegister 落地往原版表落条目走的是这条。
        fixture.registerMapping(items, "minecraft:window_probe_item", new Object());

        // 窗口关闭（对应 COMPLETE 的 FREEZE_DATA / GameData.freezeData）：根 + items + 窗口里新建的 armType。
        ForgeRegistryWindow.Closed closed = ForgeRegistryWindow.close();
        assertTrue(closed.wasOpen(), "关窗读数必须说清真的关过");
        assertEquals(3, closed.registries(), "关闭时枚举到根表、items 与窗口里新建的表: " + closed);
        assertEquals(3, closed.frozen(), "三张表全部冻结成功: " + closed);
        assertEquals(List.of(), closed.failures(), "不许有冻结失败: " + closed);
        assertTrue(fixture.probeFrozen(root), "关窗后根表必须重新冻结");
        assertTrue(fixture.probeFrozen(items), "关窗后子表必须重新冻结");
        assertTrue(fixture.probeFrozen(armType), "窗口期间新建并登记的表必须在关闭时一并冻结");

        // 窗口关闭后：普通写入仍按原版判据被拒（根表与子表两条路都验）。
        IllegalStateException rootAfter = assertThrows(
                IllegalStateException.class,
                () -> fixture.register(root, "ResourceKey[minecraft:root / create:later]", fixture.newRegistry()));
        assertEquals("Registry is already frozen (trying to add key ResourceKey[minecraft:root / create:later])",
                rootAfter.getMessage(), "关窗后根表写入的拒绝文案必须与原版一致");
        IllegalStateException childAfter = assertThrows(
                IllegalStateException.class,
                () -> fixture.registerMapping(armType, "create:late_entry", new Object()),
                "窗口期间新建的表在关窗后也必须按冻结判据拒绝写入");
        assertTrue(childAfter.getMessage().startsWith("Registry is already frozen (trying to add key "),
                "子表拒绝文案: " + childAfter.getMessage());

        // 关窗幂等：没有开着的窗口时再关一次什么都不动、不打重复读数。
        ForgeRegistryWindow.Closed again = ForgeRegistryWindow.close();
        assertFalse(again.wasOpen(), "已经关过的窗口再关必须返回 wasOpen=false");
        assertEquals(0, again.registries(), "没开窗时 close 不改任何注册表");
    }

    /** 同一时刻只允许一个窗口：已打开时再开返回 false，且不把已开的窗口状态清掉。 */
    @Test
    void secondOpenWhileWindowIsOpenIsRefusedAndKeepsTheWindow() {
        FixtureLoader fixture = new FixtureLoader(getClass().getClassLoader());
        assertTrue(ForgeRegistryWindow.open(fixture, "first"), "第一次开窗成功");
        assertFalse(ForgeRegistryWindow.open(fixture, "second"), "窗口已开时第二次开窗必须被拒");
        fixture.register(fixture.root(), CREATE_ARM, fixture.newRegistry());
        ForgeRegistryWindow.Closed closed = ForgeRegistryWindow.close();
        assertTrue(closed.wasOpen(), "被拒的第二次开窗不许把第一次的窗口清掉");
        assertEquals(3, closed.frozen(), "第一次窗口打开的两张表 + 窗口里新建的一张表: " + closed);
    }

    /** 夹具加载器不是宿主加载器：装配层装的入口点钩子对它不开窗，注册表保持冻结。 */
    @Test
    void openForConstructRefusesALoaderThatIsNotTheHost() {
        FixtureLoader fixture = new FixtureLoader(getClass().getClassLoader());
        assertFalse(ForgeRegistryWindow.openForConstruct(fixture),
                "不是 HostClassLoader 的调用方（夹具、单测）没有原版注册表，不许开窗");
        assertThrows(IllegalStateException.class,
                () -> fixture.register(fixture.root(), CREATE_ARM, fixture.newRegistry()),
                "没开窗时登记必须仍被拒");
        assertFalse(ForgeRegistryWindow.close().wasOpen(), "被拒的 openForConstruct 不许留下窗口状态");
    }

    /** reset（一次加载开始/结束）只丢弃窗口状态、不碰注册表；之后可以干净地重开一次窗口。 */
    @Test
    void resetDiscardsWindowStateAndAllowsAFreshWindow() {
        FixtureLoader fixture = new FixtureLoader(getClass().getClassLoader());
        assertTrue(ForgeRegistryWindow.open(fixture, "abandoned"), "先开一个窗口模拟上一次异常路径没关");
        fixture.register(fixture.root(), CREATE_ARM, fixture.newRegistry());

        ForgeRegistryWindow.reset();

        assertFalse(ForgeRegistryWindow.close().wasOpen(), "reset 之后旧窗口状态必须已被丢弃");
        assertTrue(ForgeRegistryWindow.open(fixture, "fresh"), "reset 之后必须能重新开窗");
        ForgeRegistryWindow.Closed closed = ForgeRegistryWindow.close();
        assertTrue(closed.wasOpen(), "新窗口正常关闭");
        assertEquals(3, closed.frozen(), "根表 + items + 上次窗口里新建的那张表: " + closed);
        assertTrue(fixture.probeFrozen(fixture.root()), "新窗口关闭后根表重新冻结");
    }

    /**
     * 关闭点只有一处：{@link RegistryBridge#land} 的 finally。落地完成（即便没有任何延迟项）就把窗口关掉，
     * 之后普通写入重新被拒——命令行路径（{@code HostRunner#execute}）与游戏路径（{@code HostRunner#landNow}）都走这里。
     */
    @Test
    void landingClosesTheWindowSoLaterWritesAreRejected() {
        FixtureLoader fixture = new FixtureLoader(getClass().getClassLoader());
        RegistryBridge.reset();
        try {
            assertTrue(ForgeRegistryWindow.open(fixture, "before-land"), "落地之前窗口是开的");
            Object armType = fixture.newRegistry();
            fixture.register(fixture.root(), CREATE_ARM, armType);

            RegistryBridge.Result result = RegistryBridge.land(fixture);

            assertEquals(0, result.gaps().size(), "空延迟项落地不该产出缺口: " + result.gaps());
            assertTrue(fixture.probeFrozen(fixture.root()), "land 返回时根表必须已重新冻结");
            assertTrue(fixture.probeFrozen(armType), "land 返回时窗口里新建的表也必须已冻结");
            assertFalse(ForgeRegistryWindow.close().wasOpen(), "land 的 finally 已经关过窗，再关一次必须是空操作");
            assertThrows(IllegalStateException.class,
                    () -> fixture.register(fixture.root(), "ResourceKey[minecraft:root / create:after_land]",
                            fixture.newRegistry()),
                    "落地之后普通写入仍被原版冻结判据拒绝");
        } finally {
            RegistryBridge.reset();
        }
    }

    /**
     * 游戏路径的接点：{@link PendingEntrypoints#onBeforeEntrypoints} 装的动作在第一条入口点<b>之前</b>跑，
     * 且整场只跑一次（一次性守卫 fired）；{@link PendingEntrypoints#reset()} 把它清掉，不带进下一次加载。
     */
    @Test
    void beforeEntrypointsHookRunsBeforeTheFirstEntrypointAndOnlyOnce(@TempDir Path directory) throws IOException {
        PendingEntrypoints.onBeforeEntrypoints(() -> Order.events.add("window-open"));
        List<String> ledger = new ArrayList<>();
        try (ModClassLoader loader = probeLoader(directory)) {
            PendingEntrypoints pending = PendingEntrypoints.open(invoker(), ledger::add);
            pending.register(MOD_ID, loader, List.of(entrypoint()));
            pending.announceDeferred();
            assertTrue(Order.events.isEmpty(), "登记阶段入口点与钩子都不许跑");

            assertTrue(pending.runPending(), "第一次触发真的执行");
            assertFalse(pending.runPending(), "第二次触发被一次性守卫挡住");

            assertEquals(List.of("window-open", "entrypoint"), Order.events,
                    "钩子必须在第一条入口点之前跑，且只跑一次（入口点构造期依赖窗口已开）");
        }
    }

    /** reset 清掉未跑的钩子：下一次加载没重新装时，入口点开跑前不会带上上一次的动作。 */
    @Test
    void resetRemovesTheBeforeEntrypointsHook(@TempDir Path directory) throws IOException {
        PendingEntrypoints.onBeforeEntrypoints(() -> Order.events.add("stale-window-open"));
        PendingEntrypoints.reset();
        List<String> ledger = new ArrayList<>();
        try (ModClassLoader loader = probeLoader(directory)) {
            PendingEntrypoints pending = PendingEntrypoints.open(invoker(), ledger::add);
            pending.register(MOD_ID, loader, List.of(entrypoint()));
            pending.announceDeferred();

            assertTrue(pending.runPending(), "入口点照常执行");

            assertEquals(List.of("entrypoint"), Order.events, "上一次加载装的钩子不许带进这一次");
        }
    }

    // ---------------------------------------------------------------- prop fixture

    /**
     * 夹具加载器：只装窗口链反射到的那几个原版类型。{@code class_7923} 的静态初始化复刻
     * {@code BuiltInRegistries.bootStrap()} 的终态——根表与已登记的子表全部冻结，之后才交给被测代码。
     */
    private static final class FixtureLoader extends ClassLoader {

        private final Map<String, byte[]> classes = new HashMap<>();

        FixtureLoader(ClassLoader parent) {
            super(parent);
            classes.put("net/minecraft/class_2370", mappedRegistry());
            classes.put("net/minecraft/class_7923", builtinRegistries());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            byte[] bytes = classes.get(name.replace('.', '/'));
            if (bytes == null) {
                return super.loadClass(name, resolve);
            }
            Class<?> loaded = findLoadedClass(name);
            if (loaded == null) {
                loaded = defineClass(name, bytes, 0, bytes.length);
            }
            if (resolve) {
                resolveClass(loaded);
            }
            return loaded;
        }

        /** 根注册表实例（{@code class_7923.field_41167}，引导后冻结）。 */
        Object root() {
            return staticField("field_41167");
        }

        /** 一张引导时就登记在根表里的子表（{@code class_7923.ITEMS}，引导后冻结）。 */
        Object items() {
            return staticField("ITEMS");
        }

        /** 窗口期间模组新建的一张表（{@code new MappedRegistry(...)}；未登记、未冻结）。 */
        Object newRegistry() {
            try {
                return Class.forName("net.minecraft.class_2370", true, this)
                        .getDeclaredConstructor()
                        .newInstance();
            } catch (ReflectiveOperationException broken) {
                throw new AssertionError("夹具装不起来", broken);
            }
        }

        /** 冻结位读数（夹具自报，用来断言「真冻上了」而不是只看返回值）。 */
        boolean probeFrozen(Object registry) {
            try {
                Method probe = registry.getClass().getMethod("probeFrozen");
                return (Boolean) probe.invoke(registry);
            } catch (ReflectiveOperationException broken) {
                throw new AssertionError("冻结位读不出来", broken);
            }
        }

        /** 原版 {@code Registry#register(key, value, lifecycle)}（{@code method_10272}）。 */
        Object register(Object registry, Object key, Object value) {
            return invokeRegistry(registry, "method_10272", key, value, "stable");
        }

        /** 原版 {@code MappedRegistry#registerMapping}（{@code method_46744}）：RegisterEvent/延迟项落地走的入口。 */
        Object registerMapping(Object registry, Object key, Object value) {
            return invokeRegistry(registry, "method_46744", key, value, "stable");
        }

        private static Object invokeRegistry(Object registry, String method, Object key, Object value, Object lifecycle) {
            try {
                Method entry = registry.getClass().getMethod(
                        method, Object.class, Object.class, Object.class);
                return entry.invoke(registry, key, value, lifecycle);
            } catch (InvocationTargetException thrown) {
                Throwable cause = thrown.getCause();
                if (cause instanceof RuntimeException runtime) {
                    throw runtime;
                }
                if (cause instanceof Error error) {
                    throw error;
                }
                throw new AssertionError("登记入口抛出受检异常", cause);
            } catch (ReflectiveOperationException broken) {
                throw new AssertionError("登记入口调不到: " + method, broken);
            }
        }

        private Object staticField(String name) {
            try {
                Class<?> builtin = Class.forName("net.minecraft.class_7923", true, this);
                return builtin.getField(name).get(null);
            } catch (ReflectiveOperationException broken) {
                throw new AssertionError("夹具装不起来", broken);
            }
        }

        /**
         * {@code class_2370}（{@code MappedRegistry}）的最小复刻：
         * 冻结位 {@code field_36463}、{@code method_40276()} 冻结、{@code iterator()} 枚举本表条目、
         * {@code method_40274(key)} 的冻结判据与原文案、{@code method_46744}/{@code method_10272} 两条登记入口。
         */
        private static byte[] mappedRegistry() {
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
            String owner = "net/minecraft/class_2370";
            writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, owner, null, "java/lang/Object", null);
            writer.visitField(Opcodes.ACC_PRIVATE, "field_36463", "Z", null, null).visitEnd();
            writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "entries", "Ljava/util/Map;", null, null)
                    .visitEnd();

            MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            init.visitCode();
            init.visitVarInsn(Opcodes.ALOAD, 0);
            init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            init.visitVarInsn(Opcodes.ALOAD, 0);
            init.visitTypeInsn(Opcodes.NEW, "java/util/LinkedHashMap");
            init.visitInsn(Opcodes.DUP);
            init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/LinkedHashMap", "<init>", "()V", false);
            init.visitFieldInsn(Opcodes.PUTFIELD, owner, "entries", "Ljava/util/Map;");
            init.visitInsn(Opcodes.RETURN);
            init.visitMaxs(0, 0);
            init.visitEnd();

            MethodVisitor freeze = writer.visitMethod(
                    Opcodes.ACC_PUBLIC, "method_40276", "()L" + owner + ";", null, null);
            freeze.visitCode();
            Label already = new Label();
            freeze.visitVarInsn(Opcodes.ALOAD, 0);
            freeze.visitFieldInsn(Opcodes.GETFIELD, owner, "field_36463", "Z");
            freeze.visitJumpInsn(Opcodes.IFNE, already);
            freeze.visitVarInsn(Opcodes.ALOAD, 0);
            freeze.visitInsn(Opcodes.ICONST_1);
            freeze.visitFieldInsn(Opcodes.PUTFIELD, owner, "field_36463", "Z");
            freeze.visitLabel(already);
            freeze.visitVarInsn(Opcodes.ALOAD, 0);
            freeze.visitInsn(Opcodes.ARETURN);
            freeze.visitMaxs(0, 0);
            freeze.visitEnd();

            MethodVisitor iterate = writer.visitMethod(
                    Opcodes.ACC_PUBLIC, "iterator", "()Ljava/util/Iterator;", null, null);
            iterate.visitCode();
            iterate.visitVarInsn(Opcodes.ALOAD, 0);
            iterate.visitFieldInsn(Opcodes.GETFIELD, owner, "entries", "Ljava/util/Map;");
            iterate.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/Map", "values",
                    "()Ljava/util/Collection;", true);
            iterate.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/Collection", "iterator",
                    "()Ljava/util/Iterator;", true);
            iterate.visitInsn(Opcodes.ARETURN);
            iterate.visitMaxs(0, 0);
            iterate.visitEnd();

            // 原版冻结判据：if (field_36463) throw new IllegalStateException("Registry is already frozen (trying to add key " + key + ")");
            MethodVisitor validate = writer.visitMethod(Opcodes.ACC_PRIVATE, "method_40274", "(Ljava/lang/Object;)V",
                    null, null);
            validate.visitCode();
            Label writable = new Label();
            validate.visitVarInsn(Opcodes.ALOAD, 0);
            validate.visitFieldInsn(Opcodes.GETFIELD, owner, "field_36463", "Z");
            validate.visitJumpInsn(Opcodes.IFEQ, writable);
            validate.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
            validate.visitInsn(Opcodes.DUP);
            validate.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
            validate.visitInsn(Opcodes.DUP);
            validate.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
            validate.visitLdcInsn("Registry is already frozen (trying to add key ");
            validate.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                    "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
            validate.visitVarInsn(Opcodes.ALOAD, 1);
            validate.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                    "(Ljava/lang/Object;)Ljava/lang/StringBuilder;", false);
            validate.visitLdcInsn(")");
            validate.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                    "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
            validate.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                    "()Ljava/lang/String;", false);
            validate.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>",
                    "(Ljava/lang/String;)V", false);
            validate.visitInsn(Opcodes.ATHROW);
            validate.visitLabel(writable);
            validate.visitInsn(Opcodes.RETURN);
            validate.visitMaxs(0, 0);
            validate.visitEnd();

            // method_46744(key, value, lifecycle)：先过冻结判据，再落表，返回 value。
            MethodVisitor mapping = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_46744",
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", null, null);
            mapping.visitCode();
            mapping.visitVarInsn(Opcodes.ALOAD, 0);
            mapping.visitVarInsn(Opcodes.ALOAD, 1);
            mapping.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "method_40274", "(Ljava/lang/Object;)V", false);
            mapping.visitVarInsn(Opcodes.ALOAD, 0);
            mapping.visitFieldInsn(Opcodes.GETFIELD, owner, "entries", "Ljava/util/Map;");
            mapping.visitVarInsn(Opcodes.ALOAD, 1);
            mapping.visitVarInsn(Opcodes.ALOAD, 2);
            mapping.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/Map", "put",
                    "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true);
            mapping.visitInsn(Opcodes.POP);
            mapping.visitVarInsn(Opcodes.ALOAD, 2);
            mapping.visitInsn(Opcodes.ARETURN);
            mapping.visitMaxs(0, 0);
            mapping.visitEnd();

            // method_10272(key, value, lifecycle)：转发到 method_46744（与原版同一调用链）。
            MethodVisitor register = writer.visitMethod(Opcodes.ACC_PUBLIC, "method_10272",
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", null, null);
            register.visitCode();
            register.visitVarInsn(Opcodes.ALOAD, 0);
            register.visitVarInsn(Opcodes.ALOAD, 1);
            register.visitVarInsn(Opcodes.ALOAD, 2);
            register.visitVarInsn(Opcodes.ALOAD, 3);
            register.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "method_46744",
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
            register.visitInsn(Opcodes.ARETURN);
            register.visitMaxs(0, 0);
            register.visitEnd();

            // 夹具自报的冻结位读数（名字不是中转名，只给用例断言用）。
            MethodVisitor probe = writer.visitMethod(Opcodes.ACC_PUBLIC, "probeFrozen", "()Z", null, null);
            probe.visitCode();
            probe.visitVarInsn(Opcodes.ALOAD, 0);
            probe.visitFieldInsn(Opcodes.GETFIELD, owner, "field_36463", "Z");
            probe.visitInsn(Opcodes.IRETURN);
            probe.visitMaxs(0, 0);
            probe.visitEnd();

            writer.visitEnd();
            return writer.toByteArray();
        }

        /**
         * {@code class_7923}（{@code BuiltInRegistries}）的最小复刻：静态初始化建根表与一张子表、把子表登记进根表，
         * 再把两张表都冻结——这就是 {@code Bootstrap.bootStrap()} 返回时的状态。
         */
        private static byte[] builtinRegistries() {
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
            String owner = "net/minecraft/class_7923";
            String registry = "net/minecraft/class_2370";
            writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, owner, null,
                    "java/lang/Object", null);
            writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "field_41167",
                    "L" + registry + ";", null, null).visitEnd();
            writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "ITEMS",
                    "L" + registry + ";", null, null).visitEnd();

            MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            clinit.visitCode();
            for (String field : List.of("field_41167", "ITEMS")) {
                clinit.visitTypeInsn(Opcodes.NEW, registry);
                clinit.visitInsn(Opcodes.DUP);
                clinit.visitMethodInsn(Opcodes.INVOKESPECIAL, registry, "<init>", "()V", false);
                clinit.visitFieldInsn(Opcodes.PUTSTATIC, owner, field, "L" + registry + ";");
            }
            // 根表登记子表：field_41167.method_10272("minecraft:item", ITEMS, "stable")
            clinit.visitFieldInsn(Opcodes.GETSTATIC, owner, "field_41167", "L" + registry + ";");
            clinit.visitLdcInsn("ResourceKey[minecraft:root / minecraft:item]");
            clinit.visitFieldInsn(Opcodes.GETSTATIC, owner, "ITEMS", "L" + registry + ";");
            clinit.visitLdcInsn("stable");
            clinit.visitMethodInsn(Opcodes.INVOKEVIRTUAL, registry, "method_10272",
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
            clinit.visitInsn(Opcodes.POP);
            // 子表登记一条原版条目：ITEMS.method_10272("minecraft:air", new Object(), "stable")
            clinit.visitFieldInsn(Opcodes.GETSTATIC, owner, "ITEMS", "L" + registry + ";");
            clinit.visitLdcInsn("minecraft:air");
            clinit.visitTypeInsn(Opcodes.NEW, "java/lang/Object");
            clinit.visitInsn(Opcodes.DUP);
            clinit.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            clinit.visitLdcInsn("stable");
            clinit.visitMethodInsn(Opcodes.INVOKEVIRTUAL, registry, "method_10272",
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
            clinit.visitInsn(Opcodes.POP);
            // 引导收尾：根表与子表都冻结（BuiltInRegistries.bootStrap() 的终态）。
            for (String field : List.of("field_41167", "ITEMS")) {
                clinit.visitFieldInsn(Opcodes.GETSTATIC, owner, field, "L" + registry + ";");
                clinit.visitMethodInsn(Opcodes.INVOKEVIRTUAL, registry, "method_40276",
                        "()L" + registry + ";", false);
                clinit.visitInsn(Opcodes.POP);
            }
            clinit.visitInsn(Opcodes.RETURN);
            clinit.visitMaxs(0, 0);
            clinit.visitEnd();

            writer.visitEnd();
            return writer.toByteArray();
        }
    }

    // ---------------------------------------------------------------- entrypoint fixture

    /** 入口点探针的记录落点：钩子与入口点各记一笔，顺序即事实。public 是因为它要被另一份 class 文件引用。 */
    public static final class Order {

        static final List<String> events = new ArrayList<>();

        private Order() {}

        public static void record(String event) {
            events.add(event);
        }
    }

    private static EntrypointInvoker invoker() {
        return new EntrypointInvoker(NeoForgeEntrypointArguments.declared());
    }

    private static ModClassLoader probeLoader(Path directory) throws IOException {
        return ModClassLoader.open(MOD_ID, probeJar(directory), ForgeRegistryWindowTest.class.getClassLoader());
    }

    private static UmIr.Entrypoint entrypoint() {
        return new UmIr.Entrypoint(
                UmIr.Slot.INIT,
                PROBE,
                "onInitialize",
                "()V",
                "net.fabricmc.api.ModInitializer",
                PROBE_ENTRY,
                new UmIr.Origin("FABRIC", "fabric.mod.json", "/entrypoints/main/0"));
    }

    private static Path probeJar(Path directory) throws IOException {
        Path jar = directory.resolve("probemod.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("fabric.mod.json"));
            out.write("{\"schemaVersion\":1,\"id\":\"probemod\",\"version\":\"1.0.0\"}"
                    .getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(PROBE_ENTRY));
            out.write(probeClass());
            out.closeEntry();
        }
        return jar;
    }

    /** 探针类：入口点方法往 {@link Order#events} 记一笔 {@code entrypoint}——「执行过」是 JVM 里的真事实。 */
    private static byte[] probeClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(
                Opcodes.V17,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                PROBE.replace('.', '/'),
                null,
                "java/lang/Object",
                null);

        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, "onInitialize", "()V", null, null);
        body.visitCode();
        body.visitLdcInsn("entrypoint");
        body.visitMethodInsn(
                Opcodes.INVOKESTATIC,
                Order.class.getName().replace('.', '/'),
                "record",
                "(Ljava/lang/String;)V",
                false);
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 0);
        body.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }
}
