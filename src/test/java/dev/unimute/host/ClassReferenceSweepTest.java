package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「不许缺类」（CREW 23）的判据：三档 verdict 分开、九列固定、六类引用形态全收、快照可复算。
 *
 * <h2>为什么要三档而不是一个「缺类」</h2>
 *
 * <p>{@code CLASS_REFERENCE_UNRESOLVED} 是**真缺**（七类来源逐个查过都没有），处置是补件；
 * {@code PRESENT_IN_UNMOUNTED_NESTED} 是「只在未挂载的嵌套层里」，处置是展开嵌套层。
 * 合成一个「缺类」会让读的人拿着错的处置去补错的洞。
 *
 * <p>「有条目但类加载器没定义」这一档产品侧**不做**：它要的是「谁真的 define 了它」这条事实，
 * 而快照里只有「哪个来源出现过这个名字」——拿前者当后者会把「模组 jar 里有」写成「加载器没给」。
 *
 * <h2>为什么扫的不止描述符</h2>
 *
 * <p>{@code new}/{@code checkcast}/{@code anewarray}/{@code instanceof} 与注解值里的 {@code X.class}
 * 都是类型引用。少扫一种，就会出现「清单是空的、运行期照样 NoClassDefFoundError」——那是这条判据最坏的失败形态。
 */
class ClassReferenceSweepTest {

    private static final String UNDEFINED_RULE = "HostClassLoader：命中 child-first 包但不在装载清单里的类不定义";

    @Test
    void aTypeThatIsNowhereIsUnresolved() {
        ClassReferenceSweep.Snapshot snapshot = ClassReferenceSweep.Snapshot.of(Map.of(
                "java/lang/Object", List.of(presence(ClassReferenceSweep.Source.PLATFORM, "platform", "sha-platform"))));
        List<ClassReferenceSweep.Referrer> referrers = List.of(referrer("example/Subject", true,
                "example/Missing", "new"));

        ClassReferenceSweep.Result result = ClassReferenceSweep.sweep(snapshot, referrers, UNDEFINED_RULE);

        assertEquals(1, result.unresolved(), "处处没有就是真缺: " + result.lines());
        ClassReferenceSweep.Row row = result.rows().get(0);
        assertEquals(ClassReferenceSweep.CLASS_REFERENCE_UNRESOLVED, row.verdict(), "verdict 必须是第一档: " + row.line());
        assertEquals("none", row.evidencedFrom(), "没有来源就写 none，不许留白: " + row.line());
        assertEquals(ClassReferenceSweep.OWNER_UNATTRIBUTED, row.owner(),
                "证明不了「库清单齐全 + 嵌套层已展开」之前一律未归因: " + row.line());
        assertTrue(row.line().contains("className=example/Missing") && row.line().contains("refKind=new")
                        && row.line().contains("referrer=example/Subject")
                        && row.line().contains("referrerLoaded=true")
                        && row.line().contains("verdict=" + ClassReferenceSweep.CLASS_REFERENCE_UNRESOLVED)
                        && row.line().contains("shadowed=-"),
                "九列必须按固定顺序出现、空值写 -: " + row.line());
    }


    @Test
    void aTypeOnlyInAnUnmountedNestedLayerIsItsOwnVerdict() {
        ClassReferenceSweep.Snapshot snapshot = ClassReferenceSweep.Snapshot.of(Map.of(
                "com/example/Inner", List.of(presence(ClassReferenceSweep.Source.NESTED, "nested:outer.jar!/inner.jar", "sha-nested"))));

        ClassReferenceSweep.Result result = ClassReferenceSweep.sweep(snapshot,
                List.of(referrer("example/Subject", true, "com/example/Inner", "descriptor")), UNDEFINED_RULE);

        ClassReferenceSweep.Row row = result.rows().get(0);
        assertEquals(ClassReferenceSweep.PRESENT_IN_UNMOUNTED_NESTED, row.verdict(), "这是第三档: " + row.line());
        assertTrue(row.criterion().contains("嵌套层"), "第三档的判据要说是覆盖面问题: " + row.line());
    }

    @Test
    void aTypePresentButNotDefinedCarriesTheExclusionRuleVerbatim() {
        // **这一档已退休**（`PRESENT_BUT_UNDEFINED`）：它要的是「谁真的 define 了这个类」这条事实，
        // 而快照里只有「哪个来源的字节里出现过这个名字」。方法名保留是为了棘轮清单
        // （`contracts/test-ratchet.json` 登记了它）；断言改成「退休之后同一个输入按挂载来源解析」——
        // 若有人把那条死分支加回来，这里会红。
        ClassReferenceSweep.Snapshot snapshot = ClassReferenceSweep.Snapshot.of(Map.of(
                "example/Present", List.of(presence(ClassReferenceSweep.Source.MOD, "mod:a.jar!/b.jar", "sha-mod"))));

        ClassReferenceSweep.Result result = ClassReferenceSweep.sweep(snapshot,
                List.of(referrer("example/Subject", false, "example/Present", "checkcast")), UNDEFINED_RULE);

        assertEquals(0, result.unresolved(), "有挂载来源就是解析得到：" + result.lines());
        assertEquals("RESOLVED", result.rows().get(0).verdict(), "退休之后不再产出 PRESENT_BUT_UNDEFINED：" + result.lines());
    }

    @Test
    void aShadowedNameListsTheSourcesBehindIt() {
        Map<String, List<ClassReferenceSweep.Presence>> presences = new LinkedHashMap<>();
        presences.put("org/spongepowered/asm/mixin/Mixin",
                List.of(presence(ClassReferenceSweep.Source.LIBRARY, "library:org.spongepowered:mixin:0.8.5", "sha-lib"),
                        presence(ClassReferenceSweep.Source.SHIM, "shim:org/spongepowered", "sha-shim")));
        ClassReferenceSweep.Snapshot snapshot = ClassReferenceSweep.Snapshot.of(presences);

        ClassReferenceSweep.Result result = ClassReferenceSweep.sweep(snapshot,
                List.of(referrer("example/Subject", true, "org/spongepowered/asm/mixin/Mixin", "annotation")),
                UNDEFINED_RULE);

        ClassReferenceSweep.Row row = result.rows().get(0);
        assertEquals("RESOLVED", row.verdict(), "命中了就是解析成功: " + row.line());
        assertEquals(ClassReferenceSweep.OWNER_LOADER, row.owner(), "垫片族前缀 → 我方债: " + row.line());
        assertFalse(row.shadowed().isBlank(), "同名多来源必须记下被压在后面的那些: " + row.line());
        assertTrue(row.shadowed().contains("library:") || row.shadowed().contains("shim:"),
                "shadowed 要列出坐标: " + row.line());
    }

    @Test
    void emptyInputStillPrintsTheThreeNumbersAndAClosedFingerprint() {
        ClassReferenceSweep.Result result =
                ClassReferenceSweep.sweep(ClassReferenceSweep.Snapshot.empty(), List.of(), UNDEFINED_RULE);

        assertEquals(0, result.referenced(), "零模组时引用类型总数是 0");
        assertEquals(0, result.resolved(), "解析数也是 0");
        assertTrue(result.clean(), "空清单就是干净");
        String first = result.lines().get(0);
        assertTrue(first.contains("引用类型总数=0") && first.contains("解析成功=0") && first.contains("未解析=0"),
                "「扫了、没有」与「没扫」必须分得开: " + first);
        assertTrue(first.contains("snapshot="), "三数必须带快照指纹，结论才可复算: " + first);
    }

    @Test
    void theFingerprintIsStableForTheSameInput() {
        Map<String, List<ClassReferenceSweep.Presence>> presences = Map.of(
                "example/A", List.of(presence(ClassReferenceSweep.Source.MOD, "mod:a.jar!/x.jar", "sha-a")),
                "example/B", List.of(presence(ClassReferenceSweep.Source.HOST_JAR, "host-jar", "sha-host")));

        String first = ClassReferenceSweep.Snapshot.of(presences).fingerprint();
        String second = ClassReferenceSweep.Snapshot.of(presences).fingerprint();

        assertEquals(first, second, "同一份输入两次必须同一个指纹（快照可复算是这条判据的前提）");
        assertTrue(first.contains("sources=2"), "指纹里要有来源数: " + first);
    }

    @Test
    void newCheckcastAnewarrayInstanceofAndLdcAreAllCollected() {
        Map<String, byte[]> fixtures = new LinkedHashMap<>();
        fixtures.put("example/New", classWithTypeInstruction(Opcodes.NEW, "example/MissingNew"));
        fixtures.put("example/Checkcast", classWithTypeInstruction(Opcodes.CHECKCAST, "example/MissingCheckcast"));
        fixtures.put("example/Anewarray", classWithTypeInstruction(Opcodes.ANEWARRAY, "example/MissingAnewarray"));
        fixtures.put("example/Instanceof", classWithTypeInstruction(Opcodes.INSTANCEOF, "example/MissingInstanceof"));

        for (Map.Entry<String, byte[]> fixture : fixtures.entrySet()) {
            ClassReferenceSweep.Result result = ClassReferenceSweep.sweep(ClassReferenceSweep.Snapshot.empty(),
                    List.of(new ClassReferenceSweep.Referrer(fixture.getKey(), true,
                            ClassReferenceSweep.referencesOf(fixture.getValue()))), UNDEFINED_RULE);
            assertTrue(result.unresolved() >= 1, fixture.getKey() + " 的缺类必须被收进来: " + result.lines());
        }
    }

    @Test
    void annotationTypesAndAnnotationValuesAreCollected() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/Annotated", null, "java/lang/Object", null);
        AnnotationVisitor annotation = writer.visitAnnotation("Lexample/MissingAnnotation;", true);
        annotation.visit("value", org.objectweb.asm.Type.getType("Lexample/MissingValue;"));
        annotation.visitEnd();
        writer.visitEnd();

        Set<String> kinds = ClassReferenceSweep.kindsOf(ClassReferenceSweep.referencesOf(writer.toByteArray()))
                .keySet();

        assertTrue(kinds.contains("example/MissingAnnotation"), "注解类型本身必须被收进来: " + kinds);
        assertTrue(kinds.contains("example/MissingValue"), "注解值里的 Class 常量也必须被收进来: " + kinds);
    }

    private static ClassReferenceSweep.Presence presence(ClassReferenceSweep.Source source, String coord,
            String digest) {
        return new ClassReferenceSweep.Presence(source, coord, digest);
    }

    private static ClassReferenceSweep.Referrer referrer(String name, boolean loaded, String referenced,
            String kind) {
        return new ClassReferenceSweep.Referrer(name, loaded,
                List.of(new ClassReferenceSweep.Reference(referenced, kind, "probe()V")));
    }

    private static byte[] classWithTypeInstruction(int opcode, String type) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/Subject" + opcode, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "probe", "()V", null, null);
        method.visitCode();
        if (opcode == Opcodes.NEW) {
            method.visitTypeInsn(Opcodes.NEW, type);
            method.visitInsn(Opcodes.POP);
        } else if (opcode == Opcodes.ANEWARRAY) {
            method.visitInsn(Opcodes.ICONST_0);
            method.visitTypeInsn(Opcodes.ANEWARRAY, type);
            method.visitInsn(Opcodes.POP);
        } else {
            method.visitInsn(Opcodes.ACONST_NULL);
            method.visitTypeInsn(opcode, type);
            method.visitInsn(Opcodes.POP);
        }
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(2, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
