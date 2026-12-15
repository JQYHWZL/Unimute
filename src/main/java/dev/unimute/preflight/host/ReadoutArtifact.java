package dev.unimute.preflight.host;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * 把一次读数落成**可按 sha256 核**的产物：同一份输入在任何机器上算出同一串字节，换了输入字节就变。
 *
 * <h2>为什么读数要落盘</h2>
 *
 * <p>解析率、联结表曝光量这类数一直是「某次会话里跑出来的」：输入带 sha256，输出却没有文件哈希，
 * 于是别人复算不出同一组数，也没法判断文档里那个数是不是这一版判据算的。落盘之后，
 * 文档里每个数都能在产物里 grep 到，产物的 sha256 能把「验过哪一次」钉死。
 *
 * <h2>产物里不放什么</h2>
 *
 * <p>路径、时间、主机名一律不进字节。`report=` 这类行带的是本机绝对路径，`readout.` 行是落盘动作本身的自述——
 * 它们进产物会让同一份输入在两台机器上得到两个 sha256，那这份哈希就没有「标识输入」的意义了。
 */
final class ReadoutArtifact {

    /** 环境相关的行：只出现在 stdout，不进产物字节。 */
    private static final List<String> ENVIRONMENT_PREFIXES = List.of("report=", "readout.");

    private ReadoutArtifact() {}

    /**
     * 写产物并返回其 sha256（小写十六进制）。
     *
     * @param summary 与 stdout 同一份读数文本；路径相关的行按 {@link #artifactContent} 的规则剔除
     */
    static String write(Path target, String summary) throws IOException {
        byte[] bytes = artifactContent(summary).getBytes(StandardCharsets.UTF_8);
        Path parent = target.toAbsolutePath().normalize().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(target, bytes);
        return sha256(bytes);
    }

    /** 产物正文：逐行保留语义行，行尾统一为 {@code \n}，空行与环境行剔除。 */
    static String artifactContent(String summary) {
        List<String> kept = new ArrayList<>();
        for (String raw : summary.split("\n")) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.isBlank()) {
                continue;
            }
            if (ENVIRONMENT_PREFIXES.stream().anyMatch(line::startsWith)) {
                continue;
            }
            kept.add(line);
        }
        return String.join("\n", kept) + "\n";
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(
                    "运行时没有 SHA-256：读数的 sha256 是它唯一的标识，不能降级成别的摘要", missing);
        }
    }
}
