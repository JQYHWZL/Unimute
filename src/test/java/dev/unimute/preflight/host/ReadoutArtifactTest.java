package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 读数产物的两条不变式：**同一份语义行 → 同一串字节与同一个 sha256**，以及**扰动输入 → 数与 sha256 都变**。
 *
 * <p>第二条是这份读数的证伪形态。少了它，「产物有 sha256」只证明文件写成功了，证明不了判据读过输入：
 * 一份被写死的常量也能算出稳定的 sha256。
 */
class ReadoutArtifactTest {

    private static final String FULL = """
            corpus.jars=37
            corpus.classes.scanned=36124
            references.intermediary.distinct=14296
            references.srg.distinct=14362
            projection.unjoined=27946
            exposure.RESOLVED=8090
            exposure.CLASS_NOT_MAPPED_AND_NOT_INDEXED=6201
            exposure.MEMBER_NOT_MAPPED=0
            exposure.MEMBER_MALFORMED=5
            """;

    @Test
    void sameSemanticLinesAtDifferentPathsCarryTheSameSha(@TempDir Path temp) throws IOException {
        String first = ReadoutArtifact.write(temp.resolve("a/unjoined.txt"), FULL);
        String second = ReadoutArtifact.write(temp.resolve("b/unjoined.txt"), FULL);

        assertEquals(first, second, "路径不进产物字节：同一份读数在两个位置必须是同一个 sha256");
        assertEquals(
                Files.readString(temp.resolve("a/unjoined.txt"), StandardCharsets.UTF_8),
                Files.readString(temp.resolve("b/unjoined.txt"), StandardCharsets.UTF_8));
    }

    @Test
    void perturbedInputChangesBothTheNumbersAndTheSha(@TempDir Path temp) throws IOException {
        String perturbed = FULL.replace("exposure.RESOLVED=8090", "exposure.RESOLVED=8089");

        String before = ReadoutArtifact.write(temp.resolve("before.txt"), FULL);
        String after = ReadoutArtifact.write(temp.resolve("after.txt"), perturbed);

        assertNotEquals(before, after, "数变了而 sha256 不变，说明产物根本没把这个数带进去");
    }

    @Test
    void environmentLinesStayOutOfTheArtifact(@TempDir Path temp) throws IOException {
        String summary = "projection.unjoined=27946\n"
                + "report=C:\\Users\\someone\\coverage.tsv\n"
                + "readout.path=C:\\build\\readouts\\unjoined.txt\n"
                + "readout.sha256=whatever\n";

        Path artifact = temp.resolve("unjoined.txt");
        ReadoutArtifact.write(artifact, summary);

        assertEquals("projection.unjoined=27946\n", Files.readString(artifact, StandardCharsets.UTF_8));
    }

    @Test
    void printedShaIsTheShaOfTheFileBytes(@TempDir Path temp) throws IOException {
        Path artifact = temp.resolve("unjoined.txt");
        String sha = ReadoutArtifact.write(artifact, FULL);

        byte[] bytes = Files.readAllBytes(artifact);
        String recomputed;
        try {
            recomputed = HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException missing) {
            throw new IllegalStateException("测试机没有 SHA-256", missing);
        }

        assertEquals(recomputed, sha, "打印的 sha256 必须等于磁盘上那份字节的 sha256（file + sha256sum 能复核）");
        assertTrue(sha.matches("[0-9a-f]{64}"), "sha256 是小写十六进制 64 位，不是缩写：缩写在两份产物上会撞");
    }
}
