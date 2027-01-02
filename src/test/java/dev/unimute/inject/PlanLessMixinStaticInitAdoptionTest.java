package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 引擎采纳通道：零注入计划的类混入类，其静态初始化经 {@code InjectionEngine.apply} 落进宿主 {@code <clinit>}。
 *
 * <p>为什么这条要在引擎层钉住：{@code MixinMerge} 本来就会搬 {@code <clinit>}，但引擎按**处理器**建计划，
 * 只有 {@code @Shadow} 加静态块的混入类（真机：step-height-entity-attribute 的
 * {@code EntityAttributesMixin}，整只 Botania-1.20.1-456-FABRIC 携带）一条计划都不产生，
 * {@code transformClass} 从不被调到它的宿主上——不补采纳通道，真机就是
 * {@code NullPointerException: Cannot invoke "class_1320.method_6169()" because "$$0" is null}
 * （宿主第一次构造生物属性时读 {@code STEP_HEIGHT}）。
 *
 * <p>判据与合入层同源：合好的宿主类真的初始化之后，静态块写的那一格必须是非 null 的值。
 */
class PlanLessMixinStaticInitAdoptionTest {

    private static final String HOST = "bench/AdoptStaticHost";
    private static final String MIXIN = "bench/AdoptStaticMixin";
    private static final String HOLDER = "bench/AdoptStaticHolder";
    private static final String REGISTER = "register";
    private static final String REGISTER_DESC = "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;";

    @Test
    void aPlanlessClassMixinLandsItsStaticInitialiserThroughApply() throws Exception {
        InjectionEngine.Outcome outcome = InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin(true))),
                Map.of(HOST, host()));

        assertTrue(outcome.transformedClasses().containsKey(HOST),
                "零计划的类混入类的静态初始化也要经引擎落进宿主，实际 " + outcome.ledger());
        byte[] merged = outcome.transformedClasses().get(HOST);

        ClassLoader loader = run(merged);
        assertEquals("y", fieldOf(loader, HOLDER, "FIELD"),
                "宿主类初始化完，静态块写的那一格必须是写进去的值，不是 null");
        assertEquals("host", fieldOf(loader, HOST, "HOST_INITED"),
                "宿主自己的静态初始化照常执行");
    }

    /** 没有 @Mixin 注解的类不是注入源：引擎一个字节都不许动它的宿主。 */
    @Test
    void aClassWithoutTheMixinAnnotationTouchesNothing() {
        InjectionEngine.Outcome outcome = InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin(false))),
                Map.of(HOST, host()));

        assertFalse(outcome.transformedClasses().containsKey(HOST),
                "没有 @Mixin 的类没有注入语义，宿主不许被改写");
    }

    // ---- 夹具 ----

    /** 宿主：已有 {@code <clinit>} 与被 {@code @Shadow} 的 {@code register}。 */
    private static byte[] host() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "HOST_INITED", "Ljava/lang/String;", null, null)
                .visitEnd();
        MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitLdcInsn("host");
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, HOST, "HOST_INITED", "Ljava/lang/String;");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        MethodVisitor register = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                REGISTER, REGISTER_DESC, null, null);
        register.visitCode();
        register.visitVarInsn(Opcodes.ALOAD, 1);
        register.visitInsn(Opcodes.ARETURN);
        register.visitMaxs(0, 0);
        register.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 零注入计划的类混入类：一条 @Shadow 加一个静态块，没有任何 @Inject。 */
    private static byte[] mixin(boolean withMixinAnnotation) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        if (withMixinAnnotation) {
            AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
            AnnotationVisitor value = mixin.visitArray("value");
            value.visit(null, Type.getObjectType(HOST));
            value.visitEnd();
            mixin.visitEnd();
        }
        MethodVisitor shadow = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, REGISTER, REGISTER_DESC, null, null);
        shadow.visitAnnotation("Lorg/spongepowered/asm/mixin/Shadow;", false).visitEnd();
        shadow.visitCode();
        shadow.visitTypeInsn(Opcodes.NEW, "java/lang/UnsupportedOperationException");
        shadow.visitInsn(Opcodes.DUP);
        shadow.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/UnsupportedOperationException", "<init>", "()V",
                false);
        shadow.visitInsn(Opcodes.ATHROW);
        shadow.visitMaxs(0, 0);
        shadow.visitEnd();
        MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitLdcInsn("x");
        clinit.visitLdcInsn("y");
        clinit.visitMethodInsn(Opcodes.INVOKESTATIC, MIXIN, REGISTER, REGISTER_DESC, false);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, HOLDER, "FIELD", "Ljava/lang/String;");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 模组侧持有类：静态块要写的那一格。 */
    private static byte[] holder() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOLDER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "FIELD", "Ljava/lang/String;", null, null)
                .visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static ClassLoader run(byte[] hostBytes) throws Exception {
        String hostName = HOST.replace('/', '.');
        String holderName = HOLDER.replace('/', '.');
        ClassLoader loader = new ClassLoader(PlanLessMixinStaticInitAdoptionTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                // 夹具类没写 StackMapTable，旧版校验器 failover 时会以**斜杠内部名**急切解析引用到的类；
                // 两种写法都接住，别让形态差异盖过判据本身。
                String dotted = name.replace('/', '.');
                Class<?> loaded = findLoadedClass(dotted);
                if (loaded != null) {
                    return loaded;
                }
                byte[] bytes;
                if (dotted.equals(hostName)) {
                    bytes = hostBytes;
                } else if (dotted.equals(holderName)) {
                    bytes = holder();
                } else {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(dotted, bytes, 0, bytes.length);
            }
        };
        // loadClass 只定义不初始化；<clinit>（含合进来的静态块）要在真正初始化时才跑。
        Class.forName(hostName, true, loader);
        return loader;
    }

    private static String fieldOf(ClassLoader loader, String internalName, String fieldName) throws Exception {
        Field field = loader.loadClass(internalName).getDeclaredField(fieldName);
        field.setAccessible(true);
        Object value = field.get(null);
        return value == null ? null : value.toString();
    }
}
