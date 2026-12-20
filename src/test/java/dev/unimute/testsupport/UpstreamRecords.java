package dev.unimute.testsupport;

import dev.unimute.failure.UpstreamLedger;
import dev.unimute.failure.UpstreamOracle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * 造「上游那一发」的记录，供用例把 {@code MOD_DEFECT} 判决走完。
 *
 * <p>为什么每条要有两个方向（{@link #failingFor} / {@link #runningFor}）：判决闸的两头都会错，
 * 只提供一个方向的夹具，另一条分支就永远没人走过——而「上游跑通、我们跑不通」正是这个项目
 * 最不允许记错的那一格。
 *
 * <p>provenance 五项全部填满且用同一个 {@code oracleVersion}：缺项的记录按规则不参与判决，
 * 拿它当正面夹具等于把「有对照」与「记录不全」混成同一个数。
 */
public final class UpstreamRecords {

    /** 夹具自称的对照工具版本；换它等于换一份记录，不许在同一批用例里混用。 */
    public static final String ORACLE_VERSION = "unimute-oracle-test/1";

    private UpstreamRecords() {}

    /** 上游对这件制品也失败了，并给出一条能复核的证据行。 */
    public static UpstreamLedger failingFor(Path artifact) throws IOException {
        return UpstreamLedger.of(List.of(record(artifact, UpstreamOracle.Outcome.FAILS, evidenceFor(artifact))));
    }

    /** 上游把同一件制品跑通了。 */
    public static UpstreamLedger runningFor(Path artifact) throws IOException {
        return UpstreamLedger.of(List.of(record(artifact, UpstreamOracle.Outcome.RUNS, "Sound engine started")));
    }

    /** 一件制品的记录，outcome 与证据行由调用方决定。 */
    public static UpstreamOracle record(Path artifact, UpstreamOracle.Outcome outcome, String evidence)
            throws IOException {
        return new UpstreamOracle(
                artifact.getFileName().toString(),
                sha256(artifact),
                "fabric",
                "0.15.11",
                "1.20.1",
                "openjdk 21.0.13.1",
                ORACLE_VERSION,
                outcome,
                evidence,
                "2026-12-20T01:58:57Z");
    }

    /** 一件制品的 sha256 十六进制小写，供用例自己断言。 */
    public static String sha256(Path artifact) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(Files.readAllBytes(artifact)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("JDK 必须带 SHA-256", impossible);
        }
    }

    private static String evidenceFor(Path artifact) {
        return "crash-reports/crash-2026-12-20_095800-client.txt（" + artifact.getFileName() + " 在构造入口抛出）";
    }
}
