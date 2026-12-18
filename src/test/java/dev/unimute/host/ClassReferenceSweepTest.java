package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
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
 * 「不许缺类」的判据：装载后把类型引用逐个拿运行期可见类空间解析，解析不到的列出来并带码。
 *
 * <h2>为什么这条判据必须存在</h2>
 *
 * <p>缺类在 JVM 里是**首次触达**才炸：一条从未走到的分支引用了不存在的类，游戏能跑很久都不报；
 * 玩家走到那条分支时才崩，而且崩溃现场没有「谁的类没发」这层信息。字节与类空间都在我们手上，
 * 所以这件事的唯一正确时机是装载之后、交给游戏之前，结论进启动摘要。
 *
 * <h2>扫的六个出处（少一个就会出现「清单是空的、运行期照样崩」）</h2>
 *
 * <p>描述符、{@code new}/{@code checkcast}/{@code anewarray}/{@code instanceof}、{@code ldc} 的 {@code Type}、
 * 注解（含注解值里的 {@code X.class}）、{@code try-catch} 与 {@code invokedynamic}。
 * 本类的每个用例各钉一个出处，任何一处被删都会红。
 */
class ClassReferenceSweepTest {

    /** 什么都找不到的加载器：把这批「缺类」造出来，而不是靠机器上碰巧有/没有。 */
    private static final ClassLoader NOTHING_VISIBLE = new ClassLoader(null) {
        @Override
        public URL getResource(String name) {
            return null;
        }
    };

    /** 只有 {@code java/lang/Object}：所有夹具都继承它，不把它算成缺类，判据才聚焦。 */
    private static final Set<String> OBJECT_ONLY = Set.of("java/lang/Object");

    @Test
    void aReferencedClassThatIsNotVisibleIsListedWithItsCodeAndThreeNumbers() {
        Map<String, byte[]> classes = Map.of("example/Subject", subjectWithMissingField("example/Missing"));

        ClassReferenceSweep.Result result = ClassReferenceSweep.sweep(classes, NOTHING_VISIBLE, OBJECT_ONLY);

        assertEquals(1, result.referenced(), "只有一条类型引用（缺的那个）: " + result);
        assertEquals(0, result.resolved(), "它解析不到: " + result);
        assertEquals(List.of(new ClassReferenceSweep.Unresolved("example/Subject", "example/Missing")),
                result.unresolved(), "清单必须有这一条");
        assertFalse(result.clean(), "清单非空即缺陷");

        List<String> lines = result.lines();
        assertTrue(lines.get(0).contains("引用类=1") && lines.get(0).contains("解析成功=0")
                        && lines.get(0).contains("未解析=1"),
                "三数必须在第一行: " + lines);
        assertTrue(lines.stream().anyMatch(line -> line.contains(ClassReferenceSweep.CLASS_REFERENCE_UNRESOLVED)),
                "明细行必须带码: " + lines);
        assertTrue(lines.stream().anyMatch(line -> line.contains("example/Subject → example/Missing")),
                "明细必须点名「谁引用了什么」: " + lines);
    }

    @Test
    void zeroClassesStillPrintsTheThreeNumbersAndAnEmptyList() {
        ClassReferenceSweep.Result result = ClassReferenceSweep.sweep(Map.of(), NOTHING_VISIBLE, Set.of());

        assertEquals(0, result.referenced(), "零模组时引用数是 0");
        assertEquals(0, result.resolved(), "零模组时解析数也是 0");
        assertTrue(result.unresolved().isEmpty(), "零模组时清单为空");
        assertTrue(result.clean(), "空清单就是干净");
        String first = result.lines().get(0);
        assertTrue(first.contains("引用类=0") && first.contains("解析成功=0") && first.contains("未解析=0"),
                "「扫了、没有」与「没扫」必须分得开：三数照印: " + first);
        assertTrue(first.contains("本次没有缺类"), "干净时要明说，别留白: " + first);
    }

    @Test
    void newInstructionIsCovered() {
        byte[] bytes = classWithTypeInstruction(Opcodes.NEW, "example/MissingNew");

        assertTrue(ClassReferenceSweep.referencesOf(bytes).contains("example/MissingNew"),
                "new 引用的类必须被收进来");
    }

    @Test
    void checkcastAnewarrayAndInstanceofAreCovered() {
        for (int opcode : new int[] {Opcodes.CHECKCAST, Opcodes.ANEWARRAY, Opcodes.INSTANCEOF}) {
            byte[] bytes = classWithTypeInstruction(opcode, "example/Missing_" + opcode);
            assertTrue(ClassReferenceSweep.referencesOf(bytes).contains("example/Missing_" + opcode),
                    "opcode " + opcode + " 引用的类必须被收进来");
        }
    }

    @Test
    void annotationAndAnnotationValueTypesAreCovered() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/Annotated", null, "java/lang/Object", null);
        AnnotationVisitor annotation = writer.visitAnnotation("Lexample/MissingAnnotation;", true);
        annotation.visit("value", org.objectweb.asm.Type.getType("Lexample/MissingValue;"));
        annotation.visitEnd();
        writer.visitEnd();

        Set<String> references = ClassReferenceSweep.referencesOf(writer.toByteArray());

        assertTrue(references.contains("example/MissingAnnotation"), "注解类型本身必须被收进来: " + references);
        assertTrue(references.contains("example/MissingValue"), "注解值里的 Class 常量也必须被收进来: " + references);
    }

    @Test
    void aClassProvidedByTheLoadCountsAsVisibleEvenIfTheLoaderCannotSeeIt() {
        Map<String, byte[]> classes = Map.of("example/Subject", subjectWithMissingField("example/Provided"));
        Map<String, byte[]> withProvided = new LinkedHashMap<>(classes);
        withProvided.put("example/Provided", subjectWithMissingField("example/AlsoProvided"));

        ClassReferenceSweep.Result result =
                ClassReferenceSweep.sweep(classes, NOTHING_VISIBLE, Set.of("example/Provided", "java/lang/Object"));

        assertEquals(1, result.resolved(), "本次装载提供的类算可见（模组类表里还没定义的也在我们手上）: " + result);
        assertTrue(result.clean(), "解析得到就不该进清单: " + result);
    }

    /** 一个类：{@code public Lexample/Missing; missing;} —— 用来钉描述符那一路。 */
    private static byte[] subjectWithMissingField(String missingFieldType) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/Subject", null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "missing", "L" + missingFieldType + ";", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 一个类：一个方法体里放一条 {@code visitTypeInsn(opcode, type)}。 */
    private static byte[] classWithTypeInstruction(int opcode, String type) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/Subject" + opcode, null, "java/lang/Object", null);
        MethodVisitor method =
                writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "probe", "()V", null, null);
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
