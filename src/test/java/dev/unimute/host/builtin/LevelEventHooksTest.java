package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.EventDispatch;
import dev.unimute.host.HostClassLoader;
import dev.unimute.host.InjectionWiring;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.class_1936;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code LevelEvent$Load}/{@code LevelEvent$Unload} 这一对的判据：**钩子登记了、注入点真的落在原版的
 * 构造器 RETURN 与 {@code Minecraft#setLevel} HEAD 上、投递走的是产品那条真派发、订阅者真的收到事件。**
 *
 * <h2>四条各自会静默失败的判据</h2>
 *
 * <ol>
 *   <li><b>没登记</b>：钩子类存在、没进 {@code InjectionWiring.BUILTIN_HOOK_CLASSES}——引擎不读它，
 *       字节不改写，日志里连一条 {@code absent} 都没有；</li>
 *   <li><b>注入点写错</b>：{@code method = "<init>(…)"} 或 {@code method_1481(…)} 的描述符对不上原版成员，
 *       引擎按零匹配/拒绝记，游戏照样起，事件永远不发；</li>
 *   <li><b>投递没接上</b>：钩子调了 {@code LevelEventDispatch}，但那个方法没把事件交给 {@code EventDispatch}——
 *       订阅者静默收不到；</li>
 *   <li><b>对象错</b>：订阅者拿到的必须是投递进去的那个关卡对象，不是 null、不是别的实例。</li>
 * </ol>
 *
 * <p>第 1、2 条走产品自己的装配路径 {@link InjectionWiring#apply}，在**真实 intermediary 客户端 jar** 上
 * 断言两处站点 {@code state=applied}——这与 {@code CommandRegisterHookTest} 同一档，比合成夹具更硬：
 * 它证明描述符与真实成员逐字对得上。第 3、4 条用真 {@code EventDispatch} 派发一次、订阅者收一次。
 */
class LevelEventHooksTest {

    private static final String VANILLA_JAR = "libs/minecraft-1.20.1-intermediary.jar";
    private static final String LOAD_HOOK = "dev.unimute.host.builtin.LevelLoadHook";
    private static final String UNLOAD_HOOK = "dev.unimute.host.builtin.LevelUnloadHook";
    private static final String CLIENT_LEVEL = "net.minecraft.class_638";
    private static final String MINECRAFT = "net.minecraft.class_310";

    private static final String CLIENT_LEVEL_CTOR =
            "<init>(Lnet/minecraft/class_634;Lnet/minecraft/class_638$class_5271;Lnet/minecraft/class_5321;"
                    + "Lnet/minecraft/class_6880;IILjava/util/function/Supplier;Lnet/minecraft/class_761;ZJ)V";

    /** 订阅者：按自己的形参类型收；类型不对 {@code EventDispatch} 根本不会调它。 */
    public static final class Recorder {

        static final List<String> SEEN = new ArrayList<>();
        static Object loadLevel;
        static Object unloadLevel;

        @SubscribeEvent
        public void onLoad(LevelEvent.Load event) {
            SEEN.add("load");
            loadLevel = event.getLevel();
        }

        @SubscribeEvent
        public void onUnload(LevelEvent.Unload event) {
            SEEN.add("unload");
            unloadLevel = event.getLevel();
        }
    }

    @BeforeEach
    @AfterEach
    void reset() {
        EventDispatch.reset();
        Recorder.SEEN.clear();
        Recorder.loadLevel = null;
        Recorder.unloadLevel = null;
    }

    @Test
    void bothHooksAreRegisteredAndLandOnTheRealVanillaMembers() throws Exception {
        String wiring = Files.readString(Path.of("src/main/java/dev/unimute/host/InjectionWiring.java"),
                StandardCharsets.UTF_8);
        assertTrue(wiring.contains("\"" + LOAD_HOOK + "\""),
                "LevelLoadHook 没登记进 BUILTIN_HOOK_CLASSES：引擎不会读它，注入点一次都不会被应用");
        assertTrue(wiring.contains("\"" + UNLOAD_HOOK + "\""),
                "LevelUnloadHook 没登记进 BUILTIN_HOOK_CLASSES：引擎不会读它，注入点一次都不会被应用");

        assertTrue(memberExists(CLIENT_LEVEL, CLIENT_LEVEL_CTOR),
                "编译视图 " + CLIENT_LEVEL + " 里没有构造器 " + CLIENT_LEVEL_CTOR + "：Load 永远发不出");
        assertTrue(memberExists(MINECRAFT, "method_1481(Lnet/minecraft/class_638;)V"),
                "编译视图 " + MINECRAFT + " 里没有 method_1481(ClientLevel)V：Unload 永远发不出");

        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(), Map.of(), HostClassLoader.readClasses(Path.of(VANILLA_JAR)));

        assertApplied(applied, LOAD_HOOK, CLIENT_LEVEL + "#<init>");
        assertApplied(applied, UNLOAD_HOOK, MINECRAFT + "#method_1481");
    }

    @Test
    void aSubscriberReceivesLoadAndUnloadThroughTheRealDispatch() {
        EventDispatch.register(new Recorder());
        class_1936 firstLevel = levelAccessor();
        class_1936 secondLevel = levelAccessor();

        LevelEventDispatch.loaded(firstLevel);
        LevelEventDispatch.unloaded(secondLevel);

        assertEquals(List.of("load", "unload"), Recorder.SEEN, "两条事件都必须真的送到订阅者");
        assertSame(firstLevel, Recorder.loadLevel, "Load 订阅者拿到的必须是投递进去的新关卡");
        assertSame(secondLevel, Recorder.unloadLevel, "Unload 订阅者拿到的必须是投递进去的旧关卡");
    }

    @Test
    void postingWithNoSubscriberNeitherThrowsNorDelivers() {
        // 反例：没人订阅时投递既不抛，也不静默记成「已送达」——只在「有人订阅」时才不出错的路径，玩家首帧就会被它打断。
        LevelEventDispatch.loaded(levelAccessor());
        LevelEventDispatch.unloaded(levelAccessor());
        assertTrue(Recorder.SEEN.isEmpty(), "没人订阅时不该有任何回调");
    }

    // ---------------------------------------------------------------- 工具

    private static void assertApplied(InjectionWiring.Applied applied, String hook, String target) {
        String line = applied.builtinSites().stream()
                .filter(candidate -> candidate.contains("mixin=" + hook))
                .findFirst()
                .orElseThrow(() -> new AssertionError("内置站点里没有 " + hook + "：" + applied.builtinSites()));
        assertTrue(line.contains("target=" + target),
                hook + " 的落点应是 " + target + "，实际：" + line);
        assertTrue(line.contains("state=applied"),
                hook + " 在真实原版字节上没有落上（state 不是 applied）：" + line);
    }

    /** 一个不做任何事的 {@code LevelAccessor} 实例：{@code LevelEvent} 只要求它非空。 */
    private static class_1936 levelAccessor() {
        return (class_1936) Proxy.newProxyInstance(
                LevelEventHooksTest.class.getClassLoader(),
                new Class<?>[] {class_1936.class},
                (proxy, method, args) -> defaultValue(method.getReturnType()));
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == double.class) {
            return 0.0d;
        }
        if (type == float.class) {
            return 0.0f;
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == char.class) {
            return (char) 0;
        }
        return 0;
    }

    private static boolean memberExists(String internalName, String nameAndDescriptor) throws Exception {
        int paren = nameAndDescriptor.indexOf('(');
        String name = nameAndDescriptor.substring(0, paren);
        String descriptor = nameAndDescriptor.substring(paren);
        Path jar = Path.of(VANILLA_JAR);
        assertTrue(Files.isRegularFile(jar), "编译视图 jar 不在：" + jar);
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(internalName.replace('.', '/') + ".class");
            if (entry == null) {
                return false;
            }
            byte[] bytes;
            try (InputStream in = zip.getInputStream(entry)) {
                bytes = in.readAllBytes();
            }
            return new String(bytes, StandardCharsets.ISO_8859_1).contains(name + descriptor);
        }
    }
}
