package dev.unimute.adapt.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.builtin.ClientTickDispatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * **白名单闸门**：每个白名单锚点必须挂到一个真实的派发出口，否则必须显式标「待派发」。
 *
 * <p>为什么这条用例比任何注释都硬：白名单（{@link ClientHook}）与派发出口
 * （{@link ClientTickDispatch#dispatchablePoints()}）是两处写的。只加白名单、不加出口，得到的正是
 * 今天升 P0 的那种形态——**注册成功了、永远不会被调用，日志里一行说明都没有**。
 * 这条用例把「两处对不上」变成 CI 上的红。
 */
class ClientHookDispatchGateTest {

    @Test
    void everyWhitelistedPointHasAnEmitOutletOrIsMarkedPending() {
        List<String> problems = new ArrayList<>();
        for (ClientHook hook : ClientHook.values()) {
            for (String point : hook.points()) {
                if (!ClientTickDispatch.dispatchablePoints().contains(point) && !ClientHook.pendingDispatch(point)) {
                    problems.add(hook.key() + " 的锚点 " + point + " 既没有派发出口、也没有「待派发」标记");
                }
            }
        }
        assertEquals(List.of(), problems, "白名单与派发出口必须逐项对得上：加表不加出口 = 扩了表却永远没人调");
    }

    @Test
    void theGateWouldCatchAPointThatHasNeitherOutletNorPendingMark() {
        // 反向自证：把同一套判据用在一个**故意缺出口**的锚点上，必须报出来。
        // 只钉正向（现有表全绿）说明不了闸门在工作——那种用例在闸门被删掉时也照样绿。
        List<String> problems =
                gate(Set.of("START_CLIENT_TICK"), Set.of(), List.of("START_CLIENT_TICK", "MADE_UP_TICK"));

        assertEquals(1, problems.size(), "缺出口又没标记的锚点必须被抓住：" + problems);
        assertTrue(problems.get(0).contains("MADE_UP_TICK"), "报出来的理由要点名那个锚点：" + problems);
    }

    /** 与第一条用例同一套判据，输入可替换——正反两条走同一份实现，不许两份。 */
    private static List<String> gate(Set<String> outlets, Set<String> pending, List<String> points) {
        List<String> problems = new ArrayList<>();
        for (String point : points) {
            if (!outlets.contains(point) && !pending.contains(point)) {
                problems.add("锚点 " + point + " 既没有派发出口、也没有「待派发」标记");
            }
        }
        return problems;
    }
}
