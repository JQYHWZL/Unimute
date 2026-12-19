package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「喂给 AT 承载面的是哪一份字节」这一格：**混淆 jar 带码拒、mojmap 投影放行**，两个方向各一条。
 *
 * <p>事故形态（2026-12-19，UNIM-224 实测）：这一步拿到的是 Mojang 发的混淆 `client.jar`，
 * 而承载面的表与 cfg 都是 mojmap 写法。于是 `namespace.coverage matched=11/8254 ratio=0.0013`，
 * 整张表会变成「字节里没有」——那不是缺数据，是拿两套名字比大小。承载面当时**带码拒了**
 * （`HOST_INDEX_PROVENANCE_MISMATCH`），这一条把「拒绝」钉住，因为它是最容易被当成噪音删掉的那一侧。
 *
 * <p>另一侧同样重要：投影过后 `at.lines` 必须真的数出规则、且判成 `CARRIED`。只验拒绝的用例，
 * 会在某天「所有输入都被拒」时依然全绿——那时没有人会发现能力已经归零。
 *
 * <p>输入全部由用例自己造（@TempDir 里一份三列 tiny、一份 ProGuard 文本、一只混淆 jar、一份 cfg），
 * 不读真实缓存、不连网：判据要能回答「这条为什么被拒」，前提是每一份字节都是已知的。
 */
class AtSurfaceMojmapProjectionTest {

    private static final String STACK = "net/minecraft/world/item/ItemStack";

    private static final String OBF_STACK = "a";

    /** 三列：official → mojmap → intermediary。第一列的存在正是「哪一份字节配哪张表」的判据来源。 */
    private static final String TABLE = """
            tiny\t2\t0\tofficial\tmojmap\tintermediary
            c\ta\tnet/minecraft/world/item/ItemStack\tnet/minecraft/class_1799
            \tf\tI\tc\tcount\tfield_8033
            \tm\t()I\tb\tgetCount\tmethod_7947
            """;

    private static final String PROGUARD = """
            net.minecraft.world.item.ItemStack -> a:
                1:1:void <init>() -> <init>
                2:2:int getCount() -> b
                int count -> c
            """;

    @Test
    void theObfuscatedClientJarIsRefusedWithItsCode(@TempDir Path directory) throws IOException {
        Path obf = obfClientJar(directory);
        Path table = write(directory, "fixture-official-mojmap-intermediary.tiny", TABLE);
        Path cfg = write(directory, "carry.cfg", """
                public net.minecraft.world.item.ItemStack getCount()I
                """);

        AccessTransformerSurfaceMain.Refused refused = assertThrows(
                AccessTransformerSurfaceMain.Refused.class,
                () -> AccessTransformerSurfaceMain.surface(options(directory, obf, table, cfg)));

        assertEquals(
                CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code(),
                refused.code(),
                "混淆字节与 mojmap 表不是同一命名空间：必须带码拒，不许算出一张全 NOT_CARRIED 的表");
        assertTrue(
                refused.getMessage().contains("0.0000"),
                "拒绝的正文要带实测覆盖率，读的人才知道差多少：" + refused.getMessage());
    }

    @Test
    void theSameBytesAfterTheMojmapProjectionCarryTheAtLines(@TempDir Path directory) throws IOException {
        Path obf = obfClientJar(directory);
        Path table = write(directory, "fixture-official-mojmap-intermediary.tiny", TABLE);
        Path cfg = write(directory, "carry.cfg", """
                public net.minecraft.world.item.ItemStack getCount()I
                """);
        Path proguard = write(directory, "client-mappings.txt", PROGUARD);
        Path projectionDirectory = Files.createDirectories(directory.resolve("mojmap"));

        HostNameMappings naming = HostNameMappings.fromProguardText("mojmap", proguard);
        HostIndexJarBuilder.Projection projection =
                HostIndexJarBuilder.projectAddressed(obf, projectionDirectory, naming);
        assertNotEquals(
                obf.toFile().getName(),
                projection.jar().getFileName().toString(),
                "投影必须是另一份产物，不许在原地改写真客户端 jar");

        AccessTransformerSurfaceMain.Surface surface =
                AccessTransformerSurfaceMain.surface(options(directory, projection.jar(), table, cfg));

        List<AccessTransformerSurfaceMain.Row> atRows = surface.rows().stream()
                .filter(row -> row.kind().startsWith("AT_") && !row.kind().equals("AT_DEFECT"))
                .toList();
        assertEquals(1, atRows.size(), "cfg 里那一条规则必须真的被数出来：" + surface.rows());
        assertEquals(
                "CARRIED",
                atRows.get(0).verdict(),
                "同一份字节投影成 mojmap 之后，这条规则必须判成能承载（原版字节里确实有 getCount()I）："
                        + atRows.get(0));
        assertEquals(
                "net/minecraft/class_1799#method_7947()I",
                atRows.get(0).intermediary(),
                "承载的行要带出投影后的 intermediary 坐标，否则读的人无法复核");
    }

    private static Map<String, List<String>> options(Path directory, Path client, Path table, Path cfg) {
        return Map.of(
                "version", List.of("fixture"),
                "client", List.of(client.toString()),
                "patched", List.of(client.toString()),
                "at", List.of(cfg.toString()),
                "table", List.of(table.toString()),
                "out", List.of(directory.resolve("out-" + client.getFileName()).toString()));
    }

    private static Path write(Path directory, String name, String text) throws IOException {
        Path path = directory.resolve(name);
        Files.writeString(path, text, StandardCharsets.UTF_8);
        return path;
    }

    /** 混淆客户端：类名 `a`、成员名 `b`/`c`——真客户端 jar 就是这种形态，不是「已经半映射好」的样本。 */
    private static Path obfClientJar(Path directory) throws IOException {
        Path jar = directory.resolve("client.jar");
        try (OutputStream stream = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(stream)) {
            zip.putNextEntry(new ZipEntry(OBF_STACK + ".class"));
            zip.write(classBytes(OBF_STACK));
            zip.closeEntry();
        }
        return jar;
    }

    private static byte[] classBytes(String name) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor count = writer.visitMethod(Opcodes.ACC_PUBLIC, "b", "()I", null, null);
        count.visitCode();
        count.visitInsn(Opcodes.ICONST_0);
        count.visitInsn(Opcodes.IRETURN);
        count.visitMaxs(0, 0);
        count.visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC, "c", "I", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
