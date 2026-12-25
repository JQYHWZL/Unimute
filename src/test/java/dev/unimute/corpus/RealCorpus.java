package dev.unimute.corpus;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 真实语料的定位点，按 <b>Minecraft 版本</b> 分族。三个用例族共用这一处，不再各自写死本机路径。
 *
 * <h2>为什么按版本分</h2>
 *
 * <p>此前的根是 {@code ~/.capy/work/{r13/corpus,round4/mods,round20/corpus/forge}}——
 * 本机某轮临时下载目录，CI 从不创建，于是全部 {@code assumeTrue} 恒假、23 条验收用例永久 SKIPPED
 * （UNIM-204 G-1）。而这几个族要的其实是<b>两种不同版本</b>的制品：
 *
 * <ul>
 *   <li><b>1.20.1</b>：{@code scripts/corpus-1201.tsv} 那 45 件，CI 由 {@code mc-inputs} →
 *       {@code scripts/fetch-mc-corpus.sh} 落到 {@code $HOME/.capy/work/corpus1201}，并导出
 *       {@code UNIMUTE_MC_CORPUS_1_20_1}；</li>
 *   <li><b>1.21.1</b>：NeoForge / Forge 那批（{@code Jade-1.21.1-NeoForge}、{@code balm-neoforge-1.21.1}…），
 *       CI 目前<b>没有任何流水线产出它们</b>。</li>
 * </ul>
 *
 * <h2>两种缺席，两种处置（这是这一笔的全部要点）</h2>
 *
 * <ol>
 *   <li><b>1.20.1 族：缺就红，不留任何 skip 分支。</b>CI 一定会把它落盘，所以「这里没有语料」只可能是
 *       环境被改坏了。红得只会是这一种原因。</li>
 *   <li><b>1.21.1 族：允许跳过，但必须留一行机器可 grep 的痕迹</b>
 *       （{@code CORPUS_ABSENT family=… cases=… expect=UNIMUTE_MC_CORPUS_1_21_1}）。
 *       光 skip 不留痕就是我们审计里点的那个形态——{@code skipped} 与「验过了」在计数里长得一样，
 *       而这一行让它能被数出来。这个数<b>只许降不许升</b>：升了就是有人加了新闸门却没接语料。</li>
 * </ol>
 *
 * <p>{@code UNIMUTE_REAL_MODS_STRICT=1}（CI 的 {@code Test} 步骤会设）表示「本次运行声明语料必须在场」。
 * 本轮它只覆盖 1.20.1 族；1.21.1 族**明确不在它的管辖内**，因为 CI 里根本没有 1.21.1 语料，
 * 拿 STRICT 去要求它只会让红变成噪音、盖住真回归。等 1.21.1 语料接进流水线，再把这一族并进 STRICT。
 */
public final class RealCorpus {

    /** 1.20.1 语料目录（{@code mc-inputs} 导出）：45 件，按 {@code scripts/corpus-1201.tsv} 钉哈希。 */
    public static final String ENV_1_20_1 = "UNIMUTE_MC_CORPUS_1_20_1";

    /** 1.21.1 语料目录：CI 本轮不设；设了就必须真的有内容。 */
    public static final String ENV_1_21_1 = "UNIMUTE_MC_CORPUS_1_21_1";

    /** 声明「语料必须在场」。CI 的 {@code Test} 步骤设它。 */
    public static final String STRICT_ENV = "UNIMUTE_REAL_MODS_STRICT";

    /** 缺席痕迹的前缀：{@code grep -c '^CORPUS_ABSENT'} 就是这个族这一轮没跑的条数。 */
    public static final String ABSENT_MARKER = "CORPUS_ABSENT";

    private RealCorpus() {}

    /**
     * 1.20.1 语料目录：<b>没有就红</b>。
     *
     * <p>不返回「空目录」、不返回 null、不跳过——缺席是环境坏了，不是这条判据不适用。
     */
    public static Path require1201() {
        String corpora = System.getenv(ENV_1_20_1);
        Path path = corpora == null || corpora.isBlank()
                ? Path.of(System.getProperty("user.home"), ".capy", "work", "corpus1201")
                : Path.of(corpora);
        Path absolute = path.toAbsolutePath().normalize();
        if (!Files.isDirectory(absolute)) {
            throw new IllegalStateException("1.20.1 语料目录不在: " + absolute
                    + "（来源 " + (corpora == null || corpora.isBlank()
                            ? "默认路径（未设 " + ENV_1_20_1 + "）" : ENV_1_20_1) + "）"
                    + "；本机跑 `bash scripts/fetch-mc-corpus.sh --into \"" + absolute + "\"` 落到该目录，"
                    + "或把 " + ENV_1_20_1 + " 指到语料目录");
        }
        return absolute;
    }

    /**
     * 1.20.1 语料目录：变量设了就用它，没设就用默认 {@code $HOME/.capy/work/corpus1201}；真的在才返回，否则空。
     *
     * <p>只给「允许带痕迹跳过」的用例族用（它们各自打一行 {@code corpus-absent} 并记 skipped）。
     * 新写的用例一律用 {@link #require1201()}：缺输入不是「判据不适用」。
     */
    public static java.util.Optional<Path> find1201() {
        String corpora = System.getenv(ENV_1_20_1);
        Path path = corpora == null || corpora.isBlank()
                ? Path.of(System.getProperty("user.home"), ".capy", "work", "corpus1201")
                : Path.of(corpora);
        path = path.toAbsolutePath().normalize();
        return Files.isDirectory(path) ? java.util.Optional.of(path) : java.util.Optional.empty();
    }

    /**
     * 语料目录下的那份台账（{@code ledger.tsv}）：语料在场才回答，台账在不在由调用方判。
     *
     * <p>变量没设时同样落到默认 {@code $HOME/.capy/work/corpus1201/ledger.tsv}。
     */
    public static java.util.Optional<Path> ledger1201() {
        return find1201().map(directory -> directory.resolve("ledger.tsv"));
    }

    /** 1.21.1 语料是否在场：变量设了<b>且</b>目录真的在。 */
    public static boolean has1211() {
        String corpora = System.getenv(ENV_1_21_1);
        return corpora != null && !corpora.isBlank() && Files.isDirectory(Path.of(corpora));
    }

    /**
     * 1.21.1 语料目录。**调用前先用 {@link #has1211()} 判**；变量设了但目录不在时这里直接红——
     * 「声明了却没有」比「没声明」更严重，不能算作可跳过的缺席。
     */
    public static Path corpus1211() {
        String corpora = System.getenv(ENV_1_21_1);
        if (corpora == null || corpora.isBlank()) {
            throw new IllegalStateException("1.21.1 语料没声明: " + ENV_1_21_1
                    + "（这一族允许缺席，但必须经 skipAbsent1211 带痕迹跳过，不许在这里当成空目录继续跑）");
        }
        return requireDirectory(Path.of(corpora), ENV_1_21_1);
    }

    /**
     * 语料里点名的一件：不在就红（能走到这里说明语料已声明在场）。
     *
     * <p>**按文件名递归找，不按平铺查**：{@code scripts/fetch-mc-corpus.sh} 落盘用的是
     * {@code <into>/<group>/<filename>}（分组子目录），平铺查会一律查不到——那会让「语料齐全」
     * 被读成「语料被改坏了」，是我们在 UNIM-204 里反复治的那个形态。
     */
    public static Path requireArtifact(Path corpus, String fileName) {
        Path flat = corpus.resolve(fileName);
        if (Files.isRegularFile(flat)) {
            return flat;
        }
        try (var walk = Files.walk(corpus)) {
            Path found = walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().equals(fileName))
                    .sorted()
                    .findFirst()
                    .orElse(null);
            if (found != null) {
                return found;
            }
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("读不了语料目录: " + corpus, failure);
        }
        throw new IllegalStateException("语料里缺这一件: " + flat
                + "（目录 " + corpus + " 下按文件名递归也没找到）；语料目录已声明在场，"
                + "缺件是语料被改坏了，不是本环境不适用");
    }

    /**
     * 1.21.1 族缺席：打一行机器可 grep 的痕迹，然后跳过。
     *
     * @param family 族名，与 {@link #ABSENT_MARKER} 一起构成可计数的一行
     * @param cases  这一族里依赖该语料的用例条数（写死在这里，涨了要显式改）
     */
    public static void skipAbsent1211(String family, int cases) {
        String line = ABSENT_MARKER + " family=" + family + " cases=" + cases
                + " expect=" + ENV_1_21_1 + " env=<unset> why=input-missing corpus-1.21.1-not-materialized";
        System.out.println(line);
        org.junit.jupiter.api.Assumptions.assumeTrue(false, line);
    }

    /** 当前是否处于「语料必须在场」的声明式运行（CI 的 Test 步骤）。 */
    public static boolean strict() {
        return "1".equals(System.getenv(STRICT_ENV));
    }

    private static Path requireDirectory(Path path, String source) {
        Path absolute = path.toAbsolutePath().normalize();
        if (!Files.isDirectory(absolute)) {
            throw new IllegalStateException("语料目录不在: " + absolute + "（来自 " + source + "）"
                    + "；目录不在是这个环境被改坏了，不是这条判据不适用");
        }
        return absolute;
    }

    /** 语料目录里所有 jar（固定排序，结果与文件系统顺序无关）。 */
    public static List<Path> jars(Path corpus) {
        try (var walk = Files.walk(corpus)) {
            return walk.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".jar"))
                    .sorted()
                    .toList();
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("读不了语料目录: " + corpus, failure);
        }
    }
}
