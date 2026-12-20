package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.injectAt.HandlerMethod;
import dev.unimute.inject.injectAt.MixinMerge;
import dev.unimute.inject.injectAt.TransformResult;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@code @ModifyVariable} 落在 {@code @At("STORE")}（值在局部变量槽里）且处理器是<b>实例方法</b>时，字节也要写得出来。
 *
 * <p>来由是真实制品：sodium 的 {@code modifyThreadPoolSize(I)I} 是实例处理器 + 槽落点，装载面在那里直接抛
 * {@code IllegalStateException: LOCAL 形态的处理器还没实现接收者形参}，那件制品因此 {@code DID_NOT_RUN}。
 *
 * <p>实例处理器不能直接调用：上游靠 MixinMerge 把它合进宿主类，调用点再压宿主 {@code this}。所以这里的输入
 * 必须先走一次 {@link MixinMerge#mergeHandlers}；否则处理器所属类还是混合类，会在前置判据上被拒成
 * {@code ARG_INSTANCE_HANDLER_UNIMPLEMENTED}——那证明不了任何东西，那条拒绝本来就在。
 */
class ModifyVariableLocalReceiverTest {

    private static final String HOST = "com.example.host.VarBridge";
    private static final String MIXIN = "com.example.mixin.VarMixin";
    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";

    /** 宿主用<b>实例</b>方法：static 目标上实例处理器会被 {@code ARG_HANDLER_NOT_STATIC} 拒，够不到这一格。 */
    private static byte[] host() {
        return ArgFixture.host(HOST)
                .method("tick", "(I)V", steps -> steps
                        .iconst(0)
                        .istore(1)
                        .iload(1)
                        .istore(2)
                        .returnVoid()
                        .local("this", "L" + HOST.replace('.', '/') + ";", 0)
                        .local("arg", "I", 1)
                        .local("v", "I", 2)
                        .local("w", "I", 3))
                .build();
    }

    /** 一个 {@code @Mixin(targets=Host)} 加一个实例处理器 {@code onVariable(I)I}；落点 kind 是唯一变量。 */
    private static byte[] mixin(String at) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MIXIN.replace('.', '/'), null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation(MIXIN_ANNOTATION, true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(HOST.replace('.', '/')));
        targets.visitEnd();
        mixin.visitEnd();

        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "onVariable", "(I)I", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitInsn(Opcodes.POP);
        method.visitVarInsn(Opcodes.ILOAD, 1);
        method.visitInsn(Opcodes.IRETURN);
        method.visitMaxs(2, 2);

        AnnotationVisitor annotation = method.visitAnnotation(MODIFY_VARIABLE, true);
        AnnotationVisitor selectors = annotation.visitArray("method");
        selectors.visit(null, "tick(I)V");
        selectors.visitEnd();
        AnnotationVisitor point = annotation.visitAnnotation("at", AT);
        point.visit("value", at);
        point.visit("ordinal", 0);
        point.visitEnd();
        annotation.visit("index", 1);
        annotation.visitEnd();
        method.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static ArgPlan plan(String at) {
        ArgParseResult result = new ArgInjectionParser().parse(mixin(at));
        return assertInstanceOf(ArgParseResult.Accepted.class, result).plans().get(0);
    }

    private static MixinMerge.Applied merge(byte[] host) {
        MixinMerge.Result result = MixinMerge.mergeHandlers(host, HOST.replace('.', '/'), mixin("STORE"),
                List.of("onVariable(I)I"), Map.of(), Set.of(), Map.of(),
                UnaryOperator.identity(), unused -> { });
        return assertInstanceOf(MixinMerge.Applied.class, result);
    }

    private static TransformResult applyOn(byte[] host, String at) {
        MixinMerge.Applied merged = merge(host);
        HandlerMethod handler = merged.handlers().get(MIXIN + "#onVariable(I)I");
        assertNotNull(handler, "合入后必须登记进处理器表");
        assertEquals(HOST.replace('.', '/'), handler.owner(), "合入后处理器的所属类是宿主");
        assertTrue(handler.needsReceiver(), "实例处理器要宿主 this");

        ArgPlan plan = plan(at);
        List<ArgPoint> points = assertInstanceOf(ArgResolveResult.Resolved.class,
                new ArgPointResolver().resolve(plan, merged.hostBytes())).points();
        return ArgTransform.apply(merged.hostBytes(), plan, points, handler);
    }

    @Test
    void mergedInstanceHandlerOnAStoreLands() {
        TransformResult result = applyOn(host(), "STORE");

        assertInstanceOf(TransformResult.Transformed.class, result,
                "实例处理器 + 槽落点必须落地，而不是抛 IllegalStateException：" + result);
    }

    @Test
    void mergedInstanceHandlerOnTheLoadSideOfTheSameSlotLands() {
        TransformResult result = applyOn(host(), "LOAD");

        assertInstanceOf(TransformResult.Transformed.class, result,
                "LOAD 是同一个槽的取指令，接收者搬运必须同样成立：" + result);
    }

    @Test
    void anInstanceHandlerOnAStaticTargetIsStillRefusedWithItsCode() {
        // 负向：static 目标上槽 0 不是接收者，压 ALOAD 0 会把形参当 this——必须带码拒绝，不许抛异常。
        byte[] staticHost = ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iload(0)
                        .istore(1)
                        .returnVoid()
                        .local("arg", "I", 0)
                        .local("v", "I", 1))
                .build();

        TransformResult result = applyOn(staticHost, "STORE");

        assertInstanceOf(TransformResult.Rejected.class, result,
                "static 目标 + 实例处理器必须被拒，不许抛异常、不许写出错字节：" + result);
    }
}
