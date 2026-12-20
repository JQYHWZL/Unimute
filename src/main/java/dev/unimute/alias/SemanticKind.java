package dev.unimute.alias;

/**
 * 别名表里「一个写法指的是什么东西」的三档。
 *
 * <p>三档不是分类学，是三种<b>必须分开判</b>的语法：标签（{@code namespace:path}）、类（内部名）、
 * 成员（{@code owner#name(descriptor)}）。同一条字符串在三档里的合法判据互不相同，混成一档就会把
 * 「这段文本不是合法的成员写法」静默当成「这个名字在表里没有」——前者是输入坏了，后者是我们缺数据，
 * 两者对玩家的后果相反（拒绝 / 记缺口），所以它们必须有不同的 {@code kind=}。
 *
 * <p>{@link #id()} 是未命中行里那个 {@code kind=} 的值，也是导出表的第一列。它<b>不随人话改</b>：
 * 报表按它分组，改了就是把同一栏拆成两栏。
 */
public enum SemanticKind {
    /** 标签：{@code c:iron_ingots}、{@code forge:ingots/iron}。 */
    TAG,
    /** 类：内部名形态，例如 {@code net/fabricmc/fabric/api/tag/convention/v1/ConventionalItemTags}。 */
    CLASS,
    /** 成员：{@code owner#name} 或 {@code owner#name(descriptor)}。 */
    MEMBER;

    /** 未命中行与导出表里的写法（小写，不加引号、不加修饰）。 */
    public String id() {
        return switch (this) {
            case TAG -> "tag";
            case CLASS -> "class";
            case MEMBER -> "member";
        };
    }
}
