package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@code @ModifyArgs} 的台账只有一条：extras 那条 APPLIED，不再有实参族的「定位到了、我们没实现」。
 *
 * <p>此前这条用例钉的是 `Status.LOCATED` + {@code ARG_TRANSFORM_UNIMPLEMENTED}。那条降级在
 * `ArgTransform` 里，而整组实参的改写其实早就由 `ExtrasTransform#modifyArgs` 做完——于是同一条声明在
 * 台账上两行，一行说「没实现」、一行说「已应用」。判据方向反过来：<b>假的那一行必须不存在</b>，
 * 真的那一行必须带改写后的字节。
 *
 * <p>夹具用 {@link ArgFixture}：它写的 {@code at} 是**单个**嵌套注解，正是 {@code @ModifyArgs} 的真实形态
 * （语料 8/8 如此；上游 {@code ModifyArgs.at()} 声明的是 {@code At}，不是 {@code At[]}）。
 * 这条用例因此同时钉住「extras 能读单数 at」——只认数组的读法会让整组实参在真实制品上全部
 * {@code AT_MISSING}。
 */
class ModifyArgsLedgerRowTest {

    private static final String HOST = "com.example.host.RenderBridge";
    private static final String MIXIN = "com.example.mixin.RenderMixin";
    private static final String SINK = "com/example/host/Sink";
    private static final String ARGS = "org/spongepowered/asm/mixin/injection/invoke/arg/Args";

    private static byte[] host() {
        return ArgFixture.host(HOST)
                .staticMethod("call", "()V", steps -> steps
                        .iconst(1)
                        .iconst(2)
                        .invokeStatic(SINK, "mix", "(II)V")
                        .returnVoid())
                .build();
    }

    /**
     * 处理器写成 <b>static</b>，因为 extras 现在只认静态处理器（实例处理器要像 Mixin 那样把方法体并进
     * 目标类，本层还没做——见报告「实例处理器 290/368 被拒」）。{@code at} 按真实形态写成单个嵌套注解。
     */
    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MIXIN.replace('.', '/'), null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(HOST.replace('.', '/')));
        targets.visitEnd();
        mixin.visitEnd();
        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "onArgs",
                "(" + ArgFixture.ARGS + ")V", null, null);
        AnnotationVisitor annotation = handler.visitAnnotation(ArgFixture.MODIFY_ARGS, true);
        AnnotationVisitor methods = annotation.visitArray("method");
        methods.visit(null, "call()V");
        methods.visitEnd();
        AnnotationVisitor at = annotation.visitAnnotation("at", ArgFixture.AT);
        at.visit("value", "INVOKE");
        at.visit("target", "L" + SINK + ";mix(II)V");
        at.visitEnd();
        annotation.visitEnd();
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    @Test
    void modifyArgsHasExactlyOneLedgerRowAndItIsTheExtrasRewrite() {
        InjectionEngine.Outcome outcome = InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin())), targets());

        assertTrue(outcome.ledger().stream()
                        .noneMatch(entry -> LedgerCodes.ARG_TRANSFORM_UNIMPLEMENTED.equals(entry.code())),
                "实参族不再产出这条假行（改写由 extras 做）：" + outcome.ledger());
        assertTrue(outcome.ledger().stream()
                        .noneMatch(entry -> entry.status() == InjectionEngine.Status.LOCATED
                                && "ModifyArgs".equals(entry.annotation())),
                "也不许留一条「定位到了、没实现」：" + outcome.ledger());

        List<InjectionEngine.LedgerEntry> applied = outcome.ledger().stream()
                .filter(entry -> "ModifyArgs".equals(entry.annotation())
                        && entry.status() == InjectionEngine.Status.APPLIED)
                .toList();
        assertTrue(applied.stream().anyMatch(entry -> !entry.site().startsWith("generated ")),
                "整组实参的改写必须落成一条带落点的 APPLIED：" + outcome.ledger());
        assertTrue(applied.stream().anyMatch(entry -> entry.site().startsWith("generated ")),
                "生成的实参载体子类也要有一行：" + outcome.ledger());
        assertTrue(outcome.transformedClasses().containsKey(HOST.replace('.', '/')),
                "记了 APPLIED 就必须交回改写后的字节");

        assertEquals(0, outcome.ledger().stream()
                        .filter(entry -> "ModifyArgs".equals(entry.annotation())
                                && entry.status() != InjectionEngine.Status.APPLIED)
                        .count(),
                "@ModifyArgs 在台账上只该有 APPLIED / 生成载体两类行：" + outcome.ledger());
    }

    private static InjectionEngine.Targets targets() {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST.replace('.', '/'), host());
        hosts.put(ARGS, carrierShim());
        return InjectionEngine.Targets.ofHosts(hosts);
    }

    /** 垫片 {@code Args} 的字节：从编译产物里取，不手写一份。 */
    private static byte[] carrierShim() {
        try (InputStream stream = ModifyArgsLedgerRowTest.class.getResourceAsStream("/" + ARGS + ".class")) {
            if (stream == null) {
                throw new IllegalStateException("类路径里没有 " + ARGS + ".class");
            }
            return stream.readAllBytes();
        } catch (java.io.IOException unreadable) {
            throw new IllegalStateException("读不到 " + ARGS + ".class", unreadable);
        }
    }
}
