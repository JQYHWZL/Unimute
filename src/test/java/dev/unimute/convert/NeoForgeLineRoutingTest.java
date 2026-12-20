package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.adapter.AdapterOutcome;
import dev.unimute.convert.adapter.AdapterRegistry;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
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
 * 1.20.1 的 NeoForge 制品要走 NeoForge 路径，而 1.20.1 的 Forge 制品不许被误判成 NeoForge。
 *
 * <p>背景（{@code docs/neoforge-1201-routing.md}）：1.20.1 的 NeoForge（47.x）沿用 Forge 的
 * {@code META-INF/mods.toml}，所以**描述符层面**只能判出 {@code forge}；能分开两边的是字节里的专有面——
 * {@code net.neoforged} 的 {@code @Mod} 注解、或任何 {@code net/neoforged} 引用。判据本身早就在
 * {@code adapt/identity/ForgeLineIdentity#judge} 里，本组用例验的是「它被接回了装载线」。
 *
 * <p>两个方向都必须有用例：只验「NeoForge 不再走 Forge」会掩盖「Forge 被吸进 NeoForge」那一侧的误杀。
 */
class NeoForgeLineRoutingTest {

    private static final String NEOFORGE_MOD_ANNOTATION = "Lnet/neoforged/fml/common/Mod;";
    private static final String FORGE_MOD_ANNOTATION = "Lnet/minecraftforge/fml/common/Mod;";
    private static final String NEOFORGED_API_TYPE = "net/neoforged/api/CustomRegistry";
    private static final String MINECRAFTFORGE_API_TYPE = "net/minecraftforge/eventbus/api/IEventBus";

    /** 1.20.1 形态的 NeoForge 元数据：条目名是 Forge 的，依赖强弱用 {@code mandatory} 布尔。 */
    private static final String MODS_TOML_1201 = """
            modLoader="javafml"
            loaderVersion="[47,)"
            license="MIT"

            [[mods]]
            modId="neomod"
            version="1.2.3"
            displayName="Neo Example Mod"

            [[dependencies.neomod]]
            modId="neoforge"
            mandatory=true
            versionRange="[47.1,48)"
            """;

    @Test
    void neoforge1201ArtifactIsRoutedToTheNeoForgeLine(@TempDir Path dir) throws Exception {
        Path jar = jar(dir, "neo-mods-toml.jar", NEOFORGE_MOD_ANNOTATION, List.of(), Map.of());
        LoaderClaims.Chosen chosen = chosen(jar);
        assertEquals(LoaderClaims.Format.FORGE, chosen.format(), "描述符层面只能判出 forge（mods.toml）");
        assertEquals(LoaderClaims.Format.NEOFORGE, chosen.effectiveFormat(), "字节里有 net.neoforged 注解，装载线走 NeoForge");
        assertTrue(chosen.rerouted(), "改判必须能被看出来");
        assertFalse(chosen.forgeLine(), "改判之后不再算 Forge 线（ForgeLineGap 不再给它记账）");
    }

    @Test
    void neoforge1201ArtifactActuallyConvertsThroughTheNeoForgeAdapter(@TempDir Path dir) throws Exception {
        Path jar = jar(dir, "neo-mods-toml.jar", NEOFORGE_MOD_ANNOTATION, List.of(), Map.of());
        AdapterRegistry registry = AdapterRegistry.defaults(
                MappingProfile.minecraft1201(), TargetProjection.shared(MappingProfile.minecraft1201()));

        NestedModules.Result.Collected collected = assertInstanceOf(
                NestedModules.Result.Collected.class, NestedModules.collect(jar, registry));
        assertEquals(1, collected.entries().size(), "一件制品一个模组层: " + collected.entries());
        NestedModules.Entry entry = collected.entries().get(0);
        assertEquals(LoaderClaims.Format.NEOFORGE, entry.format(), "清单项上的格式必须是实际装载线");
        assertEquals("neomod", entry.modId());
        assertFalse(entry.ir().entrypoints().isEmpty(),
                "NeoForge 线的 @Mod 类必须读出入口点；走 Forge 转换器时这里会是空的（那就是改造前的形态）");
        UmIr.Entrypoint entrypoint = entry.ir().entrypoints().get(0);
        assertTrue(
                entrypoint.className().replace('.', '/').contains("com/example/NeoMod"),
                "入口点来自这一件自己的 @Mod 类: " + entrypoint);
        assertEquals("<init>", entrypoint.methodName(), "@Mod 类的构造器就是 INIT 插槽");
    }

    @Test
    void forge1201ArtifactIsNotSuckedIntoTheNeoForgeLine(@TempDir Path dir) throws Exception {
        Path jar = jar(
                dir, "forge-mods-toml.jar", FORGE_MOD_ANNOTATION,
                List.of(MINECRAFTFORGE_API_TYPE), Map.of());
        LoaderClaims.Chosen chosen = chosen(jar);
        assertEquals(LoaderClaims.Format.FORGE, chosen.effectiveFormat(), "只引用 net/minecraftforge 的件必须仍走 Forge");
        assertFalse(chosen.rerouted());
        assertTrue(chosen.forgeLine());
    }

    @Test
    void artifactWithBothSidesGoesToNeoForgeByTheAnnotation(@TempDir Path dir) throws Exception {
        Path jar = jar(
                dir, "hybrid-mods-toml.jar", NEOFORGE_MOD_ANNOTATION,
                List.of(MINECRAFTFORGE_API_TYPE), Map.of());
        LoaderClaims.Chosen chosen = chosen(jar);
        assertEquals(
                LoaderClaims.Format.NEOFORGE,
                chosen.effectiveFormat(),
                "两侧都有证据时按 @Mod 注解所属包判：注解在 net.neoforged 侧即 NeoForge（docs §5 用例 4）");
    }

    @Test
    void artifactWithNoByteEvidenceStaysForgeAndKeepsItsDebt(@TempDir Path dir) throws Exception {
        Path jar = jar(dir, "plain-mods-toml.jar", "", List.of(), Map.of());
        LoaderClaims.Chosen chosen = chosen(jar);
        assertEquals(LoaderClaims.Format.FORGE, chosen.effectiveFormat(), "零 API 引用的件没有判据，保持 Forge");
        assertTrue(chosen.forgeLine(), "它仍然按 Forge 兜底，所以那笔债照记（IDENTITY 行由 ForgeLineIdentity 产出）");
        assertFalse(chosen.rerouted());
    }

    @Test
    void routedArtifactIsRefusedWithItsOwnCodeWhenTheNeoForgeUnitIsAbsent(@TempDir Path dir) throws Exception {
        Path jar = jar(dir, "neo-mods-toml.jar", NEOFORGE_MOD_ANNOTATION, List.of(), Map.of());
        AdapterRegistry withoutNeoForge = AdapterRegistry.of(
                List.of(new AdapterRegistry.Declaration(
                        LoaderClaims.Format.NEOFORGE, "dev.unimute.convert.neoforge.NoSuchAdapter")),
                MappingProfile.minecraft1201(),
                TargetProjection.shared(MappingProfile.minecraft1201()));

        List<AdapterOutcome> outcomes = withoutNeoForge.convert(LoaderClaims.Format.NEOFORGE, SourceJar.open(jar));
        assertEquals(1, outcomes.size(), "缺席必须给出一条拒绝，不许空表");
        AdapterOutcome.Refused refused = assertInstanceOf(AdapterOutcome.Refused.class, outcomes.get(0));
        assertEquals(Refusals.FORMAT_ADAPTER_ABSENT, refused.refusal().code());
        assertEquals(jar.getFileName().toString(), refused.refusal().subject());
    }

    // ---- 夹具 ----

    private static LoaderClaims.Chosen chosen(Path jar) throws IOException {
        LoaderClaims.Selection selection = LoaderClaims.select(SourceJar.open(jar));
        return assertInstanceOf(LoaderClaims.Chosen.class, selection);
    }

    /**
     * 一件 1.20.1 形态的制品：{@code META-INF/mods.toml} + 一个可选的 {@code @Mod} 类 + 可选的 API 引用。
     *
     * @param annotation   {@code @Mod} 注解的描述符；空串表示这个类不带注解
     * @param referenced   这个类要引用的类型（写进一个字段，制造常量池引用）
     */
    private static Path jar(
            Path dir, String fileName, String annotation, List<String> referenced, Map<String, String> extraToml)
            throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/mods.toml", MODS_TOML_1201.getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> extra = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : extraToml.entrySet()) {
            extra.put(entry.getKey(), entry.getValue().getBytes(StandardCharsets.UTF_8));
        }
        entries.putAll(extra);
        if (!annotation.isEmpty() || !referenced.isEmpty()) {
            entries.put("com/example/NeoMod.class", modClass(annotation, referenced));
        }
        Path jar = dir.resolve(fileName);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    /** 一个 public 类：可选类级注解，一个 public 无参构造器，每个被引用类型一个字段。 */
    private static byte[] modClass(String annotation, List<String> referenced) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "com/example/NeoMod", null,
                "java/lang/Object", null);
        if (!annotation.isEmpty()) {
            AnnotationVisitor visitor = writer.visitAnnotation(annotation, true);
            visitor.visit("value", "neomod");
            visitor.visitEnd();
        }
        int index = 0;
        for (String type : referenced) {
            writer.visitField(Opcodes.ACC_PRIVATE, "ref" + index, "L" + type + ";", null, null).visitEnd();
            index++;
        }
        MethodVisitor constructor =
                writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(1, 1);
        constructor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
