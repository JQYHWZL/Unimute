package dev.unimute.preflight.version;

import java.util.Objects;

/**
 * 一条符号要求的档位结论：它是哪一档、凭什么、指向哪里、来源是什么。
 *
 * <p>四个字段各有不可省的理由：
 *
 * <ul>
 *   <li>{@link #tier()}：四档之一（外加 {@code CARRY} / {@code MOD_DEFECT} / {@code UNPROVEN} 三个非档位结局）；</li>
 *   <li>{@link #code()}：可聚合的码——报表按码计数，不按散文；</li>
 *   <li>{@link #evidence()}：凭什么这么判（写的是**表里的事实**，不是「看起来像」）；</li>
 *   <li>{@link #target()}：映射到哪（空串表示没有目标，例如不可映射）；</li>
 *   <li>{@link #mappingSource()}：这一档的来源自述——T3 必须写出「哪个版本的哪份映射、指纹多少」，
 *       其余档位为空串。它是「指得出来」这件事的载体，缺了它 T3 就只剩一句断言。</li>
 * </ul>
 */
public record TierVerdict(String tier, String code, String evidence, String target, String mappingSource) {

    public TierVerdict {
        Objects.requireNonNull(tier, "tier");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(evidence, "evidence");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(mappingSource, "mappingSource");
        if (tier.isBlank() || code.isBlank() || evidence.isBlank()) {
            throw new IllegalArgumentException("档位结论的 tier / code / evidence 不得为空白：" + tier + "/" + code);
        }
    }

    public boolean hasTarget() {
        return !target.isEmpty();
    }

    /** 报表用的一行；字段固定顺序，脚本按 `=` 取值。 */
    public String line() {
        return "xver-tier tier=" + tier + " code=" + code
                + " target=" + (target.isEmpty() ? "-" : target)
                + " mapping=" + (mappingSource.isEmpty() ? "-" : mappingSource)
                + " evidence=" + evidence;
    }
}
