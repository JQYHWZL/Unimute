package dev.unimute.preflight.host;

import java.nio.file.Path;
import java.util.List;

/**
 * 「这个名字按哪张表翻」的<b>唯一查询面</b>：装载后的引用扫描（{@code host/**}）与 AT/投影（{@code preflight/host}）
 * 都问它，不许各写一份判据。
 *
 * <p>三态而不是两态，因为「查不到」有三种完全不同的原因，折起来就分不清是谁的债：
 * <ul>
 *   <li>{@link Answer.Resolved}：表里有，给出目标命名空间的名字；</li>
 *   <li>{@link Answer.NotDeclared}：<b>表在、名字不在</b>——这是对模组的正面否定（视野完整）；</li>
 *   <li>{@link Answer.Unavailable}：<b>没有可用的表</b>——我们的视野缺口，必须带具体码与具体表路径，
 *       调用方才能把它写成用户看得懂的一句话。</li>
 * </ul>
 *
 * <p>{@link #open} 不抛：一次启动要把「缺哪几张表」的全貌汇总出来，而不是死在第一张缺表上。
 */
public interface NameQuery {

    /** 本次查询的作用域：MC 版本 + 这一套表声明覆盖的命名空间。 */
    record Scope(String version, List<String> namespaces) {
        public Scope {
            namespaces = List.copyOf(namespaces);
        }
    }

    /** 一次查询的结局（三态，见类注释）。 */
    sealed interface Answer {

        /** 表里有：{@code name} 是 {@code namespace} 一侧的写法。 */
        record Resolved(String namespace, String name) implements Answer {}

        /**
         * 表在、名字不在：这是「我们看全了，确实没有」，与 {@link Unavailable} 不是同一件事。
         *
         * @param namespace 期望它出现在哪个命名空间
         * @param detail    表侧的原文线索（例如「映射表(namespace=…，登记 N 个类)里没有 X」）——
         *                  报表里区分「<b>这张表小</b>」与「<b>这个名字缺</b>」全靠这一句，丢了它就是一片无法归因的红
         */
        record NotDeclared(Scope scope, String namespace, String name, String detail) implements Answer {}

        /**
         * 没有可用的表，或这套表自相矛盾。
         *
         * @param code   稳定码（例如 {@code NAME_QUERY_NO_TABLE}／{@code PROJECTION_SET_INCOMPLETE}）
         * @param detail 人话细节：<b>哪张表、期望在哪、实际状态</b>——只写「没有表」调用方写不出用户视图
         */
        record Unavailable(String code, String detail) implements Answer {}
    }

    /** 本次查询的作用域（缺表时也要能回答「我本该覆盖什么」）。 */
    Scope scope();

    /** 类级查询：{@code internalName} 从 {@code fromNamespace} 一侧翻到 {@code toNamespace} 一侧。 */
    Answer classIn(String fromNamespace, String toNamespace, String internalName);

    /** 成员级查询：名字 + 描述符一起给（只按名字会命中同描述符的另一条）。 */
    Answer memberIn(String fromNamespace, String toNamespace, String ownerInternalName, String memberName,
            String descriptor);

    /**
     * 自查：本次用的表集合与快照指纹那一套是否一致（挡混版）。
     *
     * <p>为什么要在扫描前问一次：同一个接口用两套不同版本的表，读数看起来完全正常，
     * 只是每一条都对不上——那是最难查的一种。
     */
    Answer tablesSelfConsistent();

    /**
     * 按作用域与表集合开一个查询面。<b>不抛</b>：读不出来的表记成 {@link Answer.Unavailable} 的明细，
     * 其余查询照常回答，好让调用方一次汇总「缺哪几张表」。
     */
    static NameQuery open(Scope scope, List<Path> tables) {
        return TableNameQuery.open(scope, tables);
    }
}
