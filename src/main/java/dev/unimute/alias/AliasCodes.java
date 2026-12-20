package dev.unimute.alias;

/**
 * 别名表在「读它的人」这一侧可能给出的码。
 *
 * <p>与 {@code dev.unimute.failure.HostCodes} 分家，理由与 {@code dev.unimute.symtab.SymtabCodes} 相同：
 * 那一张表管的是「我们拒绝某个模组」的理由，这里管的是「这一段写法我们认不出来 / 表里没有」。
 * 混进那张表会让按码聚合的拒绝数多出一批与制品判决无关的条目——玩家会看到「被拒绝的模组」，
 * 而实际上一条都没有被拒。
 *
 * <p>三枚 {@code ALIAS_MISS_*} 与 {@link AliasMissReason} 一一对应，<b>一一对应不是重复</b>：
 * 枚举是给人读的原因，字符串是给报表聚合的键。两边都由 {@link AliasMissReason#code()} 出，
 * 没有任何一处手写第二份字面量。
 */
public final class AliasCodes {

    /** 写法本身不合语法：必须拒绝，不许当成「表里没有」。 */
    public static final String MISS_MALFORMED = "ALIAS_MISS_MALFORMED";

    /** 写法合法，但表里没有这一条。 */
    public static final String MISS_NOT_IN_TABLE = "ALIAS_MISS_NOT_IN_TABLE";

    /** 写法与语义都在表里，但目标写法体系里没有对应写法（那个加载器的常量/标签面里确实没有）。 */
    public static final String MISS_NO_COUNTERPART = "ALIAS_MISS_NO_COUNTERPART";

    /** 写法不在别名表覆盖的写法体系里（原版命名空间、模组自有包名等）：不计命中也不计未命中，单独计数。 */
    public static final String EXCLUDED_NOTATION = "ALIAS_EXCLUDED_NOTATION";

    /** 表里同一个 (kind, notation, 写法) 出现两条：别名表的完整性坏了，读表时必须炸。 */
    public static final String TABLE_DUPLICATE = "ALIAS_TABLE_DUPLICATE";

    /** 同一个语义在同一个写法体系里登记了两种写法：那会让「同一语义」的判定变成二选一。 */
    public static final String TABLE_AMBIGUOUS = "ALIAS_TABLE_AMBIGUOUS";

    private AliasCodes() {}
}
