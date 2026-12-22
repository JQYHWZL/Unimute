package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * 钉住 {@link LoaderClaims.Chosen#format()} 与 {@link LoaderClaims.Chosen#effectiveFormat()} 的关系（D2）。
 *
 * <p>两个分量语义不同、名字相近：{@code format()} 是<b>声明</b>（描述符这一层判出的族），
 * {@code effectiveFormat()} 是<b>实际装载线</b>（选适配器/转换器走的那条）。它们只在 1.20.1 的 NeoForge 上分叉。
 * 今天所有消费方都读对了，所以这不是缺陷；但没有一条用例把两个值钉在一起时，一个新人只要在新写的
 * 「选转换器」处读 {@code chosen.format()}，一件被路由到 NeoForge 的 Forge 件就会走 Forge 适配器——
 * 那是已知的误拒形态，且图上没有任何一格会提醒他。
 *
 * <p>本用例双向钉住：① 被路由的件 {@code format != effectiveFormat}，且<b>装载清单项用的正是
 * {@code effectiveFormat}</b>；② 未被路由的件两者相等。任一处将来被换成 {@code format()}，这里的断言即红。
 */
class ChosenFormatVersusEffectiveFormatTest {

    private static final String NEOFORGE_MOD_ANNOTATION = "Lnet/neoforged/fml/common/Mod;";
    /** 真 Forge 的 {@code @Mod}：声明 Forge、字节里没有 {@code net/neoforged}，所以不会被路由到 NeoForge。 */
    private static final String FORGE_MOD_ANNOTATION = "Lnet/minecraftforge/fml/common/Mod;";

    private static final String MODS_TOML_1201 = """
            modLoader="javafml"
            loaderVersion="[47,)"
            license="MIT"

            [[mods]]
            modId="probe"
            version="1.0.0"
            displayName="Probe"
            """;

    @Test
    void routedArtifactDeclaresForgeButLoadsAsNeoForge(@TempDir Path dir) throws Exception {
        Path jar = forgeJar(dir, "neo-mods-toml.jar", NEOFORGE_MOD_ANNOTATION);
        LoaderClaims.Chosen chosen = chosen(jar);

        assertEquals(LoaderClaims.Format.FORGE, chosen.format(), "声明这一层只能判出 forge（mods.toml）");
        assertEquals(LoaderClaims.Format.NEOFORGE, chosen.effectiveFormat(), "字节里有 net.neoforged 专有面，装载线走 NeoForge");
        assertEquals(chosen.effective(), chosen.effectiveFormat(), "effectiveFormat() 只是 effective 分量的读法，两者不许不一致");
        assertTrue(chosen.rerouted(), "两个值分叉即「被路由」");
        assertFalse(chosen.forgeLine(), "被路由后不再算 Forge 线");

        assertEquals(
                LoaderClaims.Format.NEOFORGE,
                onlyEntry(jar).format(),
                "装载清单项的格式必须等于 effectiveFormat()——读成 format() 就会走 Forge 适配器（误拒形态）");
    }

    @Test
    void nonRoutedArtifactDeclaresAndLoadsTheSameFormat(@TempDir Path dir) throws Exception {
        // 一个真的会转换的 Forge 件：带 net.minecraftforge 的 @Mod（有入口点、字节里没有 net/neoforged），
        // 于是声明 FORGE、装载线也 FORGE、不被路由。空注解那种件没有入口点，会被转换期按 FORGE_ENTRYPOINT_ABSENT 拒，
        // 拿它当「未路由」的样本是夹具错（产品行为正确）。
        Path jar = forgeJar(dir, "plain-mods-toml.jar", FORGE_MOD_ANNOTATION);
        LoaderClaims.Chosen chosen = chosen(jar);

        assertEquals(LoaderClaims.Format.FORGE, chosen.format());
        assertEquals(chosen.format(), chosen.effectiveFormat(), "没被路由时两个值必须相等（effective 缺省等于 format）");
        assertFalse(chosen.rerouted());
        assertEquals(LoaderClaims.Format.FORGE, onlyEntry(jar).format(), "装载清单项的格式与声明一致");
    }

    // ---- 夹具 ----

    private static LoaderClaims.Chosen chosen(Path jar) throws IOException {
        LoaderClaims.Selection selection = LoaderClaims.select(SourceJar.open(jar));
        return assertInstanceOf(LoaderClaims.Chosen.class, selection, selection.toString());
    }

    private static NestedModules.Entry onlyEntry(Path jar) throws IOException {
        MappingProfile profile = MappingProfile.minecraft1201();
        NestedModules.Result.Collected collected = assertInstanceOf(
                NestedModules.Result.Collected.class,
                NestedModules.collect(jar, dev.unimute.convert.adapter.AdapterRegistry.defaults(
                        profile, TargetProjection.shared(profile))));
        assertEquals(1, collected.entries().size(), "一件制品一个模组层: " + collected.entries());
        return collected.entries().get(0);
    }

    private static Path forgeJar(Path dir, String fileName, String annotation) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/mods.toml", MODS_TOML_1201.getBytes(StandardCharsets.UTF_8));
        entries.put("com/example/ProbeMod.class", modClass(annotation));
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

    private static byte[] modClass(String annotation) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
                Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "com/example/ProbeMod", null,
                "java/lang/Object", null);
        if (!annotation.isEmpty()) {
            AnnotationVisitor visitor = writer.visitAnnotation(annotation, true);
            visitor.visit("value", "probe");
            visitor.visitEnd();
        }
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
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
