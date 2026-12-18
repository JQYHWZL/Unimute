package dev.unimute.depend;

import dev.unimute.versions.Versions;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 加载器版本号 → 它对应的 Minecraft 版本线。
 *
 * <p>为什么需要一条独立判据：模组作者经常把 {@code minecraftVersion} 写成 {@code "[1,)"}（等于没写），
 * 光靠 MC 版本区间会把 1.21 的制品放进来；而加载器版本号是编码了 MC 版本的，反推它比读作者的手写字段更硬。
 *
 * <p><b>数据不在这里</b>：{@code 43.0 → 1.19.2} 这一串编号线住在
 * {@code resources/dev/unimute/version/profiles/*.json} 的 {@code loaderVersionLines} 里，本类只向
 * {@link Versions#loaderLines(String)} 要，不做第二份表。这样加一版只加数据，代码不动；两份表分叉的那种
 * 事故（判据答一套、拒绝理由印另一套）从结构上就不会再出现。
 *
 * <p><b>取的是区间下限</b>：{@code [46,)} 表示「至少 46」，它的确是给 1.20 线及以后的制品，不是给 1.21 的。
 * 拿下限和我们的目标比，只拒「下限已经比我们新」的制品——那是硬证据；下限更老的制品可能仍然兼容，
 * 不许拒。
 *
 * <p>判不出来就给 {@link Optional#empty()}，由调用方按「无法判定」处理：<b>猜一个版本号比判不了更贵</b>，
 * 猜错会让我们把正常模组判成版本不符。
 */
public final class LoaderVersionLine {

    /** 编号里编码了 MC 版本的加载器；其余加载器（fabric）的编号与 MC 线无关，不猜。 */
    private static final List<String> CODED_LOADERS = List.of("forge", "neoforge");

    /** 一条对应关系：主版本、次版本、编号原样写法、对应 MC 版本。 */
    private record Mapping(int major, int minor, String line, String mcVersion) {}

    private LoaderVersionLine() {}

    /**
     * 按制品的加载器版本范围反推它要的 MC 版本。
     *
     * @param loader 来源加载器（{@code forge} / {@code neoforge} / {@code fabric}）
     * @param range  制品声明的加载器版本范围原文
     * @return 反推出的 MC 版本；反推不出来就是空
     */
    public static Optional<String> mcVersionOf(String loader, String range) {
        String name = loader == null ? "" : loader.toLowerCase(Locale.ROOT);
        return lowerBound(range).<String>flatMap(lower -> switch (name) {
            case "forge" -> lookup(table(name), lower.major(), lower.minor(), false);
            case "neoforge" -> lookup(table(name), lower.major(), lower.minor(), true);
            // Fabric loader 的版本号不含 MC 线；Fabric 制品的 MC 版本由 depends.minecraft 声明，这里不猜。
            default -> Optional.empty();
        });
    }

    /**
     * 这条加载器编号是不是指向一条我们<b>完全不认识、而且比已知表里最新的那条还新</b>的编号线。
     *
     * <p>它回答的是「不是因为模组写错、而是我们的编号表缺了这一代」。三种形态必须分开，混起来就会误杀：
     *
     * <ol>
     *   <li>下限落在已知的主版本家族里、只是次版本没见过（{@code neoforge "[47,)"}）→ <b>不是</b>新线：
     *       家族认识，判不了具体次版本，由调用方记观察；</li>
     *   <li>下限比已知最早的线还老（{@code neoforge "[1,)"}）→ <b>不是</b>新线：那是作者写的恒真下限，
     *       同样记观察；</li>
     *   <li>下限既不落在任何已知家族里、又比表里最新的那一代还大（{@code forge "[62,)"}、
     *       {@code neoforge "[26.0,)"}）→ <b>是</b>新线：我们认不出这一代，按「不确定默认拒绝」拒。</li>
     * </ol>
     *
     * <p>「最新」由数据自己算（MC 版本号最大的那一条），不在代码里写数字——档案一加行，判据自动跟上。
     * Fabric loader 的编号不含 MC 线（见 {@link #mcVersionOf}），对它恒 false，不许拿它拒任何 Fabric 制品。
     *
     * @param loader 来源加载器（{@code forge} / {@code neoforge}）
     * @param range  制品声明的加载器版本范围原文
     */
    public static boolean declaresUnrecognizedNewerLine(String loader, String range) {
        List<Mapping> known = table(loader == null ? "" : loader.toLowerCase(Locale.ROOT));
        if (known.isEmpty()) {
            return false;
        }
        int newestMajor = majorOfNewestLine(known);
        return lowerBound(range)
                .filter(lower -> known.stream().noneMatch(mapping -> mapping.major() == lower.major()))
                .filter(lower -> lower.major() > newestMajor)
                .isPresent();
    }

    /**
     * 我们认得的那几代编号，写成一行给人读（拒绝理由用）。
     *
     * <p>编号按<b>对应的 MC 版本</b>排序（1.20.1 → 1.21.1 这样读下来），写法与档案里**逐字相同**：
     * 玩家在拒绝理由里看到的编号，就是他能在数据文件里查到的那个写法。
     */
    public static String knownLines(String loader) {
        String name = loader == null ? "" : loader.toLowerCase(Locale.ROOT);
        List<Mapping> known = table(name);
        if (known.isEmpty()) {
            return "（" + name + " 的编号不编码 MC 版本，没有编号线可列）";
        }
        List<Mapping> byMinecraft = new ArrayList<>(known);
        byMinecraft.sort((left, right) -> compareSegments(
                segments(left.mcVersion()), segments(right.mcVersion())));
        StringBuilder out = new StringBuilder(name).append(' ');
        for (int index = 0; index < byMinecraft.size(); index++) {
            if (index > 0) {
                out.append('、');
            }
            out.append(byMinecraft.get(index).line());
        }
        return out.toString();
    }

    /**
     * 某个加载器的编号线，来自档案数据（{@code Versions} → {@code ProfileSpecs} → {@code profiles/*.json}）。
     *
     * <p>档案里没有这个加载器、或者这个加载器不是「编号编码 MC 版本」那一类 → 空表（下面三处调用点
     * 各自按「判不了」处理）。档案本身写坏（编号不是点分数字）→ 抛，**不许把坏数据当成「没有这条线」**。
     */
    private static List<Mapping> table(String name) {
        if (!CODED_LOADERS.contains(name)) {
            return List.of();
        }
        List<Mapping> rows = new ArrayList<>();
        for (Versions.Line line : Versions.loaderLines(name)) {
            List<Integer> parsed = segments(line.line());
            if (parsed.isEmpty()) {
                throw new IllegalStateException("档案里的版本线编号不是点分数字：加载器 " + name
                        + " 编号「" + line.line() + "」（来源 " + Versions.LINES_SOURCE + "）");
            }
            rows.add(new Mapping(parsed.get(0), parsed.size() > 1 ? parsed.get(1) : 0,
                    line.line(), line.minecraft()));
        }
        return rows;
    }

    /** 表里 MC 版本最大的那一条的主版本号——「最新一代」的编号（不在代码里写数字）。 */
    private static int majorOfNewestLine(List<Mapping> table) {
        Mapping newest = null;
        for (Mapping mapping : table) {
            if (newest == null
                    || compareSegments(segments(mapping.mcVersion()), segments(newest.mcVersion())) > 0) {
                newest = mapping;
            }
        }
        return newest.major();
    }

    private static int compareSegments(List<Integer> left, List<Integer> right) {
        int length = Math.max(left.size(), right.size());
        for (int index = 0; index < length; index++) {
            int l = index < left.size() ? left.get(index) : 0;
            int r = index < right.size() ? right.get(index) : 0;
            if (l != r) {
                return Integer.compare(l, r);
            }
        }
        return 0;
    }

    /** 一条范围的下限：主版本 + 次版本（次版本缺省为 0）。 */
    private record Lower(int major, int minor) {}

    /**
     * 区间下限的主/次版本号：{@code [46,)}、{@code [47.1.0,)}、{@code (47.2,48)}、{@code 47.4.28} 都认。
     *
     * <p>只读第一个数字段：右端点不参与「下限」判断，上界另由调用方处理。
     */
    private static Optional<Lower> lowerBound(String range) {
        return Optional.ofNullable(range)
                .map(String::strip)
                .filter(text -> !text.isEmpty())
                .flatMap(LoaderVersionLine::lowerBoundOf);
    }

    private static Optional<Lower> lowerBoundOf(String text) {
        String body = text.startsWith("[") || text.startsWith("(") ? text.substring(1) : text;
        int end = body.length();
        for (int candidate : new int[] {body.indexOf(','), body.indexOf(']'), body.indexOf(')')}) {
            if (candidate >= 0 && candidate < end) {
                end = candidate;
            }
        }
        List<Integer> found = segments(body.substring(0, end));
        return found.isEmpty()
                ? Optional.empty()
                : Optional.of(new Lower(found.get(0), found.size() > 1 ? found.get(1) : 0));
    }

    /** 点分数字段；遇到字母就停（{@code 47.1.0-beta} 取到 47.1.0）。 */
    private static List<Integer> segments(String text) {
        List<Integer> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (Character.isDigit(character)) {
                current.append(character);
                continue;
            }
            if (character == '.') {
                if (current.length() > 0) {
                    segments.add(Integer.valueOf(current.toString()));
                    current.setLength(0);
                }
                continue;
            }
            break;
        }
        if (current.length() > 0) {
            segments.add(Integer.valueOf(current.toString()));
        }
        return segments;
    }

    /**
     * 在编号线里找：主版本必须相等；带次版本的那几条线要求次版本也相等。
     *
     * <p>NeoForge 的两个时代共用主子号空间之外的写法差别就在这里：{@code 47.1} 是 1.20.1，
     * 而 {@code 20.2}/{@code 20.4}/{@code 20.6} 与 {@code 21.0}/{@code 21.1} 各有各的线。
     */
    private static Optional<String> lookup(List<Mapping> table, int major, int minor, boolean exactMinor) {
        for (Mapping mapping : table) {
            if (mapping.major() != major) {
                continue;
            }
            if (exactMinor && mapping.minor() != minor) {
                continue;
            }
            return Optional.of(mapping.mcVersion());
        }
        return Optional.empty();
    }
}
