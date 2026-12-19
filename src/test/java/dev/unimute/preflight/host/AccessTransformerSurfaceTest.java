package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.Refusals;
import dev.unimute.inject.at.AccessTransformerParser;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 承载面的判据：**每一条 AT 行落在哪一格、拒绝时带哪个码**。
 *
 * <p>这一栏最容易出的错不是判错，而是「只验了该拒的那一侧」——那样误杀面（正常模组被我们判成
 * 打不到目标）从来没被执行过。所以分布写死：能承载的形状**三种各一条**（类级、字段、带描述符的方法），
 * 该拒的三种各一条（只在补丁后、表里没行、语法不成形），外加「表字节不是清单那份」的带码拒绝。
 *
 * <p>全部输入都是本用例自己造的（@TempDir 里的一份 tiny + 两个 jar），不读真实缓存、不写家目录：
 * 判据要能回答「这条为什么被拒」，而回答的前提是每一份输入的字节都是已知的。
 */
class AccessTransformerSurfaceTest {

    private static final String STACK = "net/minecraft/world/item/ItemStack";

    private static final String LEVEL = "net/minecraft/world/level/Level";

    /** 两命名空间的 tiny v2：mojmap → intermediary。成员行按上游规范，描述符写第一列命名空间的拼写。 */
    private static final String TABLE = """
            tiny\t2\t0\tmojmap\tintermediary
            c\tnet/minecraft/world/item/ItemStack\tnet/minecraft/class_1799
            \tf\tI\tcount\tfield_8033
            \tm\t()I\tgetCount\tmethod_7947
            \tm\t()V\tpatchedOnly\tmethod_99999
            c\tnet/minecraft/world/level/Level\tnet/minecraft/class_1937
            """;

    @TempDir
    Path directory;

    private Path table;

    private Path client;

    private Path patched;

    private Path out;

    @BeforeEach
    void setUp() throws IOException {
        table = write("fixture-mojmap-intermediary.tiny", TABLE);
        client = jar("client.jar", Map.of(
                STACK, List.of(new Member("count", "I", Opcodes.ACC_PRIVATE),
                        new Member("getCount", "()I", Opcodes.ACC_PUBLIC)),
                LEVEL, List.of()));
        patched = jar("patched.jar", Map.of(
                STACK, List.of(new Member("count", "I", Opcodes.ACC_PRIVATE),
                        new Member("getCount", "()I", Opcodes.ACC_PUBLIC),
                        new Member("patchedOnly", "()V", Opcodes.ACC_PUBLIC)),
                LEVEL, List.of()));
        out = Files.createDirectories(directory.resolve("out"));
    }

    @Test
    void theThreeShapesVanillaBytesCanCarryAreAllCarried() throws IOException {
        Path cfg = write("carry.cfg", """
                # 类级
                public net.minecraft.world.level.Level
                # 字段
                public net.minecraft.world.item.ItemStack count
                # 带描述符的方法
                public net.minecraft.world.item.ItemStack getCount()I
                """);

        AccessTransformerSurfaceMain.Surface surface = AccessTransformerSurfaceMain.surface(options(cfg));

        Map<String, AccessTransformerSurfaceMain.Row> rows = bySubject(surface);
        assertEquals("CARRIED", rows.get(LEVEL).verdict(), "类级规则：" + rows.get(LEVEL));
        assertEquals("CARRIED", rows.get(STACK + "#count").verdict(), "字段规则：" + rows.get(STACK + "#count"));
        assertEquals("CARRIED", rows.get(STACK + "#getCount()I").verdict(),
                "方法规则：" + rows.get(STACK + "#getCount()I"));
        assertEquals(0, notCarried(surface, cfg.getFileName().toString()),
                "三种正常的写法一条都不许被判成打不到：" + surface.rows());
        assertEquals("net/minecraft/class_1799#field_8033", rows.get(STACK + "#count").intermediary(),
                "承载的行要带出投影后的 intermediary 坐标，否则读的人无法复核");
    }

    @Test
    void aTargetThatOnlyThePatchedClientHasIsNotCarriedAndSaysWhy() throws IOException {
        Path cfg = write("patched-only.cfg", "public net.minecraft.world.item.ItemStack patchedOnly()V\n");

        AccessTransformerSurfaceMain.Surface surface = AccessTransformerSurfaceMain.surface(options(cfg));

        AccessTransformerSurfaceMain.Row row = bySubject(surface).get(STACK + "#patchedOnly()V");
        assertEquals("NOT_CARRIED", row.verdict(), row.toString());
        assertEquals(CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code(), row.code(), row.toString());
        assertEquals("PATCHED_ONLY_MEMBER", row.nature(),
                "只存在于补丁后字节里的目标必须与「表里没行」分开记，两者修法不同：" + row);
        assertTrue(rowsOfKind(surface, "PATCHED_MEMBER").stream()
                        .anyMatch(candidate -> candidate.subject().equals(STACK + "#patchedOnly()V")),
                "补丁面也要有这一行：报表要能回答「这条 AT 为什么打不到」，而不是只回答「有一条拒了」："
                        + surface.rows());
    }

    @Test
    void aMemberTheTableHasNoRowForIsOurDebtAndUsesTheUnresolvedCode() throws IOException {
        Path cfg = write("table-gap.cfg", "public net.minecraft.world.item.ItemStack notInTable()V\n");

        AccessTransformerSurfaceMain.Surface surface = AccessTransformerSurfaceMain.surface(options(cfg));

        AccessTransformerSurfaceMain.Row row = bySubject(surface).get(STACK + "#notInTable()V");
        assertEquals("NOT_CARRIED", row.verdict(), row.toString());
        assertEquals(CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code(), row.code(),
                "「我们的表缺这一行」与「字节里没有」是两个码：前者是我们的债，不许记到模组头上：" + row);
        assertEquals("TABLE_GAP", row.nature(), row.toString());
    }

    @Test
    void aMalformedLineKeepsItsOwnRowItsOwnCodeAndItsRawText() throws IOException {
        Path cfg = write("malformed.cfg", "public net.minecraft.world.item.ItemStack count I extra\n");

        AccessTransformerSurfaceMain.Surface surface = AccessTransformerSurfaceMain.surface(options(cfg));

        List<AccessTransformerSurfaceMain.Row> defects = rowsOfKind(surface, "AT_DEFECT");
        assertEquals(1, defects.size(), "坏行要单独成行，不许把整份文件一起判掉：" + surface.rows());
        assertEquals(AccessTransformerParser.Defect.CODE, defects.get(0).code(), defects.get(0).toString());
        assertEquals("MALFORMED", defects.get(0).nature(), defects.get(0).toString());
        assertTrue(defects.get(0).written().contains("count I extra"),
                "拒绝行必须贴原文，读的人才知道是哪一行：" + defects.get(0));
    }

    @Test
    void aTableWhoseBytesAreNotTheDeclaredOneIsRefusedWithItsCode() throws IOException {
        // 名字借清单登记过的那份，字节不是它：这正是「有人换过表」的形态。拿它当基准，缺口会全记到模组头上。
        Path impostor = write("mojmap-intermediary-a577a487.tiny", TABLE);
        Path cfg = write("carry.cfg", "public net.minecraft.world.level.Level\n");

        Map<String, List<String>> options = new TreeMap<>(options(cfg));
        options.put("table", List.of(impostor.toString()));

        AccessTransformerSurfaceMain.Refused refused = assertThrows(
                AccessTransformerSurfaceMain.Refused.class,
                () -> AccessTransformerSurfaceMain.surface(options));
        assertEquals(Refusals.MAPPING_TABLE_SHA_MISMATCH, refused.code(),
                "表字节与清单不符要带这个码拒绝，而不是照着算出一张表：" + refused.getMessage());
    }

    @Test
    void theSameInputsProduceTheSameTableBytesTwice() throws IOException {
        Path cfg = write("carry.cfg", """
                public net.minecraft.world.level.Level
                public net.minecraft.world.item.ItemStack count
                public net.minecraft.world.item.ItemStack getCount()I
                """);

        AccessTransformerSurfaceMain.surface(options(cfg));
        String first = onlyTable(out);

        Path second = Files.createDirectories(directory.resolve("out2"));
        Map<String, List<String>> options = new TreeMap<>(options(cfg));
        options.put("out", List.of(second.toString()));
        AccessTransformerSurfaceMain.surface(options);
        String again = onlyTable(second);

        assertEquals(first, again, "同一份输入两次产出必须逐字节相同（文件名就是内容哈希）");
    }

    // ── 夹具 ────────────────────────────────────────────────────────────────────────────

    private record Member(String name, String descriptor, int access) {}

    private Map<String, List<String>> options(Path cfg) {
        Map<String, List<String>> options = new TreeMap<>();
        options.put("version", List.of("1.21.1"));
        options.put("client", List.of(client.toString()));
        options.put("patched", List.of(patched.toString()));
        options.put("table", List.of(table.toString()));
        options.put("at", List.of(cfg.toString()));
        options.put("out", List.of(out.toString()));
        return options;
    }

    private Path write(String name, String text) throws IOException {
        return Files.writeString(directory.resolve(name), text, StandardCharsets.UTF_8);
    }

    private Path jar(String name, Map<String, List<Member>> classes) throws IOException {
        Path jar = directory.resolve(name);
        try (OutputStream stream = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(stream)) {
            for (Map.Entry<String, List<Member>> entry : classes.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey() + ".class"));
                zip.write(classBytes(entry.getKey(), entry.getValue()));
                zip.closeEntry();
            }
        }
        return jar;
    }

    private static byte[] classBytes(String name, List<Member> members) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        for (Member member : members) {
            if (member.descriptor().startsWith("(")) {
                MethodVisitor method = writer.visitMethod(member.access(), member.name(), member.descriptor(), null, null);
                method.visitCode();
                method.visitInsn(member.descriptor().endsWith(")V") ? Opcodes.RETURN : Opcodes.ICONST_0);
                if (!member.descriptor().endsWith(")V")) {
                    method.visitInsn(Opcodes.IRETURN);
                }
                method.visitMaxs(0, 0);
                method.visitEnd();
            } else {
                writer.visitField(member.access(), member.name(), member.descriptor(), null, null).visitEnd();
            }
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Map<String, AccessTransformerSurfaceMain.Row> bySubject(AccessTransformerSurfaceMain.Surface surface) {
        Map<String, AccessTransformerSurfaceMain.Row> rows = new TreeMap<>();
        for (AccessTransformerSurfaceMain.Row row : surface.rows()) {
            if (row.kind().startsWith("AT_") && !row.kind().equals("AT_DEFECT")) {
                rows.put(row.subject(), row);
            }
        }
        return rows;
    }

    private static List<AccessTransformerSurfaceMain.Row> rowsOfKind(
            AccessTransformerSurfaceMain.Surface surface, String kind) {
        return surface.rows().stream().filter(row -> row.kind().equals(kind)).toList();
    }

    private static long notCarried(AccessTransformerSurfaceMain.Surface surface, String origin) {
        return surface.rows().stream()
                .filter(row -> row.kind().startsWith("AT_") && row.origin().equals(origin))
                .filter(row -> row.verdict().equals("NOT_CARRIED"))
                .count();
    }

    private static String onlyTable(Path directory) throws IOException {
        try (var files = Files.list(directory)) {
            List<Path> tables = files.filter(path -> path.toString().endsWith(".tsv")).toList();
            assertEquals(1, tables.size(), "一次产出只该有一张表：" + tables);
            return tables.get(0).getFileName().toString();
        }
    }
}
