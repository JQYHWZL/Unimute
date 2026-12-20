package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.TypeAssignability;
import dev.unimute.inject.injectAt.HandlerMethod;
import dev.unimute.inject.injectAt.TransformRejectionCode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 垫片缺席时的两条路：**接口不写进 {@code interfaces} 表、引用也不许生成**，只留一行带码事实。
 *
 * <p>真机事故（{@code Registries.<clinit>} → {@code NoClassDefFoundError: class_3611}，证据行
 * {@code shim-vs-mod … IForgeFluid family=MOD_FIRST winner=shim shim.bytes=absent}）：判据问的是
 * 「视野里有没有这个类型」，而它有一条索引兜底——桩里有条目、我们却拿不出字节。于是接口被写进了原版类，
 * 收窄转换也补了 {@code CHECKCAST}，链接期一起炸在原版类的静态初始化里。
 *
 * <p>两条用例各自只动一格：缺席 → 字节不动 + 一行码；在场 → 行为与以前一样。
 */
class InterfaceShimAbsentTest {

    private static final String HOST = "bench/IfShimHost";
    private static final String ABSENT = "net/minecraftforge/common/extensions/bench/IForgeAbsent";
    private static final String PRESENT = "net/minecraftforge/common/extensions/bench/IForgePresent";

    @Test
    void anAbsentInterfaceShimIsNotWrittenAndLeavesOneCodedFact() {
        InterfaceInjection.install(Map.of(HOST, new InterfaceInjection.Row(List.of(ABSENT), null)));
        byte[] original = host();

        byte[] after = InterfaceInjection.apply(HOST, original, name -> true, name -> false, false);

        assertEquals(List.of(), List.of(new ClassReader(after).getInterfaces()),
                "垫片字节不存在时不许把接口写进 interfaces 表：那条引用会在链接期解析不到");
        assertFalse(containsType(after, ABSENT), "输出字节里不许出现对这个缺席类型的任何引用");
    }

    @Test
    void theCodedFactNamesTheClassTheInterfaceAndTheReason() {
        InterfaceInjection.install(Map.of(HOST, new InterfaceInjection.Row(List.of(ABSENT), null)));
        java.io.ByteArrayOutputStream captured = new java.io.ByteArrayOutputStream();
        java.io.PrintStream original = System.out;
        try {
            System.setOut(new java.io.PrintStream(captured, true, java.nio.charset.StandardCharsets.UTF_8));
            InterfaceInjection.apply(HOST, host(), name -> true, name -> false, false);
        } finally {
            System.setOut(original);
        }
        String out = captured.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(out.contains("interface-injection gap class=" + HOST), "事实行要点名是哪个类: " + out);
        assertTrue(out.contains("interface=" + ABSENT), "事实行要点名是哪个接口: " + out);
        assertTrue(out.contains("reason=interface-shim-absent"), "事实行要给出原因码: " + out);
    }

    @Test
    void aPresentInterfaceShimKeepsTheOldBehaviour() {
        InterfaceInjection.install(Map.of(HOST, new InterfaceInjection.Row(List.of(PRESENT), null)));

        byte[] after = InterfaceInjection.apply(HOST, host(), name -> true, name -> true, false);

        assertEquals(List.of(PRESENT), List.of(new ClassReader(after).getInterfaces()),
                "垫片在场时行为不变：接口照挂");
    }

    /**
     * 引用那一侧：类型层级最近的一档问「能不能取到字节」，取不到答 {@code UNKNOWN}。
     *
     * <p>答 YES 的后果是给收窄转换补 {@code CHECKCAST IForgeFluidState}——那是一条写进原版方法的引用，
     * 而模组看不见它，栈上也看不出是我们补的。
     */
    @Test
    void narrowingToATypeWeCannotSupplyIsRefusedInsteadOfCast() {
        TypeAssignability index = (from, to) -> TypeAssignability.Answer.YES;
        TypeAssignability gated = HostTypeAssignability.requiringSuppliable(index, name -> false);

        assertEquals(TypeAssignability.Answer.UNKNOWN,
                gated.assignable("java/lang/Object", ABSENT), "取不到字节的类型不许答 YES");

        HandlerMethod handler = new HandlerMethod(HOST, "handle", "(Ljava/lang/Object;)Ljava/lang/Object;",
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, false, java.util.Set.of(), true);
        HandlerMethod.ReturnCoercion coercion = handler.returnCoercion(
                Type.getObjectType(ABSENT), gated, TransformRejectionCode.ARG_HANDLER_DESCRIPTOR_MISMATCH);

        // 这一档不给转换：没有 CHECKCAST，也就不存在对缺席类型的引用。
        // （放行还是拒绝由注入层按「我方债」那一档决定；这里钉的是**字节里不许多出那条引用**。）
        assertTrue(coercion.conversion().isEmpty(),
                "取不到字节的类型不许生成 CHECKCAST，实际转换 " + coercion.conversion().describe());
        assertFalse(coercion.conversion().describe().contains(ABSENT),
                "转换里不许出现缺席类型的名字");
    }

    @Test
    void narrowingToATypeWeCanSupplyStillWorks() {
        TypeAssignability gated = HostTypeAssignability.requiringSuppliable(
                (from, to) -> TypeAssignability.Answer.YES, name -> true);

        HandlerMethod handler = new HandlerMethod(HOST, "handle", "(Ljava/lang/Object;)Ljava/lang/Object;",
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, false, java.util.Set.of(), true);
        HandlerMethod.ReturnCoercion coercion = handler.returnCoercion(
                Type.getObjectType(PRESENT), gated, TransformRejectionCode.ARG_HANDLER_DESCRIPTOR_MISMATCH);

        assertTrue(coercion.accepted(), "垫片在场时收窄照旧放行（行为不变）");
        assertFalse(coercion.conversion().isEmpty(), "在场时照旧补 CHECKCAST（行为不变）");
    }

    private static byte[] host() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, HOST, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 字节里有没有出现这个内部名（常量池里任何一处：类引用、描述符、字符串）。 */
    private static boolean containsType(byte[] bytes, String internalName) {
        return new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).contains(internalName);
    }
}
