package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientHook;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 世界 tick 两族（{@code START_WORLD_TICK} / {@code END_WORLD_TICK}）**必须落成可见缺口，理由写 no-dispatch-point**。
 *
 * <p>它们与「我们不认识这个 API」是两件事：锚点认得，缺的是「每个 world tick 调一次」的挂点
 * （{@code class_638#tick}）。把白名单从 2 个「补齐」到 4 个而没有挂点，就是「注册被接受、永不被调用」——
 * 那是假绿，比缺功能更难查。
 *
 * <p>两向都要钉住，缺一条这条缺口就还是假绿：
 * <ol>
 *   <li>白名单**保持 2 个**（只放我们真能派发的那两个）——有人把 world tick 加进去，第一条必红；</li>
 *   <li>world tick 的理由含 {@code no-dispatch-point}，而普通白名单外锚点的理由**不含**它（两件事不许同形）。</li>
 * </ol>
 */
class ClientHookWorldTickGapTest {

    @Test
    void theTickWhitelistOnlyCarriesThePointsWeCanDispatch() {
        assertEquals(List.of("END_CLIENT_TICK", "START_CLIENT_TICK"), ClientHook.TICK.points(),
                "白名单只放我们真能派发的两个：world tick 没有挂点，补进来就是假绿");
    }

    @Test
    void worldTickPointsSayNoDispatchPoint() {
        for (String point : List.of("START_WORLD_TICK", "END_WORLD_TICK")) {
            String reason = ClientHookScanner.reasonForPoint(ClientHook.TICK, point);
            assertTrue(reason.contains("no-dispatch-point"),
                    "world tick 的理由必须写清是没有派发点，而不是「不认识」：" + reason);
            assertTrue(reason.contains(point), "理由要点名那个锚点：" + reason);
        }
    }

    @Test
    void anOrdinaryUnknownPointIsNotBlamedOnDispatch() {
        String reason = ClientHookScanner.reasonForPoint(ClientHook.TICK, "SOME_UNKNOWN_PHASE");
        assertFalse(reason.contains("no-dispatch-point"),
                "普通白名单外锚点不许借「没有派发点」这个理由：" + reason);
        assertTrue(reason.contains("白名单"), reason);
    }
}
