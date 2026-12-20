package dev.unimute.host.packs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/**
 * 标签写法跨加载器这件事，在资源层台账上的三档结局。
 *
 * <p>这一层是标签写法真正进入产品的那一格：模组的 {@code data/<ns>/tags/<registry>/<path>.json} 就是它声明的标签。
 * 用例判三件事，一件不少：
 * <ol>
 *   <li><b>正例</b>：两个模组分别用 {@code c:iron_ingots} 与 {@code forge:ingots/iron}，台账要把它们并成同一个语义，
 *       并指出另一套写法有没有人定义（{@code missing=}）——不然玩家只会看到「配方缺材料」而没有任何一行解释；</li>
 *   <li><b>反例</b>：写法非法（大写）必须留下 {@code reason=写法非法} 的行，<b>不许</b>被当成「这个标签不存在」；</li>
 *   <li><b>未命中留痕</b>：合法但表里没有的跨加载器写法，留 {@code reason=表里没有} 的行；原版命名空间
 *       （{@code minecraft:}）不是未命中，只进 tally 的被排除件数。</li>
 * </ol>
 *
 * <p>另外钉一条：{@code summary()} 是既有摘要的读数，这一层不许改它的形状。
 */
class PackLedgerTagAliasTest {

    @Test
    void twoSpellingsOfOneTagAreMergedIntoOneSemanticAndTheMissingSideIsNamed() throws Exception {
        ModResourceIndex.Artifact fabricMod = artifact("alpha", "alpha-1.0.jar",
                "data/c/tags/items/iron_ingots.json");
        ModResourceIndex.Artifact forgeMod = artifact("beta", "beta-1.0.jar",
                "data/forge/tags/items/ingots/iron.json");

        PackLedger ledger = PackLedger.of(ModResourceIndex.scan(List.of(fabricMod, forgeMod)));
        List<String> lines = ledger.allLines();

        String alias = lines.stream()
                .filter(line -> line.startsWith("pack-tag-alias semantic=tag/items/iron_ingots"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("两种写法必须并到同一个语义上：" + lines));
        assertTrue(alias.contains("spellings=c:iron_ingots,forge:ingots/iron"),
                "两种写法都要写出来（台账按写法的出现顺序）：" + alias);
        assertTrue(alias.contains("packs=alpha,beta"), "提供者也要写出来：" + alias);
        assertFalse(alias.contains("missing="),
                "两套写法都有人定义时不该有 missing：" + alias);
    }

    @Test
    void oneSidedTagNamesTheOtherSpellingNobodyDefined() throws Exception {
        ModResourceIndex.Artifact fabricMod = artifact("alpha", "alpha-1.0.jar",
                "data/c/tags/items/iron_ingots.json");

        PackLedger ledger = PackLedger.of(ModResourceIndex.scan(List.of(fabricMod)));
        String alias = ledger.allLines().stream()
                .filter(line -> line.startsWith("pack-tag-alias semantic=tag/items/iron_ingots"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("单个模组的跨加载器标签也要有一行：" + ledger.allLines()));
        assertTrue(alias.contains("missing=forge:ingots/iron"),
                "没定义的 Forge 写法要点名——装着 Forge 模组的那一侧会拿到空标签：" + alias);
    }

    @Test
    void aMalformedTagSpellingLeavesAMissLineInsteadOfSilentlyNotExisting() throws Exception {
        ModResourceIndex.Artifact mod = artifact("alpha", "alpha-1.0.jar",
                "data/forge/tags/items/Ingots/Iron.json");

        PackLedger ledger = PackLedger.of(ModResourceIndex.scan(List.of(mod)));
        List<String> lines = ledger.allLines();

        String miss = lines.stream()
                .filter(line -> line.startsWith("alias-miss kind=tag name=forge:Ingots/Iron"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("写法非法必须留一行，不许当成「这个标签不存在」：" + lines));
        assertTrue(miss.contains("reason=写法非法"), miss);
        assertTrue(miss.contains("code=ALIAS_MISS_MALFORMED"), miss);
        assertTrue(miss.contains("scope=items"), "未命中行要带注册表，否则读者不知道查的是哪张表：" + miss);
    }

    @Test
    void anUnknownButLegalCrossLoaderTagIsRecordedAsNotInTable() throws Exception {
        ModResourceIndex.Artifact mod = artifact("alpha", "alpha-1.0.jar",
                "data/c/tags/items/iron_ingot.json");

        PackLedger ledger = PackLedger.of(ModResourceIndex.scan(List.of(mod)));
        List<String> lines = ledger.allLines();

        String miss = lines.stream()
                .filter(line -> line.startsWith("alias-miss kind=tag name=c:iron_ingot"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("合法但没收录的写法要留一行：" + lines));
        assertTrue(miss.contains("reason=表里没有"), miss);
        assertTrue(miss.contains("code=ALIAS_MISS_NOT_IN_TABLE"), miss);
    }

    @Test
    void vanillaAndModOwnNamespacesAreExcludedNotCountedAsMisses() throws Exception {
        ModResourceIndex.Artifact mod = artifact("alpha", "alpha-1.0.jar",
                "data/minecraft/tags/blocks/mineable/pickaxe.json",
                "data/alpha/tags/items/my_thing.json");

        PackLedger ledger = PackLedger.of(ModResourceIndex.scan(List.of(mod)));
        List<String> lines = ledger.allLines();

        assertTrue(lines.stream().noneMatch(line -> line.startsWith("alias-miss")),
                "原版与模组自有命名空间不是未命中：" + lines);
        String tally = lines.stream()
                .filter(line -> line.startsWith("alias-tally"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("读数行必须在：" + lines));
        assertTrue(tally.contains("considered=2"), "无条件分母是两条标签定义：" + tally);
        assertTrue(tally.contains("excluded=2"), "被排除件数要逐条算出来：" + tally);
        assertTrue(tally.contains("excluded_reasons:namespace-not-cross-loader=2"), tally);
    }

    @Test
    void theAliasSectionKeepsTheExistingSummaryShapeAndCountsItSeparately() throws Exception {
        ModResourceIndex.Artifact alpha = artifact("alpha", "alpha-1.0.jar",
                "data/alpha/tags/items/t.json");
        ModResourceIndex.Artifact beta = artifact("beta", "beta-1.0.jar",
                "data/alpha/tags/items/t.json");

        PackLedger ledger = PackLedger.of(ModResourceIndex.scan(List.of(alpha, beta)));

        assertTrue(ledger.summary().startsWith("pack-summary resources=0 data=2"),
                "既有摘要的形状不许动：" + ledger.summary());
        assertEquals(1, ledger.merges(), "两条制品提供同一个标签路径，合并语义一条：" + ledger.lines());
        assertTrue(ledger.allLines().stream().anyMatch(line -> line.startsWith("alias-tally")),
                "别名读数只能以新行加入，不许挤进摘要：" + ledger.allLines());
    }

    private static ModResourceIndex.Artifact artifact(String modId, String fileName, String... entries)
            throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(entry.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return new ModResourceIndex.Artifact(modId, fileName, buffer.toByteArray());
    }
}
