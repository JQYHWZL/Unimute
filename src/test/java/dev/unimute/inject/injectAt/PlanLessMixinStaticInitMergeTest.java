package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 零处理器的类混入类：静态初始化照样合进宿主 {@code <clinit>}。
 *
 * <p>真机形态（step-height-entity-attribute v1.2.0，整只 Botania-1.20.1-456-FABRIC 携带）：
 * {@code EntityAttributesMixin} 是 {@code @Mixin(class_5134)} 的<b>类</b>混入类，整类只有一条
 * {@code @Shadow}（原版 {@code Attributes.register}）加一个 {@code static {}} 块——把自定义属性
 * 注册进注册表并 {@code putstatic} 给 {@code StepHeightEntityAttributeMain.STEP_HEIGHT}。
 * 它没有任何 {@code @Inject}，一条注入计划都不产生；合入若只在「有处理器」时进行，那段静态赋值
 * 永远跑不到，{@code STEP_HEIGHT} 恒为 {@code null}，宿主第一次构造生物属性就是
 * {@code NullPointerException: Cannot invoke "class_1320.method_6169()" because "$$0" is null}
 * （Botania-1.20.1-456-FABRIC 第三轮 CI 的入口点拒绝）。
 *
 * <p>判据卡在「真的跑起来之后读到了什么」：宿主类初始化完，{@code AttrHolder.FIELD} 必须是
 * 静态块写进去的那份值，而不是 {@code null}。
 */
class PlanLessMixinStaticInitMergeTest {

    private static final String HOST = "bench/PlanLessHost";
    private static final String MIXIN = "bench/PlanLessMixin";
    private static final String HOLDER = "bench/PlanLessHolder";
    private static final String REGISTER = "register";
    private static final String REGISTER_DESC = "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;";
    private static final String REGISTER_CALL =
            "call " + HOST + " " + REGISTER + " " + REGISTER_DESC;
    private static final String HOLDER_PUT = "field " + Opcodes.PUTSTATIC + " " + HOLDER + " FIELD Ljava/lang/String;";
    private static final String CLINIT = "<clinit>()V";

    /** 宿主：已有 {@code <clinit>}（写 {@code HOST_INITED="host"}）与被 {@code @Shadow} 的 {@code register}。 */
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

    /**
     * 零处理器的类混入类：一条 {@code @Shadow}（桩体 {@code throw new UnsupportedOperationException()}，
     * 上游混入类的标准写法——它不许被搬进宿主）加一个 {@code static {}} 块：调 {@code register} 注册、
     * {@code putstatic} 给模组侧持有类 {@code HOLDER.FIELD}。
     */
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
        AnnotationVisitor shadowAnnotation = shadow.visitAnnotation(
                "Lorg/spongepowered/asm/mixin/Shadow;", false);
        shadowAnnotation.visitEnd();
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
        // @Shadow 调用在混入类自己的字节里 owner 就是混入类（javac 的写法）；合入后要改指宿主。
        clinit.visitMethodInsn(Opcodes.INVOKESTATIC, MIXIN, REGISTER, REGISTER_DESC, false);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, HOLDER, "FIELD", "Ljava/lang/String;");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 模组侧持有类：{@code public static String FIELD;}——静态块要写的那一格。 */
    private static byte[] holder() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOLDER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "FIELD", "Ljava/lang/String;", null, null)
                .visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static MixinMerge.Result merge(byte[] host, byte[] mixin, List<String> handlers) {
        return MixinMerge.mergeHandlers(host, HOST, mixin, handlers, Map.<String, byte[]>of(),
                Set.<String>of(), Map.<String, byte[]>of(), UnaryOperator.identity(), unused -> { });
    }

    @Test
    void aPlanLessMixinStillLandsItsStaticInitialiserInTheHost() throws Exception {
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                merge(host(), mixin(true), List.of()), "零处理器但有静态初始化的合入必须放行");

        // steps() 只记 call/insn，字段指令单独核（与 MixinClinitMergeTest 同一套判据）：
        // 静态块接在宿主 <clinit> 的 RETURN 之前（上游 appendInsns）——宿主自己的体先跑，混入类的后跑。
        assertEquals(List.of(REGISTER_CALL, "insn " + Opcodes.RETURN),
                TransformFixtures.steps(applied.hostBytes(), CLINIT),
                "静态块要接在宿主 <clinit> 的 RETURN 之前，宿主自己的体先跑完");
        assertEquals(List.of(
                        "field " + Opcodes.PUTSTATIC + " " + HOST + " HOST_INITED Ljava/lang/String;",
                        HOLDER_PUT),
                fieldInsns(applied.hostBytes(), CLINIT),
                "putstatic 照写模组侧持有类，宿主自己的赋值先于我们那段");

        ClassLoader loader = run(applied.hostBytes());
        assertEquals("y", fieldOf(loader, HOLDER, "FIELD"),
                "宿主类初始化完，静态块写的那一格必须是写进去的值，不是 null——这正是真机 STEP_HEIGHT 为 null 的那一格");
        assertEquals("host", fieldOf(loader, HOST, "HOST_INITED"),
                "宿主自己的静态初始化没有跑：接进来的体把原有的体挤掉了");
    }

    /** 同一份零处理器混入类合两次（两条合入路径或两轮采纳撞在同一个宿主上）只能有一份静态初始化。 */
    @Test
    void mergingTheSamePlanLessMixinTwiceInlinesTheBodyOnce() {
        MixinMerge.Applied once = assertInstanceOf(MixinMerge.Applied.class,
                merge(host(), mixin(true), List.of()));
        MixinMerge.Applied twice = assertInstanceOf(MixinMerge.Applied.class,
                merge(once.hostBytes(), mixin(true), List.of()),
                "静态初始化已被上一次合入搬走（unimute$clinit$ 标记字段在）时，重复合入是幂等的无事可做，不是失败");

        assertEquals(1L, TransformFixtures.steps(twice.hostBytes(), CLINIT).stream()
                        .filter(REGISTER_CALL::equals).count(),
                "第二次合入不许把同一段静态赋值再写一遍");
    }

    /** 计划里声明的处理器在成员链上找不到：按原样拒绝（这一档的拒绝语义不因零处理器放行而放宽）。 */
    @Test
    void aDeclaredHandlerMissingFromTheMemberChainIsStillRefused() {
        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class,
                merge(host(), mixin(true), List.of("missing()V")));
        assertEquals(TransformRejectionCode.MERGE_MEMBER_ABSENT, refused.code(), "实际 " + refused.reason());
        assertTrue(refused.reason().contains("missing()V"), "拒绝理由要点名是哪一条声明，实际 " + refused.reason());
    }

    /** 在独立加载器里 define 合好的宿主与持有类，再初始化宿主：判决只认真的跑起来之后读到什么。 */
    private static ClassLoader run(byte[] hostBytes) throws Exception {
        String hostName = HOST.replace('/', '.');
        String holderName = HOLDER.replace('/', '.');
        ClassLoader loader = new ClassLoader(PlanLessMixinStaticInitMergeTest.class.getClassLoader()) {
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
        Field field = loader.loadClass(internalName.replace('/', '.')).getDeclaredField(fieldName);
        field.setAccessible(true);
        Object value = field.get(null);
        return value == null ? null : value.toString();
    }

    private static List<String> fieldInsns(byte[] bytes, String member) {
        List<String> found = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!(name + descriptor).equals(member)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        found.add("field " + opcode + " " + owner + " " + fieldName + " " + fieldDescriptor);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found;
    }
}
