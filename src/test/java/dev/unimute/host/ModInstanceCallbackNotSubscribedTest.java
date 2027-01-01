package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.event.EventSubscription;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 实例 {@code @SubscribeEvent} 方法不能被当成「可派发订阅」：那会让宿主为了调它去 {@code new} 一次声明类。
 *
 * <h2>这条用例要防的事故（r45p journeymap）</h2>
 *
 * <p>{@code journeymap-forge} 的 {@code journeymap.common.JourneymapForge} 既是 {@code @Mod} 主类又是
 * {@code @Mod.EventBusSubscriber}，{@code serverStartingEvent / serverStartedEvent / serverStoppingEvent}
 * 是实例方法。扫描把这三条当成订阅，{@code server_starting} 派发时 {@code ModListenerResolver#bind} 用无参
 * 构造 new 了一次 {@code JourneymapForge}——构造器里 {@code registerConfig(SERVER, ...)} 把
 * {@code journeymap-server.toml} 登记进 {@code ConfigTracker}；随后入口点按 {@code @Mod} 再构造一次，
 * 第二份 {@code ModConfig} 直接撞冲突判据：{@code CONFIG_FILE_CONFLICT file=journeymap-server.toml
 * first=journeymap second=journeymap}。
 *
 * <p>上游（Forge 1.20.1 / 47.x）不这么做：{@code AutomaticEventSubscriber#inject} 把
 * {@code @Mod.EventBusSubscriber} 类交给 {@code IEventBus#register(Class)}，EventBus 的
 * {@code registerClass} 只登记 <b>static</b> 的 {@code @SubscribeEvent} 方法，实例方法跳过、类不被实例化；
 * {@code @Mod} 主类只由 FML 的入口点构造器构造一次。所以扫描出来的实例回调不建订阅，static 回调照常建。
 */
class ModInstanceCallbackNotSubscribedTest {

    private static final String MOD_ID = "a1inst";

    @Test
    void instanceCallbackOnEventBusSubscriberModClassIsNotSubscribed(@TempDir Path directory) throws IOException {
        Path jar = forgeMod(directory, "com/probe/JourneyMain", true);
        HostRunner.ModDeclarations declared = declarations(jar).get(MOD_ID);

        List<EventSubscription> subscriptions = subscriptions(declared);
        assertFalse(
                subscriptions.stream().anyMatch(entry -> "onStarting".equals(entry.callbackMethod())),
                () -> "实例 @SubscribeEvent 方法不许变成订阅——否则派发时要 new 一次 @Mod 主类（doubled constructor）: "
                        + subscriptions);
        assertTrue(
                subscriptions.stream().anyMatch(entry -> "onStopping".equals(entry.callbackMethod())),
                () -> "同一个类里的 static @SubscribeEvent 方法照上游照常订阅，不能一起丢掉: " + subscriptions);
        assertTrue(
                declared.busSubscribers().stream().anyMatch(entry -> entry.internalName().equals("com/probe/JourneyMain")),
                () -> "扫描器要认出这个类标了 @Mod.EventBusSubscriber: " + declared.busSubscribers());
    }

    @Test
    void instanceCallbackOnPlainModMainClassIsNotSubscribed(@TempDir Path directory) throws IOException {
        Path jar = forgeMod(directory, "com/probe/PlainMain", false);
        HostRunner.ModDeclarations declared = declarations(jar).get(MOD_ID);

        List<EventSubscription> subscriptions = subscriptions(declared);
        assertFalse(
                subscriptions.stream().anyMatch(entry -> "onStarting".equals(entry.callbackMethod())),
                () -> "@Mod 主类的实例 @SubscribeEvent 方法上游不自动登记，宿主也不许为它实例化主类: " + subscriptions);
        assertTrue(
                subscriptions.stream().anyMatch(entry -> "onStopping".equals(entry.callbackMethod())),
                () -> "static 方法（不依赖实例、无需构造类）仍照常订阅: " + subscriptions);
    }

    private static List<EventSubscription> subscriptions(HostRunner.ModDeclarations declared) {
        return declared.events().stream()
                .flatMap(result -> result.subscriptions().stream())
                .toList();
    }

    private static Map<String, HostRunner.ModDeclarations> declarations(Path jar) throws IOException {
        Path host = repoRoot().resolve("libs/minecraft-1.20.1-intermediary.jar");
        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict =
                pipeline.load(List.of(jar), JarInjectionTargetRegistry.fromHostJar(host));
        LoaderPipeline.Verdict.Planned planned = assertInstanceOf(
                LoaderPipeline.Verdict.Planned.class, verdict, () -> "制品必须走到计划: " + verdict);
        // 流水线会把「本次装载的模组表」装进 FabricModIndex；同一 JVM 里后续用例（ModListSurfaceBatch3Test 等）
        // 读的是同一张全局表，用完即还原，不把本用例的探针模组留给别人。
        try {
            return HostRunner.declarationsOf(planned.mods(), Map.of(jar.getFileName().toString(), jar));
        } finally {
            FabricModIndex.install(List.of(), Map.of(), null);
        }
    }

    /**
     * 一件 Forge 制品：{@code mods.toml} + 一个 {@code @Mod} 主类（可选再标 {@code @Mod.EventBusSubscriber}），
     * 主类里一个实例方法 {@code onStarting} 与一个 static 方法 {@code onStopping}，都标 {@code @SubscribeEvent}。
     */
    private static Path forgeMod(Path directory, String internalName, boolean alsoSubscriber) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/mods.toml", utf8("""
                modLoader="javafml"
                loaderVersion="[47,)"
                license="MIT"

                [[mods]]
                modId="a1inst"
                version="1.0.0"
                displayName="A1 instance callback probe"

                [[dependencies.a1inst]]
                modId="forge"
                mandatory=true
                versionRange="[47,)"
                ordering="NONE"
                side="BOTH"
                """));
        entries.put(internalName + ".class", mainClass(internalName, alsoSubscriber));
        Files.createDirectories(directory);
        Path jar = directory.resolve("a1inst-1.0.0.jar");
        try (OutputStream raw = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(raw)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    private static byte[] mainClass(String internalName, boolean alsoSubscriber) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        AnnotationVisitor mod = writer.visitAnnotation("Lnet/minecraftforge/fml/common/Mod;", true);
        mod.visit("value", MOD_ID);
        mod.visitEnd();
        if (alsoSubscriber) {
            writer.visitAnnotation("Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;", true).visitEnd();
        }
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        subscribeMethod(writer, "onStarting", "Lnet/minecraftforge/event/server/ServerStartingEvent;", false);
        subscribeMethod(writer, "onStopping", "Lnet/minecraftforge/event/server/ServerStoppedEvent;", true);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void subscribeMethod(ClassWriter writer, String name, String eventType, boolean isStatic) {
        int access = Opcodes.ACC_PUBLIC | (isStatic ? Opcodes.ACC_STATIC : 0);
        MethodVisitor method = writer.visitMethod(access, name, "(" + eventType + ")V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitAnnotation("Lnet/minecraftforge/eventbus/api/SubscribeEvent;", true).visitEnd();
        method.visitEnd();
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
}
