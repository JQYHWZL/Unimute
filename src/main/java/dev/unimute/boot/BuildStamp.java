package dev.unimute.boot;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.Properties;

/**
 * 这一份可执行产物是<b>哪一次构建</b>打的：短 sha、构建时刻、所在分支。
 *
 * <p>存在的理由是一次真实的争执：用户看着屏幕说「东西根本没变」，而我们无法回答他看的是哪一版——
 * 标题只有 {@code Unimute dev (1.20.1)}，两个相隔三十个提交的 jar 长得一模一样。**没有构建戳，
 * 「你看到的是旧版」这句话就既无法证实也无法证伪**，于是双方各自相信自己那一半。
 *
 * <p>三条来源，按优先级：
 * <ol>
 *   <li>包内资源 {@value #RESOURCE}：{@code scripts/entry-jar.sh} 打包时写进去的，这是发行形态；</li>
 *   <li>系统属性 {@value #STAMP_PROPERTY}：给「不经入口 jar 直接跑」的调试用；</li>
 *   <li>都没有：报 {@value #UNKNOWN}，**不编一个看起来像 sha 的串**。</li>
 * </ol>
 *
 * <p>构建戳只出现在启动日志与窗口标题里，不进任何转换输出——那一边要求确定性，同一份输入必须给出同一个结果。
 */
public final class BuildStamp {

    /** 入口 jar 里那份构建清单的资源名（与 {@code scripts/entry-jar.sh} 写的是同一个）。 */
    public static final String RESOURCE = "/unimute-build.properties";

    /** 调试用的覆盖属性，形如 {@code sha=abc1234 time=… tree=…}；发行形态不依赖它。 */
    public static final String STAMP_PROPERTY = "unimute.build.stamp";

    /** 拿不到构建戳时的取值：明确的「不知道」，不是空串。 */
    public static final String UNKNOWN = "unknown";

    /**
     * 产物里没有版本戳时的取值。
     *
     * <p>旧值是 {@code 0.0.0-unversioned}——**那是个假值**：它长得像一个合法版本号（三段数字 + 小写标记），
     * 于是「这一份没有版本戳」在屏幕上与「这是 0.0.0 这一版」无法分辨。假值比缺口贵：缺口至少知道自己缺什么。
     *
     * <p>现在一律 {@code unknown}，并在同一处日志里多打一行 {@link #missingReason()}——
     * 缺戳时必须一眼看出是缺戳，以及**为什么**缺（哪条 git 命令失败、返回了什么）。
     */
    public static final String MISSING = "unknown";

    /** 旧名，值已改为 {@link #MISSING}：留着只为不打断既有引用，新代码请用 {@link #MISSING}。 */
    @Deprecated
    public static final String UNVERSIONED = MISSING;

    /**
     * 产物自报的版本号：读自己这份 jar 的 {@code Implementation-Version}。
     *
     * <p>它只有一处来源——{@code build.gradle} 的 {@code version = '…'}，由打包脚本渲染进 manifest
     * 与 {@code META-INF/unimute-shim.json}。**不许在这里再写一个字面量**：玩家在窗口标题上看到的
     * 与产物自证必须永远是同一串，两处各写一份就会出现「标题说 beta1、产物说 0.1.0」。
     *
     * <p>拿不到 manifest 时返回 {@link #UNVERSIONED}：那不是「编一个版本号」，而是明确说「这份产物没有版本戳」
     * （直接跑 classes 目录、未经打包器的形态就是这种）。发行件一定有 manifest——两个打包器都会写，
     * 并从成品 jar 回读核对。
     */
    public static String version() {
        Package owner = BuildStamp.class.getPackage();
        String declared = owner == null ? null : owner.getImplementationVersion();
        if (declared != null && !declared.isBlank()) {
            return declared;
        }
        // 退一步读构建期生成的戳：跑 classes 目录的开发形态没有 manifest，但有 generateVersionStamp 的产物。
        return stampVersion().orElse(MISSING);
    }

    /** 构建期戳里那一格 {@code version=}；没有戳或戳里没写版本时为空。 */
    private static Optional<String> stampVersion() {
        return stamp()
                .map(properties -> properties.getProperty("version", "").trim())
                .filter(fromStamp -> !fromStamp.isBlank());
    }

    /**
     * 缺戳的原因：**枚举而不是一句自由文本**。
     *
     * <p>为什么要是枚举：调用方要按它分支（`NO_RESOURCE` 是「构建期那一步没跑」，
     * `GIT_FAILED` 是「跑了但 git 不配合」，两者处置不同），而自由文本只能被人读。
     * 它同时是「不拿 `unknown` 字面量兜底」的落点——缺戳时给的是**一个有名字的原因**。
     */
    public enum MissingReason {
        /** 包内根本没有那份戳：既不是入口 jar 形态，也不是 generateVersionStamp 的产物。 */
        NO_RESOURCE,
        /** 戳在，但构建期那几条 git 命令失败了（原因在戳的 {@code missing=} 里）。 */
        GIT_FAILED,
        /** 戳在且 git 正常，但 manifest 没渲染版本。 */
        MANIFEST_ABSENT;

        /** 给人看的一句：连同构建期记下的原始失败文本一起给。 */
        public String describe(String raw) {
            return switch (this) {
                case NO_RESOURCE -> "no-stamp-resource（构建期没生成 " + RESOURCE
                        + "：既不是入口 jar 形态，也不是 generateVersionStamp 产物）";
                case GIT_FAILED -> "git-failed（" + raw + "）";
                case MANIFEST_ABSENT -> "manifest-absent（打包器没渲染 Implementation-Version）";
            };
        }
    }

    /** 缺戳的原因；戳本身读得出来但没记失败原因时，按 {@link MissingReason#MANIFEST_ABSENT} 论。 */
    public static MissingReason missingReason() {
        return stamp()
                .map(stamp -> stamp.getProperty("missing", "").trim().isEmpty()
                        ? MissingReason.MANIFEST_ABSENT
                        : MissingReason.GIT_FAILED)
                .orElse(MissingReason.NO_RESOURCE);
    }

    /** 缺戳原因 + 构建期记下的原始失败文本，一句话写进日志。 */
    public static String missingReasonText() {
        String raw = stamp().map(stamp -> stamp.getProperty("missing", "").trim()).orElse("");
        return missingReason().describe(raw);
    }

    /**
     * 读包内那份构建戳。
     *
     * <p>读不到时返回空——**「没有这份资源」是一个答案，不是一次失败**（跑 classes 目录的开发形态就是没有）；
     * 但**读到了却解析不了**要抛，带码带原因：那说明戳被写坏了，而「戳坏了」与「没有戳」的处置完全不同。
     */
    private static Optional<Properties> stamp() {
        return Optional.ofNullable(BuildStamp.class.getResourceAsStream(RESOURCE)).map(BuildStamp::parse);
    }

    private static Properties parse(InputStream stream) {
        Properties properties = new Properties();
        try (InputStream open = stream) {
            properties.load(new java.io.InputStreamReader(open, java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException unreadable) {
            throw new IllegalStateException(
                    "构建戳读到了却解析不了：" + RESOURCE + " —— " + unreadable.getMessage(), unreadable);
        }
        return properties;
    }

    /**
     * 版本串是从哪来的：{@code manifest}（产物清单自带）/{@code build-stamp}（构建期戳里那一格）/{@code absent}（两处都没有）。
     *
     * <p>必须与 {@link #version()} 说同一件事。此前它只看 manifest，于是戳供版本的构建会印出
     * {@code UNIMUTE_VERSION version=0.1.0-beta1 source=absent code=UNVERSIONED_SOURCE}——
     * 一条自己打自己的日志：明明读到了版本，却声明「来源缺失」。自相矛盾的行比没有更糟，读的人会去修一个不缺的东西。
     */
    public static String versionSource() {
        Package owner = BuildStamp.class.getPackage();
        String declared = owner == null ? null : owner.getImplementationVersion();
        if (declared != null && !declared.isBlank()) {
            return "manifest";
        }
        return stampVersion().isPresent() ? "build-stamp" : "absent";
    }

    /**
     * 这份类是从哪个位置加载的（jar 文件名或目录名）。
     *
     * <p>加它的理由是一次真实的争执：jar manifest 里写着 {@code 0.1.0-beta1}，标题却印出回退值，
     * 于是「到底跑的是哪个 jar」只能靠翻目录猜。这一行让下一次直接读出文件名——不猜。
     */
    public static String origin() {
        java.security.CodeSource source = BuildStamp.class.getProtectionDomain().getCodeSource();
        if (source == null || source.getLocation() == null) {
            return "unknown(no-codesource)";
        }
        String path = source.getLocation().getPath();
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        return name.isEmpty() ? "unknown(directory)" : name;
    }

    private static final String KEY_SHA = "sha";
    private static final String KEY_TIME = "time";
    private static final String KEY_TREE = "tree";
    /** 打包集合的身份：{@code <库数> id=<坐标集合指纹>}；同一个 sha 的两次构建靠它分辨内容是否相同。 */
    private static final String KEY_LIBS = "libs";

    private static volatile BuildStamp cached;

    private final String sha;
    private final String time;
    private final String tree;
    /** 这次是从哪儿读到的：{@code entry-jar} / {@code property} / {@code absent}，写进日志便于分辨。 */
    private final String source;
    private final String libs;

    private BuildStamp(String sha, String time, String tree, String source, String libs) {
        this.sha = sha;
        this.time = time;
        this.tree = tree;
        this.source = source;
        this.libs = libs;
    }

    /** 当前进程的构建戳（进程内只解析一次：它在启动路径上，不重复读盘）。 */
    public static BuildStamp current() {
        BuildStamp local = cached;
        if (local == null) {
            synchronized (BuildStamp.class) {
                local = cached;
                if (local == null) {
                    local = resolve();
                    cached = local;
                }
            }
        }
        return local;
    }

    /**
     * 窗口标题上的后缀：{@code " - 55a81f89"}；拿不到构建戳时是 {@code " - unknown"}。
     *
     * <p>拿不到也照样显示 {@code unknown}，不留空：空后缀与「这一版没有构建戳」看起来一样，
     * 而后者恰恰是我们要让人看见的那件事。
     *
     * <p>分隔符必须是 ASCII。上一版用的是间隔号 {@code U+00B7}，于是加载器<b>自己的默认品牌串</b>
     * 一进 {@code SplashText.requireAscii} 就被当场拒掉（{@code launch-choice} 标题、烤进纹理的版本串
     * 三处都吃这一串）。早期屏幕只许 ASCII 这条规则没有例外，我们的品牌串更不该是它的第一个违反者。
     */
    public static String titleSuffix() {
        return " - " + current().sha;
    }

    /** 启动日志首行：{@code build=<sha> time=<ISO-8601> tree=<branch>}，与标题同源。 */
    public static String line() {
        BuildStamp stamp = current();
        String line = "UNIMUTE_BUILD build=" + stamp.sha + " time=" + stamp.time + " tree=" + stamp.tree
                + " source=" + stamp.source
                + " libs=" + stamp.libs;
        // 三种「不知道」的原因各不相同，混成一句话就会把读的人引到错的地方：
        // 没清单 ≠ 清单在但字段不全 ≠ 用调试属性覆盖过。只有第一种该让人去打包。
        return switch (stamp.source) {
            case "absent" -> line + " why=没有包内清单 " + RESOURCE
                    + "（这次不是入口 jar：直接跑 classes 目录），发行件由 scripts/entry-jar.sh 写这一份";
            case "entry-jar-incomplete" ->
                    line + " why=包内清单在但 sha/time/tree 缺项，缺一个即整条作废";
            case "property-incomplete" ->
                    line + " why=-D" + STAMP_PROPERTY + " 给的戳缺项（sha/time/tree 缺一个即整条作废）";
            default -> line;
        };
    }

    /** 短 sha；未打包时为 {@link #UNKNOWN}。 */
    public String sha() {
        return sha;
    }

    public String time() {
        return time;
    }

    public String tree() {
        return tree;
    }

    /**
     * 这次构建戳是从哪儿读到的：{@code entry-jar} / {@code property} / {@code absent}
     * （以及两个 {@code -incomplete} 形态）。
     *
     * <p>为什么要把这个值单独给出来：窗口标题要说清「没有版本」是哪一种缺——**没有包内清单**（整份都没打包进来）
     * 与**清单在但戳缺项**是两件不同的事，混成一句话会把读的人引到错的下一步。
     */
    public String source() {
        return source;
    }

    private static BuildStamp resolve() {
        Optional<Properties> packaged = packaged();
        if (packaged.isPresent()) {
            Properties properties = packaged.get();
            return of(properties.getProperty(KEY_SHA), properties.getProperty(KEY_TIME),
                    properties.getProperty(KEY_TREE), "entry-jar", properties.getProperty(KEY_LIBS));
        }
        String overridden = System.getProperty(STAMP_PROPERTY, "");
        if (!overridden.isBlank()) {
            Properties parsed = new Properties();
            for (String pair : overridden.trim().split("\\s+")) {
                int equals = pair.indexOf('=');
                if (equals > 0) {
                    parsed.setProperty(pair.substring(0, equals), pair.substring(equals + 1));
                }
            }
            return of(parsed.getProperty(KEY_SHA), parsed.getProperty(KEY_TIME), parsed.getProperty(KEY_TREE),
                    "property", parsed.getProperty(KEY_LIBS));
        }
        return new BuildStamp(UNKNOWN, UNKNOWN, UNKNOWN, "absent", UNKNOWN);
    }

    /** 三个字段缺一个就是「不知道」：只写一半的戳比没有更糟——它会让人以为另一半个字段是可选的。 */
    private static BuildStamp of(String sha, String time, String tree, String source, String libs) {
        boolean complete = sha != null && !sha.isBlank()
                && time != null && !time.isBlank()
                && tree != null && !tree.isBlank();
        return complete
                ? new BuildStamp(sha.trim(), time.trim(), tree.trim(), source, libs == null || libs.isBlank() ? "-" : libs.trim())
                : new BuildStamp(UNKNOWN, UNKNOWN, UNKNOWN, source + "-incomplete", "-");
    }

    /**
     * 包内那份清单；不存在时是 {@link Optional#empty()}。
     *
     * <p>「资源不存在」不是错误，而是一个**可分辨的状态**：说明这次不是入口 jar（Gradle 直跑），
     * 所以走 Optional 而不是 null 守卫——空值是缺席，不是失败，两者的下游行为不同。
     */
    private static Optional<Properties> packaged() {
        return Optional.ofNullable(BuildStamp.class.getResourceAsStream(RESOURCE)).map(BuildStamp::load);
    }

    /** 读包内清单；读不出来走缺陷汇（这一行坏了不该让游戏起不来，但必须留痕）。 */
    private static Properties load(InputStream stream) {
        try (InputStream closing = stream) {
            Properties properties = new Properties();
            properties.load(closing);
            return properties;
        } catch (IOException unreadable) {
            return reportDefect(unreadable);
        }
    }

    /** 构建戳读不出来：打一行带码的缺陷，然后按「没有戳」继续。 */
    private static Properties reportDefect(IOException unreadable) {
        System.err.println("UNIMUTE_BUILD_DEFECT reason=" + RESOURCE + " 读不出来: " + unreadable);
        return new Properties();
    }
}
