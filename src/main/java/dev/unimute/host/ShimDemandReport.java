package dev.unimute.host;

import dev.unimute.preflight.host.HostClassIndex;
import dev.unimute.preflight.host.HostIndexJarBuilder;
import dev.unimute.preflight.host.ShimCoverage;
import dev.unimute.preflight.host.ShimDemand;
import dev.unimute.preflight.MixinPreflight;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 垫片面需求的**记录侧**：本次加载里被点名过的垫片类，落进预检那一栏的 {@code ShimDemand}。
 *
 * <p>为什么需要这一层：{@code ShimCoverage} 的分母是「需求面」，而需求只存在于解析那一刻——
 * 事后拿静态清单冒充「这一次真实制品要什么」是错的。过去 {@code ShimDemand} 在产品里**零消费**，
 * 于是那条刻度算得出、却没有任何数据可算。
 *
 * <p><b>垫片源从哪儿来（2026-12-19 改）</b>：本加载器自己的字节——{@code ShimDemandReport} 所在码源
 * （发行件里是 {@code unimute-loader.jar}，开发时是 {@code build/classes/java/main}）。
 * 只把**垫片包**里、且宿主/库**没有提供**的类算进垫片面：
 *
 * <ul>
 *   <li>不按包前缀一刀切：我们自己的 jar 里有 {@code org/apache/logging/log4j/**} 这类**桩**，
 *       真字节由 log4j 库提供。把它们算成垫片面，会把「库里有这个类」读成「我们的垫片面没有它」；</li>
 *   <li>不把整只 jar 当 {@code IndexSource.shim}：{@code HostClassIndex} 在 {@code SHIM ↔ LIBRARY}
 *       同名类上抛 {@code ConflictingClassException}（{@code org/apache/logging/log4j/Logger} 就是一个真实样本），
 *       那样启动会被我方判死。修法由 {@link HostClassIndex#withShimClasses} 在这一层挑出垫片面。</li>
 * </ul>
 *
 * <p>没有那份源时只写一行 {@code shim.demand.pending classes=<D> reason=index.has-no-shim-source}，
 * 明确说这是缺席而不是零覆盖——把 {@code ShimCoverage.absent()} 算出来会把每一条需求都记成
 * 「索引里没有」，{@code cov} 恒为 0。
 *
 * <p>{@code <D>} 与落进 {@link ShimDemand} 的逐条成员**是同一份数据的两个视图**：都来自
 * {@link #collect} 收的那一遍，不许一处数类、一处数成员。
 */
final class ShimDemandReport {

    /** 需求侧只有一条来源时用不到别的；这条常量写死是有意的，读日志的人按它分辨「缺席」与「零覆盖」。 */
    static final String PENDING_REASON = "index.has-no-shim-source";

    private ShimDemandReport() {
    }

    /**
     * 收集本次加载点名的垫片类与成员。
     *
     * <p>去重由 {@link ShimDemand} 自己做（键是类名、值是成员集合）：同一个类被两件制品点名只留一份，
     * 同一个成员被要两次只留一份。所以 {@code demandedClasses()} 就是「distinct 垫片类数」。
     */
    static ShimDemand collect(List<MixinPreflight.SlotClaim> claims) {
        ShimDemand demand = new ShimDemand();
        for (MixinPreflight.SlotClaim claim : claims) {
            String target = claim.targetClass();
            if (HostIndexJarBuilder.isShimPackage(target)) {
                demand.requestedMember(target, claim.member());
            }
        }
        return demand;
    }

    /**
     * 需求面收全：{@code SlotClaim}（注入目标）<b>加上</b>每件制品类文件里的全部类引用
     * （父类/接口/描述符/签名/注解/指令 owner/类常量，与 {@link ModByteResidueGate} 同一次扫描）。
     *
     * <p>v1 只收 {@code SlotClaim}，于是「字段类型里写了一个垫片类」「父类是垫片类」这类引用在需求面上看不见——
     * 漏检的根就在这里。现在两路并集，注入目标只是其中一类证据，不是全部。
     *
     * <p>读不开的制品（zip 坏、输入流断）不静默跳过：规划阶段已经读过同一只 jar，走到这里再失败说明
     * 文件状态变了，带路径抛 {@link IllegalStateException}，不让需求面悄悄少一截。
     */
    static ShimDemand collect(List<MixinPreflight.SlotClaim> claims, List<Path> modJars) {
        ShimDemand demand = collect(claims);
        for (Path jar : modJars) {
            collectJarReferences(jar, demand);
        }
        return demand;
    }

    private static void collectJarReferences(Path jar, ShimDemand demand) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String entryName = entry.getName();
                if (!entryName.endsWith(".class") || entryName.startsWith("META-INF/")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream in = zip.getInputStream(entry)) {
                    bytes = in.readAllBytes();
                }
                for (String referenced : ModByteResidueGate.referencedClasses(entryName, bytes)) {
                    if (HostIndexJarBuilder.isShimPackage(referenced)) {
                        demand.requestedClass(referenced.replace('/', '.'));
                    }
                }
            }
        } catch (IOException | RuntimeException unreadable) {
            // 不吞：规划阶段已经用 ZipFile 读过同一只 jar，这里再读不开说明状态变了（文件被换/被删）。
            // 静默跳过会让需求面悄悄少一截，正是本类要堵的那类漏洞，故带 jar 路径抛出。
            throw new IllegalStateException("模组制品读不出来（需求面收集）：" + jar + " → " + unreadable, unreadable);
        }
    }

    /**
     * 本次点名、但本加载器**确实取不到字节**的垫片类（升序点名）。
     *
     * <p>判据是运行期真正供字节的那一处（{@link HostClassLoader#shimBytes}），不是索引里的声明：
     * 索引说「我们是垫片」而字节取不到时，模组拿到的是 {@code HOST_CLASS_ABSENT}，那就是缺口。
     * 行尾的 {@code reason=shim-bytes-absent} 与 {@code pendingLine} 的 {@code reason=} 同一格式。
     */
    static String missingLine(ShimDemand demand) {
        TreeSet<String> missing = new TreeSet<>();
        for (String name : demand.snapshot().keySet()) {
            if (HostClassLoader.shimBytes(name.replace('.', '/')).isEmpty()) {
                missing.add(name);
            }
        }
        return "shim.demand.missing classes=" + missing.size()
                + " names=" + (missing.isEmpty() ? "[]" : String.join(",", missing))
                + " reason=shim-bytes-absent";
    }

    /** 一个都没点名时也要有对象可印（{@code <D>=0} 是真值，不是「没算」）。 */
    static ShimDemand collect(Collection<String> demandedClasses) {
        ShimDemand demand = new ShimDemand();
        for (String target : new TreeSet<>(demandedClasses)) {
            if (HostIndexJarBuilder.isShimPackage(target)) {
                demand.requestedClass(target);
            }
        }
        return demand;
    }

    /**
     * 启动摘要那一行。**不许出现 {@code cov}**：没有带 SHIM 源的索引时那个比值恒为 0，
     * 印出来就是把「我们没问」读成「一条都没覆盖」。
     */
    static String pendingLine(ShimDemand demand) {
        return "shim.demand.pending classes=" + demand.demandedClasses() + " reason=" + PENDING_REASON;
    }

    /**
     * 本次装配的垫片字节在哪儿：本类自己的码源。
     *
     * <p>取不到码源（用 {@code java -cp} 起、或从内存加载）是合法形态，所以用 {@link java.util.Optional}
     * 表达「说不清」，不写「{@code null} 就静默返回」的分支——那条分支与「我们没查」在日志上长得一样。
     * 位置解析失败则是我们自己的错（URL 变成非文件路径），带原文抛，不折成「没有垫片源」。
     */
    static java.util.Optional<Path> shimSource() {
        try {
            return java.util.Optional.ofNullable(ShimDemandReport.class.getProtectionDomain().getCodeSource())
                    .map(java.security.CodeSource::getLocation)
                    .map(url -> {
                        try {
                            return Path.of(url.toURI());
                        } catch (java.net.URISyntaxException unresolvable) {
                            throw new IllegalStateException(
                                    "垫片源的位置解析不了（加载器说不清从哪儿加载）: " + unresolvable,
                                    unresolvable);
                        }
                    });
        } catch (IllegalArgumentException unresolvable) {
            throw new IllegalStateException(
                    "垫片源的位置解析不了（加载器说不清从哪儿加载）: " + unresolvable, unresolvable);
        }
    }

    /**
     * 本次装配的**垫片面**索引：垫片包里的类、且宿主/库没有提供的那一批，标成 {@code SHIM}。
     *
     * <p>为什么排除「宿主/库已经提供的名字」：我们 jar 里的 {@code org/apache/logging/log4j/**} 是桩，
     * 真字节由 log4j 库给。把桩算进垫片面，等于把「库里有这个类」读成「我们的垫片面没有它」——
     * 方向正好相反的一条假债。判据只看 {@code hostIndex.kindOf(...)} 是否为空，不猜包名。
     *
     * <p>为什么不是 {@code IndexSource.shim(我们的 jar)}：那样整只 jar 的类都会被标成 {@code SHIM}，
     * 我们与库同名的桩（log4j 那一族）会让 {@code HostClassIndex} 抛 {@code ConflictingClassException}，
     * 启动当场被判死。这里先按来源事实建一份索引，再把垫片面逐类标出来。
     *
     * @param hostIndex 本次加载的宿主索引（客户端 jar + 库）；用来回答「这个类是不是宿主/库已经有的」
     * @return 空表示说不清垫片源在哪儿（没有码源）——那时只印 {@code pending}，不印 `cov`
     */
    static java.util.Optional<HostClassIndex> shimIndex(HostClassIndex hostIndex) {
        java.util.Objects.requireNonNull(hostIndex, "宿主索引不得为空");
        return shimSource().map(location -> shimFaceOf(location, hostIndex));
    }

    /**
     * 垫片面索引本体：源位置已经定下来之后的那一步。{@link #shimIndex} 只回答「源在不在」，
     * 缺席沿 {@link java.util.Optional} 传出去，所以这里不存在「查了又空就提前返回」的分支。
     *
     * @param location  垫片源：类目录或 jar
     * @param hostIndex 本次加载的宿主索引
     * @return 只把「垫片包里的类、且宿主/库没有提供」的那一批标成 {@code SHIM}
     */
    private static HostClassIndex shimFaceOf(Path location, HostClassIndex hostIndex) {
        HostClassIndex raw;
        try {
            raw = java.nio.file.Files.isDirectory(location)
                    ? HostClassIndex.ofClassesDirectory(location)
                    : HostClassIndex.ofJar(location);
        } catch (IOException unreadable) {
            throw new IllegalStateException(
                    "垫片源读不出来（" + location + "）：没有它，「垫片里确实没有」就只能记成「加载器没看垫片」",
                    unreadable);
        }
        java.util.Set<String> face = new TreeSet<>();
        for (String name : raw.classNames()) {
            if (HostIndexJarBuilder.isShimPackage(name) && hostIndex.kindOf(name).isEmpty()) {
                face.add(name);
            }
        }
        return raw.withShimClasses(face);
    }

    /**
     * 垫片面覆盖的摘要行（P1-3 / P1-5）：库存、类级三档、**成员级**覆盖，以及差哪些成员的逐条点名。
     *
     * <p>为什么要有成员级那一行：类级 {@code cov} 只在「这个类的成员表算不算全」上分档，一个
     * {@code PARTIAL} 的垫片类永远是 0，而它到底缺哪个成员没人说得出来。成员级的分母是
     * 「本次被点名过的成员数」，分子是「我们字节里真的有的那些」——删掉一个垫片成员，
     * 这一行当天就会从 {@code 11/12} 掉到 {@code 10/12} 并点名，不需要谁去查。
     *
     * <p><b>空输入不许当满分</b>：一个成员都没被点名时写 {@code state=not-collected}，
     * 不写 {@code complete}——「没有需求」与「全部覆盖」是两件事。
     */
    static List<String> coverageLines(java.util.Optional<HostClassIndex> shims, ShimDemand demand) {
        return shims.map(index -> coverageOf(index, demand))
                .orElseGet(() -> List.of(pendingLine(demand)));
    }

    /** 有了垫片面索引之后的读数：缺席那一档由 {@link #coverageLines} 的 {@code orElseGet} 接走。 */
    private static List<String> coverageOf(HostClassIndex index, ShimDemand demand) {
        String source = shimSource().map(Path::getFileName).map(Path::toString).orElse("-");
        if (index.shimFaceClasses() == 0) {
            // 源在、垫片面却是空的：把这份空源拿去算覆盖，会把每一条需求都记成「索引里没有」——
            // 那是「我们看错了地方」，不是「垫片一条都没覆盖」。两件事必须分成两行。
            return List.of(
                    "shim.face.classes=0 state=absent reason=shim-source-has-no-shim-classes source=" + source,
                    pendingLine(demand));
        }
        ShimCoverage coverage = ShimCoverage.of(index, demand.snapshot());
        List<String> lines = new ArrayList<>();
        lines.add("shim.face.classes=" + coverage.shimFaceClasses()
                + " state=present source=" + source);
        lines.add(coverage.line());
        int demanded = 0;
        int covered = 0;
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, java.util.Set<String>> entry : new TreeMap<>(demand.snapshot()).entrySet()) {
            java.util.Set<String> selectors = new TreeSet<>(entry.getValue());
            if (selectors.isEmpty()) {
                continue;
            }
            demanded += selectors.size();
            List<String> absent = index.absentMembers(entry.getKey(), selectors);
            covered += selectors.size() - absent.size();
            for (String member : absent) {
                missing.add(index.canonicalName(entry.getKey()) + "#" + member);
            }
        }
        String state = demanded == 0 ? "not-collected" : (covered == demanded ? "complete" : "incomplete");
        lines.add("shim.coverage covered=" + covered + "/" + demanded + " state=" + state
                + (demanded == 0 ? " reason=shim.demand.has-no-member-selectors" : ""));
        for (String member : missing) {
            lines.add("shim.coverage.missing " + member);
        }
        return List.copyOf(lines);
    }
}
