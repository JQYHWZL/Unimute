package dev.unimute.alias;

/**
 * 一条别名的<b>来源依据</b>：哪个规范、哪一版、在哪个文件里能逐字核到。
 *
 * <p>为什么每一行都要带，而不是整张表写一次：整张表写一次时，后来补进来的一行<b>不需要</b>说清依据，
 * 于是「查出来的」与「听说的」在表里长得一样。别名表最坏的失效形态不是查不到，是<b>查到了错的那一对</b>——
 * 两个本来不同的语义被并成一个，玩家的配方会把铁锭当金锭。所以要能逐行回答「你凭什么说这两个写法是同一个」。
 *
 * <p>{@code spec} 与 {@code version} 回答「哪份规范、哪一版」，{@code evidence} 回答「在哪个文件的哪一格」。
 * 语料外的推断（例如「对方常量表里没有对应写法」）也写成一条可复核的证据，不是一句「凭经验」。
 */
public record AliasBasis(String spec, String version, String evidence) {

    public AliasBasis {
        require(spec, "basis.spec");
        require(version, "basis.version");
        require(evidence, "basis.evidence");
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 不许为空：别名表里没有「来源不详」的一行");
        }
    }

    /** 导出表里的人话形态：{@code spec=… version=… evidence=…}。 */
    public String line() {
        return "spec=" + spec + " version=" + version + " evidence=" + evidence;
    }
}
