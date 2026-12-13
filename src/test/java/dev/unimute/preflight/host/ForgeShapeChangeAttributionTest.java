package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * G-28 的第二档：**名字翻得过去、但形态与请求不同**（原版是数组、模组按 List 取；原版不是 Map、模组按 Map 取）。
 *
 * <p>实测形态（PuzzlesLib）：`LootTable#pools` 原版是 `LootPool[]`，模组按 `java.util.List` 取；
 * `BlockColors#blockColors` / `ItemColors#itemColors` 原版不是 `Map`。那是 Forge 侧对同一字段处理过的形态，
 * 属我方能力面。判据的前半段在这里钉住：投影必须能给出「映射表里这个名字的全部描述符」。
 */
class ForgeShapeChangeAttributionTest {

    @Test
    void theProjectionReportsEveryMappedDescriptorOfAName(@TempDir Path dir) throws IOException {
        Path tiny = dir.resolve("mappings.tiny");
        Files.writeString(
                tiny,
                String.join(
                        "\n",
                        "tiny\t2\t0\tmojmap\tintermediary",
                        "c\tnet/minecraft/world/level/storage/loot/LootTable\tnet/minecraft/class_52",
                        "\tf\t[Lnet/minecraft/world/level/storage/loot/LootPool;\tpools\tfield_943"),
                StandardCharsets.UTF_8);
        HostMemberProjection projection = HostMemberProjection.join(
                HostNameMappings.fromTinyV2("mojmap", tiny), HostNameMappings.fromTinyV2("intermediary", tiny));

        Set<String> descriptors =
                projection.mappedDescriptors("net.minecraft.world.level.storage.loot.LootTable", "pools");

        assertEquals(
                Set.of("[Lnet/minecraft/world/level/storage/loot/LootPool;"),
                descriptors,
                "映射表里这个名字的形态（数组）必须被如实报出来——判据靠它区分「形态不同」与「名字不存在」");
        assertTrue(
                projection.mappedDescriptors("net.minecraft.world.level.storage.loot.LootTable", "noSuchName")
                        .isEmpty(),
                "名字不在表里时返回空集：那一档仍走 G-28 的第一条（我方债），不许与「形态不同」混");
    }
}
