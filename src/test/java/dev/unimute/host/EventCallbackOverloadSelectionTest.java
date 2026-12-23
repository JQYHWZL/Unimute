package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.event.EventKind;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 同名多重重载的回调：由**事件对象**决定这一次调哪一条，而不是由 {@code getMethods()} 的返回顺序决定。
 *
 * <p>真实形态：{@code architectury-9.2.14-forge} 的 {@code EventHandlerImplCommon} 有 49 个
 * {@code public static void event(...)}，每个形参一种 Forge 事件类、每个都标 {@code @SubscribeEvent}。
 * 旧判据按「名字 + 形参个数」取第一条，取到哪条看 JVM 顺序：派发
 * {@code server_lifecycle:server_starting} 时形参对不上，抛出加载器自己的 {@code IllegalArgumentException}，
 * 再被记成 {@code MOD_DEFECT/EVENT_DISPATCH_FAILED}——**回调一次都没收到，账还记在模组头上**。
 *
 * <p>两条用例：①同一条订阅键先派两件不同事件、必须各自命中形参正好是那种事件的那一条；
 * ②候选里没有能接受该事件的形参时，不许把事件塞给错的形状，要带码记我方债。
 */
class EventCallbackOverloadSelectionTest {

    private static final String MOD_ID = "probemod";
    private static final String CALLBACKS = "com.example.overload.Callbacks";
    private static final String PICKED = "unimute.overloadprobe.picked";

    @AfterEach
    void clearProbe() {
        System.clearProperty(PICKED);
    }

    @Test
    void eachEventReachesTheOverloadWhoseParameterIsThatEventClass(@TempDir Path directory) throws Exception {
        try (ModClassLoader loader = loader(directory)) {
            HostEvents events = new HostEvents(new ModListenerResolver(Map.of(MOD_ID, loader)));
            events.subscribe(MOD_ID, EventKind.SERVER_STARTING, CALLBACKS, "event");
            events.subscribe(MOD_ID, EventKind.SERVER_STARTED, CALLBACKS, "event");

            HostEvents.Dispatch starting =
                    events.fire(EventKind.SERVER_STARTING, new ServerStartingEvent(null), true);
            assertEquals(0, starting.failures().size(),
                    "挑错重载不许记成模组缺陷（MOD_DEFECT/EVENT_DISPATCH_FAILED）：" + starting.failures());
            assertEquals(1, starting.delivered().size(), "起服事件必须交给 event(ServerStartingEvent)");
            assertEquals("server-starting", System.getProperty(PICKED),
                    "跑起来的必须是形参正好是 ServerStartingEvent 的那一条");

            HostEvents.Dispatch started = events.fire(EventKind.SERVER_STARTED, new ServerStartedEvent(null), true);
            assertEquals(0, started.failures().size(), started.failures().toString());
            assertEquals(1, started.delivered().size(), "收服完成事件必须交给 event(ServerStartedEvent)");
            assertEquals("server-started", System.getProperty(PICKED));
        }
    }

    @Test
    void aCallbackShapeThatCannotAcceptTheEventIsACodedLoaderGapNotTheModsDefect(@TempDir Path directory)
            throws Exception {
        try (ModClassLoader loader = loader(directory)) {
            HostEvents events = new HostEvents(new ModListenerResolver(Map.of(MOD_ID, loader)));
            events.subscribe(MOD_ID, EventKind.SERVER_STARTING, CALLBACKS, "onlyTick");

            HostEvents.Dispatch dispatched =
                    events.fire(EventKind.SERVER_STARTING, new ServerStartingEvent(null), true);

            assertEquals(0, dispatched.failures().size(),
                    "回调形状对不上是我们解析的债，不许按模组缺陷拒绝：" + dispatched.failures());
            assertEquals(1, dispatched.unresolved().size(), "接不上的订阅必须留在 unresolved 栏，不许静默少调用");
            assertEquals(0, dispatched.delivered().size());
            assertTrue(dispatched.unresolved().get(0).callbackMethod().equals("onlyTick"),
                    "缺口行要点名那条订阅：" + dispatched.unresolved());
        }
    }

    private static ModClassLoader loader(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(CALLBACKS.replace('.', '/') + ".class", callbacks());
        Path jar = ModJarBuilder.write(directory, "overload-probe.jar", entries);
        return ModClassLoader.open(MOD_ID, jar, EventCallbackOverloadSelectionTest.class.getClassLoader());
    }

    /**
     * 合成 {@code Callbacks}：三条同名 {@code event(...)}（各形参一种事件类）+ 一条只有 tick 形态的
     * {@code onlyTick(...)}。方法体只有一次 {@code System.setProperty}，用来观察「哪一条真的跑了」。
     */
    private static byte[] callbacks() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                CALLBACKS.replace('.', '/'), null, "java/lang/Object", null);
        propertySetter(writer, "event", "Lnet/minecraftforge/event/server/ServerStartingEvent;", "server-starting");
        propertySetter(writer, "event", "Lnet/minecraftforge/event/server/ServerStartedEvent;", "server-started");
        propertySetter(writer, "event", "Lnet/minecraftforge/event/TickEvent$ServerTickEvent;", "server-tick");
        propertySetter(writer, "onlyTick", "Lnet/minecraftforge/event/TickEvent$ServerTickEvent;", "only-tick");
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void propertySetter(ClassWriter writer, String name, String parameter, String value) {
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, "(" + parameter + ")V", null, null);
        method.visitCode();
        method.visitLdcInsn(PICKED);
        method.visitLdcInsn(value);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "setProperty",
                "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false);
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(2, 1);
        method.visitEnd();
    }
}
