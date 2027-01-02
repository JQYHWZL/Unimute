package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientHook;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 世界 tick 两族（{@code START_WORLD_TICK} / {@code END_WORLD_TICK}）**已进白名单且有真派发点**。
 *
 * <p>2027-01-02：此前两族按 {@code reason=no-dispatch-point} 记缺口（锚点认得、注册被接受、永不调用）。
 * 现在派发点落地：{@code host/builtin/ClientWorldTickHook} 注入 {@code class_638#method_18116}
 * （{@code ClientLevel#tickEntities}）的 HEAD / RETURN，与上游 {@code ClientWorldMixin} 同一位置，
 * 由 {@code ClientTickDispatch} 派发（{@code client-tick point=START_WORLD_TICK …} 自证行同一族）。
 *
 * <p>两向都要钉住，缺一条就还是假绿：
 * <ol>
 *   <li>白名单里四个锚点都在（含世界 tick 两族）——有人把它删回去，第一条必红；</li>
 *   <li>钩子文件真的声明了那个 {@code @Mixin} 目标与注入点，且处理器调了派发常量——只进白名单而没有挂点
 *       就是「注册被接受、永不被调用」。</li>
 * </ol>
 */
class ClientHookWorldTickGapTest {

    private static final Path HOOK =
            Path.of("src/main/java/dev/unimute/host/builtin/ClientWorldTickHook.java");

    @Test
    void theTickWhitelistOnlyCarriesThePointsWeCanDispatch() {
        assertEquals(
                List.of("END_CLIENT_TICK", "END_WORLD_TICK", "START_CLIENT_TICK", "START_WORLD_TICK"),
                ClientHook.TICK.points(),
                "白名单只放我们真能派发的四个：客户端 tick 两族 + 世界 tick 两族（后者挂 class_638#method_18116）");
    }

    @Test
    void worldTickPointsSayNoDispatchPoint() throws IOException {
        for (String point : List.of("START_WORLD_TICK", "END_WORLD_TICK")) {
            assertTrue(ClientHook.TICK.supportsPoint(point),
                    "世界 tick 锚点必须在白名单里（今天已有派发点）: " + point);
        }
        String hook = Files.readString(HOOK, StandardCharsets.UTF_8);
        assertTrue(hook.contains("@Mixin(targets = \"net.minecraft.class_638\")"),
                "世界 tick 钩子的目标类是 class_638: " + HOOK);
        assertTrue(hook.contains("method = \"method_18116()V\""),
                "世界 tick 钩子的注入点是 ClientLevel#tickEntities（method_18116()V）: " + HOOK);
        assertTrue(hook.contains("ClientTickDispatch.START_WORLD") && hook.contains("ClientTickDispatch.END_WORLD"),
                "头部处理器必须调 START_WORLD、尾部处理器必须调 END_WORLD: " + HOOK);
    }

    @Test
    void anOrdinaryUnknownPointIsNotBlamedOnDispatch() {
        String reason = ClientHookScanner.reasonForPoint(ClientHook.TICK, "SOME_UNKNOWN_PHASE");
        assertFalse(reason.contains("no-dispatch-point"),
                "普通白名单外锚点不许借「没有派发点」这个理由：" + reason);
        assertTrue(reason.contains("白名单"), reason);
    }
}
