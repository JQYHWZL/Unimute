package dev.unimute.inject.at;

import dev.unimute.failure.LoadRefusal;

/**
 * 两件制品的 AT 对同一个成员要求相反的 {@code final}：**本次加载必须停**。
 *
 * <p>为什么是异常而不是记一笔缺口：{@code final} 只有两个终态，方向相反的两条规则没有任何一个终态能同时
 * 满足两边。继续加载等于替其中一件制品做了一个它没要求的决定，而症状会出现在运行期、指向模组自己
 * （{@code IllegalAccessError} 或「写不进去的字段」）。
 *
 * <p>携带的是**完整的拒绝记录**（码 + 冲突集 + 来源 + 归因），接缝上只把它转成自己的拒绝形态：
 * 这里是产点，判决在那里，两边都不许重新拼一遍理由。
 */
public final class AccessTransformerConflict extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient LoadRefusal refusal;

    public AccessTransformerConflict(LoadRefusal refusal) {
        super(refusal.code() + ": " + refusal.detail());
        this.refusal = java.util.Objects.requireNonNull(refusal, "refusal");
    }

    /** 这条拒绝的结构化记录：码、对象、条款、理由、归因，一处不缺。 */
    public LoadRefusal refusal() {
        return refusal;
    }
}
