package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * 裸名引用的两个方向：名字表各用**自己的键命名空间**。
 *
 * <p>{@code join} 建了两张名字表，键不是同一套：{@code nameOnlyToIntermediary} 的键是
 * 「mojmap owner + mojmap 名」，{@code nameOnlyToMojmap} 的键是「intermediary owner + intermediary 名」。
 * 两张表拿同一个键去查时，只有「名字在两侧恰好同名」的行能命中——真实形态是 modernfix 的
 * {@code class_4599#put}（映射表里 {@code put → method_23798}，宿主里有），被判成「成员确实不存在」，
 * 归因翻到模组头上。
 *
 * <p>三条用例，各自钉一个方向与一条边界：
 *
 * <ol>
 *   <li><b>mojmap → intermediary</b>：索引拼写是 intermediary、引用写 mojmap 名 → 必须解析到中介成员；</li>
 *   <li><b>intermediary → mojmap</b>：反方向的旧路一字不动（不许为了修第一条把第二条改坏）；</li>
 *   <li><b>同名多候选</b>：一个 mojmap 名在同一 owner 上对应两条重载 → 不许挑一个，必须逐条列出。</li>
 * </ol>
 */
class HostMemberNameNamespaceTest {

    private static final String MOJMAP = "mojmap";
    private static final String INTERMEDIARY = "intermediary";

    @Test
    void aMojmapBareNameResolvesThroughTheForwardNameTable(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, false);

        HostMemberProjection.Resolution.Resolved resolved = assertInstanceOf(
                HostMemberProjection.Resolution.Resolved.class,
                fixture.projection().resolve(fixture.index(), INTERMEDIARY, INTERMEDIARY, "net/minecraft/class_1", "tick"),
                "索引是 intermediary、引用写 mojmap 名：forward 名字表必须用 mojmap 的 owner 与名字当键才查得中");

        assertEquals("method_1()V", resolved.member(), "命中的必须是宿主字节码里那条");
    }

    @Test
    void anIntermediaryBareNameStillResolves(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, false);

        HostMemberProjection.Resolution.Resolved resolved = assertInstanceOf(
                HostMemberProjection.Resolution.Resolved.class,
                fixture.projection().resolve(fixture.index(), INTERMEDIARY, INTERMEDIARY, "net/minecraft/class_1", "method_1"),
                "反方向的旧路必须一字不动：intermediary 名照旧解析得到");

        assertEquals("method_1()V", resolved.member());
    }

    @Test
    void aNameWithTwoSameNameMembersListsBothInsteadOfPickingOne(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, true);

        HostMemberProjection.Resolution resolution =
                fixture.projection().resolve(fixture.index(), INTERMEDIARY, INTERMEDIARY, "net/minecraft/class_1", "tick");

        HostMemberProjection.Resolution.Multiple multiple = assertInstanceOf(
                HostMemberProjection.Resolution.Multiple.class,
                resolution,
                "同一 owner 上一条 mojmap 名对应两条重载：上游语义是全部命中，不许挑一个: " + resolution);
        assertEquals(2, multiple.matches().size(), "两条重载都要列出来：" + multiple.matches());
        assertTrue(
                multiple.matches().stream().allMatch(match -> match.member().startsWith("method_")),
                "列出来的必须是索引拼写的成员：" + multiple.matches());
    }

    private record Fixture(HostClassIndex index, HostMemberProjection projection) {}

    private static Fixture fixture(Path directory, boolean overloaded) throws IOException {
        Path classes = directory.resolve("classes");
        writeClass(
                classes,
                "net/minecraft/class_1",
                overloaded ? new String[] {"method_1:()V", "method_3:(I)V"} : new String[] {"method_1:()V"});

        Path proguard = directory.resolve("client.txt");
        Files.writeString(
                proguard,
                String.join("\n", "net.minecraft.Entity -> a:", "    1:1:void tick() -> a", "    2:2:void tick(int) -> b"),
                StandardCharsets.UTF_8);
        Path tiny = directory.resolve("mappings.tiny");
        Files.writeString(
                tiny,
                String.join(
                        "\n",
                        "tiny\t2\t0\tmojmap\tintermediary",
                        "c\tnet/minecraft/Entity\tnet/minecraft/class_1",
                        "\tm\t()V\ttick\tmethod_1",
                        overloaded ? "\tm\t(I)V\ttick\tmethod_3" : "\tm\t()V\tunused\tmethod_9"),
                StandardCharsets.UTF_8);

        HostNameMappings mojmapSide = HostNameMappings.fromProguardText(MOJMAP, proguard);
        HostNameMappings intermediarySide = HostNameMappings.fromTinyV2(INTERMEDIARY, tiny);
        HostMemberProjection projection = HostMemberProjection.join(mojmapSide, intermediarySide);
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
