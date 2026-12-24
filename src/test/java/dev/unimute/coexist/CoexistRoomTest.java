package dev.unimute.coexist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.merge.InjectionMerge;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 房间：一件制品的多个加载器变体同房，共享同一份输入与 API 解析，输出走同一个闸门；
 * 默认关闭，冲突时弹窗并立刻停止。
 */
class CoexistRoomTest {

    private static CoexistMode enabled() {
        return CoexistMode.fromEnvironment(Map.of(CoexistMode.ENV, "1"), List.of());
    }

    private static OutputClaim.Injection redirect(String variant, String mixinClass) {
        return new OutputClaim.Injection(
                variant,
                mixinClass,
                "net/minecraft/class_310",
                "method_1551",
                "()V",
                InjectionMerge.Kind.REDIRECT,
                "INVOKE",
                "Lnet/minecraft/class_310;method_1594()V",
                -1,
                "",
                1000,
                variant + ":mixins.json");
    }

    @Test
    void defaultOffAndExperimentalSummary() {
        CoexistMode off = CoexistMode.fromEnvironment(Map.of(), List.of());
        assertFalse(off.enabled(), "共存模式默认关闭：默认仍由用户选择一种加载器");
        assertTrue(off.experimental());
        assertTrue(off.summaryLine().contains("experimental=true"), off.summaryLine());

        CoexistMode on = CoexistMode.fromEnvironment(Map.of(), List.of(CoexistMode.FLAG));
        assertTrue(on.enabled());
        assertTrue(on.requestedByArgument());
        assertTrue(on.summaryLine().contains("experimental=true"), on.summaryLine());

        RoomInput input = new RoomInput("batch-1", Map.of("mc", "1.20.1"));
        CoexistVariant variant = new CoexistVariant(
                "variant-fabric", "fabric", "demo.jar", Map.of(), Set.of(), List.of());
        assertThrows(IllegalStateException.class,
                () -> CoexistRoom.open("demo.jar", off, input, List.of(variant), line -> { }),
                "没开显式开关就必须拒绝建房");
    }

    @Test
    void roomSharesOneInputAndApiResolutionAcrossVariants() {
        RoomInput input = new RoomInput("batch-1", Map.of("mc", "1.20.1"));
        CoexistVariant fabric = new CoexistVariant(
                "variant-fabric",
                "fabric",
                "demo.jar",
                Map.of("dev/demo/Api", new byte[] {1, 2, 3}, "dev/demo/PrivateFabric", new byte[] {4}),
                Set.of("dev.demo.Api"),
                List.of());
        CoexistVariant forge = new CoexistVariant(
                "variant-forge",
                "forge",
                "demo.jar",
                Map.of("dev/demo/PrivateForge", new byte[] {5}),
                Set.of(),
                List.of());

        CoexistRoom room = CoexistRoom.open("demo.jar", enabled(), input, List.of(fabric, forge), line -> { });

        assertSame(input, room.sharedInput(), "所有变体收到的是同一份输入实例");
        assertSame(room.roomLoader(), room.loaderFor("variant-fabric").getParent(), "同一批类加载器");
        assertSame(room.roomLoader(), room.loaderFor("variant-forge").getParent(), "同一批类加载器");
        assertEquals("variant-fabric", room.apiProvider("dev/demo/Api").orElseThrow(),
                "房间共享 API 索引记录规范提供方");
        assertEquals("variant-fabric",
                room.loaderFor("variant-forge").resolveSharedApi("dev.demo.Api").orElseThrow(),
                "forge 变体可以经共享索引解析 fabric 变体提供的 API 类");
    }

    @Test
    void roomAlertsAndStopsOnConflictingOutputs() {
        List<String> shown = new ArrayList<>();
        CoexistVariant fabric = new CoexistVariant(
                "variant-fabric", "fabric", "demo.jar", Map.of(), Set.of(),
                List.of(redirect("variant-fabric", "dev/mixin/MixinA")));
        CoexistVariant forge = new CoexistVariant(
                "variant-forge", "forge", "demo.jar", Map.of(), Set.of(),
                List.of(redirect("variant-forge", "dev/mixin/MixinB")));
        CoexistRoom room = CoexistRoom.open(
                "demo.jar",
                enabled(),
                new RoomInput("batch-1", Map.of()),
                List.of(fabric, forge),
                shown::add);

        CoexistConflictException thrown = assertThrows(
                CoexistConflictException.class, room::applyOutputsOrStop);

        assertEquals(1, shown.size(), "冲突必须交给弹窗接缝");
        assertEquals(thrown.line(), shown.get(0), "弹窗显示的就是结构化错误行");
        assertTrue(thrown.line().contains("code=MIXIN_SLOT_EXCLUSIVE_CONFLICT"), thrown.line());
        assertTrue(thrown.line().contains("parties=variant-fabric,variant-forge"), thrown.line());
        assertTrue(thrown.line().contains("witnessed=true"), thrown.line());
    }
}
