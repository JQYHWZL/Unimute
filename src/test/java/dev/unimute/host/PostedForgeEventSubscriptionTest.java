package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「我们真的 post 过这个事件」必须让缺口消失；「真的没人 post」必须仍然记缺口。
 *
 * <p>来由：垫片自己会投递一大批 Forge 事件（`ForgeEventFactory` 的 tick/render、`ForgeHooks` 的
 * living tick、`RegistryBridge` 反射投递的 `FMLCommonSetupEvent`…），而订阅扫描器只认六条
 * `EventKind` 投影，于是**已经在派发的事件**也被记成 `EVENT_UNMAPPED` —— 账本朝悲观方向说谎。
 *
 * <p>两个方向同钉，唯一变量是「这个事件在我们仓里有没有投递点」：
 *
 * <ul>
 *   <li>有投递点（{@code FMLCommonSetupEvent}）→ **不产** `EVENT_UNMAPPED`；</li>
 *   <li>没有投递点（{@code InputEvent$Key}）→ **仍产** `EVENT_UNMAPPED`（不许因为「类型有垫片」就放行）。</li>
 * </ul>
 */
class PostedForgeEventSubscriptionTest {

    private static final String POSTED = "net/minecraftforge/fml/event/lifecycle/FMLCommonSetupEvent";
    /**
     * 「真的没人投递」的样本：{@code RenderLevelStageEvent} 属于渲染面，仓里没有任何
     * {@code post(new RenderLevelStageEvent…)} 调用，也不在任何一张投递表里。
     *
     * <p><b>2026-12-20 第二次换样本</b>：上一条样本是 {@code InputEvent$Key}，它在这一轮接上了真投递
     * （{@code host/builtin/InputKeyHook} 注入 {@code KeyboardHandler#keyPress} 的 HEAD，投递点在
     * {@code InputKeyDispatch}，见 {@code DispatchSites}）。拿一条**已经派发**的事件当「没人投递」的样本，
     * 会把已经生效的功能判成缺口——那是账本朝悲观方向说谎。判据不变，样本换代：
     * 与上一次（{@code FMLClientSetupEvent} → {@code InputEvent$Key}）同一条裁定——换样本，不许为了迁就
     * 用例而不打开投递。
     */
    private static final String NOT_POSTED = "net/minecraftforge/client/event/RenderLevelStageEvent";

    @Test
    void aPostedEventStopsBeingAGap() throws IOException {
        assertTrue(PostedForgeEvents.isPosted(POSTED), "表里必须有这一条（投递点在 RegistryBridge:937）");

        HostRunner.ModDeclarations declarations = scan("probemod", POSTED);
        List<String> gapDetails = declarations.events().stream()
                .flatMap(scan -> scan.unmapped().stream())
                .map(unmapped -> unmapped.reason() + " " + unmapped.shape())
                .toList();
        assertFalse(
                gapDetails.stream().anyMatch(detail -> detail.contains("FMLCommonSetupEvent")),
                "已经投递过的事件不许再记成没承载：" + gapDetails);
    }

    @Test
    void anEventNobodyPostsStillCountsAsAGap() throws IOException {
        assertEquals("", PostedForgeEvents.siteOf(NOT_POSTED), "这一条本来就没有投递点，不许混进表");

        HostRunner.ModDeclarations declarations = scan("probemod", NOT_POSTED);
        List<String> gapDetails = declarations.events().stream()
                .flatMap(scan -> scan.unmapped().stream())
                .map(unmapped -> unmapped.reason() + " " + unmapped.shape())
                .toList();
        assertTrue(
                gapDetails.stream().anyMatch(detail -> detail.contains("RenderLevelStageEvent")),
                "没人 post 的事件必须仍然记缺口（放行它就是假绿）：" + gapDetails);
    }

    private static HostRunner.ModDeclarations scan(String modId, String eventType) throws IOException {
        Path directory = Files.createTempDirectory("posted-event");
        String descriptor = "{\"schemaVersion\":1,\"id\":\"" + modId + "\",\"version\":\"1.0.0\"}";
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", descriptor.getBytes(StandardCharsets.UTF_8));
        entries.put("com/example/Probe.class", subscriberClass(eventType));
        Path jar = ModJarBuilder.write(directory, modId + ".jar", entries);
        Map<String, Path> jars = Map.of(modId + ".jar", jar);
        UmIrModHolder holder = new UmIrModHolder(modId);
        return HostRunner.declarationsOf(List.of(holder.mod()), jars).get(modId);
    }

    /** 一条 {@code @SubscribeEvent}：形参类型就是订阅的事件。 */
    private static byte[] subscriberClass(String eventType) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/example/Probe", null, "java/lang/Object", null);
        MethodVisitor handler = writer.visitMethod(
                Opcodes.ACC_PUBLIC, "onEvent", "(L" + eventType.replace('.', '/') + ";)V", null, null);
        AnnotationVisitor subscribe = handler.visitAnnotation("Lnet/minecraftforge/eventbus/api/SubscribeEvent;", true);
        subscribe.visitEnd();
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 2);
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 最小 {@link dev.unimute.ir.UmIr.Mod} 包装（测试只需要 id 与制品名）。 */
    private record UmIrModHolder(String modId) {
        dev.unimute.ir.UmIr.Mod mod() {
            return new dev.unimute.ir.UmIr.Mod(
                    dev.unimute.ir.UmIr.VERSION,
                    "fabric",
                    dev.unimute.ir.UmIr.Side.BOTH,
                    new dev.unimute.ir.UmIr.Artifact(modId + ".jar", "0".repeat(64), 1L),
                    new dev.unimute.ir.UmIr.Identity(modId, "1.0.0", modId, List.of(), List.of()),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of());
        }
    }
}
