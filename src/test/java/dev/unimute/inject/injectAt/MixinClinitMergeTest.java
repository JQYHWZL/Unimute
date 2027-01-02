package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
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

/**
 * 混入类的静态初始化跟着合入：{@code <clinit>} 的体要么整段接进宿主，要么带码拒绝，不许半搬。
 *
 * <p>为什么这条判据单独存在：字段声明合进去了、赋值留在混入类里，宿主读到的就永远是 {@code null}。
 * 真实制品上这不是纸面推理——fabric-api 的 {@code SimpleRegistryMixin} 自己声明
 * {@code private static final Set<String> VANILLA_NAMESPACES}，赋值写在它的 {@code <clinit>} 里；
 * 只搬字段不搬初始化，{@code Registries.<clinit>} 就 NPE 成 {@code ExceptionInInitializerError}，
 * 整发启动 {@code GAME_MAIN_THREW}。
 *
 * <p>判据卡在类真的跑起来之后读到什么（{@code names()} 返回 2、{@code HOST_INITED} 仍是宿主自己写的值），
 * 不卡在「合成了一条指令」上——后者只证明我们写了字节，证明不了那段静态赋值跑在了宿主的初始化里。
 *
 * <p>体必须<b>内联</b>进宿主 {@code <clinit>}，不能搬成一个静态方法再调：{@code putstatic} 写
 * {@code static final} 字段只在本类 {@code <clinit>} 里合法（JVMS §6.5），而真实那片字段正是
 * {@code ACC_PRIVATE|ACC_STATIC|ACC_FINAL}。第四条用例把这条约束钉在字节上。
 */
class MixinClinitMergeTest {

    private static final String HOST = "bench/ClinitHost";
    private static final String MIXIN = "bench/ClinitMixin";
    private static final String HANDLER = "names()I";
    private static final String CLINIT_NAME = "<clinit>";
    private static final String CLINIT = CLINIT_NAME + "()V";
    private static final String NS_PUT = "field " + Opcodes.PUTSTATIC + " " + HOST + " NS Ljava/util/List;";

    /** 宿主：已有 {@code <clinit>}，先把 {@code HOST_INITED} 写成 {@code "host"}。 */
    private static byte[] host() {
        return TransformFixtures.classFile(HOST, "java/lang/Object",
                List.of(new TransformFixtures.FieldSpec("HOST_INITED", "Ljava/lang/String;",
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC)),
                List.of(new TransformFixtures.MethodSpec(CLINIT_NAME, "()V", Opcodes.ACC_STATIC, visitor -> {
                    visitor.visitLdcInsn("host");
                    visitor.visitFieldInsn(Opcodes.PUTSTATIC, HOST, "HOST_INITED", "Ljava/lang/String;");
                    visitor.visitInsn(Opcodes.RETURN);
                })));
    }

    /**
     * 混入类：静态字段 {@code NS} 的赋值写在 {@code <clinit>} 里，处理器 {@code names()} 读它。
     *
     * @param withStaticInitialiser 唯一变量：那段静态初始化在不在（证伪用例只动这一格）
     */
    private static byte[] mixin(boolean withStaticInitialiser) {
        List<TransformFixtures.MethodSpec> methods = new ArrayList<>();
        if (withStaticInitialiser) {
            methods.add(new TransformFixtures.MethodSpec(CLINIT_NAME, "()V", Opcodes.ACC_STATIC, visitor -> {
                visitor.visitLdcInsn("a");
                visitor.visitLdcInsn("b");
                // 接口上的静态方法：指令是 INVOKESTATIC，但符号引用必须是 InterfaceMethodref（最后一个参数 true），
                // 否则 JVM 判 IncompatibleClassChangeError: must be InterfaceMethodref constant。
                visitor.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/List", "of",
                        "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/List;", true);
                visitor.visitFieldInsn(Opcodes.PUTSTATIC, MIXIN, "NS", "Ljava/util/List;");
                visitor.visitInsn(Opcodes.RETURN);
            }));
        }
        methods.add(new TransformFixtures.MethodSpec("names", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                visitor -> {
                    visitor.visitFieldInsn(Opcodes.GETSTATIC, MIXIN, "NS", "Ljava/util/List;");
                    visitor.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "size", "()I", true);
                    visitor.visitInsn(Opcodes.IRETURN);
                }));
        return TransformFixtures.classFile(MIXIN, "java/lang/Object",
                List.of(new TransformFixtures.FieldSpec("NS", "Ljava/util/List;",
                        Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL)),
                methods);
    }

    private static MixinMerge.Result merge(byte[] host, byte[] mixin) {
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(HANDLER), Map.<String, byte[]>of(),
                Set.<String>of(), Map.<String, byte[]>of(), UnaryOperator.identity(), unused -> { });
    }

    private static MixinMerge.Applied applied(byte[] host, byte[] mixin) {
        return assertInstanceOf(MixinMerge.Applied.class, merge(host, mixin));
    }

    @Test
    void theStaticInitialiserOfTheMixinRunsInsideTheHostInitialiser() throws Exception {
        MixinMerge.Applied applied = applied(host(), mixin(true));

        List<String> steps = TransformFixtures.steps(applied.hostBytes(), CLINIT);
        assertEquals("call java/util/List of (Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/List;", steps.get(0),
                "混入类的静态初始化体要接在宿主 <clinit> 的 RETURN 之前（与上游 appendInsns 一致），实际 " + steps);
        assertEquals(List.of(
                        "field " + Opcodes.PUTSTATIC + " " + HOST + " HOST_INITED Ljava/lang/String;",
                        NS_PUT),
                fieldInsns(applied.hostBytes(), CLINIT),
                "先是宿主自己那条（上游 Mixin 先跑目标自己的静态初始化），后是我们那段赋值（目标已改到宿主类名下）");
        assertTrue(steps.stream().noneMatch(step -> step.contains("unimute$clinit$")),
                "不许改成「静态方法 + 调用」：putstatic 写 static final 字段只在本类 <clinit> 里合法，实际 " + steps);

        assertTrue(maxs(applied.hostBytes(), CLINIT).get(0) >= 2,
                "宿主自己的 max_stack 只有 1，接进来的体要 2：少写这一位就是宿主类上的 VerifyError");
        assertEquals(2, invokeNames(applied.hostBytes()),
                "合入之后宿主读到的 NS 必须是静态初始化写进去的那一份，不是 null");
        assertEquals("host", invokeHostInited(applied.hostBytes()),
                "宿主自己的那条赋值还在，而且先于我们的体执行");
    }

    /**
     * 混入类的静态块读宿主 {@code <clinit>} 才赋好值的静态字段（Create 的 {@code BuiltInRegistriesMixin}
     * 读 {@code WRITABLE_REGISTRY} 那一发）：宿主自己的初始化必须先跑完，混入类那段才轮到。
     *
     * <p>唯一变量是插入位置：接在最前面时读到的 {@code HOST_INITED} 是 {@code null}，
     * {@code length()} 当场 NPE；接在宿主 {@code RETURN} 之前时读到 {@code "host"}，长度 4。
     */
    @Test
    void aMixinInitialiserThatReadsHostStateSeesItAlreadyInitialised() throws Exception {
        byte[] reader = TransformFixtures.classFile("bench/ClinitReader", "java/lang/Object",
                List.of(new TransformFixtures.FieldSpec("LEN", "I",
                        Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)),
                List.of(
                        new TransformFixtures.MethodSpec(CLINIT_NAME, "()V", Opcodes.ACC_STATIC, visitor -> {
                            visitor.visitFieldInsn(Opcodes.GETSTATIC, HOST, "HOST_INITED", "Ljava/lang/String;");
                            visitor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "length", "()I",
                                    false);
                            visitor.visitFieldInsn(Opcodes.PUTSTATIC, "bench/ClinitReader", "LEN", "I");
                            visitor.visitInsn(Opcodes.RETURN);
                        }),
                        new TransformFixtures.MethodSpec("len", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                                visitor -> {
                                    visitor.visitFieldInsn(Opcodes.GETSTATIC, "bench/ClinitReader", "LEN", "I");
                                    visitor.visitInsn(Opcodes.IRETURN);
                                })));
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                MixinMerge.mergeHandlers(host(), HOST, reader, List.of("len()I"), Map.<String, byte[]>of(),
                        Set.<String>of(), Map.<String, byte[]>of(), UnaryOperator.identity(), unused -> { }));

        Object value = invokeStatic(applied.hostBytes(), "len", "()I");
        assertEquals(4, value,
                "混入类静态块读到的是宿主先赋好的 HOST_INITED；读到 null 说明它跑在宿主 <clinit> 前面了");
    }

    private static Object invokeStatic(byte[] hostBytes, String name, String descriptor) throws Exception {
        byte[] probe = TransformFixtures.classFile("bench.ClinitProbe", "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec("run", descriptor, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        visitor -> {
                            visitor.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, name, descriptor, false);
                            visitor.visitInsn(Opcodes.IRETURN);
                        })));
        return run(hostBytes, probe);
    }

    @Test
    void aHostWithoutAnInitialiserGainsOneCarryingTheMergedBody() {
        byte[] bare = TransformFixtures.classFile(HOST, "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec("tick", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        TransformFixtures.EMPTY_VOID)));
        MixinMerge.Applied applied = applied(bare, mixin(true));

        assertEquals(List.of(
                        "call java/util/List of (Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/List;",
                        "insn " + Opcodes.RETURN),
                TransformFixtures.steps(applied.hostBytes(), CLINIT),
                "新建的 <clinit> 就是接进来的体 + 一条 RETURN：体末尾那条 RETURN 摘掉了，否则它后面的宿主代码不可达");
        assertEquals(List.of(NS_PUT), fieldInsns(applied.hostBytes(), CLINIT),
                "赋值目标是宿主类里的 NS");
        assertEquals(0, maxs(applied.hostBytes(), CLINIT).get(1), "体不占局部变量槽，新建的 <clinit> 也不留槽");
        assertEquals(0, frames(applied.hostBytes(), CLINIT), "无分支的体不写栈帧");
    }

    /**
     * 证伪：同一份夹具，唯一变量是「混入类的 {@code <clinit>} 在不在」。
     *
     * <p>没有那段初始化，字段照样被合进宿主（处理器读它，它就在闭合里），可读出来是 {@code null}——
     * 这正是当前线上那一发崩溃的形状（{@code VANILLA_NAMESPACES is null}）。所以第一条用例断言的非 null
     * 不是「字节里多了一条指令」凑出来的，是靠那段体真的跑过了。
     */
    @Test
    void withoutTheStaticInitialiserTheSameFixtureReadsNullAndThrows() {
        MixinMerge.Applied applied = applied(host(), mixin(false));

        assertEquals(List.of("field " + Opcodes.PUTSTATIC + " " + HOST + " HOST_INITED Ljava/lang/String;"),
                fieldInsns(applied.hostBytes(), CLINIT), "没有静态初始化可搬时宿主 <clinit> 一条都不该多");

        InvocationTargetException thrown =
                assertThrows(InvocationTargetException.class, () -> invokeNames(applied.hostBytes()),
                        "NS 恒为 null 时读它的处理器必须炸，不许返回一个看起来对的值");
        assertInstanceOf(NullPointerException.class, thrown.getCause(),
                "真相是静态字段没被初始化（NPE），不是别的失败形态，实际 " + thrown.getCause());
    }

    /**
     * 静态初始化体用了局部变量槽：带码拒绝，不把两段体硬拼在一起。
     *
     * <p>判据落在码与理由上，不落在「合入失败」上：拒绝必须说清是哪一档（我们没实现），否则这一档会消失在
     * 「合入出了点问题」里。
     */
    @Test
    void aStaticInitialiserThatUsesLocalSlotsIsRefusedWithItsOwnCode() {
        byte[] mixin = TransformFixtures.classFile(MIXIN, "java/lang/Object",
                List.of(new TransformFixtures.FieldSpec("NS", "Ljava/util/List;",
                        Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL)),
                List.of(
                        new TransformFixtures.MethodSpec(CLINIT_NAME, "()V", Opcodes.ACC_STATIC, visitor -> {
                            visitor.visitInsn(Opcodes.ACONST_NULL);
                            visitor.visitVarInsn(Opcodes.ASTORE, 0);
                            visitor.visitInsn(Opcodes.RETURN);
                        }),
                        new TransformFixtures.MethodSpec("names", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                                visitor -> {
                                    visitor.visitFieldInsn(Opcodes.GETSTATIC, MIXIN, "NS", "Ljava/util/List;");
                                    visitor.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "size", "()I",
                                            true);
                                    visitor.visitInsn(Opcodes.IRETURN);
                                })));

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, merge(host(), mixin));
        assertEquals(TransformRejectionCode.MERGE_STATIC_INIT_UNIMPLEMENTED, refused.code(),
                "用局部变量槽的静态初始化是我们没实现，不是一个笼统的合入失败，实际 " + refused.reason());
        assertTrue(refused.reason().contains(MIXIN),
                "拒绝理由要点名是哪个混入类，实际 " + refused.reason());
    }

    /**
     * 同一份混入类合入两次（两条合入路径撞在同一个宿主上）只能有一份静态初始化。
     *
     * <p>静态初始化跑两遍是副作用跑两遍，不是幂等；记号就是那个常量字段。
     */
    @Test
    void mergingTheSameMixinTwiceInlinesTheBodyOnce() {
        MixinMerge.Applied once = applied(host(), mixin(true));
        MixinMerge.Applied twice = applied(once.hostBytes(), mixin(true));

        long spliced = TransformFixtures.steps(twice.hostBytes(), CLINIT).stream()
                .filter("call java/util/List of (Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/List;"::equals)
                .count();
        assertEquals(1L, spliced, "第二次合入不许把同一段静态赋值再跑一遍");
    }

    /** 在独立加载器里 define 改好的宿主，再调它的 {@code names()}：判决只认真的跑起来之后读到什么。 */
    private static int invokeNames(byte[] hostBytes) throws Exception {
        byte[] probe = TransformFixtures.classFile("bench.ClinitProbe", "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec("run", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        visitor -> {
                            visitor.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "names", "()I", false);
                            visitor.visitInsn(Opcodes.IRETURN);
                        })));
        return (Integer) run(hostBytes, probe);
    }

    private static String invokeHostInited(byte[] hostBytes) throws Exception {
        byte[] probe = TransformFixtures.classFile("bench.ClinitProbe", "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec("run", "()Ljava/lang/String;",
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, visitor -> {
                            visitor.visitFieldInsn(Opcodes.GETSTATIC, HOST, "HOST_INITED", "Ljava/lang/String;");
                            visitor.visitInsn(Opcodes.ARETURN);
                        })));
        Object value = run(hostBytes, probe);
        assertNotNull(value, "宿主自己的静态初始化没有跑：接进来的体把原有的体挤掉了");
        return (String) value;
    }

    private static Object run(byte[] hostBytes, byte[] probeBytes) throws Exception {
        ClassLoader loader = new ClassLoader(MixinClinitMergeTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.equals(HOST.replace('/', '.'))) {
                    return defineClass(name, hostBytes, 0, hostBytes.length);
                }
                if (name.equals("bench.ClinitProbe")) {
                    return defineClass(name, probeBytes, 0, probeBytes.length);
                }
                return super.findClass(name);
            }
        };
        return loader.loadClass("bench.ClinitProbe").getMethod("run").invoke(null);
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

    private static List<Integer> maxs(byte[] bytes, String member) {
        int[] max = {-1, -1};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!(name + descriptor).equals(member)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMaxs(int maxStack, int maxLocals) {
                        max[0] = maxStack;
                        max[1] = maxLocals;
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return List.of(max[0], max[1]);
    }

    private static int frames(byte[] bytes, String member) {
        int[] count = {0};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!(name + descriptor).equals(member)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFrame(int type, int numLocal, Object[] local, int numStack, Object[] stack) {
                        count[0]++;
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG);
        return count[0];
    }
}
