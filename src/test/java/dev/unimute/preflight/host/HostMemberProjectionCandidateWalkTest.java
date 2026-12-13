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
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 成员候选要**各走一遍**继承链：一条候选没找到，不许把「已经探过哪些类」带给下一条。
 *
 * <p>真实形态（modernfix / modmenu / trinkets 的 `@Accessor`，同一族）：目标类写在 mojmap 里、成员写的却是索引里的
 * intermediary 名（`class_304#field_1655:Lnet/minecraft/class_3675$class_306;`）。候选表里第一条是 mojmap 拼写
 * （`key:…`），它走一遍链把 `class_304` 记进 `visited`；随后那条**能在索引里落地的** identity 候选（`field_1655:…`）
 * 一进 `declaringClass` 就把每一环当「走过」跳过，于是宿主里明明有这一格，却被答成「类没索引」
 * （`CLASS_MAPPED_BUT_NOT_INDEXED`），归因随之落在我方视野上。
 *
 * <p>三条用例把正反与边界都钉住：
 *
 * <ol>
 *   <li>第一条候选走空、第二条候选命中 → **必须解析成功**（这就是本笔修的形态）；</li>
 *   <li>成员本来就是索引拼写、且表里没有 mojmap 对照 → 仍按原路解析成功；</li>
 *   <li>宿主确实没有这一格 → 仍然拒绝（不许因为「候选各走一遍」把不存在变成命中）。</li>
 * </ol>
 */
class HostMemberProjectionCandidateWalkTest {

    private static final String MOJMAP = "mojmap";
    private static final String INTERMEDIARY = "intermediary";

    @Test
    void aCandidateThatWalksTheChainDoesNotHideTheNextCandidate(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, true);

        HostMemberProjection.Resolution.Resolved resolved = assertInstanceOf(
                HostMemberProjection.Resolution.Resolved.class,
                fixture.projection()
                        .resolve(fixture.index(), MOJMAP, INTERMEDIARY, "net/minecraft/class_1", "field_1:I"),
                "第一条候选（mojmap 拼写）走空之后，identity 候选仍必须自己走一遍链并命中");

        assertEquals("field_1:I", resolved.member());
        assertEquals("net.minecraft.class_1", resolved.declaredBy());
    }

    @Test
    void aMemberWithoutAnyMappingParentStillResolves(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, false);

        HostMemberProjection.Resolution resolved = fixture.projection()
                .resolve(fixture.index(), MOJMAP, INTERMEDIARY, "net/minecraft/class_1", "field_1:I");

        assertInstanceOf(
                HostMemberProjection.Resolution.Resolved.class,
                resolved,
                "表里没有这条对照时走的是原路（identity），结论必须一样: " + resolved);
    }

    @Test
    void aFieldTheHostDoesNotDeclareIsStillRefused(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, true);

        HostMemberProjection.Resolution resolution = fixture.projection()
                .resolve(fixture.index(), MOJMAP, INTERMEDIARY, "net/minecraft/class_1", "field_9:I");

        assertInstanceOf(
                HostMemberProjection.Resolution.Unresolved.class,
                resolution,
                "宿主没有这一格：候选各走一遍只许让该命中的命中，不许把不存在变成命中: " + resolution);
    }

    private record Fixture(HostClassIndex index, HostMemberProjection projection) {}

    /**
     * @param withMojmapMember 表里是否给出 mojmap 侧的成员对照（{@code count} ↔ {@code field_1}）
     */
    private static Fixture fixture(Path directory, boolean withMojmapMember) throws IOException {
        Path classes = directory.resolve("classes");
        writeClass(classes, "net/minecraft/class_1", new String[] {"field_1:I", "field_2:I"});

        Path proguard = directory.resolve("client.txt");
        Files.writeString(
                proguard,
                String.join("\n", "net.minecraft.Holder -> a:", "    1:1:int count -> a", "    2:2:long size -> b"),
                StandardCharsets.UTF_8);
        Path tiny = directory.resolve("mappings.tiny");
        String memberRows = withMojmapMember
                ? String.join("\n", "\tf\tI\tcount\tfield_1", "\tf\tJ\tsize\tfield_2")
                : String.join("\n", "\tf\tJ\tsize\tfield_2");
        Files.writeString(
                tiny,
                String.join(
                        "\n",
                        "tiny\t2\t0\tmojmap\tintermediary",
                        "c\tnet/minecraft/Holder\tnet/minecraft/class_1",
                        memberRows),
                StandardCharsets.UTF_8);

        HostNameMappings mojmapSide = HostNameMappings.fromProguardText(MOJMAP, proguard);
        HostNameMappings intermediarySide = HostNameMappings.fromTinyV2(INTERMEDIARY, tiny);
        HostMemberProjection projection = HostMemberProjection.join(mojmapSide, intermediarySide);
        return new Fixture(HostClassIndex.ofClassesDirectory(classes), projection);
    }

    private static void writeClass(Path root, String name, String... members) throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        for (String member : members) {
            int separator = member.indexOf(':');
            String fieldName = member.substring(0, separator);
            String descriptor = member.substring(separator + 1);
            FieldVisitor visitor = writer.visitField(Opcodes.ACC_PUBLIC, fieldName, descriptor, null, null);
            visitor.visitEnd();
        }
        writer.visitEnd();
        Path target = root.resolve(name + ".class");
        Files.createDirectories(target.getParent());
        Files.write(target, writer.toByteArray());
    }
}
