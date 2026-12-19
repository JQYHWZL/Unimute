package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.injectAt.MixinMerge;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 合入到<b>接口</b>宿主时，指向宿主自己成员的引用必须是 {@code InterfaceMethodref}——包括
 * {@code invokespecial} 调 private 方法这一档（Java 9 起接口可以有 private 方法，默认/静态方法里
 * 用 {@code invokespecial} 调它就是正确写法）。
 *
 * <p><b>修的是什么</b>：{@code MixinMerge.RemappingMethodVisitor} 在「处理器调自己那个被改名的私有助手」这条
 * 分支上把 {@code itf} 写死成 {@code false}（2026-12-18 前的形态）。宿主是接口时，写出来的是「Methodref 指向
 * 接口成员」——{@code WrittenBytecodeVerification#selfCallFamilyMismatch} 会按
 * {@code WRITTEN_BYTECODE_INVALID} 拒掉，JVM 真跑则是 {@code IncompatibleClassChangeError}。
 *
 * <p><b>证伪（修复前必须原样红）</b>：把 {@code false} 贴回去，本文件的
 * {@link #aPrivateSelfCallMergedIntoAnInterfaceHostIsAnInterfaceReference()} 断言的是
 * {@code itf=true}，那条断言会以「实得 false」红——同一份夹具、同一处断言，只是被改的那一格不同。
 *
 * <p><b>反例</b>：宿主是类时，同一条引用必须仍然是 {@code itf=false}（改宽成「一律 true」会把普通类写坏）。
 */
class InterfacePrivateSelfCallTest {

    private static final String HOST = "bench/IfaceHost";
    private static final String MIXIN = "bench/IfaceMixin";
    private static final String HANDLER = "onRun()V";
    private static final String HELPER = "helper";

    @Test
    void aPrivateSelfCallMergedIntoAnInterfaceHostIsAnInterfaceReference() throws Exception {
        // 夹具写出的宿主先要过 JVM 这一关：接口带 ACC_SUPER 时写出的是 0x621，
        // 下面几条断言照样全绿，而产物一到 defineClass 就 `ClassFormatError: Illegal class modifiers`。
        assertTrue(define(host(true)).isInterface(), "夹具写出的宿主字节必须能被 defineClass 成接口");

        byte[] merged = mergeInto(true);
        assertTrue(define(merged).isInterface(), "合入之后的接口宿主也必须能被 defineClass");
        List<CallSite> calls = callsTo(merged, HELPER);

        assertTrue(!calls.isEmpty(), "合入之后的处理器体里必须留下那条对私有用手的调用：" + calls);
        assertTrue(calls.stream().allMatch(call -> call.isInterface()),
                "宿主是接口，指向它自己成员的引用必须是 InterfaceMethodref（itf=true），"
                        + "实得：" + calls);
        assertTrue(calls.stream().allMatch(call -> call.opcode() == Opcodes.INVOKESPECIAL),
                "接口默认方法里调自己的 private 方法用 invokespecial，实得：" + calls);
    }

    @Test
    void aPrivateSelfCallMergedIntoAClassHostStaysAClassReference() {
        byte[] merged = mergeInto(false);
        List<CallSite> calls = callsTo(merged, HELPER);

        assertTrue(!calls.isEmpty(), "类宿主这一侧同样要留下那条调用：" + calls);
        assertTrue(calls.stream().noneMatch(CallSite::isInterface),
                "宿主是类时引用必须是 Methodref（itf=false）——一律改成 true 会把普通类写坏：" + calls);
    }

    private static byte[] mergeInto(boolean hostIsInterface) {
        MixinMerge.Result result = MixinMerge.mergeHandlers(
                host(hostIsInterface), HOST, mixin(), Set.of(HANDLER), Map.of(),
                Set.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                java.util.function.UnaryOperator.identity(), line -> { });
        assertTrue(result instanceof MixinMerge.Applied,
                "合入被拒：" + (result instanceof MixinMerge.Refused refused ? refused.code() + " " + refused.reason() : result));
        return ((MixinMerge.Applied) result).hostBytes();
    }

    /**
     * 把字节真装进 JVM：每次新建一个装载器，所以同名类可以反复定义。
     *
     * <p>为什么要它：读指令序列只看得到「写了什么」，看不到「这段字节能不能被装」。接口带 {@code ACC_SUPER}
     * 的夹具在这一层之前全绿，是 defineClass 把它打回来的。
     */
    private static Class<?> define(byte[] bytes) throws ClassNotFoundException {
        return new ClassLoader(InterfacePrivateSelfCallTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.replace('.', '/').equals(HOST)) {
                    return defineClass(name, bytes, 0, bytes.length);
                }
                return super.findClass(name);
            }
        }.loadClass(HOST.replace('/', '.'));
    }

    /** 宿主：接口（或同形的类）里有一个 {@code run()V}，合入的处理器挂在这个类上。 */
    private static byte[] host(boolean asInterface) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        // 接口不许带 ACC_SUPER（JVMS 4.1：0x20 只在类上合法）。带上时写出的是 0x621，
        // 断言照样全绿，而 defineClass 报 `ClassFormatError: Illegal class modifiers`。
        writer.visit(Opcodes.V17,
                Opcodes.ACC_PUBLIC | (asInterface ? Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT : Opcodes.ACC_SUPER),
                HOST, null, "java/lang/Object", null);
        if (!asInterface) {
            MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            constructor.visitCode();
            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            constructor.visitInsn(Opcodes.RETURN);
            constructor.visitMaxs(0, 0);
            constructor.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 混入类：一个私有助手 + 一个调它的处理器（合入时助手会被改名搬进宿主）。 */
    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        MethodVisitor helper = writer.visitMethod(Opcodes.ACC_PRIVATE, HELPER, "()V", null, null);
        helper.visitCode();
        helper.visitInsn(Opcodes.RETURN);
        helper.visitMaxs(0, 0);
        helper.visitEnd();

        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PUBLIC, "onRun", "()V", null, null);
        handler.visitCode();
        handler.visitVarInsn(Opcodes.ALOAD, 0);
        handler.visitMethodInsn(Opcodes.INVOKESPECIAL, MIXIN, HELPER, "()V", false);
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static List<CallSite> callsTo(byte[] bytes, String name) {
        List<CallSite> found = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String descriptor, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String invoked, String invokedDescriptor,
                            boolean isInterface) {
                        if (name.equals(invoked) && HOST.equals(owner)) {
                            found.add(new CallSite(opcode, isInterface));
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return List.copyOf(found);
    }

    /** 一条调用点：指令与它引用的常量池种类。 */
    private record CallSite(int opcode, boolean isInterface) {

        @Override
        public String toString() {
            return "opcode=" + opcode + " itf=" + isInterface;
        }
    }
}
