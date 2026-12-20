package dev.unimute.failure;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个制品在<b>上游加载器</b>里的那一次运行结果，是我们对外说「这是模组的缺陷」时唯一可出示的对照。
 *
 * <p>为什么需要它：单制品证据（{@link Attribution.SingleModArtifact}）只证明「缺陷位置落在制品内部」，
 * 不证明「上游也同样跑不通」。同一件制品上游跑得通、我们跑不通，那是我们的债；
 * 把它记成 {@code MOD_DEFECT} 等于把我们的债记给模组，而玩家看到的是「模组坏了」。
 *
 * <p>因此 {@link UpstreamGate} 只认一条判据：<b>能指向上游同一制品的同一失败</b>。
 * 指向需要五样东西（provenance），缺任何一样这条记录都<b>不参与判决</b>：
 * {@code oracleVersion}、{@code minecraftVersion}、{@code jdkVersion}、{@code loaderVersion}、
 * {@code artifactSha256}。少一样就没法说清「上游那一发是什么环境下的」——
 * 一句「上游也崩了」在换过 loader 版本之后可能完全不成立。
 *
 * @param artifactFileName 制品文件名，用于人读与日志对位（判定不依赖它，依赖 sha256）
 * @param artifactSha256   制品内容哈希（{@code <hex64>}），身份的唯一依据
 * @param loaderName       上游加载器名，例如 {@code fabric}、{@code neoforge}
 * @param loaderVersion    上游加载器版本，例如 {@code 0.15.11}
 * @param minecraftVersion 目标游戏版本，例如 {@code 1.20.1}
 * @param jdkVersion       上游那一发用的 JDK，例如 {@code openjdk 21.0.13.1}
 * @param oracleVersion    产出这条记录的对照工具版本
 * @param outcome          上游结局：跑通或失败
 * @param evidence         上游那一发的具体证据（日志行 / 退出码 / 断言名），失败时不得为空
 * @param when             该次运行的 UTC 时间戳，同一制品有多条记录时按它取最新
 */
public record UpstreamOracle(
        String artifactFileName,
        String artifactSha256,
        String loaderName,
        String loaderVersion,
        String minecraftVersion,
        String jdkVersion,
        String oracleVersion,
        Outcome outcome,
        String evidence,
        String when) {

    /** 上游结局。{@link #FAILS} 是 {@code MOD_DEFECT} 成立的<b>必要条件</b>。 */
    public enum Outcome {
        /** 上游把同一件制品跑通了（进到可观测的成功点）。 */
        RUNS,
        /** 上游对同一件制品也失败了。 */
        FAILS
    }

    /** 判决必须的五项 provenance，按报告里的固定顺序列出。 */
    private static final String[] PROVENANCE_KEYS = {
        "oracleVersion", "minecraftVersion", "jdkVersion", "loaderVersion", "artifactSha256"
    };

    public UpstreamOracle {
        artifactFileName = text(artifactFileName, "");
        evidence = text(evidence, "");
        when = text(when, "");
        loaderName = text(loaderName, "");
        loaderVersion = text(loaderVersion, "");
        minecraftVersion = text(minecraftVersion, "");
        jdkVersion = text(jdkVersion, "");
        oracleVersion = text(oracleVersion, "");
        artifactSha256 = text(artifactSha256, "").toLowerCase(java.util.Locale.ROOT);
        if (outcome == null) {
            throw new IllegalArgumentException("上游对照必须给出结局（RUNS / FAILS）: " + artifactFileName);
        }
    }

    private static String text(String value, String fallback) {
        return value == null ? fallback : value.trim();
    }

    /**
     * 缺哪些 provenance 键。返回空表示这条记录可以参与判决；非空表示它只能作参考。
     *
     * <p>为什么按「缺哪几个键」而不是一个布尔：报告里要能写出「这条记录缺 jdkVersion」，
     * 否则读的人只知道它没用，不知道补什么才能让它有用。
     */
    public List<String> missingProvenance() {
        List<String> missing = new ArrayList<>();
        if (oracleVersion.isEmpty()) {
            missing.add("oracleVersion");
        }
        if (minecraftVersion.isEmpty()) {
            missing.add("minecraftVersion");
        }
        if (jdkVersion.isEmpty()) {
            missing.add("jdkVersion");
        }
        if (loaderVersion.isEmpty()) {
            missing.add("loaderVersion");
        }
        if (!artifactSha256.matches("[0-9a-f]{64}")) {
            missing.add("artifactSha256");
        }
        return missing;
    }

    /** 五项 provenance 是否齐全。缺任何一项，这条记录不参与判决。 */
    public boolean provenanceComplete() {
        return missingProvenance().isEmpty();
    }

    /** 供判决与报告复述的一行身份，例如 {@code fabric:0.15.11 / MC 1.20.1 / openjdk 21.0.13.1}。 */
    public String identityLine() {
        return loaderName
                + ":"
                + loaderVersion
                + " / MC "
                + minecraftVersion
                + " / "
                + jdkVersion
                + " / 制品 sha256 "
                + artifactSha256;
    }

    /** provenance 五项键名的固定顺序，报告与拒绝理由按它列缺失项。 */
    public static List<String> provenanceKeys() {
        return List.of(PROVENANCE_KEYS);
    }
}
