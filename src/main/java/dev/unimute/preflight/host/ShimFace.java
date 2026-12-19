package dev.unimute.preflight.host;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 垫片源：我们自己的那批类在哪儿、这一面上有哪些类。
 *
 * <h2>为什么必须是一个能回答的入口</h2>
 *
 * <p>没有这一面时，一句「模组点名的垫片类不存在」只能降级成「我们没看垫片」——索引里没有这个来源，
 * 我们就无法区分「垫片确实没有这个类」与「垫片有、只是没并进索引」。两句话的归因正好相反：
 * 前者是模组写错，后者是我们的视野缺口。**判据要能分开两者，就必须先有这一面。**
 *
 * <h2>三样东西，一个产出方</h2>
 *
 * <ul>
 *   <li>{@link #source()}：垫片字节在哪（发行件里是 {@code unimute-loader.jar}，开发时是类目录）。</li>
 *   <li>{@link #classNames(Path)}：来自**按名单收源**的那一半——只按条目名判定，不读字节。发行件也带同一张名单
 *       （{@code META-INF/unimute-shim-classes.tsv}，读法见 {@link HostIndexJarBuilder#shimClassesOf(Path)}），
 *       两条路的类名因此可以逐条对照。</li>
 *   <li>{@link #indexOf(Path, HostClassIndex)}：带成员事实的那一份垫片面索引（摘要里的 {@code shim.face}）。</li>
 * </ul>
 *
 * <p>{@code host/ShimDemandReport} 与 {@code preflight/host/JarInjectionTargetRegistry} 都从这里取，
 * 而不是各算一遍：同一个「哪批类算垫片面」两处实现，迟早一处改了、一处没改，而症状是
 * 「摘要说垫片面 1146 个类、注入判定说垫片里没有」。
 */
public final class ShimFace {

    /** 名字名单来自按条目名枚举（{@link #classNames(Path)}）。 */
    public static final String ORIGIN_BYTES = "shim-source-bytes";

    private ShimFace() {
    }

    /**
     * 垫片字节的位置：本包所在码源。
     *
     * <p>取不到码源（{@code java -cp} 起、从内存加载）是合法形态，所以用 {@link Optional} 表达「说不清」，
     * 不写「{@code null} 就静默返回」的分支——那条分支与「我们没查」在日志上长得一样。
     * 位置解析失败则是我们自己的错（URL 变成非文件路径），带原文抛，不折成「没有垫片源」。
     */
    public static Optional<Path> source() {
        try {
            return Optional.ofNullable(ShimFace.class.getProtectionDomain().getCodeSource())
                    .map(java.security.CodeSource::getLocation)
                    .map(url -> {
                        try {
                            return Path.of(url.toURI());
                        } catch (java.net.URISyntaxException unresolvable) {
                            throw new IllegalStateException(
                                    "垫片源的位置解析不了（加载器说不清从哪儿加载）: " + unresolvable, unresolvable);
                        }
                    });
        } catch (IllegalArgumentException unresolvable) {
            throw new IllegalStateException(
                    "垫片源的位置解析不了（加载器说不清从哪儿加载）: " + unresolvable, unresolvable);
        }
    }

    /**
     * 按名单收源：这个垫片源里落在垫片包（{@link HostIndexJarBuilder#isShimPackage(String)}）下的全部类名。
     *
     * <p>只读条目名、不读字节：这一档要回答的是「我们发得出哪些垫片类」，条目的存在就是答案。
     * 与发行件自带的那张 {@code META-INF/unimute-shim-classes.tsv} 是同一批类的两种取法
     * （一张名单 / 一次枚举），两者的类名可以逐条对照。
     *
     * <p>读不开（zip 坏、目录不可遍历）带路径抛：把「垫片源读不出来」静默折成「垫片面上零个类」，
     * 会让所有「垫片里确实没有」重新变成「我们没看垫片」——那正是这个类要消除的形态。
     */
    public static Set<String> classNames(Path location) throws IOException {
        java.util.Objects.requireNonNull(location, "垫片源路径不得为空");
        Set<String> names = new TreeSet<>();
        if (Files.isDirectory(location)) {
            try (java.util.stream.Stream<Path> files = Files.walk(location)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    String internal = location.relativize(file).toString().replace('\\', '/');
                    addIfShim(names, internal);
                }
            }
            return Set.copyOf(names);
        }
        try (ZipFile zip = new ZipFile(location.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                addIfShim(names, entries.nextElement().getName());
            }
        } catch (IOException unreadable) {
            throw new IOException("垫片源读不出来（" + location + "）：没有它，「垫片里确实没有」只能记成「加载器没看垫片」",
                    unreadable);
        }
        return Set.copyOf(names);
    }

    private static void addIfShim(Set<String> names, String entryName) {
        if (!entryName.endsWith(".class") || entryName.startsWith("META-INF/")) {
            return;
        }
        String internal = entryName.substring(0, entryName.length() - ".class".length());
        if (HostIndexJarBuilder.isShimPackage(internal)) {
            names.add(internal.replace('/', '.'));
        }
    }

    /**
     * 垫片面索引：垫片包里的类、且宿主/库没有提供的那一批，标成 {@code SHIM}。
     *
     * <p>为什么排除「宿主/库已经提供的名字」：我们 jar 里的 {@code org/apache/logging/log4j/**} 是桩，
     * 真字节由 log4j 库给。把桩算进垫片面，等于把「库里有这个类」读成「我们的垫片面没有它」——方向正好相反。
     *
     * <p>为什么不是 {@code IndexSource.shim(我们的 jar)}：那样整只 jar 的类都会被标成 {@code SHIM}，
     * 我们与库同名的桩会让 {@link HostClassIndex} 抛 {@code ConflictingClassException}，启动当场被判死。
     * 这里先按来源事实建一份索引，再把垫片面逐类标出来。
     */
    public static HostClassIndex indexOf(Path location, HostClassIndex hostIndex) throws IOException {
        java.util.Objects.requireNonNull(hostIndex, "宿主索引不得为空");
        HostClassIndex raw = Files.isDirectory(location)
                ? HostClassIndex.ofClassesDirectory(location)
                : HostClassIndex.ofJar(location);
        Set<String> face = new TreeSet<>();
        for (String name : raw.classNames()) {
            if (HostIndexJarBuilder.isShimPackage(name) && !providedByHostOrLibrary(hostIndex, name)) {
                face.add(name);
            }
        }
        return raw.withShimClasses(face);
    }

    /**
     * 这个名字是不是**宿主 / 库 / 制品**已经提供的（垫片自己的条目不算）。
     *
     * <p>为什么要把 {@code SHIM} 排除在外：调用方的宿主索引里可能已经并过一份按名单收的垫片源
     * （{@code JarInjectionTargetRegistry#withShimClasses}）。把它算成「本轮已提供」，这一面就会被判成
     * 「源里一个垫片类都没有」——摘要里于是出现「垫片源在场、垫片面却是空的」这种自相矛盾的行。
     */
    private static boolean providedByHostOrLibrary(HostClassIndex hostIndex, String name) {
        return hostIndex.kindOf(name)
                .filter(kind -> kind != HostClassIndex.SourceKind.SHIM
                        && kind != HostClassIndex.SourceKind.SHIM_VERIFIED)
                .isPresent();
    }

    /** 两个名单的差集行：{@code a-b} 用 {@code -} 打头，只印条数与前若干个名字（对照用，不做判定）。 */
    public static String contrastLine(Set<String> declared, Set<String> observed) {
        List<String> onlyDeclared = new ArrayList<>(new TreeSet<>(declared));
        onlyDeclared.removeAll(observed);
        List<String> onlyObserved = new ArrayList<>(new TreeSet<>(observed));
        onlyObserved.removeAll(declared);
        return "list.declared=" + declared.size() + " list.observed=" + observed.size()
                + " only-declared=" + sample(onlyDeclared) + " only-observed=" + sample(onlyObserved);
    }

    private static String sample(List<String> names) {
        int shown = Math.min(names.size(), 5);
        return names.size() <= shown
                ? "[" + String.join(",", names) + "]"
                : "[" + String.join(",", names.subList(0, shown)) + ",…(+" + (names.size() - shown) + ")]";
    }
}
