package dev.unimute.alias;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 别名表的「正例」与它自己的完整性闸门。
 *
 * <p>正例只有一条判据：<b>两种写法落到同一个语义 id 上</b>。不是「看起来像」，是「两行的 semantic 逐字相同」。
 * 反方向（往回换）同样要成立——只做单向的表，换个方向就变成两套对照。
 *
 * <p>另三条：同一个 (kind, 作用域, 写法) 出现两行必须造表即炸；同一语义在同一体系里登记两种写法同样炸；
 * 标签不带注册表不许查（{@code c:wooden_barrels} 在 items 与 blocks 上各有一个）。
 */
class AliasTableTest {

    private static final AliasTable TABLE = AliasTable.catalog();

    @Test
    void twoSpellingsOfOneSemanticResolveToTheSameSemanticId() {
        AliasResolution fabric = TABLE.resolve(SemanticKind.TAG, "items", "c:iron_ingots");
        AliasResolution forge = TABLE.resolve(SemanticKind.TAG, "items", "forge:ingots/iron");

        AliasResolution.Hit fabricHit = assertInstanceOf(AliasResolution.Hit.class, fabric,
                "c:iron_ingots 必须是命中：" + fabric);
        AliasResolution.Hit forgeHit = assertInstanceOf(AliasResolution.Hit.class, forge,
                "forge:ingots/iron 必须是命中：" + forge);

        assertEquals(fabricHit.row().semantic(), forgeHit.row().semantic(),
                "两种写法必须落到同一个语义 id 上，否则它们在经济系统里就是两种东西");
        assertEquals("tag/items/iron_ingots", fabricHit.row().semantic());
        assertTrue(fabricHit.row().basis().spec().contains("Fabric"),
                "Fabric 侧的依据要说是哪份规范：" + fabricHit.row().basis().line());
        assertTrue(forgeHit.row().basis().version().contains("47.4.28"),
                "Forge 侧的依据要说是哪一版：" + forgeHit.row().basis().line());
    }

    @Test
    void translationWorksInBothDirections() {
        AliasResolution toForge = TABLE.translate(SemanticKind.TAG, "items", "c:iron_ingots", AliasNotation.FORGE);
        AliasResolution.Hit forge = assertInstanceOf(AliasResolution.Hit.class, toForge,
                "c: → forge: 必须换得出来：" + toForge);
        assertEquals("forge:ingots/iron", forge.row().spelling());

        AliasResolution toFabric = TABLE.translate(SemanticKind.TAG, "items", "forge:ingots/iron",
                AliasNotation.FABRIC);
        AliasResolution.Hit fabric = assertInstanceOf(AliasResolution.Hit.class, toFabric,
                "forge: → c: 必须换得出来：" + toFabric);
        assertEquals("c:iron_ingots", fabric.row().spelling());
    }

    @Test
    void classAndMemberKindsCarryTheSameSemanticAcrossLoaders() {
        AliasResolution.Hit itemTagsFabric = assertInstanceOf(AliasResolution.Hit.class,
                TABLE.resolve(SemanticKind.CLASS,
                        "net/fabricmc/fabric/api/tag/convention/v1/ConventionalItemTags"));
        AliasResolution.Hit itemTagsForge = assertInstanceOf(AliasResolution.Hit.class,
                TABLE.resolve(SemanticKind.CLASS, "net/minecraftforge/common/Tags$Items"));
        assertEquals(itemTagsFabric.row().semantic(), itemTagsForge.row().semantic(),
                "承载同一个注册表常量面的两个类必须是同一个语义");

        AliasResolution.Hit memberForge = assertInstanceOf(AliasResolution.Hit.class,
                TABLE.resolve(SemanticKind.MEMBER, "net/minecraftforge/common/Tags$Items#INGOTS_IRON"));
        AliasResolution.Hit memberFabric = assertInstanceOf(AliasResolution.Hit.class,
                TABLE.resolve(SemanticKind.MEMBER,
                        "net/fabricmc/fabric/api/tag/convention/v1/ConventionalItemTags#IRON_INGOTS"));
        assertEquals(memberForge.row().semantic(), memberFabric.row().semantic(),
                "两个加载器的常量字段指向同一个语义（同一个标签）");
        assertEquals("tag/items/iron_ingots", memberForge.row().semantic());
    }

    @Test
    void dottedClassNameIsAcceptedAndCanonicalisedToInternalName() {
        AliasResolution.Hit dotted = assertInstanceOf(AliasResolution.Hit.class,
                TABLE.resolve(SemanticKind.CLASS, "net.minecraftforge.common.Tags$Items"));
        assertEquals("net/minecraftforge/common/Tags$Items", dotted.row().spelling(),
                "点分形态是合法输入，但表里只存规范形态（内部名）");
    }

    @Test
    void theTableIsEnumerableAndExportsEveryRowWithItsBasis() {
        List<AliasRow> rows = TABLE.rows();
        assertEquals(TABLE.size(), rows.size());
        assertTrue(TABLE.size(SemanticKind.TAG) > 0, "标签行不许为空");
        assertTrue(TABLE.size(SemanticKind.CLASS) > 0, "类行不许为空");
        assertTrue(TABLE.size(SemanticKind.MEMBER) > 0, "成员行不许为空");

        String export = TABLE.export();
        List<String> lines = export.lines().toList();
        assertEquals("# unimute-alias-table/1", lines.get(0));
        assertTrue(lines.get(1).contains("rows=" + TABLE.size()), "表头自证行数：" + lines.get(1));
        assertTrue(lines.get(1).contains("tag=" + TABLE.size(SemanticKind.TAG)), lines.get(1));
        assertEquals(3 + rows.size(), lines.size(), "表头三行 + 每条一行，不许漏行：" + lines.size());
        for (String line : lines.subList(3, lines.size())) {
            String[] cells = line.split("\t", -1);
            assertEquals(8, cells.length, "导出列数固定为 8：" + line);
            assertFalse(cells[4].isBlank(), "语义 id 不许空：" + line);
            assertFalse(cells[5].isBlank(), "spec 不许空：" + line);
            assertFalse(cells[6].isBlank(), "version 不许空：" + line);
            assertFalse(cells[7].isBlank(), "evidence 不许空：" + line);
        }
    }

    @Test
    void duplicateSpellingInOneNotationIsRefusedWhenTheTableIsBuilt() {
        AliasBasis basis = new AliasBasis("测试规范", "1.0", "合成行");
        AliasRow first = new AliasRow(SemanticKind.TAG, "items", AliasNotation.FABRIC, "tag/items/x", "c:x", basis);
        AliasRow second = new AliasRow(SemanticKind.TAG, "items", AliasNotation.FABRIC, "tag/items/y", "c:x", basis);

        IllegalArgumentException duplicate = assertThrows(IllegalArgumentException.class,
                () -> AliasTable.of(List.of(first, second)));
        assertTrue(duplicate.getMessage().contains(AliasCodes.TABLE_DUPLICATE),
                "同一个写法指向两个语义必须带码拒绝：" + duplicate.getMessage());
    }

    @Test
    void twoSpellingsOfOneSemanticInOneNotationAreRefused() {
        AliasBasis basis = new AliasBasis("测试规范", "1.0", "合成行");
        AliasRow first = new AliasRow(SemanticKind.TAG, "items", AliasNotation.FABRIC, "tag/items/x", "c:x", basis);
        AliasRow second = new AliasRow(SemanticKind.TAG, "items", AliasNotation.FABRIC, "tag/items/x", "c:y", basis);

        IllegalArgumentException ambiguous = assertThrows(IllegalArgumentException.class,
                () -> AliasTable.of(List.of(first, second)));
        assertTrue(ambiguous.getMessage().contains(AliasCodes.TABLE_AMBIGUOUS),
                "同一语义在同一体系里两种写法会让判定变成二选一：" + ambiguous.getMessage());
    }

    @Test
    void aTagRowWithoutRegistryScopeIsRefused() {
        AliasBasis basis = new AliasBasis("测试规范", "1.0", "合成行");
        IllegalArgumentException noScope = assertThrows(IllegalArgumentException.class,
                () -> new AliasRow(SemanticKind.TAG, "", AliasNotation.FABRIC, "tag/items/x", "c:x", basis));
        assertTrue(noScope.getMessage().contains("作用域"), noScope.getMessage());
    }

    @Test
    void invalidSpellingCannotEnterTheTable() {
        AliasBasis basis = new AliasBasis("测试规范", "1.0", "合成行");
        assertThrows(IllegalArgumentException.class,
                () -> new AliasRow(SemanticKind.TAG, "items", AliasNotation.FABRIC, "tag/items/x", "c:X", basis),
                "大写标签不是合法写法，表里不许出现一条自己都不合法的行");
        assertThrows(IllegalArgumentException.class,
                () -> new AliasRow(SemanticKind.MEMBER, "", AliasNotation.FORGE, "x", "FIELD_ONLY", basis),
                "成员写法不带 owner# 不许进表");
    }

    @Test
    void askingForATagWithoutItsRegistryIsARefusalNotAGuess() {
        IllegalArgumentException noScope = assertThrows(IllegalArgumentException.class,
                () -> TABLE.resolve(SemanticKind.TAG, "c:wooden_barrels"));
        assertTrue(noScope.getMessage().contains("注册表"),
                "标签的身份是 (注册表, 写法)：同一个写法在两个注册表上各有一个 —— " + noScope.getMessage());
    }

    @Test
    void semanticsAreEnumeratedPerKind() {
        List<String> tagSemantics = TABLE.semantics(SemanticKind.TAG);
        assertTrue(tagSemantics.contains("tag/items/iron_ingots"), tagSemantics.toString());
        assertEquals(tagSemantics.size(), new ArrayList<>(tagSemantics).stream().distinct().count(),
                "枚举出来的语义不许重复：" + tagSemantics.size());
    }
}
