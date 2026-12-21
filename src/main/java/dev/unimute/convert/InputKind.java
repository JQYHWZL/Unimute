package dev.unimute.convert;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * 「我们收进来的到底是什么」：按<b>内容</b>判一份输入的形态（不按文件名、不按来源站点标注）。
 *
 * <h2>为什么要有它</h2>
 *
 * <p>{@code mods/} 目录里出现一个不是模组的东西（玩家手滑把资源包丢进来、整合包把光影包塞进 mods/），
 * 此前的结局是 {@code MOD_DEFECT/MOD_METADATA_MISSING}——把「这不是模组」写成「这个模组坏了」。
 * 那句主语是错的：模组没坏，它压根不是模组。判据必须先回答「是什么」，再回答「怎么办」。
 *
 * <h2>七种形态与判据</h2>
 *
 * <table border="1">
 *   <caption>判据只看条目名与条目内容的位置，不看文件扩展名</caption>
 *   <tr><th>形态</th><th>判据</th></tr>
 *   <tr><td>{@link Kind#MOD}</td><td>根上有 {@code fabric.mod.json} 或 {@code META-INF/mods.toml}
 *       或 {@code META-INF/neoforge.mods.toml}</td></tr>
 *   <tr><td>{@link Kind#RESOURCE_PACK}</td><td>有 {@code pack.mcmeta} 且有 {@code assets/} 下的条目</td></tr>
 *   <tr><td>{@link Kind#DATA_PACK}</td><td>有 {@code pack.mcmeta} 且有 {@code data/} 下的条目</td></tr>
 *   <tr><td>{@link Kind#RESOURCE_AND_DATA}</td><td>有 {@code pack.mcmeta} 且 {@code assets/} 与 {@code data/}
 *       <b>都有</b>——这是合法形态，不是冲突</td></tr>
 *   <tr><td>{@link Kind#SHADER_PACK}</td><td>有 {@code shaders/} 且里面有 GLSL 源文件
 *       （{@code .vsh}/{@code .fsh}/{@code .glsl}/{@code .frag}/{@code .comp} 任一）</td></tr>
 *   <tr><td>{@link Kind#COMPOSITE}</td><td>jar/zip 里装着别的包（嵌套的 {@code .zip}/{@code .jar}，
 *       或 {@code packs/} 下的包），且这些嵌套物自身判成上面任一种「包」</td></tr>
 *   <tr><td>{@link Kind#UNKNOWN}</td><td>以上都不成立</td></tr>
 * </table>
 *
 * <h2>两处顺序判断，写在这里免得下一处改走样</h2>
 *
 * <ol>
 *   <li><b>模组优先</b>：一个 jar 既有模组描述符又有 {@code assets/}，它是模组（模组把自己的资源放在自己 jar 里
 *       是常态，见 {@code PackLedger} 那条「随模组加载」的路）。</li>
 *   <li><b>光影先于资源包</b>：光影包常带 {@code pack.mcmeta}（Iris 也读它），但原版加载不了
 *       {@code shaders/} 里的 GLSL；判成资源包会让它进 {@code resourcepacks/} 然后什么都不发生。
 *       所以只要有 GLSL 源，就按光影包处置。</li>
 * </ol>
 *
 * <h2>不做什么</h2>
 *
 * <p>不判「这个资源包能不能用」（那是 {@code RESOURCE_PACK_FORMAT_INCOMPATIBLE} 的事），
 * 不判加载器家族（那是 {@code LoaderClaims}/{@code classification} 的事），不移动任何文件（那是
 * {@code dev.unimute.host.InputSorting} 的事）。本类只回答形态，且只读不写。
 */
public final class InputKind {

    /** 一份输入的形态。 */
    public enum Kind {
        MOD,
        RESOURCE_PACK,
        DATA_PACK,
        RESOURCE_AND_DATA,
        SHADER_PACK,
        COMPOSITE,
        UNKNOWN
    }

    /**
     * 判型结果。
     *
     * @param kind     形态
     * @param evidence 一句可复述的证据（命中的条目名，或「哪个判据都不成立」）
     */
    public record Verdict(Kind kind, String evidence) {
        public Verdict {
            evidence = evidence == null ? "" : evidence;
        }
    }

    private static final String MOD_JSON = "fabric.mod.json";

    /** 包内可见：用例要核对它与唯一处同值（不为了用例把它做成 public）。 */
    static final String MODS_TOML = DescriptorPaths.MODS_TOML;

    private static final String NEOFORGE_TOML = "META-INF/neoforge.mods.toml";

    private static final String PACK_MCMETA = "pack.mcmeta";

    private static final String ASSETS = "assets/";

    private static final String DATA = "data/";

    private static final String SHADERS = "shaders/";

    private static final List<String> SHADER_SOURCE_SUFFIXES =
            List.of(".vsh", ".fsh", ".glsl", ".frag", ".comp");

    /** 嵌套包里最多再读这么多条目判型：够判两种包，又不至于把一个巨包整份读过。 */
    private static final int NESTED_ENTRY_BUDGET = 4096;

    private InputKind() {}

    /**
     * 只按条目名判型（不打开任何东西）：给已经手上有条目清单的调用方用。
     *
     * <p>它<b>判不出</b> {@link Kind#COMPOSITE}——复合包要看嵌套物里面的条目，那需要打开嵌套容器。
     * 判不出时返回 {@link Kind#UNKNOWN}，由 {@link #classify(Path)} 升级成 {@code COMPOSITE}。
     */
    public static Verdict classify(List<String> entries) {
        List<String> normalized = new ArrayList<>(entries.size());
        for (String entry : entries) {
            normalized.add(entry.replace('\\', '/'));
        }
        if (normalized.contains(MOD_JSON)) {
            return new Verdict(Kind.MOD, "根上有 " + MOD_JSON);
        }
        if (normalized.contains(MODS_TOML)) {
            return new Verdict(Kind.MOD, "有 " + MODS_TOML);
        }
        if (normalized.contains(NEOFORGE_TOML)) {
            return new Verdict(Kind.MOD, "有 " + NEOFORGE_TOML);
        }
        Optional<String> glsl = normalized.stream()
                .filter(entry -> entry.startsWith(SHADERS) && isShaderSource(entry))
                .findFirst();
        if (glsl.isPresent()) {
            return new Verdict(Kind.SHADER_PACK, "shaders/ 下有 GLSL 源：" + glsl.get());
        }
        boolean packMeta = normalized.contains(PACK_MCMETA);
        boolean assets = normalized.stream().anyMatch(entry -> entry.startsWith(ASSETS) && entry.length() > ASSETS.length());
        boolean data = normalized.stream().anyMatch(entry -> entry.startsWith(DATA) && entry.length() > DATA.length());
        if (packMeta && assets && data) {
            return new Verdict(Kind.RESOURCE_AND_DATA,
                    PACK_MCMETA + " 同时带 assets/ 与 data/ 的条目：合法形态，不是冲突");
        }
        if (packMeta && assets) {
            return new Verdict(Kind.RESOURCE_PACK, PACK_MCMETA + " + assets/ 下的条目");
        }
        if (packMeta && data) {
            return new Verdict(Kind.DATA_PACK, PACK_MCMETA + " + data/ 下的条目");
        }
        String why = packMeta
                ? "有 " + PACK_MCMETA + " 但 assets/ 与 data/ 都没有条目：判不出是资源包还是数据包"
                : "既没有模组描述符，也没有 " + PACK_MCMETA + "/shaders/ 下的内容";
        return new Verdict(Kind.UNKNOWN, why);
    }

    /**
     * 打开 jar/zip 判型：在 {@link #classify(List)} 之上补一步「里面有别的包吗」。
     *
     * @throws IOException 打不开或读不了（调用方按「读不了」处置，不许折成 {@code UNKNOWN}——
     *                     那会把「我们没读到」写成「它什么都不是」）
     */
    public static Verdict classify(Path archive) throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            List<String> entries = new ArrayList<>();
            List<String> nested = new ArrayList<>();
            var enumeration = zip.entries();
            while (enumeration.hasMoreElements()) {
                ZipEntry entry = enumeration.nextElement();
                String name = entry.getName().replace('\\', '/');
                entries.add(name);
                if (!entry.isDirectory() && isNestedContainer(name)) {
                    nested.add(name);
                }
            }
            Verdict top = classify(entries);
            if (top.kind() != Kind.UNKNOWN) {
                return top;
            }
            List<String> nestedKinds = new ArrayList<>();
            for (String name : nested) {
                Optional<Kind> inside = classifyNested(zip, name);
                if (inside.isPresent() && inside.get() != Kind.MOD && inside.get() != Kind.UNKNOWN) {
                    nestedKinds.add(name + "=" + inside.get());
                }
            }
            if (!nestedKinds.isEmpty()) {
                return new Verdict(Kind.COMPOSITE,
                        "顶层判不出包，但里面装着别的包：" + String.join("、", nestedKinds));
            }
            return top;
        }
    }

    /** 嵌套条目是不是一个「容器」（{@code .jar}/{@code .zip}，或 {@code packs/} 目录下的包）。 */
    public static boolean isNestedContainer(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jar") || lower.endsWith(".zip");
    }

    /** 读一个嵌套容器的条目名并判型；读不了就是 {@link Optional#empty()}（不猜、不当成 UNKNOWN）。 */
    /**
     * 读一个嵌套容器的条目名并判型。
     *
     * <p><b>读不了就抛</b>（{@link IOException}）：把它折成 {@link Optional#empty()} 会把「我们没读到」
     * 写成「它里面什么都没有」，而这两件事在报表里必须区分开。
     */
    static Optional<Kind> classifyNested(ZipFile outer, String name) throws IOException {
        try (InputStream raw = outer.getInputStream(outer.getEntry(name));
                ZipInputStream zip = new ZipInputStream(raw)) {
            List<String> entries = new ArrayList<>();
            ZipEntry entry = zip.getNextEntry();
            while (entry != null && entries.size() < NESTED_ENTRY_BUDGET) {
                entries.add(entry.getName().replace(java.io.File.separatorChar, '/'));
                entry = zip.getNextEntry();
            }
            if (entries.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(classify(entries).kind());
        }
    }

    /** 是不是一个 GLSL 源文件（按扩展名；大小写不敏感）。 */
    public static boolean isShaderSource(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String suffix : SHADER_SOURCE_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    /** 一份输入是不是「包」（资源包/数据包/资源+数据/光影包）：决定它要不要被搬去别的目录。 */
    public static boolean isPack(Kind kind) {
        return kind == Kind.RESOURCE_PACK || kind == Kind.DATA_PACK
                || kind == Kind.RESOURCE_AND_DATA || kind == Kind.SHADER_PACK;
    }

    /** 判型用的文件是不是普通文件（目录与缺失由调用方先说清楚）。 */
    public static boolean isArchive(Path path) {
        return Files.isRegularFile(path) && !Files.isSymbolicLink(path);
    }
}
