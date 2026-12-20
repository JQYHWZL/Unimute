package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.cache.CacheKey;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 发行件里那两张预检表的读端：**表在就按三来源作答，表缺就带码留痕，表对不上就带码拒**。
 *
 * <p>三条用例的输入都是真的打包产物（{@link PreflightTableBundleMain#buildBundle} 写出来的目录），
 * 不是手搓的清单——手搓清单只能证明读代码认得我写的字，证明不了写端与读端是一套。
 */
class PatchProvenanceTest {

    private static final String HOST_CLASS = "net/minecraft/class_1";
    private static final String SHIM_CLASS = "net/minecraftforge/example/Shim";

    /** ① 表在：三个来源各自按标注作答，三处都没有的那个坐标答 Absent，没覆盖的类答 Unknown。 */
    @Test
    void aVerifiedBundleAnswersBySourceAndSaysWhenNobodyDeclaresTheMember(@TempDir Path dir) throws IOException {
        Path bundle = bundle(dir, true);
        PatchProvenance provenance = PatchProvenance.fromDirectory(bundle);

        assertEquals(PatchProvenance.State.PRESENT, provenance.state(), provenance.line());
        assertTrue(provenance.line().contains("state=present"), provenance.line());
        assertTrue(provenance.line().contains("license="), "清单里的许可证必须印出来: " + provenance.line());
        assertTrue(provenance.line().contains("version=1.20.1-47.4.28"), provenance.line());

        assertSource(provenance, HOST_CLASS, "tick(I)V", MemberSource.VANILLA);
        assertSource(provenance, HOST_CLASS, "lastBrightnessX:F", MemberSource.PATCH_ADDED);
        assertSource(provenance, SHIM_CLASS, "frame()F", MemberSource.SHIM_ADDED);

        Object absent = provenance.factOf(HOST_CLASS, "nothing()V");
        PatchProvenance.Fact.Absent missing = assertInstanceOf(PatchProvenance.Fact.Absent.class, absent,
                "类被表覆盖、三个来源都没有这个坐标 ⇒ 这是 Absent（事实），不是 Unknown");
        assertTrue(missing.detail().contains(HOST_CLASS), missing.detail());

        Object unknown = provenance.factOf("com/example/NotInTable", "x()V");
        PatchProvenance.Fact.Unknown undecided =
                assertInstanceOf(PatchProvenance.Fact.Unknown.class, unknown, "没覆盖的类不许答 Absent");
        assertEquals(CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code(), undecided.code());
    }

    /** ② 表缺失：带码留痕，并且明确写出「退回映射表推断」——不许静默。 */
    @Test
    void aMissingBundleLeavesACodedLineAndFallsBackInsteadOfStayingSilent(@TempDir Path dir) {
        PatchProvenance provenance = PatchProvenance.fromDirectory(dir);

        assertEquals(PatchProvenance.State.ABSENT, provenance.state());
        assertTrue(provenance.line().contains("state=absent"), provenance.line());
        assertTrue(provenance.line().contains("code=" + Refusals.MAPPING_TABLE_ABSENT), provenance.line());
        assertTrue(provenance.line().contains("falls-back-to-mapping-table-inference"),
                "缺件时必须说清归因怎么办，不许静默: " + provenance.line());

        PatchProvenance.Fact.Unknown fact =
                assertInstanceOf(PatchProvenance.Fact.Unknown.class, provenance.factOf(HOST_CLASS, "tick(I)V"));
        assertEquals(Refusals.MAPPING_TABLE_ABSENT, fact.code());
        PatchProvenance.TableRefused refused =
                assertThrows(PatchProvenance.TableRefused.class, provenance::requireTable);
        assertEquals(Refusals.MAPPING_TABLE_ABSENT, refused.code());
    }

    /** ③ 哈希不符：带码拒。读端拒绝用它作答，归因落我方债，绝不拿坏表指认模组。 */
    @Test
    void aTableWhoseBytesDoNotMatchTheManifestIsRefusedWithTheProvenanceCode(@TempDir Path dir) throws IOException {
        Path bundle = bundle(dir, false);
        Path table = onlyTable(bundle.resolve("META-INF/unimute-tables"));
        // 换掉正文但保持是一个合法的 gzip 容器：这一档判的是「内容与清单不符」，不是「容器读不开」。
        byte[] original = ThreeSourceDiff.gunzip(Files.readAllBytes(table));
        byte[] tampered = (new String(original, StandardCharsets.UTF_8) + "\n").getBytes(StandardCharsets.UTF_8);
        try (java.util.zip.GZIPOutputStream gzip = new java.util.zip.GZIPOutputStream(
                Files.newOutputStream(table))) {
            gzip.write(tampered);
        }

        PatchProvenance provenance = PatchProvenance.fromDirectory(bundle);
        assertEquals(PatchProvenance.State.MISMATCH, provenance.state());
        assertTrue(provenance.line().contains("code=" + CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()),
                provenance.line());
        assertTrue(provenance.line().contains("attribution=refused-never-blames-the-mod"), provenance.line());

        PatchProvenance.Fact.Unknown fact =
                assertInstanceOf(PatchProvenance.Fact.Unknown.class, provenance.factOf(HOST_CLASS, "tick(I)V"));
        assertEquals(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code(), fact.code());
        PatchProvenance.TableRefused refused =
                assertThrows(PatchProvenance.TableRefused.class, provenance::requireTable);
        assertEquals(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code(), refused.code());
    }

    /** 容器本身坏掉（不是「内容不符」）：带码拒，连三态都不给——那份字节根本不是一张表。 */
    @Test
    void aContainerThatIsNotEvenAGzipStreamIsRefusedWithTheProvenanceCode(@TempDir Path dir) throws IOException {
        Path bundle = bundle(dir, false);
        Path table = onlyTable(bundle.resolve("META-INF/unimute-tables"));
        Files.writeString(table, "not a gzip stream at all", StandardCharsets.UTF_8);

        PatchProvenance.TableRefused refused = assertThrows(
                PatchProvenance.TableRefused.class, () -> PatchProvenance.fromDirectory(bundle));
        assertEquals(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code(), refused.code());
    }

    /** 归因：表能作答时按事实落码；表缺席/对不上时**不**动归因（退回既有推断）。 */
    @Test
    void attributionFollowsTheTableWhenItCanAnswerAndFallsBackWhenItCannot(@TempDir Path dir) throws IOException {
        Path bundle = bundle(dir, false);
        JarInjectionTargetRegistry registry = registry(dir);
        Set<String> explored = new LinkedHashSet<>(List.of(HOST_CLASS, "java.lang.Object"));
        Set<String> declared = Set.of("method_1()V");

        PatchProvenance present = PatchProvenance.fromDirectory(bundle);
        assertEquals(
                CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_NOT_PROVEN.code(),
                codeOf(registry.attributionFromThreeSource(
                        present, HOST_CLASS, "lastBrightnessX:F", explored, declared)),
                "补丁面声明、链上没有 ⇒ 我方债");
        assertEquals(
                CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_UNRESOLVED.code(),
                codeOf(registry.attributionFromThreeSource(present, HOST_CLASS, "ghost()V", explored, declared)),
                "三来源表覆盖了这个类、三个来源都没有它 ⇒ 模组侧缺口");

        PatchProvenance absent = PatchProvenance.fromDirectory(dir.resolve("empty-bundle"));
        assertTrue(registry
                .attributionFromThreeSource(absent, HOST_CLASS, "lastBrightnessX:F", explored, declared)
                .isEmpty(), "表缺席时归因不许被它改写（退回既有推断，由上面那行带码的自述说明）");
    }

    private static void assertSource(
            PatchProvenance provenance, String className, String member, MemberSource expected) {
        Object fact = provenance.factOf(className, member);
        PatchProvenance.Fact.Declared declared = assertInstanceOf(PatchProvenance.Fact.Declared.class, fact,
                className + "#" + member + " 应当被表标注成一个来源，实际: " + fact);
        assertEquals(expected, declared.source(), declared.detail());
    }

    private static String codeOf(Optional<LoadRefusal> refusal) {
        return refusal.orElseThrow(() -> new AssertionError("应当给出拒绝记录")).code();
    }

    /**
     * 包里**唯一的那张表**（不是它的 sidecar）。
     *
     * <p>缺陷形态（CI 实测，2026-12-20）：打包按内容寻址写出两个名字都以 {@code three-source-} 开头的文件——
     * 表 {@code three-source-<sha8>.tsv.gz} 与 sidecar {@code three-source-<sha8>.tsv.gz.properties}
     * （{@code ThreeSourceDiff.write} 里 {@code baseName} 只在 {@code .tsv} 结尾时才截，压缩版因此带着后缀）。
     * 这里此前按前缀取 {@code findFirst()}：目录顺序随文件系统变，ext4 上先返回 sidecar（一份文本），
     * 于是「换掉正文再解压」那条用例在 CI 上解的是 properties 文件（{@code ZipException: Not in GZIP format}），
     * 「容器不是 gzip」那条则改错了文件、真表没动，读端当然不拒。
     *
     * <p>判据改成**按后缀认出表**并断言唯一：表只有 {@code .tsv} 与 {@code .tsv.gz} 两种形态，
     * sidecar 是 {@code .properties}。这不是放宽产品判据——产品那侧一条都没改，改的是夹具选错了文件。
     */
    private static Path onlyTable(Path directory) throws IOException {
        try (java.util.stream.Stream<Path> files = Files.list(directory)) {
            List<Path> tables = files
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        return name.startsWith("three-source-") && (name.endsWith(".tsv") || name.endsWith(".tsv.gz"));
                    })
                    .sorted()
                    .toList();
            if (tables.size() != 1) {
                throw new IOException("三来源表应当恰好一张，实际 " + tables.size() + " 张（目录里还有 sidecar，不许按前缀取）: "
                        + directory);
            }
            return tables.get(0);
        }
    }

    /** 造一套真输入（宿主 jar + 补丁面表 + 垫片 classes 目录），再走真实的打包入口。 */
    private static Path bundle(Path dir, boolean withYarn) throws IOException {
        Path vanilla = hostJar(dir.resolve("vanilla.jar"));
        Path surface = surfaceTable(dir.resolve("surface"));
        Path shim = shimClasses(dir.resolve("shim-classes"));
        Path maps = dir.resolve("maps");
        Files.createDirectories(maps);
        Files.createDirectories(dir.resolve("empty-bundle"));
        if (withYarn) {
            writeYarnAlias(maps);
        }
        Path out = dir.resolve("bundle-" + (withYarn ? "yarn" : "plain"));
        PreflightTableBundleMain.buildBundle(
                new PreflightTableBundleMain.Options(
                        vanilla, surface, Optional.of(shim), Optional.of(maps), "1.20.1", "47.4.28"),
                out);
        return out;
    }

    private static Path hostJar(Path jar) throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, HOST_CLASS, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "(I)V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 2);
        method.visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC, "flag", "Z", null, null).visitEnd();
        writer.visitEnd();
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(HOST_CLASS + ".class"));
            zip.write(writer.toByteArray());
            zip.closeEntry();
        }
        return jar;
    }

    private static Path shimClasses(Path root) throws IOException {
        Path target = root.resolve(SHIM_CLASS + ".class");
        Files.createDirectories(target.getParent());
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, SHIM_CLASS, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "frame", "()F", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.FCONST_0);
        method.visitInsn(Opcodes.FRETURN);
        method.visitMaxs(1, 1);
        method.visitEnd();
        writer.visitEnd();
        Files.write(target, writer.toByteArray());
        return root;
    }

    private static Path surfaceTable(Path base) throws IOException {
        String body = String.join("\n",
                "# forge patch surface: vanilla vs patched",
                "MEMBER_ADDED\t" + HOST_CLASS + "\tlastBrightnessX\tF\tsynthetic\t0\t9",
                "");
        Path table = base.resolve("forge-47.4.28-surface-42b42b9a.tsv");
        Files.createDirectories(base);
        Files.writeString(table, body, StandardCharsets.UTF_8);
        String sha = CacheKey.sha256Hex(body.getBytes(StandardCharsets.UTF_8));
        Files.writeString(base.resolve("forge-47.4.28-surface-42b42b9a.properties"), String.join("\n",
                "format=tsv",
                "columns=" + String.join(",", PatchSurfaceTable.COLUMNS),
                "namespace=intermediary",
                "surface=" + table.getFileName(),
                "surface.sha256=" + sha,
                "surface.rows=1",
                "source.vanilla.sha256=34d604be01282a22e502bd41e3ff2cc69eb16f809bf8f59622e6eecd2cf57c70",
                ""), StandardCharsets.UTF_8);
        return table;
    }

    private static void writeYarnAlias(Path maps) throws IOException {
        String text = "net/minecraft/server/world/ServerWorld\tnet/minecraft/class_3218\n";
        Path table = maps.resolve("yarn-alias-a1b2c3d4.tsv");
        Files.writeString(table, text, StandardCharsets.UTF_8);
        Files.writeString(maps.resolve("yarn-alias-a1b2c3d4.properties"), String.join("\n",
                "table=" + table.getFileName(),
                "table.sha256=" + CacheKey.sha256Hex(text.getBytes(StandardCharsets.UTF_8)),
                "format=tsv",
                "columns=named\tintermediary",
                "namespaces=intermediary,named",
                "source.jar=yarn-1.20.1+build.10-v2.jar",
                "source.jar.sha256=deadbeef",
                "classes=1",
                ""), StandardCharsets.UTF_8);
    }

    private static JarInjectionTargetRegistry registry(Path dir) throws IOException {
        return new JarInjectionTargetRegistry(HostClassIndex.ofSources(
                List.of(HostClassIndex.IndexSource.host(hostJar(dir.resolve("index.jar"))))));
    }
}
