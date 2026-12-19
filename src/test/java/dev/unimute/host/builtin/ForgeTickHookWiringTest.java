package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.EventDispatch;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 六条 Forge 派发钩子的接线证明：**注册了、注入点存在、处理器真的调了那个投递方法、派发计数真的涨**。
 *
 * <h2>它防的形态</h2>
 *
 * <p>审计 H12 的发现不是「钩子写得不对」，而是「钩子根本不存在」：{@code ForgeEventFactory} 里
 * {@code onPreServerTick} / {@code onPreLevelTick} / {@code onPlayerPreTick} / {@code onRenderTickStart} /
 * {@code firePlayerLoggedIn} 这些投递方法全仓**零调用方**，于是订阅了对应事件的模组永远收不到，
 * 而「已投递」表上写着派发过。
 *
 * <p>接线有三个各自会静默失败的地方，所以三处都钉：
 *
 * <ol>
 *   <li><b>类没登记</b>：钩子类存在、没进 {@code InjectionWiring.BUILTIN_HOOK_CLASSES} —— 引擎不会去读它，
 *       字节根本不会被改写，日志里连一条 {@code absent} 都没有；</li>
 *   <li><b>注入点写错</b>：{@code method = "method_xxx(...)"} 里的名字/描述符与目标类里的成员对不上 ——
 *       引擎按「零匹配」记 {@code builtin-site state=absent}，游戏照样起，事件永远不发；</li>
 *   <li><b>处理器没调投递方法</b>：注入了、也算 APPLIED，但方法体里调的是别的东西（或复制粘贴漏改）。</li>
 * </ol>
 *
 * <p>第 1、2 条按源码 + 编译视图 jar 的字节核对（{@code libs/minecraft-1.20.1-intermediary.jar} 就是
 * 我们编译期的原版视图，所以「这条方法存在」在这里是硬事实，不是印象）；第 3 条读处理器自己的字节，
 * 认 {@code INVOKESTATIC ForgeEventFactory.<方法名>}。第 4 条用真派发验一次：登记一个订阅者，
 * 调一次投递方法，{@code EventDispatch.deliveredCount()} 必须涨——这验的是「注册 + 派发」整条链，
 * 而不是「我们写过一行代码」。
 *
 * <p><b>没有覆盖到的</b>：钩子是否真的被 Mixin 应用到运行期的原版类上（那要在真启动里看
 * {@code builtin-site … state=applied}）。本用例能保证的是「名字与名字指的东西一致」，
 * 「引擎真的落地了」仍以启动日志为准。
 */
class ForgeTickHookWiringTest {

    /** 一条接线：钩子类 → 目标类 / 注入方法 / 处理器应当调的投递方法。 */
    private record Wiring(String hook, String target, String injected, String dispatched) {}

    private static final List<Wiring> WIRINGS = List.of(
            new Wiring("PlayerTickHook", "net.minecraft.class_1309", "method_5773()V",
                    "onPlayerPreTick"),
            new Wiring("ClientLevelTickHook", "net.minecraft.class_638",
                    "method_8441(Ljava/util/function/BooleanSupplier;)V", "onPreLevelTick"),
            new Wiring("ServerLevelTickHook", "net.minecraft.class_3218",
                    "method_18765(Ljava/util/function/BooleanSupplier;)V", "onPreLevelTick"),
            new Wiring("ServerTickHook", "net.minecraft.server.MinecraftServer",
                    "method_3748(Ljava/util/function/BooleanSupplier;)V", "onPreServerTick"),
            new Wiring("RenderTickHook", "net.minecraft.class_310", "method_1523(Z)V", "onRenderTickStart"),
            new Wiring("PlayerLoggedInHook", "net.minecraft.class_3324",
                    "method_14570(Lnet/minecraft/class_2535;Lnet/minecraft/class_3222;)V",
                    "firePlayerLoggedIn"));

    private static final Path HOOKS = Path.of("src/main/java/dev/unimute/host/builtin");
    private static final Path WIRING = Path.of("src/main/java/dev/unimute/host/InjectionWiring.java");
    private static final Path CLIENT_JAR = Path.of("libs/minecraft-1.20.1-intermediary.jar");

    @BeforeEach
    @AfterEach
    void clearBus() {
        EventDispatch.reset();
    }

    @Test
    void everyHookIsRegisteredAsABuiltinInjectionSource() throws IOException {
        String wiring = Files.readString(WIRING, StandardCharsets.UTF_8);
        for (Wiring w : WIRINGS) {
            assertTrue(wiring.contains("\"dev.unimute.host.builtin." + w.hook() + "\""),
                    w.hook() + " 没有登记进 BUILTIN_HOOK_CLASSES：引擎不会读它，注入点一次都不会被应用");
        }
    }

    @Test
    void everyHookDeclaresTheTargetAndInjectionPointItClaims() throws IOException {
        for (Wiring w : WIRINGS) {
            Path source = HOOKS.resolve(w.hook() + ".java");
            assertTrue(Files.isRegularFile(source), w.hook() + " 源文件不存在：" + source);
            String text = Files.readString(source, StandardCharsets.UTF_8);
            assertTrue(text.contains("@Mixin(targets = \"" + w.target() + "\")"),
                    w.hook() + " 的 @Mixin targets 不是 " + w.target());
            assertTrue(text.contains("method = \"" + w.injected() + "\""),
                    w.hook() + " 没有声明注入点 " + w.injected());
        }
    }

    @Test
    void everyInjectionPointExistsInTheCompileViewOfTheGame() {
        for (Wiring w : WIRINGS) {
            assertTrue(memberExists(w.target(), w.injected()),
                    "编译视图里 " + w.target() + " 没有成员 " + w.injected()
                            + "：这条注入点只会在运行期零匹配，按 absent 记，而事件永远不会发");
        }
    }

    @Test
    void everyHandlerCallsItsDispatchMethod() throws IOException {
        for (Wiring w : WIRINGS) {
            byte[] bytes = readProductClass("dev/unimute/host/builtin/" + w.hook());
            assertTrue(bytes != null, "读不到 " + w.hook() + " 的字节：这条判据会变成假绿，所以直接判红");
            boolean[] found = new boolean[1];
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                        String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String method, String desc,
                                boolean isInterface) {
                            if (owner.equals("net/minecraftforge/event/ForgeEventFactory")
                                    && method.equals(w.dispatched())) {
                                found[0] = true;
                            }
                        }
                    };
                }
            }, 0);
            assertTrue(found[0], w.hook() + " 的处理器没有调 ForgeEventFactory." + w.dispatched()
                    + "()：注入了也不会派发");
        }
    }

    @Test
    void theRatherTouchableEventsReallyReachASubscriber() {
        Ticker ticker = new Ticker();
        EventDispatch.register(ticker);
        int before = EventDispatch.deliveredCount();

        ForgeEventFactory.onPreServerTick(() -> true, null);
        ForgeEventFactory.onPostServerTick(() -> true, null);
        ForgeEventFactory.onRenderTickStart(0.5f);
        ForgeEventFactory.onRenderTickEnd(0.5f);

        assertEquals(4, EventDispatch.deliveredCount() - before,
                "投递方法调了，订阅者必须真的收到：收到的条数为 0 说明这条链是断的");
        assertEquals(2, ticker.serverTicks, "服务端 tick 的 START/END 各一次");
        assertEquals(2, ticker.renderTicks, "渲染 tick 的 START/END 各一次");
    }

    @Test
    void anEventNobodySubscribesToDeliversNothing() {
        int before = EventDispatch.deliveredCount();
        ForgeEventFactory.onPreServerTick(() -> true, null);
        assertEquals(0, EventDispatch.deliveredCount() - before,
                "没有订阅者时交付数不许动——否则计数会变成「我们发过」的假证据");
    }

    /** 订阅者：两条 tick 各计一次，用来验「调了投递方法，订阅者真的收到」。 */
    public static final class Ticker {
        int serverTicks;
        int renderTicks;

        @SubscribeEvent
        public void onServer(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
            serverTicks++;
        }

        @SubscribeEvent
        public void onRender(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
            renderTicks++;
        }
    }

    // ---------------------------------------------------------------- 判据本体

    /** 读一个产品类的字节：优先编译产物目录，读不到回落 classpath；两条都读不到返回 {@code null}。 */
    private static byte[] readProductClass(String internalName) {
        Path compiled = Path.of(java.net.URI.create(
                dev.unimute.host.InjectionWiring.class.getProtectionDomain().getCodeSource().getLocation().toString()))
                .resolve(internalName + ".class");
        try {
            if (Files.isRegularFile(compiled)) {
                return Files.readAllBytes(compiled);
            }
            try (InputStream in = ForgeTickHookWiringTest.class.getClassLoader()
                    .getResourceAsStream(internalName + ".class")) {
                return in == null ? null : in.readAllBytes();
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException("读不出 " + internalName + " 的字节", unreadable);
        }
    }

    /** {@code name+descriptor} 形态的成员在编译视图 jar 里存不存在。 */
    private static boolean memberExists(String internalName, String nameAndDescriptor) {
        int paren = nameAndDescriptor.indexOf('(');
        String name = nameAndDescriptor.substring(0, paren);
        String descriptor = nameAndDescriptor.substring(paren);
        Path jar = CLIENT_JAR;
        assertTrue(Files.isRegularFile(jar), "编译视图 jar 不在：" + jar);
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(internalName.replace('.', '/') + ".class");
            assertTrue(entry != null, "编译视图里没有类 " + internalName);
            byte[] bytes;
            try (InputStream in = zip.getInputStream(entry)) {
                bytes = in.readAllBytes();
            }
            Map<String, Boolean> seen = new LinkedHashMap<>();
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String method, String desc, String signature,
                        String[] exceptions) {
                    seen.put(method + desc, true);
                    return null;
                }
            }, ClassReader.SKIP_CODE);
            return seen.containsKey(name + descriptor);
        } catch (IOException failed) {
            throw new UncheckedIOException("读编译视图失败：" + jar, failed);
        }
    }
}
