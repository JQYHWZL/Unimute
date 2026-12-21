package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 模组 jar 读不动，不许说成「库 jar 用不了」（审③ ⑫）。
 *
 * <p>缺陷原形：上游对照要先给每件输入制品算哈希，而这一步会抛 {@code IOException}；它唯一的上级是入口
 * 那条「输入不可读 → {@code LIBRARY_JAR_UNUSABLE}」（{@code subject=library-jar}）。玩家把坏 jar 放进
 * {@code mods/}，我们的码让他去查 {@code libraries/}——两处目录、两类处置，却共用一枚码。
 *
 * <p>判据：读失败在 {@link LoaderPipeline#shaOfSubject} 就地分档——
 * ①没人认领的（既不在已转换集合、也不在拒绝表里）补一条制品级 {@code MOD_ARCHIVE_UNREADABLE}（带制品名），
 * 由 {@code gateUpstream} 并进判决；
 * ②已经认领的（已交付给加载器 / 已有一条拒绝）只留一行台账——{@code REFUSED} 严格等于「没进运行期」，
 * 给一件已交付的制品再记 REFUSED 会当场撞 {@code LoadReport} 的不变式（整场启动 exit 3）。
 * 两档都**不抛** {@code IOException}。
 */
class ModArchiveReadFailureTest {

    /** 读失败会往放弃清单里记一条（SC002 要求的证据）：本类不验它，但也不许把它漏给同 JVM 的别的用例。 */
    @org.junit.jupiter.api.BeforeEach
    @org.junit.jupiter.api.AfterEach
    void clearLedger() {
        HostBridge.reset();
    }

    @Test
    void anUnclaimedUnreadableJarBecomesAnArtifactLevelRefusal(@TempDir Path directory) {
        Path missing = directory.resolve("gone.jar");
        LoaderPipeline pipeline = new LoaderPipeline();

        LoaderPipeline.ArtifactHashes hashes = pipeline.shaOfSubject(
                new LoaderPipeline.Verdict.Refused(List.of(unrelated()), List.of()), List.of(missing));

        assertEquals(1, hashes.unaccounted().size(), "没人认领的读失败必须变成一条制品级拒绝: " + hashes.unaccounted());
        LoadRefusal refusal = hashes.unaccounted().get(0);
        assertEquals(Refusals.MOD_ARCHIVE_UNREADABLE, refusal.code(),
                "模组侧读不动用制品自己的码，不许折成 LIBRARY_JAR_UNUSABLE");
        assertEquals("gone.jar", refusal.subject(), "必须带制品名，否则玩家不知道该动哪一件");
    }

    @Test
    void anAlreadyRefusedArtifactIsNotRefusedTwice(@TempDir Path directory) throws IOException {
        Path missing = directory.resolve("gone.jar");
        LoadRefusal existing = new LoadRefusal(
                Refusals.MOD_METADATA_MISSING,
                "gone.jar",
                "CLS-006",
                "这件制品的元数据缺字段，转换阶段已经拒过一次，这里不许再补第二条",
                new dev.unimute.failure.Attribution.SingleModArtifact("examplemod", "fabric.mod.json", List.of("fabric.mod.json")),
                false);
        LoaderPipeline pipeline = new LoaderPipeline();

        LoaderPipeline.ArtifactHashes hashes = pipeline.shaOfSubject(
                new LoaderPipeline.Verdict.Refused(List.of(existing), List.of()), List.of(missing));

        assertTrue(hashes.unaccounted().isEmpty(),
                "已经在拒绝表里的制品不许被拒第二次（REFUSED 是「没进运行期」，重复记录会撞报表的不变式）");
        assertTrue(hashes.bySubject().apply("gone.jar").isEmpty(),
                "读不出哈希就是读不出：这张表里不许凭空补一个值");
    }

    @Test
    void anUnreadableJarNeverEscapesAsAnIoException(@TempDir Path directory) throws IOException {
        Path missing = directory.resolve("also-gone.jar");
        Files.writeString(directory.resolve("unrelated.txt"), "x");

        // 方法签名里没有 throws IOException：这一行本身既是编译期断言，也是运行期的「不抛」证明。
        LoaderPipeline.ArtifactHashes hashes = new LoaderPipeline().shaOfSubject(
                new LoaderPipeline.Verdict.Refused(List.of(unrelated()), List.of()), List.of(missing));

        assertTrue(hashes.unaccounted().stream()
                        .anyMatch(refusal -> Refusals.MOD_ARCHIVE_UNREADABLE.equals(refusal.code())),
                "这一件谁都没认领，必须补一条 MOD_ARCHIVE_UNREADABLE: " + hashes.unaccounted());
    }

    /** 读得动的制品照旧拿到哈希：守正方向，防止把「读不出来」当成常态。 */
    @Test
    void aReadableJarStillGetsItsHash(@TempDir Path directory) throws IOException {
        Path jar = directory.resolve("readable.jar");
        Files.writeString(jar, "not really a zip, but readable");

        LoaderPipeline.ArtifactHashes hashes = new LoaderPipeline().shaOfSubject(
                new LoaderPipeline.Verdict.Refused(List.of(unrelated()), List.of()), List.of(jar));

        assertTrue(hashes.unaccounted().isEmpty(), "读得动就不该有任何拒绝: " + hashes.unaccounted());
        assertTrue(hashes.bySubject().apply("readable.jar").isPresent(), "读得动就必须拿到哈希");
    }

    /** 已交付的制品读不出哈希时：不抛、不补拒绝（只留一行台账）。 */
    @Test
    void aDeliveredArtifactIsNotTurnedIntoARefusal(@TempDir Path directory) throws IOException {
        Path missing = directory.resolve("delivered-but-gone.jar");
        UmIr.Mod mod = new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact("delivered-but-gone.jar", "0".repeat(63) + "1", 512L),
                new UmIr.Identity("examplemod", "1.0.0", "examplemod"),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        // Refused(converted) 这一栏里的制品是「转换成功过」的：它们在 read 那一刻已经读得动了，
        // 之后读不动只能是文件被挪走/占用，不许再补一条 REFUSED。
        LoaderPipeline.Verdict verdict =
                new LoaderPipeline.Verdict.Refused(List.of(unrelated()), List.of(mod));

        LoaderPipeline.ArtifactHashes hashes =
                new LoaderPipeline().shaOfSubject(verdict, List.of(missing));

        assertTrue(hashes.unaccounted().isEmpty(),
                "已经交付给加载器的制品不可能再被拒（REFUSED 严格等于没进运行期）");
    }
    /** 一条与本次制品无关的拒绝：Verdict.Refused 的构造要求至少一条记录，而这里只借它的壳。 */
    private static LoadRefusal unrelated() {
        return new LoadRefusal(
                Refusals.MOD_METADATA_MISSING,
                "另一件制品",
                "CLS-006",
                "这条记录只用来满足「拒绝必须带码带证据」的构造不变式，与本次读失败无关",
                new dev.unimute.failure.Attribution.LoaderInternal("preflight", "拒绝必须带记录", true),
                false);
    }
}
