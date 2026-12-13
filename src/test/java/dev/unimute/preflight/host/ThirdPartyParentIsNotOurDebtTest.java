package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import dev.unimute.preflight.InjectionTargetRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 继承链走断时，结局分三档：**第三方缺席不是我的债**。
 *
 * <p>由头（163 的读数，run 49133524829）：{@code modernfix} 的两行理由把
 * {@code cofh.lib.util.flags.FlagManager}（第三方模组自带的类）与
 * {@code net.minecraftforge.registries.GameData}（我们的垫片/索引面）记成了同一个码
 * {@code MIXIN_TARGET_INHERITED_UNSUPPORTED}，而前者是「玩家没装那件可选兼容模组」，后者才是我们的索引缺口。
 *
 * <p>两条用例**成对**，唯一变量是断点类型属于谁：
 *
 * <ul>
 *   <li>{@code cofh.*}（第三方、不在集合）→ 记 {@link InjectionTargetRegistry.Resolution.Skipped}，
 *       台账码 {@code SKIPPED_OPTIONAL_TARGET}，**不产生拒绝**；</li>
 *   <li>{@code net.minecraft.*}（我们该有的面）→ **仍产生** {@code MIXIN_TARGET_INHERITED_UNSUPPORTED}。</li>
 * </ul>
 *
 * <p>只做第一条就是「一律跳过」的通行证——今天已经收过两次单向偏置的账。
 */
class ThirdPartyParentIsNotOurDebtTest {

    @Test
    void aParentFromAThirdPartyModIsAnOptionalSkipNotAGap(@TempDir Path dir) throws IOException {
        JarInjectionTargetRegistry registry = registry(dir, "cofh/lib/util/flags/FlagManager");

        InjectionTargetRegistry.Resolution resolution = registry.resolve("net.minecraft.class_400", "flag()V");

        InjectionTargetRegistry.Resolution.Skipped skipped = assertInstanceOf(
                InjectionTargetRegistry.Resolution.Skipped.class,
                resolution,
                () -> "第三方模组提供的父类缺席不是我们的债，要记跳过而不是拒绝: " + resolution);
        assertEquals("SKIPPED_OPTIONAL_TARGET", skipped.ledgerCode(),
                () -> "跳过必须留一行台账，码是共用那一枚: " + skipped.ledgerCode());
        assertTrue(skipped.reason().contains("cofh"),
                () -> "跳过的理由要点名断在哪个类上，否则读者查不到: " + skipped.reason());
    }

    @Test
    void aParentOnOurOwnFaceStillReportsTheIndexGap(@TempDir Path dir) throws IOException {
        JarInjectionTargetRegistry registry = registry(dir, "net/minecraft/class_999");

        InjectionTargetRegistry.Resolution resolution = registry.resolve("net.minecraft.class_400", "flag()V");

        InjectionTargetRegistry.Resolution.Unresolved unresolved = assertInstanceOf(
                InjectionTargetRegistry.Resolution.Unresolved.class,
                resolution,
                () -> "原版面的父类缺席是我们的索引缺口，不许被当成「可选跳过」: " + resolution);
        assertEquals("MIXIN_TARGET_INHERITED_UNSUPPORTED", unresolved.refusal().code(),
                () -> "我方债那一档的码不许跟着改: " + unresolved.refusal().detail());
        assertEquals(Refusals.declaredCodes().contains("MIXIN_TARGET_INHERITED_UNSUPPORTED"), false,
                "这条码属缺口表而非拒绝表——写死这一行是为了防止有人把两表并起来");
    }

    private static JarInjectionTargetRegistry registry(Path dir, String parent) throws IOException {
        HostClassIndex index = HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(hostJar(dir, parent))));
        // 最小投影：这条判据只用到「类名在不在索引里」，不需要任何名字换算，给两张只含一行的表即可。
        Path proguard = dir.resolve("client-mappings.txt");
        Files.writeString(proguard, "net.minecraft.world.entity.Entity -> epq:\n", java.nio.charset.StandardCharsets.UTF_8);
        Path tiny = dir.resolve("mappings.tiny");
        Files.writeString(tiny, "tiny\t2\t0\tofficial\tintermediary\nc\tepq\tnet/minecraft/class_340\n",
                java.nio.charset.StandardCharsets.UTF_8);
        HostMemberProjection projection = HostMemberProjection.join(
                HostNameMappings.fromProguardText("mojmap", proguard),
                HostNameMappings.fromTinyV2("intermediary", tiny));
        return new JarInjectionTargetRegistry(index, projection);
    }

    /** 一个类：{@code net.minecraft.class_400}，父类是 {@code parent}，自己**不声明** {@code flag()V}。 */
    private static Path hostJar(Path dir, String parent) throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "net/minecraft/class_400", null, parent, null);
        writer.visitEnd();
        Path jar = dir.resolve("host.jar");
        try (OutputStream raw = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(raw)) {
            zip.putNextEntry(new ZipEntry("net/minecraft/class_400.class"));
            zip.write(writer.toByteArray());
            zip.closeEntry();
        }
        return jar;
    }
}
