package dev.unimute.alias;

/**
 * 一次未命中的原因，只有三种——多一种就是把两件事混成一栏。
 *
 * <p>{@link #MALFORMED} 与另外两种的关系是<b>先后</b>不是并列：语法不合法时先拒，
 * 不再问「表里有没有」。允许把坏写法判成缺数据，就等于允许它既不进拒绝面也不进记录表。
 */
public enum AliasMissReason {

    /** 语义在表里，但目标写法体系没有对应写法：「这个加载器没有这种写法」。 */
    NO_COUNTERPART("没有对应写法", AliasCodes.MISS_NO_COUNTERPART),
    /** 写法合法，但表里没有：「我们没收录」。 */
    NOT_IN_TABLE("表里没有", AliasCodes.MISS_NOT_IN_TABLE),
    /** 写法本身不合语法：「输入坏了，拒绝」。 */
    MALFORMED("写法非法", AliasCodes.MISS_MALFORMED);

    private final String label;
    private final String code;

    AliasMissReason(String label, String code) {
        this.label = label;
        this.code = code;
    }

    /** 未命中行 {@code reason=} 的人话值（三个值固定，报表按它们分栏）。 */
    public String label() {
        return label;
    }

    /** 同一件事的机器码（导出表、tally、聚合都用它）。 */
    public String code() {
        return code;
    }
}
