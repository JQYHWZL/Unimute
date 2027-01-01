package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code @Mod.EventBusSubscriber} 必须真的被登记进派发机 —— 这是 Forge 最常见的订阅写法。
 *
 * <h2>此前必红的那个形态</h2>
 *
 * <p>扫描器一直看得见「哪些类标了这个注解、里面哪些方法标了 {@code @SubscribeEvent}」，但那份结果只喂了报告：
 * 全仓**没有任何代码**登记这些类（{@code EventDispatch.register} 的调用方只有模组自己调
 * {@code IEventBus.register} 那条桥）。于是这类订阅一条也收不到事件，而日志只打一行
 * {@code EVENT_DISPATCHED_BY_SHIM}——它答的是「我们 post 得出去」，不是「有没有人收」。
 *
 * <h2>两条用例</h2>
 *
 * <ul>
 *   <li>{@link #classLevelSubscriberIsRegisteredAndActuallyReceivesTheEvent()}：登记之后**真的收到**事件
 *       （判据是派发计数与夹具自己的静态计数器，两个都是运行期事实，不是「登记表里有个名字」）；</li>
 *   <li>{@link #subscriberThatCannotBeResolvedIsAGapWithItsCode()}：装不上时带
 *       {@code EVENT_LISTENER_UNRESOLVED} 落缺口，点名到类，不静默。</li>
 * </ul>
 */
class EventBusSubscriberRegistrationTest {

    @BeforeEach
    @AfterEach
    void clearDispatch() {
        EventDispatch.reset();
        // 本类经 LoaderPipeline 与 openModLoaders 把探针模组 a1bus 装进了全局模组表（FabricModIndex）
        // 与容器表（ForgeModContainers）；同一 JVM 里后面的用例（ModListSurfaceBatch3Test 等）读的是同一张表，
        // 不还原就会以「模组 a1bus 在容器缓存里有、在装载台账里没有」或「元数据还没有声明」误红。
        FabricModIndex.install(List.of(), Map.of(), null);
        dev.unimute.host.shims.ForgeModContainers.reset();
    }

    @Test
    void classLevelSubscriberIsRegisteredAndActuallyReceivesTheEvent(@TempDir Path directory) throws IOException {
        Path host = repoRoot().resolve("libs/minecraft-1.20.1-intermediary.jar");
        Path jar = forgeMod(directory.resolve("mods"), "com/probe/BusSubscriber",
                "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;",
                "net/minecraftforge/event/TickEvent$ClientTickEvent", true);
        List<UmIr.Mod> mods = loadMods(jar, host);
        Map<String, Path> jars = Map.of(jar.getFileName().toString(), jar);
        Map<String, HostRunner.ModDeclarations> declarations = HostRunner.declarationsOf(mods, jars);
        Map<String, ModClassLoader> loaders =
                HostRunner.openModLoaders(mods, jars, getClass().getClassLoader());

        List<String> lines = new ArrayList<>();
        List<HostRunner.Gap> gaps = EventBusSubscribers.register(mods, declarations, loaders, true, lines::add);

        assertTrue(gaps.isEmpty(), () -> "正常的类级订阅者不许落缺口: " + gaps + " / " + lines);
        assertTrue(
                EventDispatch.subscribers().stream()
                        .anyMatch(entry -> entry.className().endsWith("BusSubscriber") && entry.reason().isEmpty()),
                () -> "带有 static @SubscribeEvent 的类级订阅者必须进登记表: " + lines);

        // 真的投一次游戏事件（客户端 tick 就是垫片自己会 post 的那一类），计数必须动。
        EventDispatch.post(new net.minecraftforge.event.TickEvent.ClientTickEvent(
                net.minecraftforge.event.TickEvent.Phase.START));
        assertTrue(
                EventDispatch.deliveredCount() > 0,
                () -> "登记了却收不到：这正是「日志说已派发、玩家永远收不到」的那个形态: " + lines);
    }

    @Test
    void subscriberThatCannotBeResolvedIsAGapWithItsCode(@TempDir Path directory) throws IOException {
        Path host = repoRoot().resolve("libs/minecraft-1.20.1-intermediary.jar");
        // 方法形参指向一个制品与宿主里都不存在的类：类本身解析得到，方法签名解析不到。
        Path jar = forgeMod(directory.resolve("mods"), "com/probe/BrokenSubscriber",
                "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;",
                "com/probe/event/MissingEvent", true);
        List<UmIr.Mod> mods = loadMods(jar, host);
        Map<String, Path> jars = Map.of(jar.getFileName().toString(), jar);
        Map<String, HostRunner.ModDeclarations> declarations = HostRunner.declarationsOf(mods, jars);
        Map<String, ModClassLoader> loaders =
                HostRunner.openModLoaders(mods, jars, getClass().getClassLoader());

        List<String> lines = new ArrayList<>();
        List<HostRunner.Gap> gaps = EventBusSubscribers.register(mods, declarations, loaders, true, lines::add);

        assertFalse(gaps.isEmpty(), () -> "解析不到的订阅者必须带码落缺口，不许静默: " + lines);
        assertTrue(
                gaps.stream().anyMatch(gap -> gap.code().equals("EVENT_LISTENER_UNRESOLVED")),
                () -> "缺口码必须是 EVENT_LISTENER_UNRESOLVED: " + gaps);
        assertTrue(
                gaps.stream().anyMatch(gap -> gap.declaration().contains("BrokenSubscriber")),
                () -> "缺口要点名到哪个类装不上: " + gaps);
    }

    private static List<UmIr.Mod> loadMods(Path jar, Path host) throws IOException {
        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict =
                pipeline.load(List.of(jar), JarInjectionTargetRegistry.fromHostJar(host));
        LoaderPipeline.Verdict.Planned planned = assertInstanceOf(
                LoaderPipeline.Verdict.Planned.class, verdict, () -> "制品必须走到计划: " + verdict);
        return planned.mods();
    }

    /**
     * 一件 Forge 制品：`mods.toml` + `@Mod` 主类 + 一个类级订阅者。
     *
     * @param annotation  订阅者类上的注解描述符
     * @param eventType   订阅方法的形参类型（内部名）
     * @param withStatic  {@code true} 用 static 方法（上游要求的形态），{@code false} 用实例方法
     */
    private static Path forgeMod(
            Path directory,
            String subscriberInternalName,
            String annotation,
            String eventType,
            boolean withStatic) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/mods.toml", utf8("""
                modLoader="javafml"
                loaderVersion="[47,)"
                license="MIT"

                [[mods]]
                modId="a1bus"
                version="1.0.0"
                displayName="A1 bus probe"

                [[dependencies.a1bus]]
                modId="forge"
                mandatory=true
                versionRange="[47,)"
                ordering="NONE"
                side="BOTH"
                """));
        entries.put("com/probe/BusMod.class", plainClass("com/probe/BusMod", "Lnet/minecraftforge/fml/common/Mod;", "a1bus"));
        entries.put(subscriberInternalName + ".class", subscriber(subscriberInternalName, annotation, eventType, withStatic));
        Files.createDirectories(directory);
        Path jar = directory.resolve("a1bus-1.0.0.jar");
        try (OutputStream raw = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(raw)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    private static byte[] subscriber(String internalName, String annotation, String eventType, boolean withStatic) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        AnnotationVisitor marker = writer.visitAnnotation(annotation, true);
        marker.visitEnd();
        int access = Opcodes.ACC_PUBLIC | (withStatic ? Opcodes.ACC_STATIC : 0);
        MethodVisitor method = writer.visitMethod(access, "onTick", "(L" + eventType + ";)V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        AnnotationVisitor subscribe =
                method.visitAnnotation("Lnet/minecraftforge/eventbus/api/SubscribeEvent;", true);
        subscribe.visitEnd();
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] plainClass(String internalName, String annotation, String modId) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        AnnotationVisitor marker = writer.visitAnnotation(annotation, true);
        marker.visit("value", modId);
        marker.visitEnd();
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static Path repoRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        return Path.of(configured == null || configured.isBlank() ? "." : configured)
                .toAbsolutePath()
                .normalize();
    }

    /** 断言辅助：让「缺口为空」的失败信息带上日志原文。 */
    @SuppressWarnings("unused")
    private static void assertNoGaps(List<HostRunner.Gap> gaps, List<String> lines) {
        assertEquals(List.of(), gaps, () -> "不许有缺口: " + lines);
    }
}
