package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 补丁成员并入宿主索引的判据用例：补丁成员查得到、原版成员不受影响、重复引用只有一份。
 */
class PatchedMembersIndexLookupTest {

    private static final String ITEM = "net/minecraft/class_1792";
    private static final String ITEM_MOJMAP = "net/minecraft/world/item/Item";

    private static byte[] classBytes(String internalName, String field, String method) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        if (field != null) {
            FieldVisitor fieldVisitor = writer.visitField(Opcodes.ACC_PUBLIC, field, "I", null, null);
            fieldVisitor.visitEnd();
        }
        if (method != null) {
            MethodVisitor methodVisitor =
                    writer.visitMethod(Opcodes.ACC_PUBLIC, method, "()V", null, null);
            methodVisitor.visitCode();
            methodVisitor.visitInsn(Opcodes.RETURN);
            methodVisitor.visitMaxs(0, 1);
            methodVisitor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path sampleJar(Path directory, String className, String field, String method) throws IOException {
        Path jar = directory.resolve("host.jar");
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream zip = new JarOutputStream(out)) {
            zip.putNextEntry(new JarEntry(className + ".class"));
            zip.write(classBytes(className, field, method));
            zip.closeEntry();
        }
        return jar;
    }

    @Test
    void patchedMemberIsFoundInTheMergedHostIndex(@TempDir Path directory) throws IOException {
        Path jar = sampleJar(directory, ITEM, "field_1", "method_1");
        HostClassIndex index = HostClassIndex.ofJar(jar).withPatchedMembers(PatchedMemberTable.bundledRows());
        HostClassIndex.ClassFacts facts = index.facts(ITEM).orElseThrow();
        assertTrue(facts.fields().contains("renderProperties:Ljava/lang/Object;"),
                "补丁成员 renderProperties 应已在宿主类表里，实际字段表=" + facts.fields());
        assertEquals(
                2,
                facts.fieldAccess().get("renderProperties:Ljava/lang/Object;"),
                "补丁成员的访问位应来自补丁后字节（private=2）");
        assertTrue(
                facts.methods().contains("getRenderPropertiesInternal()Ljava/lang/Object;"),
                "补丁方法应能从索引查到，实际方法表=" + facts.methods());
    }

    @Test
    void vanillaMembersAreUnaffectedByThePatchMerge(@TempDir Path directory) throws IOException {
        Path jar = sampleJar(directory, ITEM, "field_1", "method_1");
        HostClassIndex before = HostClassIndex.ofJar(jar);
        HostClassIndex.ClassFacts original = before.facts(ITEM).orElseThrow();
        HostClassIndex after = before.withPatchedMembers(PatchedMemberTable.bundledRows());
        HostClassIndex.ClassFacts merged = after.facts(ITEM).orElseThrow();
        assertTrue(merged.fields().contains("field_1:I"), "原版字段必须保留");
        assertTrue(merged.methods().contains("method_1()V"), "原版方法必须保留");
        assertEquals(original.superClassName(), merged.superClassName());
        assertEquals(original.classAccess(), merged.classAccess());
        long expectedFields = PatchedMemberTable.bundledRows().stream()
                .filter(row -> row.owner().equals(ITEM) && !row.isMethod())
                .map(row -> row.name() + row.descriptor())
                .distinct()
                .count();
        long expectedMethods = PatchedMemberTable.bundledRows().stream()
                .filter(row -> row.owner().equals(ITEM) && row.isMethod())
                .map(row -> row.name() + row.descriptor())
                .distinct()
                .count();
        assertEquals(original.fields().size() + expectedFields, merged.fields().size(),
                "字段只应新增补丁成员，原版成员条数不变");
        assertEquals(original.methods().size() + expectedMethods, merged.methods().size(),
                "方法只应新增补丁成员，原版成员条数不变");
    }

    @Test
    void theSamePatchMemberRepeatedStillAppearsOnlyOnce(@TempDir Path directory) throws IOException {
        Path jar = sampleJar(directory, ITEM, "field_1", "method_1");
        List<PatchedMemberTable.Row> rows = new ArrayList<>(PatchedMemberTable.bundledRows());
        PatchedMemberTable.Row renderProperties = rows.stream()
                .filter(row -> row.owner().equals(ITEM) && row.name().equals("renderProperties"))
                .findFirst()
                .orElseThrow();
        List<PatchedMemberTable.Row> repeated = new ArrayList<>();
        repeated.add(renderProperties);
        repeated.add(renderProperties);
        HostClassIndex once = HostClassIndex.ofJar(jar).withPatchedMembers(repeated);
        HostClassIndex twice = HostClassIndex.ofJar(jar).withPatchedMembers(repeated).withPatchedMembers(repeated);
        for (HostClassIndex index : List.of(once, twice)) {
            long count = index.facts(ITEM).orElseThrow().fields().stream()
                    .filter(field -> field.startsWith("renderProperties:"))
                    .count();
            assertEquals(1, count, "同一条补丁被多处引用时只能有一份");
        }
        assertEquals(once.facts(ITEM), twice.facts(ITEM), "重复合并必须是幂等的");
    }

    @Test
    void indexJarBuilderAppliesThePatchTableAndRecordsTheSource(@TempDir Path directory) throws IOException {
        Path jar = sampleJar(directory, ITEM, "field_1", "method_1");
        Path tiny = directory.resolve("identity.tiny");
        // 映射表要求至少一条类行（否则 fromTinyV2 直接拒）：给 ITEM 一条自映射。
        Files.writeString(tiny, "tiny\t2\t0\tofficial\tintermediary\n"
                + "c\tnet/minecraft/class_1792\tnet/minecraft/class_1792\n", StandardCharsets.UTF_8);
        HostNameMappings naming = HostNameMappings.fromTinyV2("intermediary", tiny);
        HostIndexJarBuilder.Projection projection =
                HostIndexJarBuilder.project(jar, directory.resolve("index.jar"), naming);
        HostClassIndex index = HostClassIndex.ofJar(projection.jar());
        assertTrue(index.facts(ITEM).orElseThrow().fields().contains("renderProperties:Ljava/lang/Object;"),
                "索引 jar 产物里应带上补丁成员");
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(projection.jar().toFile())) {
            assertNotNull(zip.getEntry(HostIndexJarBuilder.PATCHED_MEMBERS_ENTRY),
                    "产物应带补丁成员来源台账（名字 + 来源补丁）");
        }
    }

    @Test
    void tamperedPatchTableIsRefusedWithTheProvenanceCode(@TempDir Path directory) throws IOException {
        Path tsv = directory.resolve("patched.tsv");
        Path sidecar = directory.resolve("patched.properties");
        Files.writeString(tsv, "tampered\n", StandardCharsets.UTF_8);
        Files.writeString(sidecar, "table.sha256=deadbeef\n", StandardCharsets.UTF_8);
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> PatchedMemberTable.read(tsv));
        assertTrue(refused.getMessage().contains("PATCH_PROVENANCE_MISMATCH"),
                "哈希不符时必须带码拒绝，实际=" + refused.getMessage());
    }

    @Test
    void mojmapOwnerSpellingIsMatchedToo(@TempDir Path directory) throws IOException {
        HostClassIndex base = HostClassIndex.ofJar(sampleJar(directory, ITEM_MOJMAP, "field_1", "method_1"));
        HostClassIndex merged = base.withPatchedMembers(PatchedMemberTable.bundledRows());
        HostClassIndex.ClassFacts facts = merged.facts(ITEM_MOJMAP).orElseThrow();
        assertTrue(facts.fields().contains("renderProperties:Ljava/lang/Object;"),
                "mojmap 命名空间的索引也要吃到补丁成员");
        assertFalse(facts.fields().isEmpty());
    }
}
