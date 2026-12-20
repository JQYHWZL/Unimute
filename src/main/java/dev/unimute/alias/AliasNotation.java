package dev.unimute.alias;

/**
 * 同一个语义在各加载器里的<b>写法体系</b>。别名表的每一行都属于其中一个体系。
 *
 * <p>为什么「写法体系」不是「加载器」：{@code forge:ingots/iron} 与
 * {@code net/minecraftforge/common/Tags$Items#INGOTS_IRON} 是同一个加载器的两种形态（标签 / 成员），
 * 而 {@code c:iron_ingots} 与 {@code ConventionalItemTags#IRON_INGOTS} 是另一个加载器的两种形态。
 * 所以判「两种写法是不是同一语义」要按 (kind, notation) 两维分桶——只按加载器分，标签与成员会互相撞键。
 *
 * <p>{@link #tagNamespace()} 只对 {@link SemanticKind#TAG} 有意义：标签命名空间是写法的前缀，
 * 而类与成员的前缀是包名，见 {@link #notationOf}。
 */
public enum AliasNotation {
    /** Fabric 生态：标签命名空间 {@code c:}（Fabric API convention tags v1）。 */
    FABRIC("fabric", "c"),
    /** Forge 生态：标签命名空间 {@code forge:}。 */
    FORGE("forge", "forge");

    private final String id;
    private final String tagNamespace;

    AliasNotation(String id, String tagNamespace) {
        this.id = id;
        this.tagNamespace = tagNamespace;
    }

    /** 导出表与未命中行的 {@code notation=} 值。 */
    public String id() {
        return id;
    }

    /** 这个体系里标签用的命名空间（{@code c} / {@code forge}）。 */
    public String tagNamespace() {
        return tagNamespace;
    }

    /**
     * 一段合法写法属于哪个体系；不属于任何一个时返回 {@code null}——<b>调用方必须把它记成「不在别名范围内」，
     * 不许当成「表里没有」</b>：玩家的存档里全是 {@code minecraft:} 与原版类名，把它们算成未命中，
     * 命中率的分母会被原版内容淹掉（那正是「无条件分母」必须配「被排除件数」的理由）。
     */
    public static AliasNotation notationOf(SemanticKind kind, String canonical) {
        if (kind == SemanticKind.TAG) {
            int colon = canonical.indexOf(':');
            String namespace = colon > 0 ? canonical.substring(0, colon) : "";
            for (AliasNotation notation : values()) {
                if (notation.tagNamespace.equals(namespace)) {
                    return notation;
                }
            }
            return null;
        }
        String owner = kind == SemanticKind.MEMBER ? ownerOf(canonical) : canonical;
        if (owner.startsWith("net/fabricmc/")) {
            return FABRIC;
        }
        if (owner.startsWith("net/minecraftforge/")) {
            return FORGE;
        }
        return null;
    }

    /** 成员写法 {@code owner#name} 里的 owner；标签与类原样返回（只有 {@link #notationOf} 用）。 */
    private static String ownerOf(String canonical) {
        int hash = canonical.indexOf('#');
        return hash < 0 ? canonical : canonical.substring(0, hash);
    }
}
