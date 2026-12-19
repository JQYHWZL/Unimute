package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 双描述符制品的格式作用域：只有一套进扫描，另一套的 mixin 与 refmap **0 命中**，且判定必须能说出「因为 Y」。
 *
 * <p>正例取真实制品的形态（`BadOptimizations-3.0.1-1.20.1.jar`：`META-INF/mods.toml` + `fabric.mod.json`
 * + 三份 mixin 配置并存）。
 */
class FormatScopeTest {

    private static final List<String> ENTRIES = List.of(
            "META-INF/mods.toml",
            "fabric.mod.json",
            "badoptimizations-forge.mixins.json",
            "badoptimizations-forge.mixins.refmap.json",
            "badoptimizations-fabric.mixins.json",
            "META-INF/versions/9/module-info.class",
            "me/thosea/badoptimizations/Config.class");

    @Test
    void twoDescriptorsLoadExactlyOneSetAndTheOtherIsExcludedByName() {
        FormatScope.Decision decision = FormatScope.decide(
                new FormatScope.Shape(true, "javafml", true, 1, false), ENTRIES);

        FormatScope.Decision.Load load = assertInstanceOf(FormatScope.Decision.Load.class, decision);
        assertEquals(FormatScope.Format.FORGE, load.format(), "modLoader 是加载器标识本身，两份并存时以它为准");
        assertTrue(load.reason().contains("javafml"), "判定要能说出「因为 Y」：" + load.reason());

        String excluded = String.join("\n", load.excluded());
        assertTrue(excluded.contains("badoptimizations-fabric.mixins.json"), "另一套的 mixin 必须逐条点名：" + excluded);
        assertTrue(excluded.contains("META-INF/versions/9/module-info.class"), "多版本目录也要给出理由：" + excluded);
        assertTrue(
                load.excluded().stream().noneMatch(entry -> entry.startsWith("badoptimizations-forge.mixins.json")),
                "本套的 mixin 不许被排除：" + excluded);
    }

    @Test
    void aSingleDescriptorIsUnchangedBehaviour() {
        FormatScope.Decision.Load fabric = assertInstanceOf(
                FormatScope.Decision.Load.class,
                FormatScope.decide(new FormatScope.Shape(false, "", true, 1, false), ENTRIES));
        assertEquals(FormatScope.Format.FABRIC, fabric.format());
        assertTrue(fabric.reason().contains("schemaVersion=1"), "单描述符时理由就是它自己：" + fabric.reason());

        FormatScope.Decision.Load forge = assertInstanceOf(
                FormatScope.Decision.Load.class,
                FormatScope.decide(new FormatScope.Shape(true, "javafml", false, null, false), ENTRIES));
        assertEquals(FormatScope.Format.FORGE, forge.format());
    }

    @Test
    void noUsableDescriptorIsRefusedWithTheOriginalShape() {
        FormatScope.Decision decision = FormatScope.decide(
                new FormatScope.Shape(true, "", false, null, false), ENTRIES);

        FormatScope.Decision.Refuse refusal = assertInstanceOf(FormatScope.Decision.Refuse.class, decision);
        assertEquals("MOD_METADATA_MISSING", refusal.code());
        assertTrue(refusal.detail().contains("modLoader=\"\""), "拒绝要把读到的形态原样交出去：" + refusal.detail());
    }

    @Test
    void lowcodeJarsHaveNoCodeEntryAndThatIsNormal() {
        // 与下一条唯一变量是 modLoader：同一份条目、同一个双描述符形态。
        FormatScope.Decision.Load lowcode = assertInstanceOf(
                FormatScope.Decision.Load.class,
                FormatScope.decide(new FormatScope.Shape(true, "lowcodefml", true, 1, false), ENTRIES));
        assertEquals(FormatScope.Format.FORGE_LOWCODE, lowcode.format(), "lowcode 独立成一档，不折进 FORGE");
        assertTrue(lowcode.reason().contains("正常形态"), "理由要写明「无代码入口是正常形态」：" + lowcode.reason());

        FormatScope.Decision.Load javafml = assertInstanceOf(
                FormatScope.Decision.Load.class,
                FormatScope.decide(new FormatScope.Shape(true, "javafml", true, 1, false), ENTRIES));
        assertEquals(FormatScope.Format.FORGE, javafml.format(), "javafml 才是要认 @Mod 的那一档");
    }

    @Test
    void coverageNeverDividesClassNameByAllEntries() {
        FormatScope.Coverage mixed = new FormatScope.Coverage(95, 80);
        assertEquals("entries=95 classes=80 scanned=80/80", mixed.line(),
                "分母必须是类条目数，不许拿全部条目（含 15 个非类）当分母");
        assertEquals(1.0, mixed.ratio(), 0.0);

        FormatScope.Coverage onlyClasses = new FormatScope.Coverage(80, 80);
        assertEquals(1.0, onlyClasses.ratio(), 0.0, "只有类条目的 jar：分子分母相等");
    }
}
