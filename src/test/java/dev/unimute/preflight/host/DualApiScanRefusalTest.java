package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 双 API 扫描**真的按 {@code CROSS_PLATFORM_API_CONFLICT} 拒绝**，而不是只把计数加一。
 *
 * <p>这条码此前只在 {@code DualApiScanMain} 的 javadoc 里出现过一次——即「登记在案、从不产出」。
 * 判据要能当场复算，所以两个方向各一条：
 *
 * <ul>
 *   <li>两族引用**平铺**（没有身份判定分支隔开）⇒ 一排 {@code REFUSED <码>:} 证据行，三样齐全
 *       （制品名、领域名、每一族的代表类名）；</li>
 *   <li>两族引用**落在同一次身份判定分支之后** ⇒ 一条都不拒（那是跨平台模组的正常形态，一刀切就是误杀）。</li>
 * </ul>
 *
 * <p>再加一条判决档：{@code --fail-on-refusal} 下退出码必须是 {@value DualApiScanMain#EXIT_REFUSED}。
 * 没有这一档，「扫出来了」与「按码拒绝了」在流水线里长得一模一样。
 */
class DualApiScanRefusalTest {

    private static final String FABRIC_ITEM = "net/fabricmc/fabric/api/transfer/v1/item/ItemStorage";
    private static final String FORGE_ITEM = "net/minecraftforge/items/ItemHandlerHelper";

    @Test
    void aFlatDualFamilyArtifactIsRefusedWithTheRegisteredCode(@TempDir Path directory) throws IOException {
        Path jar = jarOf(directory.resolve("dual-flat.jar"), flatDualReferences());

        List<String> refusals = DualApiScanMain.refusals(jar);

        assertEquals(1, refusals.size(), "一个领域、两族平铺引用 ⇒ 一条拒绝：" + refusals);
        String line = refusals.get(0);
        assertTrue(line.startsWith("REFUSED " + Refusals.CROSS_PLATFORM_API_CONFLICT + ":"),
                "拒绝行必须以登记的那个码开头（裸串会在报表里被算成未登记码）：" + line);
        assertTrue(line.contains("artifact=dual-flat.jar"), "取证要点的第一样：制品名：" + line);
        assertTrue(line.contains("domain=物品存储"), "取证要点的第二样：领域名：" + line);
        assertTrue(line.contains("loaders=fabric,forge"), "两族都要点名：" + line);
        assertTrue(line.contains("representatives=fabric:" + FABRIC_ITEM),
                "取证要点的第三样：每一族的代表类名：" + line);
        assertTrue(line.contains("representatives=fabric:" + FABRIC_ITEM + ",forge:" + FORGE_ITEM)
                        || line.contains(",forge:" + FORGE_ITEM),
                "两族的代表类都要在里面：" + line);
        assertTrue(line.contains("flat="), "要说清我们查了什么（平铺计数非 0 才是拒绝的依据）：" + line);
    }

    @Test
    void theSameReferencesBehindAnIdentityBranchAreNotRefused(@TempDir Path directory) throws IOException {
        Path jar = jarOf(directory.resolve("dual-branch.jar"), dualReferencesBehindIdentityBranch());

        List<String> refusals = DualApiScanMain.refusals(jar);

        assertEquals(List.of(), refusals,
                "两族引用都落在同一次加载器身份判定分支之后 ⇒ 放行；一刀切拒绝会把正常跨平台模组判死");
    }

    @Test
    void singleFamilyArtifactsAreNeverRefused(@TempDir Path directory) throws IOException {
        Path jar = jarOf(directory.resolve("single.jar"), referencesOf(List.of(FABRIC_ITEM)));

        assertEquals(List.of(), DualApiScanMain.refusals(jar), "只引一族没有可冲突的两方");
    }

    @Test
    void theJudgementModeEndsWithTheRefusalExitCode(@TempDir Path directory) throws IOException {
        Path jar = jarOf(directory.resolve("dual-flat.jar"), flatDualReferences());
        ByteArrayOutputStream sink = new ByteArrayOutputStream();

        int code = DualApiScanMain.run(
                new String[] {jar.toString(), "--fail-on-refusal"},
                new PrintStream(sink, true, StandardCharsets.UTF_8));
        String log = sink.toString(StandardCharsets.UTF_8);

        assertEquals(DualApiScanMain.EXIT_REFUSED, code, "有制品被拒时判决档必须以拒绝码退出：\n" + log);
        assertTrue(log.contains("REFUSED " + Refusals.CROSS_PLATFORM_API_CONFLICT + ":"),
                "stdout 必须带着那条带码拒绝行，读日志的人才知道是哪一件、为什么：\n" + log);
        assertTrue(log.contains("refusals=1 code=" + Refusals.CROSS_PLATFORM_API_CONFLICT),
                "汇总行要能按码聚合：\n" + log);

        int reportOnly = DualApiScanMain.run(
                new String[] {jar.toString()},
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        assertEquals(0, reportOnly, "报告档（默认）不该因为一件制品让整批语料扫描挂掉");
    }

    // ---------------------------------------------------------------- 夹具

    /** 两族引用平铺在同一个方法里：没有任何身份判定、没有条件跳转。 */
    private static byte[] flatDualReferences() {
        return classWithMethod("com/example/DualFlat", method -> {
            method.visitMethodInsn(Opcodes.INVOKESTATIC, FABRIC_ITEM, "of", "()V", false);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, FORGE_ITEM, "giveItemStack", "()V", false);
        });
    }

    /** 同样两族引用，但都落在 `isModLoaded(...)` + 条件跳转之后。 */
    private static byte[] dualReferencesBehindIdentityBranch() {
        return classWithMethod("com/example/DualBranch", method -> {
            method.visitMethodInsn(
                    Opcodes.INVOKESTATIC, "net/fabricmc/loader/api/FabricLoader", "isModLoaded", "(Ljava/lang/String;)Z", false);
            method.visitInsn(Opcodes.POP);
            Label skip = new Label();
            method.visitJumpInsn(Opcodes.IFEQ, skip);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, FABRIC_ITEM, "of", "()V", false);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, FORGE_ITEM, "giveItemStack", "()V", false);
            method.visitLabel(skip);
        });
    }

    private static byte[] referencesOf(List<String> owners) {
        return classWithMethod("com/example/Single", method -> owners.forEach(owner ->
                method.visitMethodInsn(Opcodes.INVOKESTATIC, owner, "of", "()V", false)));
    }

    private static byte[] classWithMethod(String name, java.util.function.Consumer<MethodVisitor> body) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        body.accept(method);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(2, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path jarOf(Path jar, byte[] bytes) throws IOException {
        Files.createDirectories(jar.getParent());
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("com/example/Probe.class"));
            zip.write(bytes);
            zip.closeEntry();
        }
        return jar;
    }
}
