package dev.unimute.preflight.host;

import java.util.Optional;

/**
 * 一行索引事实的**来源**：原版客户端 jar、Forge 补丁面（口径 {@code 42b42b9a}）、加载器的垫片面。
 *
 * <h2>为什么来源必须是一个可查的值</h2>
 *
 * <p>同一个成员名在加载器这里可能来自三处，而三处的失败含义完全不同：
 *
 * <ul>
 *   <li>{@link #VANILLA}：原版客户端 jar 自己声明的。查不到它，是<b>加载器的索引漏了</b>；</li>
 *   <li>{@link #PATCH_ADDED}：只有打完 Forge 二进制补丁的客户端才有。模组按补丁后的签名写着，
 *       加载器的宿主是「原版 + 垫片」，所以这类名字<b>只可能来自补丁面</b>——归加载器侧未完成项；</li>
 *   <li>{@link #SHIM_ADDED}：加载器自己的垫片面声明的（{@code net/minecraftforge/**} 这类上游包名前缀）。
 *       垫片面的成员表<b>按构造不全</b>，所以「垫片里有这个类但没这个成员」不等于宿主里也没有。</li>
 * </ul>
 *
 * <p>过去这三者混在一张表里、来源只写在注释与本机日志里，于是「加载器查不到」与「本来就没有」分不清，
 * 归因只能靠推断（「映射表里没有这一行，所以大概是补丁加的」）。推断不是事实：它把「加载器的表不全」
 * 也算成「补丁加的」，方向刚好是把模组的事改记成加载器的债。这一列是把这个事实变成可查询的输入。
 *
 * <h2>为什么「标不出来」不是第四种来源</h2>
 *
 * <p>{@link #UNLABELED} 不是一种来源，而是「加载器对这一行没有资格下结论」：补丁面自己记着
 * {@code MEMBER_UNRESOLVED}、或那一行自称的来源加载器读不懂。这种行必须带码留痕，<b>绝不许默认成
 * {@link #VANILLA}</b>——默认成原版会让「本来就没有」长成「加载器漏了」，下一次有人照它去补一份不存在的成员。
 */
public enum MemberSource {

    /** 原版客户端 jar（{@code libs/minecraft-1.20.1-intermediary.jar}，intermediary 命名空间）自己声明。 */
    VANILLA("vanilla", "原版"),

    /** 只有打完 Forge 二进制补丁的客户端才有：补丁面的 {@code MEMBER_ADDED} / {@code CLASS_ADDED} 那一档。 */
    PATCH_ADDED("patch", "补丁加"),

    /** 加载器自己的垫片面（上游包名前缀目录）声明；成员表按构造不全，缺成员不代表宿主没有。 */
    SHIM_ADDED("shim", "垫片加");

    /**
     * 这一行的来源标不出来时的取值。它不是来源，是「没有结论」，所以不进枚举：
     * 枚举里多一个值，{@code switch} 的穷尽性就会把「没有结论」当成一种正常来源来处理。
     */
    public static final String UNLABELED = "unresolved";

    private final String id;
    private final String label;

    MemberSource(String id, String label) {
        this.id = id;
        this.label = label;
    }

    /** 表里的稳定拼写（ASCII）：写进 TSV 的 {@code source.id} 列，跨语言消费方按它判。 */
    public String id() {
        return id;
    }

    /** 玩家与报告读的中文标注：{@code 原版} / {@code 补丁加} / {@code 垫片加}。 */
    public String label() {
        return label;
    }

    /**
     * 按中文标注反查。查不到返回空：调用方必须自己决定「拒绝还是留痕」，本枚举不替它默认成任何一种。
     */
    public static Optional<MemberSource> byLabel(String label) {
        for (MemberSource source : values()) {
            if (source.label.equals(label)) {
                return Optional.of(source);
            }
        }
        return Optional.empty();
    }

    /** 按 {@link #id()} 反查；{@link #UNLABELED} 不在这里，它是「没有结论」。 */
    public static Optional<MemberSource> byId(String id) {
        for (MemberSource source : values()) {
            if (source.id.equals(id)) {
                return Optional.of(source);
            }
        }
        return Optional.empty();
    }
}
