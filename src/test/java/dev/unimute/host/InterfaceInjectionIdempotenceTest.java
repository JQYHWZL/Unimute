package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.HostCodes;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 接口注入的三件事：真的长上去了、重复注入是幂等的、目标不存在要留痕而不是崩。
 *
 * <p>为什么「幂等」非钉不可：装配期现在会把表里的类**提前**改一遍（{@code HostClassLoader#prepareHostView}），
 * 运行期定义这些类时同一条 {@code apply} 还会再被调用一次。两次都要落在同一份字节上——多补一次会让 JVM
 * 报 {@code ClassFormatError}，而栈指向别处；少补一次则是「装配期改了、运行期又改回去」。
 *
 * <p>为什么「目标不存在」也要钉：表里一行点名的类在某个版本里不存在时，静默跳过会让
 * {@code interface-injection=0/78} 看起来像「一条都没命中」，而真相是「一个目标都没到」。
 */
class InterfaceInjectionIdempotenceTest {

    private static final String TARGET = "probe/Target";
    private static final String ADDED = "probe/AddedInterface";

    @AfterEach
    void clear() throws Exception {
        InterfaceInjection.installForStartup(java.util.Optional.empty());
    }

    @Test
    void theDeclaredInterfaceReallyLandsOnTheClass() {
        install(ADDED);

        byte[] after = InterfaceInjection.apply(TARGET, targetClass(), unused -> true);

        assertEquals(List.of(ADDED), List.of(new ClassReader(after).getInterfaces()),
                "表里声明的接口必须真的出现在字节的 interfaces 表里");
    }

    /** 第二次调用必须原样返回同一个数组：装配期已经改过，运行期定义时那一次不许再改一遍。 */
    @Test
    void applyingTwiceYieldsTheSameBytes() {
        install(ADDED);

        byte[] first = InterfaceInjection.apply(TARGET, targetClass(), unused -> true);
        byte[] second = InterfaceInjection.apply(TARGET, first, unused -> true);

        assertSame(first, second, "已经是那个接口的实现时，第二次注入必须原样返回（幂等，不重写字节）");
        assertEquals(1, new ClassReader(second).getInterfaces().length, "接口表里不许出现第二份同名接口");
    }

    /** 目标类不在我们的视图里：一行带码的事实，不抛、不静默。 */
    @Test
    void aMissingTargetIsReportedWithACode() {
        Map<String, InterfaceInjection.Row> table = new LinkedHashMap<>();
        table.put(TARGET, new InterfaceInjection.Row(List.of(ADDED), null));
        table.put("probe/AbsentTarget", new InterfaceInjection.Row(List.of(ADDED), null));
        InterfaceInjection.install(table);

        String printed = capture(() -> InterfaceInjection.reportAbsentTarget("probe/AbsentTarget"));

        assertTrue(printed.contains("interface-injection gap class=probe/AbsentTarget"),
                "目标类不在视图里必须有一行自己的事实: " + printed);
        assertTrue(printed.contains(HostCodes.HOST_CLASS_ABSENT),
                "事实行必须带码，报表才能按码聚合: " + printed);
        assertTrue(printed.contains("reason=target-class-not-in-host-view"), printed);
    }

    /** 一件注入一行自证：目标、接口、合成方法数、已有接口数。 */
    @Test
    void everyInjectionPrintsOneLineWithItsNumbers() {
        install(ADDED);

        String printed = capture(() -> InterfaceInjection.apply(TARGET, targetClass(), unused -> true));

        assertTrue(printed.contains("interface-injection applied class=" + TARGET), printed);
        assertTrue(printed.contains("interfaces=" + ADDED), printed);
        assertTrue(printed.contains("synthesized=0"), "上游接口注入只加名字，方法由 default 兜住: " + printed);
        assertTrue(printed.contains("method-source=interface-default"), printed);
    }

    /**
     * 构建期视图（`strictSuper=false`）遇到取不到的超类：跳过并留痕，不抛。
     *
     * <p>为什么要这一条：CI 上编译视图红在这里——`class_1799` 要换成 `CapabilityProvider`，而那个类
     * 不在 atgen 的 classpath 上。运行期必须硬拒（延迟解析会把崩溃推到第一次实例化、栈还在我们换的
     * 构造器上），构建期必须跳过（写进去等于让所有引用它的源码编不过）。两档并存，只测一档等于没测。
     */
    @Test
    void anUnresolvableSuperIsSkippedInTheBuildTimeViewAndReportedAsAFact() {
        Map<String, InterfaceInjection.Row> table = new LinkedHashMap<>();
        table.put(TARGET, new InterfaceInjection.Row(List.of(ADDED), "probe/MissingParent"));
        InterfaceInjection.install(table);

        String printed = capture(() -> InterfaceInjection.apply(
                TARGET, targetClass(), unused -> false, unused -> true, false));

        assertTrue(printed.contains("interface-injection gap class=" + TARGET), printed);
        assertTrue(printed.contains("reason=super-shim-absent"), printed);
        assertTrue(printed.contains(HostCodes.HOST_CLASS_ABSENT), printed);
    }

    /** 运行期那一档：同一个输入必须带码拒，不许被上面那条的宽松口径盖住。 */
    @Test
    void anUnresolvableSuperIsRefusedAtRuntime() {
        Map<String, InterfaceInjection.Row> table = new LinkedHashMap<>();
        table.put(TARGET, new InterfaceInjection.Row(List.of(ADDED), "probe/MissingParent"));
        InterfaceInjection.install(table);

        IllegalStateException refused = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> InterfaceInjection.apply(TARGET, targetClass(), unused -> false, unused -> true, true));

        assertTrue(refused.getMessage().contains(HostCodes.INTERFACE_INJECTION_SUPER_UNRESOLVED),
                "运行期取不到超类必须带码拒：" + refused.getMessage());
    }

    // ---- 夹具 ----

    private static void install(String addedInterface) {
        Map<String, InterfaceInjection.Row> table = new LinkedHashMap<>();
        table.put(TARGET, new InterfaceInjection.Row(List.of(addedInterface), null));
        InterfaceInjection.install(table);
    }

    private static byte[] targetClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, TARGET, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static String capture(Runnable work) {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            work.run();
        } finally {
            System.setOut(original);
        }
        return captured.toString(StandardCharsets.UTF_8);
    }
}
