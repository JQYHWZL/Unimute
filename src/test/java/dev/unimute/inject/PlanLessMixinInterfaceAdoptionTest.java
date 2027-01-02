package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 零注入计划的类混入类：它 {@code implements} 的接口与实现方法必须一起合进宿主。
 *
 * <p>真机形态（create-fabric 里 flywheel 的 {@code EntityTypeMixin}）：{@code @Mixin(class_1299)}
 * {@code abstract class EntityTypeMixin implements EntityTypeExtension}，没有一条 {@code @Inject}，
 * 方法 {@code flywheel$getVisualizer}/{@code flywheel$setVisualizer} 就是那个接口的实现。此前
 * {@code InterfaceMixinAdoption} 只把接口挂到宿主类头，实现方法没有合进去，运行期第一次调用就是
 * {@code AbstractMethodError: FabricEntityType.flywheel$setVisualizer(...)V is abstract}。
 *
 * <p>判据是运行期真的按接口调用：宿主类被加载后转型成接口、调那个方法必须拿到混入类写下的返回值。
 */
class PlanLessMixinInterfaceAdoptionTest {

    private static final String HOST = "bench/PlanlessHost";
    private static final String IFACE = "bench/PlanlessExtra";
    private static final String MIXIN = "bench/PlanlessMixin";

    @Test
    void aPlanlessClassMixinLandsItsInterfaceImplementationThroughApply() throws Exception {
        InjectionEngine.Outcome outcome = InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin())),
                Map.of(HOST, host()));

        byte[] merged = outcome.transformedClasses().get(HOST);
        assertNotNull(merged, "零计划的类混入类的接口与实现方法必须经引擎合进宿主，实际 " + outcome.ledger());

        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(HOST, merged);
        classes.put(IFACE, iface());
        classes.put(MIXIN, mixin());
        ClassLoader loader = new ClassLoader(PlanLessMixinInterfaceAdoptionTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                String dotted = name.replace('/', '.');
                byte[] bytes = classes.get(dotted.replace('.', '/'));
                if (bytes == null) {
                    throw new ClassNotFoundException(name);
                }
                return defineClass(dotted, bytes, 0, bytes.length);
            }
        };

        Class<?> iface = Class.forName(IFACE.replace('/', '.'), false, loader);
        Class<?> hostClass = Class.forName(HOST.replace('/', '.'), true, loader);
        Object instance = hostClass.getDeclaredConstructor().newInstance();
        assertTrue(iface.isInstance(instance), "宿主类必须实现混入类声明的接口");
        Method label = iface.getMethod("label");
        assertEquals("from-helper", label.invoke(instance),
                "接口方法必须真正落到混入类的实现上（含它引用的私有助手），不能是 AbstractMethodError");
    }

    // ---- 夹具 ----

    private static byte[] host() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] iface() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, IFACE, null,
                "java/lang/Object", null);
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "label", "()Ljava/lang/String;", null, null)
                .visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_SUPER, MIXIN, null,
                "java/lang/Object", new String[] {IFACE});
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor value = mixin.visitArray("value");
        value.visit(null, Type.getObjectType(HOST));
        value.visitEnd();
        mixin.visitEnd();

        MethodVisitor label = writer.visitMethod(Opcodes.ACC_PUBLIC, "label", "()Ljava/lang/String;", null, null);
        label.visitCode();
        label.visitVarInsn(Opcodes.ALOAD, 0);
        label.visitMethodInsn(Opcodes.INVOKESPECIAL, MIXIN, "helper", "()Ljava/lang/String;", false);
        label.visitInsn(Opcodes.ARETURN);
        label.visitMaxs(0, 0);
        label.visitEnd();

        MethodVisitor helper = writer.visitMethod(Opcodes.ACC_PRIVATE, "helper", "()Ljava/lang/String;", null, null);
        helper.visitCode();
        helper.visitLdcInsn("from-helper");
        helper.visitInsn(Opcodes.ARETURN);
        helper.visitMaxs(0, 0);
        helper.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
