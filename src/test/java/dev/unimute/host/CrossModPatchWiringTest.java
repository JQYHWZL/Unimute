package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import dev.unimute.inject.InjectionEngine;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 三组夹具，走的是产品装配入口 {@link InjectionWiring#apply}（{@code LoaderMain --execute} 调的就是它）：
 *
 * <ol>
 *   <li><b>R1 只加成员</b>：一个模组用 {@code @Accessor} 给另一个模组的类加成员 → 无冲突、有记账；</li>
 *   <li><b>R2/R3 同落点两来源</b>：两个模组改另一个模组的<b>同一个</b> {@code (类, 成员, 描述符)}
 *       → 带 {@link Refusals#CROSS_MOD_PATCH_COLLISION} 拒绝 + 见证 + <b>零 {@code APPLIED}</b>；</li>
 *   <li><b>R4 同目标不同落点</b>：两个模组改同一个类的<b>不同</b>成员 → 全部 {@code APPLIED} + 恰好一条通知行。</li>
 * </ol>
 *
 * <p>夹具是合成制品（{@code ModJarBuilder} 现场写出），只证判据路径，不参与真实通过率。
 * 三个模组各有自己的 id 与可读名：玩家那一行要印的是可读名，「first/second」这种 id 不算。
 */
class CrossModPatchWiringTest {

    private static final String OWNER_FILE = "owner-1.0.0.jar";
    private static final String FIRST_FILE = "first-1.0.0.jar";
    private static final String SECOND_FILE = "second-1.0.0.jar";
    private static final String OWNER_INTERNAL = "com/example/owner/Widget";
    private static final String OWNER_BINARY = "com.example.owner.Widget";
    private static final String HOST_INTERNAL = "net/minecraft/client/MinecraftClient";

    @Test
    void anExtensionAloneIsLoadedAndLedgered(@TempDir Path directory) throws IOException {
        Workspace workspace = workspace(directory.resolve("mods"));
        Path first = workspace.jar(FIRST_FILE, Map.of(
                "com/example/first/AccessorMixin.class", accessorMixin()));

        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(workspace.mod(FIRST_FILE, "first", "First Mod", List.of(
                        mixin("com.example.first.AccessorMixin", "com/example/first/AccessorMixin.class",
                                FIRST_FILE, "first"))),
                        workspace.ownerMod()),
                Map.of(FIRST_FILE, first, OWNER_FILE, workspace.ownerJar()),
                Map.of(HOST_INTERNAL, hostClass()));

        assertTrue(applied.refusal().isEmpty(), "只加成员不是冲突（R1）: " + applied.ledgerLines());
        assertEquals(1, applied.applied(), "加成员要真的落地（R1 允许并记账）: " + applied.ledgerLines());
        assertEquals(1, applied.ledger().stream()
                        .filter(entry -> "com.example.first.AccessorMixin".equals(entry.mixinClass())
                                && entry.status() == InjectionEngine.Status.APPLIED)
                        .count(),
                "台账里要有这一条 APPLIED，说清是谁给谁加了成员: " + applied.ledgerLines());
        assertTrue(applied.ledgerLines().stream().anyMatch(line -> line.startsWith("crossmod.patches ")),
                "自证行必须出现（零冲突也照印）: " + applied.ledgerLines());
        assertTrue(applied.ledgerLines().stream().anyMatch(line -> line.contains("r1-extend=1")),
                "扩展要计在 r1-extend 那一格: " + applied.ledgerLines());
        assertTrue(applied.ledgerLines().stream().noneMatch(line -> line.contains("R4") || line.contains("都改了")),
                "只有一家改的时候不该有通知行: " + applied.ledgerLines());
    }

    @Test
    void twoModsOnTheSameLandingAreRefusedWithZeroApplied(@TempDir Path directory) throws IOException {
        Workspace workspace = workspace(directory.resolve("mods"));
        Path first = workspace.jar(FIRST_FILE, Map.of("com/example/first/InjectMixin.class", injectMixin("com/example/first/InjectMixin", "tick", "onReturn")));
        Path second = workspace.jar(SECOND_FILE, Map.of("com/example/second/OverwriteMixin.class", overwriteMixin("com/example/second/OverwriteMixin")));

        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(
                        workspace.mod(FIRST_FILE, "first", "First Mod", List.of(mixin("com.example.first.InjectMixin",
                                "com/example/first/InjectMixin.class", FIRST_FILE, "first"))),
                        workspace.mod(SECOND_FILE, "second", "Second Mod", List.of(mixin(
                                "com.example.second.OverwriteMixin", "com/example/second/OverwriteMixin.class",
                                SECOND_FILE, "second"))),
                        workspace.ownerMod()),
                Map.of(FIRST_FILE, first, SECOND_FILE, second, OWNER_FILE, workspace.ownerJar()),
                Map.of(HOST_INTERNAL, hostClass()));

        InjectionWiring.Applied.Refusal refusal = applied.refusal().orElseThrow(
                () -> new AssertionError("两个模组改 B 的同一落点必须拒绝并停止: " + applied.ledgerLines()));
        assertEquals(Refusals.CROSS_MOD_PATCH_COLLISION, refusal.code(),
                "拒绝要用登记过的那一枚码（不是警告码）: " + refusal.why());
        assertTrue(refusal.why().contains("落点=" + OWNER_BINARY + "#tick"),
                "拒绝事实里要带可重算的落点: " + refusal.why());
        assertTrue(refusal.why().contains("First Mod") && refusal.why().contains("Second Mod"),
                "玩家那一行点名两个模组的可读名: " + refusal.why());

        assertEquals(0, applied.applied(), "R3 的结局是一条都不许落地（零 APPLIED）: " + applied.ledgerLines());
        assertTrue(applied.transformedClasses().isEmpty(),
                "被拒的那一轮不许交出去任何改写后的字节: " + applied.transformedClasses().keySet());
        List<InjectionEngine.LedgerEntry> refused = applied.ledger().stream()
                .filter(entry -> Refusals.CROSS_MOD_PATCH_COLLISION.equals(entry.code()))
                .toList();
        assertEquals(2, refused.size(), "两方各落一条拒绝行，谁都不许静默: " + applied.ledgerLines());
        refused.forEach(entry -> {
            assertEquals(InjectionEngine.Status.REFUSED, entry.status());
            assertTrue(entry.detail().contains("来源1=") && entry.detail().contains("来源2="),
                    "每条拒绝都带同一份见证: " + entry.detail());
        });
        assertTrue(applied.ledgerLines().stream().anyMatch(line -> line.contains("r3-collision=1")),
                "自证行要数出这一处冲突: " + applied.ledgerLines());
    }

    @Test
    void twoModsOnDifferentLandingsAreLoadedWithOneNotice(@TempDir Path directory) throws IOException {
        Workspace workspace = workspace(directory.resolve("mods"));
        Path first = workspace.jar(FIRST_FILE, Map.of("com/example/first/TickMixin.class", injectMixin("com/example/first/TickMixin", "tick", "onReturn")));
        Path second = workspace.jar(SECOND_FILE, Map.of("com/example/second/SpinMixin.class", injectMixin("com/example/second/SpinMixin", "spin", "onHead")));

        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(
                        workspace.mod(FIRST_FILE, "first", "First Mod", List.of(mixin(
                                "com.example.first.TickMixin", "com/example/first/TickMixin.class", FIRST_FILE,
                                "first"))),
                        workspace.mod(SECOND_FILE, "second", "Second Mod", List.of(mixin(
                                "com.example.second.SpinMixin", "com/example/second/SpinMixin.class", SECOND_FILE,
                                "second"))),
                        workspace.ownerMod()),
                Map.of(FIRST_FILE, first, SECOND_FILE, second, OWNER_FILE, workspace.ownerJar()),
                Map.of(HOST_INTERNAL, hostClass()));

        assertTrue(applied.refusal().isEmpty(), "落点不同不是冲突（R4）: " + applied.ledgerLines());
        assertEquals(2, applied.applied(),
                "两处不同的落点都要真的落地: " + applied.ledgerLines());
        List<String> notices = applied.ledgerLines().stream()
                .filter(line -> line.contains("都") && line.contains("照常加载"))
                .toList();
        assertEquals(1, notices.size(), "同一个宿主只许一条通知行: " + applied.ledgerLines());
        String notice = notices.get(0);
        assertTrue(notice.contains("First Mod") && notice.contains("Second Mod"),
                "通知行要点名两个模组: " + notice);
        assertTrue(notice.contains("Owner Mod"), "还要点名被改的那个模组: " + notice);
        assertTrue(notice.contains("Widget.tick") && notice.contains("Widget.spin"),
                "改的是哪些成员要说清: " + notice);
        assertTrue(applied.ledgerLines().stream().anyMatch(line -> line.contains("r4-notice=1")),
                "自证行要数出这一条通知: " + applied.ledgerLines());
        assertFalse(applied.ledgerLines().stream().anyMatch(line -> line.contains("CROSS_MOD_PATCH_COLLISION")),
                "R4 不许带拒绝码: " + applied.ledgerLines());
    }

    // ────────────────────────────── 夹具 ──────────────────────────────

    /** 三件制品的落盘与模组声明：目标类归 {@code owner}，两件模组各有自己的 mixin。 */
    private record Workspace(Path directory, Path ownerJar) {

        Path jar(String fileName, Map<String, byte[]> entries) throws IOException {
            Map<String, byte[]> withMetadata = new LinkedHashMap<>(entries);
            withMetadata.put("fabric.mod.json",
                    ("{\"schemaVersion\":1,\"id\":\"" + fileName.replace("-1.0.0.jar", "")
                            + "\",\"version\":\"1.0.0\"}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return ModJarBuilder.write(directory, fileName, withMetadata);
        }

        UmIr.Mod ownerMod() {
            return new UmIr.Mod(
                    UmIr.VERSION,
                    "FABRIC",
                    UmIr.Side.BOTH,
                    new UmIr.Artifact(OWNER_FILE, "1".repeat(64), 1024L),
                    new UmIr.Identity("owner", "1.0.0", "Owner Mod"),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of());
        }

        UmIr.Mod mod(String fileName, String modId, String name, List<UmIr.MixinClass> mixins) {
            return new UmIr.Mod(
                    UmIr.VERSION,
                    "FABRIC",
                    UmIr.Side.BOTH,
                    new UmIr.Artifact(fileName, "2".repeat(64), 1024L),
                    new UmIr.Identity(modId, "1.0.0", name),
                    List.of(),
                    List.of(new UmIr.MixinConfig(
                            modId + ".mixins.json",
                            modId + ".mixins.json",
                            "com.example." + modId,
                            true,
                            0,
                            List.of(),
                            mixins,
                            new UmIr.Origin("FABRIC", modId + ".mixins.json", "/mixins/0"))),
                    List.of(),
                    List.of());
        }
    }

    private static Workspace workspace(Path directory) throws IOException {
        java.nio.file.Files.createDirectories(directory);
        Map<String, byte[]> ownerEntries = new LinkedHashMap<>();
        ownerEntries.put(OWNER_INTERNAL + ".class", widgetClass());
        ownerEntries.put("fabric.mod.json",
                "{\"schemaVersion\":1,\"id\":\"owner\",\"version\":\"1.0.0\"}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Path ownerJar = ModJarBuilder.write(directory, OWNER_FILE, ownerEntries);
        return new Workspace(directory, ownerJar);
    }

    private static UmIr.MixinClass mixin(String className, String classEntry, String fileName, String modId) {
        return new UmIr.MixinClass(
                className,
                classEntry,
                List.of(),
                new UmIr.Origin("FABRIC", modId + ".mixins.json", "/mixins/0"));
    }

    /** 宿主类：原版那一侧的代表，只为把两张类表都填上（判据不看它）。 */
    private static byte[] hostClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null, "java/lang/Object",
                null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 目标类：B 的类。两个方法两个落点，另有一个字段给 {@code @Accessor} 用。 */
    private static byte[] widgetClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, OWNER_INTERNAL, null, "java/lang/Object",
                null);
        FieldVisitor field = writer.visitField(Opcodes.ACC_PRIVATE, "value", "I", null, null);
        field.visitEnd();
        constructor(writer);
        simpleMethod(writer, "tick");
        simpleMethod(writer, "spin");
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void constructor(ClassWriter writer) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 1);
        method.visitEnd();
    }

    private static void simpleMethod(ClassWriter writer, String name) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, name, "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
    }

    /** {@code @Mixin(Widget.class)} + {@code @Inject(method="tick()V"|"spin()V", at=@At("RETURN"|"HEAD"))}。 */
    private static byte[] injectMixin(String internal, String targetMethod, String handler) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal, null, "java/lang/Object", null);
        mixinAnnotation(writer);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, handler, "()V", null, null);
        AnnotationVisitor inject = body.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        inject.visit("method", targetMethod + "()V");
        AnnotationVisitor at = inject.visitAnnotation("at", "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", "onReturn".equals(handler) ? "RETURN" : "HEAD");
        at.visitEnd();
        inject.visitEnd();
        body.visitCode();
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 1);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code @Mixin(Widget.class)} + {@code @Overwrite tick()V}：改的是同一个落点。 */
    private static byte[] overwriteMixin(String internal) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal, null, "java/lang/Object", null);
        mixinAnnotation(writer);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        AnnotationVisitor overwrite = body.visitAnnotation("Lorg/spongepowered/asm/mixin/Overwrite;", true);
        overwrite.visitEnd();
        body.visitCode();
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 1);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code @Mixin(Widget.class)} + {@code @Accessor("value") int getValue()}：给 B 加一个成员。 */
    private static byte[] accessorMixin() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "com/example/first/AccessorMixin", null,
                "java/lang/Object", null);
        mixinAnnotation(writer);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, "getValue", "()I", null, null);
        AnnotationVisitor accessor = body.visitAnnotation("Lorg/spongepowered/asm/mixin/gen/Accessor;", true);
        accessor.visit("value", "value");
        accessor.visitEnd();
        body.visitCode();
        body.visitInsn(Opcodes.IRETURN);
        body.visitMaxs(1, 1);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void mixinAnnotation(ClassWriter writer) {
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(OWNER_INTERNAL));
        targets.visitEnd();
        mixin.visitEnd();
    }
}
