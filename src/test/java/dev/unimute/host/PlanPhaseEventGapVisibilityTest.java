package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 事件面的能力缺口必须**在计划面就看得见**，而不是只在装载期露一次。
 *
 * <p>来由：{@code EVENT_UNMAPPED} 的唯一产出点是 {@code adapt/event/EventBinder}，而它只被
 * {@code HostRunner}（装载路径）调。判分走的是计划路径，于是「这个模组装了、但它订阅的事件我们派不了」
 * 在判决那一面一个字都没有——32 件里 12 件的首条码就是这么被藏起来的。
 *
 * <p>本笔的判据：复用**同一个扫描器**（{@code HostRunner.declarationsOf}）与**同一枚码**
 * （{@code EVENT_UNMAPPED}），只把事实搬到计划面，**不改判决**。三个方向都钉：
 *
 * <ul>
 *   <li>有订阅且我们派不了 → 计划面出该行；</li>
 *   <li>没有订阅 → **不**出该行（防噪声）；</li>
 *   <li>判决不变：两条用例都必须是 {@code PASS}（不因为这条把制品从放行推成拒绝）。</li>
 * </ul>
 */
class PlanPhaseEventGapVisibilityTest {

    private static final String HOST_ENTRY = "net/minecraft/client/MinecraftClient";
    /** 我们派不了的 Forge 事件类型（真实制品里最常见的那一类）。 */
    private static final String UNDISPATCHABLE = "net/minecraftforge/client/event/EntityRenderersEvent$AddLayers";

    @Test
    void aSubscriptionWeCannotDispatchIsVisibleOnThePlanSide(@TempDir Path directory) throws IOException {
        Path host = hostJar(directory.resolve("host"));
        Path mod = modJar(directory.resolve("mods"), true);

        Captured captured = capture(host.toString(), mod.toString());

        assertEquals(LoaderMain.EXIT_PLANNED, captured.exitCode(), captured.err());
        assertTrue(
                captured.out().contains("PASS"),
                "判决不许因为「事件面有缺口」而翻成拒绝：" + captured.out());
        assertTrue(
                captured.out().contains("EVENT_UNMAPPED"),
                "计划面必须出现事件缺口行（与装载期同一枚码）：" + captured.out());
        assertTrue(
                captured.out().contains(UNDISPATCHABLE),
                "那行要点名具体事件类型，否则读的人查不到是哪一条：" + captured.out());
    }

    @Test
    void anArtifactWithoutSubscriptionsGetsNoSuchLine(@TempDir Path directory) throws IOException {
        Path host = hostJar(directory.resolve("host"));
        Path mod = modJar(directory.resolve("mods"), false);

        Captured captured = capture(host.toString(), mod.toString());

        assertEquals(LoaderMain.EXIT_PLANNED, captured.exitCode(), captured.err());
        assertFalse(
                captured.out().contains("EVENT_UNMAPPED"),
                "没有订阅就不许凭空出行，否则真缺口会被噪声淹掉：" + captured.out());
    }

    private static Captured capture(String... args) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try (PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
                PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            int exitCode = LoaderMain.run(args, outStream, errStream);
            return new Captured(exitCode, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
        }
    }

    private record Captured(int exitCode, String out, String err) {}

    private static Path hostJar(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(HOST_ENTRY + ".class", ModJarBuilder.classBytes(HOST_ENTRY));
        return ModJarBuilder.write(directory, "host.jar", entries);
    }

    /** 一件 fabric 制品：{@code withSubscription} 为真时它的类上挂一条我们派不了的 {@code @SubscribeEvent}。 */
    private static Path modJar(Path directory, boolean withSubscription) throws IOException {
        String descriptor = "{\"schemaVersion\":1,\"id\":\"probemod\",\"version\":\"1.0.0\","
                + "\"entrypoints\":{\"main\":[\"com.example.Probe\"]}}";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", descriptor.getBytes(StandardCharsets.UTF_8));
        entries.put("com/example/Probe.class", probeClass(withSubscription));
        return ModJarBuilder.write(Files.createDirectories(directory), "probemod.jar", entries);
    }

    private static byte[] probeClass(boolean withSubscription) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/Probe", null, "java/lang/Object", null);
        if (withSubscription) {
            MethodVisitor handler = writer.visitMethod(
                    Opcodes.ACC_PUBLIC, "onLayers", "(L" + UNDISPATCHABLE.replace('.', '/') + ";)V", null, null);
            AnnotationVisitor subscribe = handler.visitAnnotation(
                    "Lnet/minecraftforge/eventbus/api/SubscribeEvent;", true);
            subscribe.visitEnd();
            handler.visitCode();
            handler.visitInsn(Opcodes.RETURN);
            handler.visitMaxs(0, 2);
            handler.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
