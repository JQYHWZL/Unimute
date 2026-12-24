package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code IClientItemExtensions} 的接口注入面真的接进了原版物品渲染路径，且每次被问都留一行记录。
 *
 * <h2>它防的形态</h2>
 *
 * <p>垫片（{@code net/minecraftforge/client/extensions/common/IClientItemExtensions}）按上游语义写好了，
 * 但 {@code dev/unimute/**} 里一度**零消费点**：模组的自定义物品渲染器永远不会被问，玩家看到的是原版模型，
 * 日志里一行都没有。三个地方各自会静默失败，所以三处都钉：
 *
 * <ol>
 *   <li><b>类没登记</b>：钩子类存在、没进 {@code InjectionWiring.BUILTIN_HOOK_CLASSES} —— 引擎不读它；</li>
 *   <li><b>注入点写错</b>：{@code method = "method_23179(...)"} 的名字/描述符与目标类对不上 ——
 *       运行期零匹配按 absent 记，游戏照样起，渲染器永远不被问；</li>
 *   <li><b>处理器没调派发</b>：注入了但方法体调的是别的东西。</li>
 * </ol>
 *
 * <p>第 1、2 条按源码 + 编译视图 jar 的字节核对（{@code libs/minecraft-1.20.1-intermediary.jar} 是编译期
 * 原版视图，「这条方法存在」在这里是硬事实）；第 3 条读处理器自己的字节，认
 * {@code INVOKESTATIC ClientItemExtensionDispatch.render}；最后一条调一次派发的记录出口，
 * 断言自证行真的出现且计数为 1（「被调用一次有记录」）。
 *
 * <p><b>没有覆盖到的</b>：钩子是否真的被应用到运行期的原版类上（那要在真启动里看
 * {@code builtin-site … state=applied}），以及 {@code render(...)} 在真游戏里画出来的像素。
 */
class ClientItemExtensionHookTest {

    private static final String HOOK = "ClientItemExtensionHook";
    private static final String TARGET = "net.minecraft.class_918";
    private static final String INJECTED = "method_23179"
            + "(Lnet/minecraft/class_1799;Lnet/minecraft/class_811;ZLnet/minecraft/class_4587;"
            + "Lnet/minecraft/class_4597;IILnet/minecraft/class_1087;)V";

    private static final Path HOOKS = Path.of("src/main/java/dev/unimute/host/builtin");
    private static final Path WIRING = Path.of("src/main/java/dev/unimute/host/InjectionWiring.java");
    private static final Path CLIENT_JAR = Path.of("libs/minecraft-1.20.1-intermediary.jar");

    @AfterEach
    void clearEvidence() {
        ClientItemExtensionDispatch.resetEvidence();
    }

    @Test
    void hookIsRegisteredAsABuiltinInjectionSource() throws IOException {
        String wiring = Files.readString(WIRING, StandardCharsets.UTF_8);
        assertTrue(wiring.contains("\"dev.unimute.host.builtin." + HOOK + "\""),
                HOOK + " 没有登记进 BUILTIN_HOOK_CLASSES：引擎不会读它，原版永远不会问 IClientItemExtensions");
        assertTrue(wiring.contains("ClientItemExtensionDispatch\", \"render\""),
                "HANDLER_CALLS 里没有登记 ClientItemExtensionDispatch#render：注入前那条 public 自检读不到它");
    }

    @Test
    void hookDeclaresTheTargetAndInjectionPointItClaims() throws IOException {
        Path source = HOOKS.resolve(HOOK + ".java");
        assertTrue(Files.isRegularFile(source), HOOK + " 源文件不存在：" + source);
        String text = Files.readString(source, StandardCharsets.UTF_8);
        assertTrue(text.contains("@Mixin(targets = \"" + TARGET + "\")"),
                HOOK + " 的 @Mixin targets 不是 " + TARGET);
        assertTrue(text.contains("method = RENDER + RENDER_DESCRIPTOR") || text.contains("method = \"" + INJECTED + "\""),
                HOOK + " 没有声明注入点 " + INJECTED);
    }

    @Test
    void injectionPointExistsInTheCompileViewOfTheGame() throws IOException {
        assertTrue(memberExists(TARGET, INJECTED),
                "编译视图里 " + TARGET + " 没有成员 " + INJECTED
                        + "：这条注入点只会在运行期零匹配、按 absent 记，渲染器永远不会被问");
    }

    @Test
    void handlerCallsTheClientItemExtensionDispatch() throws IOException {
        byte[] bytes = readProductClass("dev/unimute/host/builtin/" + HOOK);
        assertTrue(bytes != null, "读不到 " + HOOK + " 的字节：这条判据会变成假绿，所以直接判红");
        boolean[] found = new boolean[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String method, String desc,
                            boolean isInterface) {
                        if (owner.equals("dev/unimute/host/builtin/ClientItemExtensionDispatch")
                                && method.equals("render")) {
                            found[0] = true;
                        }
                    }
                };
            }
        }, 0);
        assertTrue(found[0], HOOK + " 的处理器没有调 ClientItemExtensionDispatch.render：注入了也不会问 IClientItemExtensions");
    }

    @Test
    void oneInvocationLeavesOneRecord() {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            ClientItemExtensionDispatch.recordInvocation(
                    "minecraft:stone", true, "com.example.CustomRenderer");
        } finally {
            System.setOut(original);
        }
        String printed = captured.toString(StandardCharsets.UTF_8);
        assertEquals(1, ClientItemExtensionDispatch.invocations(),
                "调一次派发记录出口，计数必须是 1");
        assertTrue(printed.contains(ClientItemExtensionDispatch.LEDGER + " item=minecraft:stone"
                        + " extension=present customRenderer=com.example.CustomRenderer"),
                "被调用一次必须留下自证行，实际输出：" + printed);
    }

    @Test
    void theSameShapeIsRecordedOnlyOnceButEveryCallCounts() {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            ClientItemExtensionDispatch.recordInvocation("minecraft:dirt", false, null);
            ClientItemExtensionDispatch.recordInvocation("minecraft:dirt", false, null);
        } finally {
            System.setOut(original);
        }
        String printed = captured.toString(StandardCharsets.UTF_8);
        assertEquals(2, ClientItemExtensionDispatch.invocations(),
                "两次调用两次都要计数（节流只节流日志行，不节流事实）");
        long lines = printed.lines().filter(line -> line.contains(ClientItemExtensionDispatch.LEDGER)).count();
        assertEquals(1, lines, "同一（物品, 扩展有无, 渲染器类）只打一行，实际输出：" + printed);
        assertTrue(printed.contains("extension=absent customRenderer=default"),
                "原版物品（没有扩展）也要留下记录，并写明没有自定义渲染器：" + printed);
    }

    // ---------------------------------------------------------------- 判据本体

    private static byte[] readProductClass(String internalName) {
        Path compiled = Path.of(java.net.URI.create(
                dev.unimute.host.InjectionWiring.class.getProtectionDomain().getCodeSource().getLocation().toString()))
                .resolve(internalName + ".class");
        try {
            if (Files.isRegularFile(compiled)) {
                return Files.readAllBytes(compiled);
            }
            try (InputStream in = ClientItemExtensionHookTest.class.getClassLoader()
                    .getResourceAsStream(internalName + ".class")) {
                return in == null ? null : in.readAllBytes();
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException("读不出 " + internalName + " 的字节", unreadable);
        }
    }

    private static boolean memberExists(String internalName, String nameAndDescriptor) {
        int paren = nameAndDescriptor.indexOf('(');
        String name = nameAndDescriptor.substring(0, paren);
        String descriptor = nameAndDescriptor.substring(paren);
        assertTrue(Files.isRegularFile(CLIENT_JAR), "编译视图 jar 不在：" + CLIENT_JAR);
        try (ZipFile zip = new ZipFile(CLIENT_JAR.toFile())) {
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
            throw new UncheckedIOException("读不出编译视图 " + CLIENT_JAR, failed);
        }
    }
}
