package dev.unimute.convert.forge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@code [mods."<modid>:<key>"]}（如 Oculus 的 {@code [mods."sodium:options"]}）：Forge 的 mods.toml
 * 挂在 {@code [[mods]]} 上的<b>模组私有子表</b>（IConfigurable 通道，模组自己用
 * {@code ModInfo#getConfigElement} 读），与 {@code [modproperties.<modid>]} 同一档——逐键留痕，
 * 不记加载器的能力缺口（{@code METADATA_KEY_UNSUPPORTED} 是「我们欠了东西」，这份数据不是我们欠的）。
 *
 * <p>真实锚：oculus-mc1.20.1-1.8.0 的 mods.toml 第 18–21 行；
 * 读它的是 Embeddium 的 {@code MixinConfig}（{@code getConfigElement("sodium:options")}）。
 */
class ModsTomlModConfigElementTest {

    private static final String HEAD = """
            modLoader = "javafml"
            loaderVersion = "[47,)"
            license = "MIT"

            [[mods]]
            modId = "oculus"
            version = "1.8.0"
            """;

    @Test
    void quotedModSubTableIsTracedNotAGap() {
        ModsTomlScan.Scanned scanned = ModsTomlScan.Scanned.of(HEAD + """
                [mods."sodium:options"]
                "mixin.features.render.world.sky" = false
                "mixin.features.render.gui.font" = false
                """);

        assertTrue(scanned.issues().isEmpty(), () -> "这是合法结构，不是制品缺陷：" + scanned.issues());
        assertTrue(scanned.unmapped().isEmpty(),
                () -> "[mods.\"modid:key\"] 是模组私有数据，不是加载器能力缺口：" + scanned.unmapped());
        assertTrue(scanned.metadataKeys().isEmpty(), () -> "不许把它标成没映射的元数据键：" + scanned.metadataKeys());
        // HEAD 里的 loaderVersion / license 本来就按「展示/描述性字段」留痕；这里只看子表那两条逐键留痕。
        List<ModsTomlScan.Ignored> traced = scanned.ignored().stream()
                .filter(ignored -> ignored.declaration().contains("sodium:options"))
                .toList();
        assertEquals(2, traced.size(),
                () -> "逐键留痕（两条都要能回答「我们去哪了」）：" + scanned.ignored());
        assertTrue(traced.get(0).declaration().contains("mixin.features.render"),
                () -> "留痕要指回那个键：" + traced);
    }

    /** 不带引号的 {@code [mods.x]} 不是这条通道（TOML 里它是 {@code [[mods]]} 子表的另一种写法）：仍然按未承载记。 */
    @Test
    void unquotedModSubTableIsStillUnsupported() {
        ModsTomlScan.Scanned scanned = ModsTomlScan.Scanned.of(HEAD + """
                [mods.extra]
                key = "value"
                """);

        assertEquals(1, scanned.unmapped().size(), () -> "不认识的单表仍要报缺口：" + scanned.unmapped());
        assertTrue(scanned.metadataKeys().contains("[mods.extra]"), () -> scanned.metadataKeys().toString());
    }

    /** 带引号但里面没有 {@code modid:key} 的键名不是 IConfigurable 通道的写法：不猜，仍按未承载记。 */
    @Test
    void quotedKeyWithoutModIdSeparatorIsStillUnsupported() {
        ModsTomlScan.Scanned scanned = ModsTomlScan.Scanned.of(HEAD + """
                [mods."plainName"]
                key = "value"
                """);

        List<ModsTomlScan.Ignored> traced = scanned.ignored().stream()
                .filter(ignored -> ignored.declaration().contains("plainName"))
                .toList();
        assertEquals(List.of(), traced, () -> "别把不认识的写法算成留痕：" + traced);
        assertEquals(1, scanned.unmapped().size(), () -> "不认识的单表仍要报缺口：" + scanned.unmapped());
    }
}
