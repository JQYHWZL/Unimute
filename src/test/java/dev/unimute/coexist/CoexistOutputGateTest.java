package dev.unimute.coexist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.failure.Refusals;
import dev.unimute.merge.InjectionMerge;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 共存输出闸门的三条用例：重合去重 / 不重合各应用一次 / 不重合但冲突立即停止并给出可重算见证。
 */
class CoexistOutputGateTest {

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
                variant + ":/META-INF/mixins.json");
    }

    @Test
    void sameDeclarationFromTwoVariantsIsAppliedOnceAndLoggedAsCoincided() {
        List<OutputClaim> claims = List.of(
                new OutputClaim.Registration(
                        "variant-fabric", "mymod", "shared_item", "minecraft:item",
                        "net.minecraft.world.item.Item", "fabric.mod.json"),
                new OutputClaim.Registration(
                        "variant-forge", "mymod", "shared_item", "minecraft:item",
                        "net.minecraft.world.item.Item", "mods.toml"));

        OutputGate.Result result = OutputGate.apply(claims);
        OutputGate.Result.Applied applied = assertInstanceOf(OutputGate.Result.Applied.class, result);

        assertEquals(1, applied.entries().size(), "同一声明身份只应用一次");
        assertEquals("mymod:shared_item", applied.entries().get(0).identity());
        assertEquals(1, applied.coincided().size());
        assertEquals(List.of("variant-fabric", "variant-forge"), applied.coincided().get(0).variants());
        assertTrue(applied.log().stream().anyMatch(line -> line.contains("重合去重")),
                "日志必须写明「重合去重」：" + applied.log());
    }

    @Test
    void distinctNonConflictingOutputsAreEachAppliedOnce() {
        List<OutputClaim> claims = List.of(
                new OutputClaim.Registration(
                        "variant-fabric", "mymod", "alpha_item", "minecraft:item",
                        "net.minecraft.world.item.Item", "fabric.mod.json"),
                new OutputClaim.Registration(
                        "variant-forge", "mymod", "beta_item", "minecraft:item",
                        "net.minecraft.world.item.Item", "mods.toml"));

        OutputGate.Result result = OutputGate.apply(claims);
        OutputGate.Result.Applied applied = assertInstanceOf(OutputGate.Result.Applied.class, result);

        assertEquals(2, applied.entries().size(), "不重合、不冲突：两边各应用一次");
        assertTrue(applied.coincided().isEmpty());
        assertEquals(List.of("mymod:alpha_item", "mymod:beta_item"),
                applied.entries().stream().map(OutputGate.Result.Entry::identity).sorted().toList());
        assertFalse(applied.log().stream().anyMatch(line -> line.contains("重合去重")),
                "两条不同输出不该出现重合去重：" + applied.log());
    }

    @Test
    void nonOverlappingConflictStopsImmediatelyWithWitnessedErrorLine() {
        OutputGate.Result result = OutputGate.apply(List.of(
                redirect("variant-fabric", "dev/mixin/MixinA"),
                redirect("variant-forge", "dev/mixin/MixinB")));

        OutputGate.Result.Stopped stopped = assertInstanceOf(OutputGate.Result.Stopped.class, result);
        assertFalse(stopped.stops().isEmpty(), "冲突必须带出停止记录");
        CoexistStop stop = stopped.stops().get(0);
        assertTrue(stop.witnessed(), "见证必须可重算：两件互不相同、各自单独存在时都放行");
        assertEquals(Refusals.MIXIN_SLOT_EXCLUSIVE_CONFLICT, stop.refusal().code());
        assertEquals(FailureKind.MOD_CONFLICT, stop.refusal().kind());

        String line = stop.line();
        assertTrue(line.startsWith(CoexistErrorLine.PREFIX), line);
        assertTrue(line.contains("code=MIXIN_SLOT_EXCLUSIVE_CONFLICT"), line);
        assertTrue(line.contains("parties=variant-fabric,variant-forge"), line);
        assertTrue(line.contains("minimal=variant-fabric,variant-forge"), line);
        assertTrue(line.contains("singleton=variant-fabric=true,variant-forge=true"), line);
        assertTrue(line.contains("witnessed=true"), line);
        assertTrue(CoexistErrorLine.decode(field(line, "key="))
                        .contains("net/minecraft/class_310#method_1551()V @INVOKE("),
                "冲突键必须点名注入点：" + CoexistErrorLine.decode(field(line, "key=")));
    }

    private static String field(String line, String name) {
        int start = line.indexOf(name);
        assertTrue(start >= 0, "错误行缺字段 " + name + "：" + line);
        int valueStart = start + name.length();
        int end = line.indexOf(' ', valueStart);
        return end < 0 ? line.substring(valueStart) : line.substring(valueStart, end);
    }
}
