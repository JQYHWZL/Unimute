package dev.unimute.alias;

/**
 * 一条别名行：{@code (kind, 作用域, notation, 写法)} → 语义，附带来源依据。
 *
 * <p>语义 id 是<b>跨写法稳定</b>的那一个键（标签用 {@code tag/<注册表>/<convention 路径>}）。
 * 它是判定「两种写法是不是同一个东西」的唯一依据：{@code c:iron_ingots} 与 {@code forge:ingots/iron}
 * 之所以能并成一栏，不是因为字符串像，而是因为两行都写着同一个语义 id。
 *
 * <p><b>作用域为什么是身份的一部分</b>：标签的身份是 (注册表, 写法)——{@code c:wooden_barrels} 在
 * {@code items} 与 {@code blocks} 上各有一个，写法一模一样。把注册表丢掉，表里就会出现同一个写法指向两个语义
 * （造表时会当场被 {@link AliasCodes#TABLE_DUPLICATE} 拒掉，这正是它该做的事）。类与成员没有这一层，作用域是空串。
 *
 * <p>构造时就过语法闸门：表里不许存在一条自己都不合法的写法。一条坏行会让「表里有这个名字」
 * 与「这个名字不合法」同时成立，那时候下游无论怎么读都错。
 */
public record AliasRow(SemanticKind kind, String scope, AliasNotation notation, String semantic, String spelling,
        AliasBasis basis) {

    public AliasRow {
        if (kind == null) {
            throw new IllegalArgumentException("row.kind 不许为 null");
        }
        if (scope == null) {
            throw new IllegalArgumentException("row.scope 不许为 null（没有作用域时给空串）");
        }
        if (kind == SemanticKind.TAG && scope.isBlank()) {
            throw new IllegalArgumentException("标签行的作用域不许为空：标签的身份是 (注册表, 写法)");
        }
        if (kind != SemanticKind.TAG && !scope.isEmpty()) {
            throw new IllegalArgumentException("类与成员行没有作用域：" + kind.id() + " scope=" + scope);
        }
        if (notation == null) {
            throw new IllegalArgumentException("row.notation 不许为 null（没有写法体系的别名行无法判定方向）");
        }
        if (semantic == null || semantic.isBlank()) {
            throw new IllegalArgumentException("row.semantic 不许为空：没有语义 id 的一行只是字符串对照，判不了「同一语义」");
        }
        if (basis == null) {
            throw new IllegalArgumentException("row.basis 不许为 null：每一行都要说清来源");
        }
        if (!(Spelling.check(kind, spelling) instanceof Spelling.Verdict.Ok ok) || !ok.canonical().equals(spelling)) {
            throw new IllegalArgumentException("row.spelling 必须是该 kind 的合法写法且已是规范形态：kind=" + kind.id()
                    + " spelling=「" + spelling + "」");
        }
    }

    /** 导出表的一行：{@code kind \t 作用域 \t notation \t spelling \t semantic \t spec \t version \t evidence}。 */
    public String exportLine() {
        return kind.id() + "\t" + scope + "\t" + notation.id() + "\t" + spelling + "\t" + semantic
                + "\t" + basis.spec() + "\t" + basis.version() + "\t" + basis.evidence();
    }
}
