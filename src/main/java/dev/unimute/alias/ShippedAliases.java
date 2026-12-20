package dev.unimute.alias;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 随包发布的那张别名表：<b>数据在这里，判据不在这里。</b>
 *
 * <h2>每条依据都是仓里能逐字核到的一格</h2>
 *
 * <p>两侧的常量面都在本仓里，而且都是「照上游真值抄的」：
 * <ul>
 *   <li>Fabric 侧：{@code retired/fabric-api-shims/net/fabricmc/fabric/api/tag/convention/v1/Conventional*Tags.java}
 *       ——那是退出产品编译面的迁移存档（fabric-api 现在是独立模组，它的类不进我们的产物），
 *       但常量面仍是「上游写了什么」的证据；对标 {@code fabric-api-0.92.12+1.20.1} 的 convention-tags-v1，
 *       命名空间固定 {@code c:}；</li>
 *   <li>Forge 侧：{@code src/main/java/net/minecraftforge/common/Tags.java}
 *       （对标 {@code forge-1.20.1-47.4.28}，命名空间固定 {@code forge:}）。</li>
 * </ul>
 *
 * <p>所以每一行的证据都写成「哪个文件的哪个字段、它的常量值是什么」，而不是一句「两者同义」。
 * 用例 {@code alias/AliasEvidenceTest} 会打开这两个文件逐条核对——表与常量面漂移时它先红，
 * 而不是等到玩家的配方串味。
 *
 * <h2>三档配对，强度不同，逐行标出来</h2>
 *
 * <ol>
 *   <li><b>同词集</b>（{@code INGOTS_IRON} ↔ {@code IRON_INGOTS}）：字段名是同一组词的不同语序，
 *       路径也一一对上。这是最强的一档，{@code forge:} 的 {@code <类别>/<材料>} 与 {@code c:} 的
 *       {@code <材料>_<类别>} 正是同一条规范的两种语序；</li>
 *   <li><b>规范约定</b>（{@code gems/diamond} ↔ {@code diamonds}）：两侧常量都在，语义相同由 convention 规范定，
 *       但<b>没做内容比对</b>——证据栏这么写，不许在报表里说成「已核对内容」；</li>
 *   <li><b>单边</b>（只有一侧登记）：这一档存在的意义就是让「没有对应写法」这条未命中<b>真的产得出来</b>。
 *       依据是「对方常量表里逐字段核对无对应」——不是「对方加载器没有这个东西」。</li>
 * </ol>
 */
final class ShippedAliases {

    private static final String FABRIC_SPEC = "Fabric API convention-tags-v1";

    private static final String FABRIC_VERSION = "0.92.12+1.20.1";

    private static final String FORGE_SPEC = "Forge net.minecraftforge.common.Tags";

    private static final String FORGE_VERSION = "1.20.1-47.4.28";

    private static final String FABRIC_ROOT = "net/fabricmc/fabric/api/tag/convention/v1/";

    private static final String FORGE_ROOT = "net/minecraftforge/common/Tags$";

    private static final String FABRIC_SOURCE = "retired/fabric-api-shims/net/fabricmc/fabric/api/tag/convention/v1/";

    private static final String FORGE_SOURCE = "src/main/java/net/minecraftforge/common/Tags.java";

    /** 注册表 id ↔ 两侧承载标签常量的类。顺序固定：导出与用例都按它读。 */
    private static final List<Family> FAMILIES = List.of(
            new Family("blocks", "ConventionalBlockTags", "Blocks"),
            new Family("items", "ConventionalItemTags", "Items"),
            new Family("fluids", "ConventionalFluidTags", "Fluids"),
            new Family("biomes", "ConventionalBiomeTags", "Biomes"),
            new Family("entity_types", "ConventionalEntityTypeTags", "EntityTypes"));

    /** 两侧都有、字段名是同一组词的不同语序的标签对（40 条，逐条来自两个常量面）。 */
    private static final List<String[]> WORD_SET_PAIRS = List.of(
            new String[] {"blocks", "BARRELS_WOODEN", "barrels/wooden", "WOODEN_BARRELS"},
            new String[] {"blocks", "BOOKSHELVES", "bookshelves", "BOOKSHELVES"},
            new String[] {"blocks", "CHESTS", "chests", "CHESTS"},
            new String[] {"blocks", "GLASS_PANES", "glass_panes", "GLASS_PANES"},
            new String[] {"blocks", "ORES", "ores", "ORES"},
            new String[] {"blocks", "ORES_QUARTZ", "ores/quartz", "QUARTZ_ORES"},
            new String[] {"fluids", "MILK", "milk", "MILK"},
            new String[] {"items", "BARRELS_WOODEN", "barrels/wooden", "WOODEN_BARRELS"},
            new String[] {"items", "BOOKSHELVES", "bookshelves", "BOOKSHELVES"},
            new String[] {"items", "CHESTS", "chests", "CHESTS"},
            new String[] {"items", "DUSTS", "dusts", "DUSTS"},
            new String[] {"items", "DUSTS_REDSTONE", "dusts/redstone", "REDSTONE_DUSTS"},
            new String[] {"items", "DYES", "dyes", "DYES"},
            new String[] {"items", "DYES_BLACK", "dyes/black", "BLACK_DYES"},
            new String[] {"items", "DYES_BLUE", "dyes/blue", "BLUE_DYES"},
            new String[] {"items", "DYES_BROWN", "dyes/brown", "BROWN_DYES"},
            new String[] {"items", "DYES_CYAN", "dyes/cyan", "CYAN_DYES"},
            new String[] {"items", "DYES_GRAY", "dyes/gray", "GRAY_DYES"},
            new String[] {"items", "DYES_GREEN", "dyes/green", "GREEN_DYES"},
            new String[] {"items", "DYES_LIGHT_BLUE", "dyes/light_blue", "LIGHT_BLUE_DYES"},
            new String[] {"items", "DYES_LIGHT_GRAY", "dyes/light_gray", "LIGHT_GRAY_DYES"},
            new String[] {"items", "DYES_LIME", "dyes/lime", "LIME_DYES"},
            new String[] {"items", "DYES_MAGENTA", "dyes/magenta", "MAGENTA_DYES"},
            new String[] {"items", "DYES_ORANGE", "dyes/orange", "ORANGE_DYES"},
            new String[] {"items", "DYES_PINK", "dyes/pink", "PINK_DYES"},
            new String[] {"items", "DYES_PURPLE", "dyes/purple", "PURPLE_DYES"},
            new String[] {"items", "DYES_RED", "dyes/red", "RED_DYES"},
            new String[] {"items", "DYES_WHITE", "dyes/white", "WHITE_DYES"},
            new String[] {"items", "DYES_YELLOW", "dyes/yellow", "YELLOW_DYES"},
            new String[] {"items", "GEMS", "gems", "GEMS"},
            new String[] {"items", "GLASS_PANES", "glass_panes", "GLASS_PANES"},
            new String[] {"items", "INGOTS", "ingots", "INGOTS"},
            new String[] {"items", "INGOTS_COPPER", "ingots/copper", "COPPER_INGOTS"},
            new String[] {"items", "INGOTS_GOLD", "ingots/gold", "GOLD_INGOTS"},
            new String[] {"items", "INGOTS_IRON", "ingots/iron", "IRON_INGOTS"},
            new String[] {"items", "INGOTS_NETHERITE", "ingots/netherite", "NETHERITE_INGOTS"},
            new String[] {"items", "NUGGETS", "nuggets", "NUGGETS"},
            new String[] {"items", "ORES", "ores", "ORES"},
            new String[] {"items", "ORES_QUARTZ", "ores/quartz", "QUARTZ_ORES"},
            new String[] {"items", "SHEARS", "shears", "SHEARS"});

    /** 两侧都有、但对应关系靠 convention 规范而不是字段名语序（未做内容比对）。 */
    private static final List<String[]> SPEC_PAIRS = List.of(
            new String[] {"items", "GEMS_DIAMOND", "gems/diamond", "DIAMONDS"},
            new String[] {"items", "GEMS_EMERALD", "gems/emerald", "EMERALDS"},
            new String[] {"items", "GEMS_LAPIS", "gems/lapis", "LAPIS"},
            new String[] {"items", "GEMS_QUARTZ", "gems/quartz", "QUARTZ"});

    /** 只有 Fabric 常量面登记的写法：目标体系里「没有对应写法」这一档靠它们产得出来。 */
    private static final List<String[]> FABRIC_ONLY = List.of(
            new String[] {"items", "POTIONS"},
            new String[] {"items", "FOODS"},
            new String[] {"items", "SPEARS"},
            new String[] {"items", "WATER_BUCKETS"},
            new String[] {"items", "LAVA_BUCKETS"},
            new String[] {"items", "MILK_BUCKETS"},
            new String[] {"items", "EMPTY_BUCKETS"});

    /** 只有 Forge 常量面登记的写法。 */
    private static final List<String[]> FORGE_ONLY = List.of(
            new String[] {"items", "NUGGETS_IRON", "nuggets/iron"},
            new String[] {"items", "NUGGETS_GOLD", "nuggets/gold"},
            new String[] {"items", "ORES_IRON", "ores/iron"},
            new String[] {"items", "ORES_DIAMOND", "ores/diamond"},
            new String[] {"items", "STORAGE_BLOCKS_IRON", "storage_blocks/iron"},
            new String[] {"items", "INGOTS_BRICK", "ingots/brick"});

    private ShippedAliases() {}

    /** 全部别名行。每次造表调用一次，之后由 {@link AliasTable} 缓存。 */
    static List<AliasRow> rows() {
        List<AliasRow> rows = new ArrayList<>();
        for (String[] pair : WORD_SET_PAIRS) {
            paired(rows, pair, EvidenceLevel.WORD_SET);
        }
        for (String[] pair : SPEC_PAIRS) {
            paired(rows, pair, EvidenceLevel.SPEC);
        }
        for (String[] only : FABRIC_ONLY) {
            fabricOnly(rows, only[0], only[1]);
        }
        for (String[] only : FORGE_ONLY) {
            forgeOnly(rows, only[0], only[1], only[2]);
        }
        for (Family family : FAMILIES) {
            tagFamily(rows, family);
        }
        enchantmentsFamily(rows);
        return List.copyOf(rows);
    }

    /** 三种证据强度。导出表的 {@code evidence=} 里带这个词，读者不必去猜哪一行是「已核内容」。 */
    enum EvidenceLevel {
        /** 字段名同词集（{@code INGOTS_IRON} ↔ {@code IRON_INGOTS}），路径也一一对上。 */
        WORD_SET("两侧常量字段名同词集、路径一一对上"),
        /** 规范约定，未做内容比对。 */
        SPEC("规范约定（gems/<材料> ↔ <材料>s），未做内容比对"),
        /** 只有一侧登记：对方常量表里逐字段核对无对应写法。 */
        SINGLE("只有这一侧登记：对方常量表里逐字段核对没有对应写法");

        private final String note;

        EvidenceLevel(String note) {
            this.note = note;
        }

        String note() {
            return note;
        }
    }

    private static void paired(List<AliasRow> rows, String[] pair, EvidenceLevel level) {
        String registry = pair[0];
        String forgeField = pair[1];
        String forgePath = pair[2];
        String fabricField = pair[3];
        String fabricPath = fabricField.toLowerCase(Locale.ROOT);
        String semantic = tagSemantic(registry, fabricPath);
        Family family = family(registry);
        AliasBasis fabricBasis = fabricBasis(family, fabricField, fabricPath, level);
        AliasBasis forgeBasis = forgeBasis(family, forgeField, forgePath, level);
        rows.add(tagRow(AliasNotation.FABRIC, registry, "c:" + fabricPath, semantic, fabricBasis));
        rows.add(tagRow(AliasNotation.FORGE, registry, "forge:" + forgePath, semantic, forgeBasis));
        rows.add(memberRow(AliasNotation.FABRIC, FABRIC_ROOT + family.fabric(), fabricField, semantic, fabricBasis));
        rows.add(memberRow(AliasNotation.FORGE, FORGE_ROOT + family.forge(), forgeField, semantic, forgeBasis));
    }

    private static void fabricOnly(List<AliasRow> rows, String registry, String fabricField) {
        String fabricPath = fabricField.toLowerCase(Locale.ROOT);
        String semantic = tagSemantic(registry, fabricPath);
        Family family = family(registry);
        AliasBasis basis = fabricBasis(family, fabricField, fabricPath, EvidenceLevel.SINGLE);
        rows.add(tagRow(AliasNotation.FABRIC, registry, "c:" + fabricPath, semantic, basis));
        rows.add(memberRow(AliasNotation.FABRIC, FABRIC_ROOT + family.fabric(), fabricField, semantic, basis));
    }

    private static void forgeOnly(List<AliasRow> rows, String registry, String forgeField, String forgePath) {
        String semantic = tagSemantic(registry, forgePath.replace('/', '_'));
        Family family = family(registry);
        AliasBasis basis = forgeBasis(family, forgeField, forgePath, EvidenceLevel.SINGLE);
        rows.add(tagRow(AliasNotation.FORGE, registry, "forge:" + forgePath, semantic, basis));
        rows.add(memberRow(AliasNotation.FORGE, FORGE_ROOT + family.forge(), forgeField, semantic, basis));
    }

    /** 承载标签常量的类本身也是一条跨加载器别名：同一个注册表族的常量面，两侧各一个类。 */
    private static void tagFamily(List<AliasRow> rows, Family family) {
        String semantic = "class/tagfamily/" + family.registry();
        AliasBasis fabricOne = new AliasBasis(FABRIC_SPEC, FABRIC_VERSION,
                FABRIC_SOURCE + family.fabric() + ".java（承载 " + family.registry() + " 注册表的 c: 常量面）");
        AliasBasis forgeOne = new AliasBasis(FORGE_SPEC, FORGE_VERSION,
                FORGE_SOURCE + " 的内部类 Tags$" + family.forge()
                        + "（承载 " + family.registry() + " 注册表的 forge: 常量面）");
        rows.add(new AliasRow(SemanticKind.CLASS, "", AliasNotation.FABRIC, semantic,
                FABRIC_ROOT + family.fabric(), fabricOne));
        rows.add(new AliasRow(SemanticKind.CLASS, "", AliasNotation.FORGE, semantic,
                FORGE_ROOT + family.forge(), forgeOne));
    }

    /** 附魔标签族只有 Fabric 侧有常量面（Forge 的 Tags 里没有 Enchantments 内部类）。 */
    private static void enchantmentsFamily(List<AliasRow> rows) {
        rows.add(new AliasRow(SemanticKind.CLASS, "", AliasNotation.FABRIC, "class/tagfamily/enchantments",
                FABRIC_ROOT + "ConventionalEnchantmentTags",
                new AliasBasis(FABRIC_SPEC, FABRIC_VERSION,
                        FABRIC_SOURCE + "ConventionalEnchantmentTags.java（承载 enchantments 注册表的 c: 常量面）；"
                                + EvidenceLevel.SINGLE.note())));
    }

    private static AliasRow tagRow(AliasNotation notation, String registry, String spelling, String semantic,
            AliasBasis basis) {
        return new AliasRow(SemanticKind.TAG, registry, notation, semantic, spelling, basis);
    }

    private static AliasRow memberRow(AliasNotation notation, String owner, String field, String semantic,
            AliasBasis basis) {
        return new AliasRow(SemanticKind.MEMBER, "", notation, semantic, owner + "#" + field, basis);
    }

    private static String tagSemantic(String registry, String conventionPath) {
        return "tag/" + registry + "/" + conventionPath;
    }

    private static Family family(String registry) {
        for (Family family : FAMILIES) {
            if (family.registry().equals(registry)) {
                return family;
            }
        }
        throw new IllegalArgumentException("注册表 " + registry + " 没有对应的常量面类：" + FAMILIES);
    }

    /** Fabric 侧一行的依据：哪个文件的哪个字段、常量值是什么、较强弱。 */
    private static AliasBasis fabricBasis(Family family, String field, String path, EvidenceLevel level) {
        return new AliasBasis(FABRIC_SPEC, FABRIC_VERSION,
                FABRIC_SOURCE + family.fabric() + ".java: 字段 " + field + " = register(…, \"" + path
                        + "\")（命名空间 c 由 register 固定）；" + level.note());
    }

    /** Forge 侧一行的依据：同上，字段在 {@code Tags$<内部类>} 里。 */
    private static AliasBasis forgeBasis(Family family, String field, String path, EvidenceLevel level) {
        return new AliasBasis(FORGE_SPEC, FORGE_VERSION,
                FORGE_SOURCE + ": Tags$" + family.forge() + " 的字段 " + field + " = tag(…, \"" + path
                        + "\")（命名空间 forge 由 tag 固定）；" + level.note());
    }

    /** 一个注册表族：注册表 id 与两侧承载常量面的类名。 */
    private record Family(String registry, String fabric, String forge) {}
}
