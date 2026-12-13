package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 解析用的**类名拼写**必须跟着索引走。
 *
 * <p>产品装配走 {@code LoaderMain#intermediaryIndex}：索引建在 <b>intermediary</b>
 * （{@code HostClassIndex.ofSources(...).inNamespace("intermediary")}，**不装 mojmap 别名**），
 * 而 {@code HostMemberProjection#resolve} 一律先把类名投到 mojmap 再查索引。于是
 * 「类写 intermediary（或官方名被投成 intermediary 之后）、成员写 mojmap」这一格每次都查空，
 * 结论被写成 {@code CLASS_MAPPED_BUT_NOT_INDEXED}——真实的 17 条
 * {@code MIXIN_TARGET_MEMBER_UNRESOLVED}（architectury-9.2.14-forge）就是这一格。
 *
 * <p>修法是**收窄的回落**：先按 mojmap 查，查不到才用请求方原样给的拼写；只作用在「查索引」那一层，
 * 输出的类名与成员名一字不变。这里三个方向各钉一条：
 *
 * <ol>
 *   <li>没有别名、索引是 intermediary 时，mojmap 拼写的成员仍然解析得到（正例）；</li>
 *   <li>装了别名（旧的装配形态）时同一条解析结论不变（不回归）；</li>
 *   <li>宿主确实没有这条成员时仍然拒绝（不许靠换拼写换出命中）。</li>
 * </ol>
 */
class HostMemberProjectionIndexSpellingTest {

    private static final String MOJMAP = "mojmap";
    private static final String INTERMEDIARY = "intermediary";

    @Test
    void withoutAliasesAnIntermediaryIndexStillFindsTheMojmapSpelledMember(@TempDir Path directory)
            throws IOException {
        Fixture fixture = fixture(directory);

        HostMemberProjection.Resolution.Resolved resolved = assertInstanceOf(
                HostMemberProjection.Resolution.Resolved.class,
                fixture.projection().resolve(fixture.index(), INTERMEDIARY, MOJMAP, "net/minecraft/class_1", "tick()V"),
                "索引是 intermediary、成员写 mojmap：类名拼写要跟着索引回落，否则这一格永远是假缺口");

        assertEquals("method_1()V", resolved.member(), "必须给出宿主字节码里的真实成员");
        assertEquals(HostMemberProjection.Projection.MAPPED, resolved.projection());
    }

    @Test
    void anAnsweredIndexKeepsTheSameConclusion(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory);

        HostMemberProjection.Resolution resolved = fixture.projection().resolve(
                fixture.index().answering(fixture.projection()), INTERMEDIARY, MOJMAP, "net/minecraft/class_1", "tick()V");

        assertInstanceOf(
                HostMemberProjection.Resolution.Resolved.class,
                resolved,
                "装了别名的那条装配（旧形态）结论必须一样：换索引拼写不许改判据: " + resolved);
    }

    @Test
    void aMemberTheHostDoesNotDeclareIsStillRefused(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory);

        HostMemberProjection.Resolution resolution = fixture.projection().resolve(
                fixture.index(), INTERMEDIARY, MOJMAP, "net/minecraft/class_1", "tick(I)V");

        assertInstanceOf(
                HostMemberProjection.Resolution.Unresolved.class,
                resolution,
                "宿主没有这条签名：换拼写只许让「查得到」的查得到，不许把「查不到」变成命中: " + resolution);
    }

    private record Fixture(HostClassIndex index, HostMemberProjection projection) {}

    private static Fixture fixture(Path directory) throws IOException {
        Path classes = directory.resolve("classes");
        writeClass(classes, "net/minecraft/class_1", "method_1:()V");

        Path proguard = directory.resolve("client.txt");
        Files.writeString(
                proguard,
                String.join("\n", "net.minecraft.Entity -> a:", "    1:1:void tick() -> a"),
                StandardCharsets.UTF_8);
        Path tiny = directory.resolve("mappings.tiny");
        Files.writeString(
                tiny,
                String.join(
                        "\n",
                        "tiny\t2\t0\tmojmap\tintermediary",
                        "c\tnet/minecraft/Entity\tnet/minecraft/class_1",
                        "\tm\t()V\ttick\tmethod_1"),
                StandardCharsets.UTF_8);

        HostNameMappings mojmapSide = HostNameMappings.fromProguardText(MOJMAP, proguard);
        HostNameMappings intermediarySide = HostNameMappings.fromTinyV2(INTERMEDIARY, tiny);
        HostMemberProjection projection = HostMemberProjection.join(mojmapSide, intermediarySide);
        // 产品形态：索引只按条目自己的写法（intermediary）建键，**不装 mojmap 别名**。
        return new Fixture(HostClassIndex.ofClassesDirectory(classes), projection);
    }

    private static void writeClass(Path root, String name, String... methods) throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        for (String method : methods) {
            int separator = method.indexOf(':');
            MethodVisitor visitor = writer.visitMethod(
                    Opcodes.ACC_PUBLIC, method.substring(0, separator), method.substring(separator + 1), null, null);
            visitor.visitCode();
            visitor.visitInsn(Opcodes.RETURN);
            visitor.visitMaxs(0, 1);
            visitor.visitEnd();
        }
        writer.visitEnd();
        Path target = root.resolve(name + ".class");
        Files.createDirectories(target.getParent());
        Files.write(target, writer.toByteArray());
    }
}
