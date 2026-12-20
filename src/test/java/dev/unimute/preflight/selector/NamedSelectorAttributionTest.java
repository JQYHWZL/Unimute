package dev.unimute.preflight.selector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.HostClassIndex;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「选择器写了非混淆名」的三归属判定：三个方向各一条，缺一条这个判据就只有一个方向被验过。
 *
 * <ol>
 *   <li><b>yarn 名能解析</b>：{@code centerIndicesToUpgrade} 经 yarn 表落到真实宿主字段；</li>
 *   <li><b>模组自有</b>：目标类是模组自己的类、或同制品声明（{@code @Unique}）里有这个成员时判
 *       {@code MOD_OWN}，**不算缺口**；</li>
 *   <li><b>真正不存在</b>：三关都过不了时仍是 {@code GAP}，不许为了解析率好看把它写成别的桶。</li>
 * </ol>
 *
 * <p>另加两条边界用例：名字原样就是宿主名（{@code identity}）必须能救回来——它是本次语料里最大的一档
 * 假缺口，缺这一档会让「缺 yarn 表」看起来比实际严重得多；上游证据存在时必须判 {@code UPSTREAM_APPENDED}
 * 而不是 {@code GAP}，否则玩家会拿着一个「宿主是补丁版」的事实去改模组。
 */
class NamedSelectorAttributionTest {

    private static final String UPGRADE_DATA = "net/minecraft/class_2843";
    private static final String SERVER_CHUNK_MANAGER = "net/minecraft/class_3215";
    private static final String YARN_UPGRADE_DATA = "net/minecraft/world/chunk/UpgradeData";
    private static final String YARN_CHUNK_STATUS = "net/minecraft/world/chunk/ChunkStatus";

    @Test
    void yarnNameResolvesToARealHostMember(@TempDir Path directory) throws IOException {
        HostClassIndex index = index(directory);
        YarnMemberTable yarn = YarnMemberTable.parse(yarnTable(), "test:yarn");

        NamedSelectorAttribution.Result result = NamedSelectorAttribution.attribute(
                Optional.of(yarn), index, UPGRADE_DATA, "centerIndicesToUpgrade", Set.of(),
                NamedSelectorAttribution.UpstreamEvidence.none());

        assertEquals(NamedSelectorAttribution.Kind.NAMED, result.kind(), "yarn 名必须落到真实成员：" + result.line());
        assertEquals("yarn", result.table(), "命中的是哪一张表必须写清：" + result.line());
        assertEquals("field_12955:[[I", result.resolvedMember(), "落到的宿主成员身份（name:desc）");
        assertTrue(result.resolved(), "yarn 表命中算已解析");
        assertTrue(result.line().contains("kind=NAMED table=yarn"), "台账行必须能一眼看出走的是 yarn：" + result.line());
        assertTrue(yarn.provenance().memberRows() >= 2, "表里成员行数要能自证：" + yarn.provenance().line());
        // 导出格式就是产品读的那一种：四列、成员级（namedOwner/namedMember/descriptor/intermediaryMember）。
        // 断言两头都点名，格式或映射任何一头漂了都会红。
        assertTrue(yarn.exportRows().stream().anyMatch(row -> row.startsWith(YARN_UPGRADE_DATA + "\t")
                        && row.endsWith("\tfield_12955")),
                "对照表必须可导出（成员级四列，与 YarnMemberAliasTableMain 同一份）：" + yarn.exportRows());
    }

    @Test
    void fieldSelectorWithDescriptorResolvesToAHostField(@TempDir Path directory) throws IOException {
        HostClassIndex index = index(directory);
        YarnMemberTable yarn = YarnMemberTable.parse(yarnTable(), "test:yarn");

        NamedSelectorAttribution.Result result = NamedSelectorAttribution.attribute(
                Optional.of(yarn), index, UPGRADE_DATA, "centerIndicesToUpgrade:[[I", Set.of(),
                NamedSelectorAttribution.UpstreamEvidence.none());

        assertEquals(NamedSelectorAttribution.Kind.NAMED, result.kind(),
                "字段选择器带描述符（name:desc）也必须能落到宿主：" + result.line());
        assertEquals("field_12955:[[I", result.resolvedMember(), "字段身份是 name:desc");
    }

    @Test
    void modOwnClassIsNotAGap(@TempDir Path directory) throws IOException {
        HostClassIndex index = index(directory);

        NamedSelectorAttribution.Result ownClass = NamedSelectorAttribution.attribute(
                Optional.empty(), index, "com/example/ModThing", "whatever()V", Set.of(),
                NamedSelectorAttribution.UpstreamEvidence.none());
        assertEquals(NamedSelectorAttribution.Kind.MOD_OWN, ownClass.kind(), "模组自有类不是原版成员缺口");
        assertFalse(ownClass.countsAsGap(), "模组自有不算缺口：" + ownClass.line());

        NamedSelectorAttribution.Result ownMember = NamedSelectorAttribution.attribute(
                Optional.empty(), index, UPGRADE_DATA, "myOwnField:I", Set.of("myOwnField:I"),
                NamedSelectorAttribution.UpstreamEvidence.none());
        assertEquals(NamedSelectorAttribution.Kind.MOD_OWN, ownMember.kind(),
                "同制品 @Unique 声明里有这个成员，必须判模组自有：" + ownMember.line());
        assertTrue(ownMember.line().contains("table=artifact"), "同制品声明走 artifact 通道：" + ownMember.line());
    }

    @Test
    void trulyAbsentMemberStaysAGap(@TempDir Path directory) throws IOException {
        HostClassIndex index = index(directory);
        YarnMemberTable yarn = YarnMemberTable.parse(yarnTable(), "test:yarn");

        NamedSelectorAttribution.Result result = NamedSelectorAttribution.attribute(
                Optional.of(yarn), index, UPGRADE_DATA, "totallyAbsent()V", Set.of(),
                NamedSelectorAttribution.UpstreamEvidence.none());

        assertEquals(NamedSelectorAttribution.Kind.GAP, result.kind(),
                "三关都过不了就是缺口，不许为了让解析率好看改判：" + result.line());
        assertTrue(result.countsAsGap(), "GAP 才是缺口");
        assertFalse(result.missing().isEmpty(), "缺口必须写清还缺什么证据：" + result.line());
        assertTrue(result.line().contains("不是「成员不存在」"),
                "缺口只能说「我们解析不到」，不许说「成员不存在」：" + result.line());
    }

    @Test
    void nameAsWrittenIsResolvedBeforeAnyTable(@TempDir Path directory) throws IOException {
        HostClassIndex index = index(directory);

        NamedSelectorAttribution.Result result = NamedSelectorAttribution.attribute(
                Optional.empty(), index, SERVER_CHUNK_MANAGER, "tickChunks()V", Set.of(),
                NamedSelectorAttribution.UpstreamEvidence.none());

        assertEquals(NamedSelectorAttribution.Kind.NAMED, result.kind(),
                "名字原样就是运行期名时必须直接命中，不能记成缺表：" + result.line());
        assertEquals("identity", result.table(), "这一档不经过任何映射表：" + result.line());
        assertEquals("tickChunks()V", result.resolvedMember(), "落到的宿主成员身份（名字原样就是宿主名）");
    }

    @Test
    void descriptorIsNormalisedThroughTheYarnTable(@TempDir Path directory) throws IOException {
        HostClassIndex index = index(directory);
        YarnMemberTable yarn = YarnMemberTable.parse(yarnTable(), "test:yarn");

        NamedSelectorAttribution.Result result = NamedSelectorAttribution.attribute(
                Optional.of(yarn), index, SERVER_CHUNK_MANAGER,
                "getChunk(IIL" + YARN_CHUNK_STATUS + ";Z)Lnet/minecraft/class_2791;", Set.of(),
                NamedSelectorAttribution.UpstreamEvidence.none());

        assertEquals(NamedSelectorAttribution.Kind.NAMED, result.kind(),
                "描述符里的类名是 yarn 写法时也要能落到宿主（描述符换空间）：" + result.line());
        assertEquals("identity", result.table(), "名字与描述符换完之后就是宿主原名");
        assertEquals("getChunk(IILnet/minecraft/class_2806;Z)Lnet/minecraft/class_2791;", result.resolvedMember());
    }

    @Test
    void upstreamEvidenceWinsOverGap(@TempDir Path directory) throws IOException {
        HostClassIndex index = index(directory);

        NamedSelectorAttribution.Result result = NamedSelectorAttribution.attribute(
                Optional.empty(), index, UPGRADE_DATA, "forgeAdded()V", Set.of(),
                (targetClass, member, descriptor) -> "forgeAdded".equals(member)
                        ? Optional.of("Forge 47.4.28 补丁段给 UpgradeData 加了 forgeAdded()V")
                        : Optional.empty());

        assertEquals(NamedSelectorAttribution.Kind.UPSTREAM_APPENDED, result.kind(),
                "上游证据存在时不许判成缺口：" + result.line());
        assertFalse(result.countsAsGap(), "上游追加不是缺口");
        assertFalse(result.resolved(), "上游追加缺证据时不算已解析，这一档单独计");
    }

    @Test
    void wildcardIsExcludedInsteadOfCountedAsGap(@TempDir Path directory) throws IOException {
        HostClassIndex index = index(directory);

        for (String selector : List.of("*", "tick*", "tick+", "/tick.*/")) {
            NamedSelectorAttribution.Result result = NamedSelectorAttribution.attribute(
                    Optional.empty(), index, SERVER_CHUNK_MANAGER, selector, Set.of(),
                    NamedSelectorAttribution.UpstreamEvidence.none());
            assertEquals(NamedSelectorAttribution.Kind.EXCLUDED, result.kind(),
                    "\"" + selector + "\" 不是成员名，必须单列排除理由而不是算缺口：" + result.line());
        }
    }

    @Test
    void aTableWithoutIntermediaryAsFirstNamespaceIsRejected(@TempDir Path directory) {
        String reversed = String.join("\n",
                "tiny\t2\t0\tnamed\tintermediary",
                "c\tnet/minecraft/world/chunk/UpgradeData\tnet/minecraft/class_2843",
                "\tf\t[[I\tcenterIndicesToUpgrade\tfield_12955",
                "");
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> YarnMemberTable.parse(reversed, "test:reversed"));
        assertTrue(refused.getMessage().contains("ns0"), "拒绝理由必须说清是列顺序不对：" + refused.getMessage());
    }

    private static HostClassIndex index(Path directory) throws IOException {
        Path classes = directory.resolve("classes");
        classFile(classes, UPGRADE_DATA, "java/lang/Object",
                "field:field_12955:[[I",
                "field:field_12951:Ljava/util/EnumSet;",
                "field:field_12950:L" + UPGRADE_DATA + ";",
                "method:<init>:()V");
        classFile(classes, SERVER_CHUNK_MANAGER, "java/lang/Object",
                "method:tickChunks:()V",
                "method:getChunk:(IILnet/minecraft/class_2806;Z)Lnet/minecraft/class_2791;");
        classFile(classes, "net/minecraft/class_2806", "java/lang/Object", "method:toString:()Ljava/lang/String;");
        return HostClassIndex.ofClassesDirectory(classes);
    }

    private static void classFile(Path root, String internalName, String superName, String... members)
            throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, superName, null);
        for (String member : members) {
            String[] parts = member.split(":", 3);
            if ("field".equals(parts[0])) {
                writer.visitField(Opcodes.ACC_PRIVATE, parts[1], parts[2], null, null).visitEnd();
            } else {
                MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, parts[1], parts[2], null, null);
                method.visitCode();
                method.visitInsn(Opcodes.RETURN);
                method.visitMaxs(0, 1);
                method.visitEnd();
            }
        }
        writer.visitEnd();
        Path file = root.resolve(internalName + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, writer.toByteArray());
    }

    private static String yarnTable() {
        return String.join("\n",
                "tiny\t2\t0\tintermediary\tnamed",
                "c\tnet/minecraft/class_2843\t" + YARN_UPGRADE_DATA,
                "\tf\t[[I\tfield_12955\tcenterIndicesToUpgrade",
                "\tf\tLjava/util/EnumSet;\tfield_12951\tsidesToUpgrade",
                "c\tnet/minecraft/class_2806\t" + YARN_CHUNK_STATUS,
                "\tm\t()Ljava/lang/String;\tmethod_1234\ttoString",
                "");
    }
}
