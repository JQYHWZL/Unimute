package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code TimeTracker#trackEnd(T,long)} 的「没 start 过就 end」必须走清空并返回，**不许记一笔账**。
 *
 * <p>事故（2026-12-18，195 按上游字节码指出，UNIM-182 实现）：上游分支是
 * <pre>
 *   0: aload_0
 *   1: getfield currentlyTracking
 *   4: ifnull 18          ← **currentlyTracking 为 null 也走清空并返回**
 *   7: aload_0
 *   8: getfield currentlyTracking
 *  11: invokevirtual WeakReference.get
 *  14: aload_1
 *  15: if_acmpeq 24      ← 是同一个对象才记账
 *  18: aload_0 / aconst_null / putfield / return
 *  24: …记账…
 * </pre>
 * 我们把条件写成 {@code currentlyTracking != null && get() != object}，于是「没 start 过就 end」
 * **掉进记账分支**，记下 {@code now - timing}（`timing` 还是 0 或上一个对象的时刻）——不崩，只悄悄记错账。
 *
 * <p><b>判据为什么是字节码结构而不是行为</b>：`TimeTracker` 的两个静态字段声明就是
 * {@code TimeTracker<class_2586>} / {@code TimeTracker<class_1297>}，测试运行期加载这个类会先撞
 * {@code NoClassDefFoundError}（原版类型是 {@code compileOnly}），那时测的是类加载失败。
 * 所以直接读 {@code build/classes/java/main} 的字节码。
 *
 * <p><b>判据怎么分辨对错</b>：两种写法里 {@code IFNULL} 都存在，差别在**它跳到哪**——
 * 正确写法里它跳到「清空并返回」那块，与 {@code IF_ACMPEQ} 的假分支**同一个落点**；
 * 错误写法里它跳到记账那块。所以断言「两个跳转的落点是同一处」。
 */
class TimeTrackerTrackEndBranchTest {

    private static final String OWNER = "net/minecraftforge/server/timings/TimeTracker";

    private static MethodNode method() throws Exception {
        Path file = Path.of("build", "classes", "java", "main", OWNER + ".class");
        assertTrue(Files.exists(file), "找不到编译产物: " + file + "（先跑 compileJava）");
        try (InputStream in = Files.newInputStream(file)) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_FRAMES);
            return node.methods.stream()
                    .filter(m -> m.name.equals("trackEnd"))
                    .filter(m -> m.desc.startsWith("(Ljava/lang/Object;J)"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("没找到 private trackEnd(Object,long)"));
        }
    }

    @Test
    void nullCurrentlyTrackingMustJumpToTheClearingPath() throws Exception {
        MethodNode method = method();

        FieldInsnNode fieldRead = null;
        JumpInsnNode nullCheck = null;
        JumpInsnNode sameObjectCheck = null;
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD
                    && f.name.equals("currentlyTracking")) {
                AbstractInsnNode next = insn.getNext();
                if (nullCheck == null && next instanceof JumpInsnNode j && j.getOpcode() == Opcodes.IFNULL) {
                    fieldRead = f;
                    nullCheck = j;
                }
            }
            if (nullCheck != null && insn instanceof JumpInsnNode j && j.getOpcode() == Opcodes.IF_ACMPEQ) {
                sameObjectCheck = j;
                break;
            }
        }

        assertNotNull(fieldRead, "trackEnd 里应当先读 currentlyTracking 再判空");
        assertNotNull(nullCheck, "currentlyTracking 的判空必须是 IFNULL（上游就是 ifnull）");
        assertNotNull(sameObjectCheck, "判空之后应当有 IF_ACMPEQ（比较 WeakReference.get() 与入参）");

        // 正确写法：IFNULL 跳到「清空并返回」那块 = IF_ACMPEQ 的假分支落点（紧随其后的指令）。
        AbstractInsnNode clearingPath = sameObjectCheck.getNext();
        assertEquals(clearingPath, nullCheck.label,
                "currentlyTracking 为 null 时必须跳到清空并返回那块（与 IF_ACMPEQ 的假分支同一落点）；"
                        + "跳到记账那块就会给「没 start 过就 end」记一笔伪造耗时");
    }
}
