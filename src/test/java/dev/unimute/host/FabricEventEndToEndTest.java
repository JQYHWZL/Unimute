package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 端到端（不经人手交 listener）：**扫描生成的模组类 → 得到的 Registration → 派发 → 回调体真的被执行**。
 *
 * <p>反例不是口头承诺，同一条链上换一个唯一变量就跑红：
 * <ol>
 *   <li>把事件键换掉 → 回调计数仍是 0（键过滤是载荷，不是摆设）；</li>
 *   <li>事件对象没有 {@code invoker()} → 计数 0 且落 skipped（真正调 listener 的是 {@code invoker()}，
 *       不是我们自己的反射循环）。</li>
 * </ol>
 */
class FabricEventEndToEndTest {

    private static final AtomicInteger CALLS = new AtomicInteger();

    private static final String HOLDER =
            "net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents";
    private static final String FAKE_EVENT = "dev/unimute/host/FabricEventEndToEndTest$FakeEvent";
    private static final String NO_INVOKER_EVENT = "dev/unimute/host/FabricEventEndToEndTest$NoInvokerEvent";

    /** 假的事件对象：{@code invoker()} 就是 fabric-api 把 listener 数组跑一遍的地方。 */
    public static final class FakeEvent {
        public void invoker() {
            CALLS.incrementAndGet();
        }
    }

    /** 没有 {@code invoker()} 的事件对象：用来证明「计数器没涨」不是因为别的环节。 */
    public static final class NoInvokerEvent {}

    public static final class Events {
        public static final FakeEvent STARTED = new FakeEvent();
        public static final NoInvokerEvent BROKEN = new NoInvokerEvent();
    }

    @Test
    void aScannedRegistrationReachesTheCallbackBody() throws Exception {
        CALLS.set(0);
        Class<?> holder = load("JOIN", FAKE_EVENT);
        FabricEventScanner.Scan scan = FabricEventScanner.scan(Map.of("demo.Mod", generatedMod("JOIN")));
        assertEquals(1, scan.registrations().size(), "扫描器必须给出这条登记：" + scan.registrations());

        FabricEventDispatch.Outcome outcome = FabricEventDispatch.fire(
                scan.registrations(), "player:join", name -> holder);

        assertEquals(1, CALLS.get(), "注册 → 派发 → 回调体必须真的被执行：" + outcome);
        assertEquals(1, outcome.fired().size(), outcome.toString());
    }

    @Test
    void theEventKeyIsLoadBearing() throws Exception {
        CALLS.set(0);
        Class<?> holder = load("JOIN", FAKE_EVENT);
        FabricEventScanner.Scan scan = FabricEventScanner.scan(Map.of("demo.Mod", generatedMod("JOIN")));

        FabricEventDispatch.Outcome outcome = FabricEventDispatch.fire(
                scan.registrations(), "server_lifecycle:server_started", name -> holder);

        assertEquals(0, CALLS.get(), "不是这个事件键时不许点着：" + outcome);
        assertTrue(outcome.fired().isEmpty(), outcome.toString());
    }

    @Test
    void withoutInvokerTheBodyNeverRuns() throws Exception {
        CALLS.set(0);
        Class<?> holder = load("JOIN", NO_INVOKER_EVENT);
        FabricEventScanner.Scan scan = FabricEventScanner.scan(Map.of("demo.Mod", generatedMod("JOIN")));

        FabricEventDispatch.Outcome outcome = FabricEventDispatch.fire(
                scan.registrations(), "player:join", name -> holder);

        assertEquals(0, CALLS.get(), "没有 invoker() 就不可能调到 listener：" + outcome);
        assertEquals(1, outcome.skipped().size(), "点不着必须留一行：" + outcome);
        assertTrue(outcome.skipped().get(0).contains("invoker"), outcome.skipped().get(0));
    }

    /** 生成一个模组类：{ static { <白名单容器>.<field>.register(lambda) }} —— 与真实模组同形。 */
    private static byte[] generatedMod(String field) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/Mod", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, HOLDER, field, "Ljava/lang/Object;");
        method.visitInvokeDynamicInsn("accept", "()Ljava/lang/Object;",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                                + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                                + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                Type.getType("(Ljava/lang/Object;)V"),
                new Handle(Opcodes.H_INVOKESTATIC, "dev/unimute/host/FabricEventEndToEndTest", "onTick", "()V", false),
                Type.getType("()V"));
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, HOLDER, "register", "(Ljava/lang/Object;)V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 造一个**白名单里真有**的事件容器：静态字段装一个假事件对象，字段名由用例指定。 */
    private static byte[] holder(String field, String valueClass) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, HOLDER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, field, "Ljava/lang/Object;", null, null).visitEnd();
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        init.visitCode();
        init.visitTypeInsn(Opcodes.NEW, valueClass);
        init.visitInsn(Opcodes.DUP);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, valueClass, "<init>", "()V", false);
        init.visitFieldInsn(Opcodes.PUTSTATIC, HOLDER, field, "Ljava/lang/Object;");
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 同一个加载器里定义模组类与它的白名单容器，然后加载模组类。 */
    private static Class<?> load(String field, String valueClass) {
        byte[] mod = generatedMod(field);
        byte[] holder = holder(field, valueClass);
        ClassLoader loader = new ClassLoader(FabricEventEndToEndTest.class.getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if ("demo.Mod".equals(name)) {
                    return defineClass(name, mod, 0, mod.length);
                }
                if (HOLDER.replace('/', '.').equals(name)) {
                    return defineClass(name, holder, 0, holder.length);
                }
                throw new ClassNotFoundException(name);
            }
        };
        try {
            return loader.loadClass(HOLDER.replace('/', '.'));
        } catch (ClassNotFoundException absent) {
            throw new IllegalStateException("生成的容器类加载不了", absent);
        }
    }
}
