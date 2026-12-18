package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import dev.unimute.corpus.RealCorpus;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

/**
 * 真实大制品必须能进得来：配额是按真实语料的画像定的，不是按想象定的。
 *
 * <p>语料在仓库外（{@code scripts/corpus-1201.tsv} 那 45 件 1.20.1 制品，含四个大制品），不提交进仓库；
 * 目录由 {@code UNIMUTE_MC_CORPUS_1_20_1} 指（CI 的 {@code mc-inputs} 导出）。
 * **缺语料直接失败，不跳过**：CI 一定会把它落盘，这里缺席只可能是环境被改坏了（UNIM-204 G-1）。
 *
 * <p>这一条钉住的是我们自己的回归：条目数上限曾是 5000，四个真实大模组（Steam n Rails 24524 条、
 * create-fabric 13334 条、create 12338 条、女仆 5124 条）因此被整个拒收，而它们本身完全合法。
 */
class RealArtifactQuotaTest {


    /** 改动前的条目数上限：用来证明这四个制品的拒收确实来自我们的旧配额，而不是制品本身。 */
    private static final int FORMER_MAX_ENTRY_COUNT = 5000;

    /** 四个被旧上限咬掉的真实大制品：文件名 → 真实条目数（含目录条目，与 ZipFile 一致）。 */
    private static final List<String> LARGE_ARTIFACTS = List.of(
            "Steam_Rails-1.7.3+forge-mc1.20.1.jar",
            "create-fabric-6.0.8.1+build.1744-mc1.20.1.jar",
            "create-1.20.1-6.0.8.jar",
            "touhoulittlemaid-1.5.3-forge+mc1.20.1.jar");

    @Test
    void everyRealArtifactInTheCorpusOpensUnderTheNewQuotas() throws IOException {
        Path corpus = RealCorpus.require1201();
        List<Path> jars = RealCorpus.jars(corpus);
        assertTrue(jars.size() >= 4, "1.20.1 语料至少要有 4 件，实际找到 " + jars.size() + " 个 jar（目录: " + corpus + "）");

        for (Path jar : jars) {
            SourceJar.Outcome outcome = SourceJar.read(jar);
            if (outcome instanceof SourceJar.Outcome.Refused refused) {
                fail(jar.getFileName() + " 必须在新配额下打开，实际被拒: " + refused.refusal().code() + " / "
                        + refused.refusal().detail());
            }
            SourceJar opened = ((SourceJar.Outcome.Opened) outcome).jar();
            assertEquals(
                    fileEntryCount(jar),
                    opened.entryNames().size(),
                    jar.getFileName() + " 的每个非目录条目都必须读入");
            for (String entry : opened.entryNames()) {
                assertTrue(
                        opened.requireEntry(entry).length <= SourceJar.MAX_ENTRY_UNCOMPRESSED_BYTES,
                        jar.getFileName() + " 的条目 " + entry + " 不得越过单条目限额");
            }
        }
    }

    @Test
    void theFourLargeArtifactsThatTheFormerEntryCapRejectedNowPass() throws IOException {
        Path corpus = RealCorpus.require1201();

        for (String fileName : LARGE_ARTIFACTS) {
            Path jar = RealCorpus.requireArtifact(corpus, fileName);

            long count = allEntryCount(jar);
            assertTrue(
                    count > FORMER_MAX_ENTRY_COUNT,
                    fileName + " 的条目数 " + count + " 必须大于旧上限 " + FORMER_MAX_ENTRY_COUNT
                            + "，否则这条用例证明不了旧上限误杀过它");
            assertTrue(
                    count <= SourceJar.MAX_ENTRY_COUNT,
                    fileName + " 的条目数 " + count + " 必须在新上限 " + SourceJar.MAX_ENTRY_COUNT + " 之内");
            assertInstanceOf(SourceJar.Outcome.Opened.class, SourceJar.read(jar), fileName + " 必须可打开");
        }
    }

    /** 用 JDK 的 ZipFile 独立数一遍中央目录条目（含目录条目，配额数的是这一层），避免被测代码自己证明自己。 */
    private static long allEntryCount(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.stream().count();
        }
    }

    /** 非目录条目数：SourceJar 的条目视图只保留这一层（目录条目没有内容可展开）。 */
    private static long fileEntryCount(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.stream().filter(entry -> !entry.isDirectory()).count();
        }
    }
}
