package dev.unimute.merge;

/**
 * 合层面要合并的四类对象。<b>一份制品对每一类只交一次「声称」，本层不读 jar</b>。
 *
 * <p>为什么把类别做成枚举而不是四个互不相干的入口：冲突检测层对玩家只讲一句话，
 * 「哪一类、谁和谁、撞在哪个 id/成员/路径上」。类别是那句话的第一个词，
 * 四条路径各写一份拼法时，报表按类聚合就会分裂成四个拼写变体。
 */
public enum MergeSubject {

    /** {@code META-INF/accesstransformer.cfg}：可见性与 {@code final} 位的放宽。 */
    ACCESS_TRANSFORMER("accesstransformer"),

    /** {@code *.mixins.json} 里指向的注入点：同一落点上第二家能否也落地。 */
    MIXIN("mixin-config"),

    /** {@code assets/**}、{@code data/**}、{@code pack.mcmeta}：同名路径谁覆盖谁。 */
    RESOURCE("resource"),

    /** 同一依赖被多件以不同区间要求：本批可用版本能否同时满足。 */
    DEPENDENCY("dependency");

    private final String label;

    MergeSubject(String label) {
        this.label = label;
    }

    /** 报表与记录表里的写法：小写、连字符，和产物文件名同一套。 */
    public String label() {
        return label;
    }
}
