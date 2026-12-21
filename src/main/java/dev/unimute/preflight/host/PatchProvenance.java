package dev.unimute.preflight.host;

import dev.unimute.cache.CacheKey;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.Refusals;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * 发行件里那两张**预检表**的读端与自证：三来源表（{@code three-source}）与 yarn 对照表（{@code yarn-alias}）。
 *
 * <h2>为什么是「内容寻址 + 清单」而不是「放个文件在 jar 里」</h2>
 *
 * <p>这两张表都没有版本可言，只有内容。同一个名字被两处并发重写，「我验的是哪一份」永远说不清——
 * 本仓为这条付过代价（索引 jar 被换回旧版，结论集体指向模组）。所以每份表的名字带内容 sha，
 * 旁边一份 {@code META-INF/unimute-tables/manifest.properties} 逐项记 sha / 字节数 / 版本 / 来源 / 许可证。
 *
 * <h2>三种状态，三种结局</h2>
 *
 * <ul>
 *   <li>{@link State#PRESENT}：清单在、每份表的正文哈希都对得上——归因可以按三来源表作答；</li>
 *   <li>{@link State#ABSENT}：这份分发没带表（例如只打了类、没跑表打包那一步）。**带码留痕**，
 *       归因退回映射表推断，且这一行印出码与原因，绝不静默；</li>
 *   <li>{@link State#MISMATCH}：清单说一份内容、字节是另一份。**带码拒**：本类拒绝用它作答
 *       （{@link #factOf} 返回 {@code Unknown(PATCH_PROVENANCE_MISMATCH)}），归因只能落加载器侧未完成项，
 *       绝不拿一份来历不明的表去指认模组。</li>
 * </ul>
 *
 * <p>「退回推断」与「拿坏表作答」必须分开：前者是缺件（可见、可补），后者是把错答案钉进归因。
 */
public final class PatchProvenance {

    /** 清单在容器里的相对路径（jar 内或 {@code tables/} 目录内都用同一个键）。 */
    public static final String MANIFEST_RESOURCE = "META-INF/unimute-tables/manifest.properties";

    /** 清单格式标记：换键、换语义都要换这个值，读端据此拒绝读错版本。 */
    public static final String FORMAT = "unimute-tables/1";

    /** 三来源表的键名（清单里 {@code table.<key>.*}）。 */
    public static final String THREE_SOURCE = "three-source";

    /** yarn 对照表的键名。 */
    public static final String YARN_ALIAS = "yarn-alias";

    /** 这两张表的结局三态。 */
    public enum State {
        PRESENT,
        ABSENT,
        MISMATCH
    }

    /**
     * 一个成员坐标的来处：三来源表说的那一句。
     *
     * <p>{@link Declared} 表示某个来源声明了它（原版 / 补丁加 / 垫片加），{@link Absent} 表示三处都没有，
     * {@link Unknown} 表示加载器答不了——**答不了的时候不许默认成任何一种来源**。
     */
    public sealed interface Fact {

        /** 某个来源声明了它；{@code detail} 写清是哪一份表、哪一条 note。 */
        record Declared(MemberSource source, String detail) implements Fact {}

        /** 三份快照都没有它：模组点名的成员在宿主面上不存在。 */
        record Absent(String detail) implements Fact {}

        /** 答不了：表缺失、哈希不符，或那个类根本不在表里。码必须带出去。 */
        record Unknown(String code, String detail) implements Fact {}
    }

    /** 表自证的失败：携带码与原因，调用方原样收下，不必从消息里再解析一遍。 */
    public static final class TableRefused extends IllegalStateException {

        private final String code;

        TableRefused(String code, String detail) {
            super(code + ": " + detail);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    private final State state;
    private final String code;
    private final String detail;
    private final String tableName;
    private final String tableSha256;
    private final String tableBytes;
    private final String sourceOfTables;
    private final String license;
    private final String version;
    private final ThreeSourceDiff table;
    private final boolean yarnPresent;
    private final String yarnName;
    private final String yarnSha256;

    private PatchProvenance(
            State state,
            String code,
            String detail,
            String tableName,
            String tableSha256,
            String tableBytes,
            String sourceOfTables,
            String license,
            String version,
            ThreeSourceDiff table,
            boolean yarnPresent,
            String yarnName,
            String yarnSha256) {
        this.state = state;
        this.code = code;
        this.detail = detail;
        this.tableName = tableName;
        this.tableSha256 = tableSha256;
        this.tableBytes = tableBytes;
        this.sourceOfTables = sourceOfTables;
        this.license = license;
        this.version = version;
        this.table = table;
        this.yarnPresent = yarnPresent;
        this.yarnName = yarnName;
        this.yarnSha256 = yarnSha256;
    }

    /**
     * 发行件自带的那一份（loader jar 的 {@code META-INF/unimute-tables/}）。
     *
     * <p>同一个 JVM 只读一次并**只印一行**：归因路径上每次解析都去读盘既慢又会把同一行刷满日志，
     * 而「这一次加载用的是哪份表」只需要说一次。
     */
    public static PatchProvenance shared() {
        return Shared.INSTANCE;
    }

    /** 读一个目录（测试与打包自检走这条路）。 */
    public static PatchProvenance fromDirectory(Path directory) {
        return load(key -> {
            Path file = directory.resolve(key);
            return Files.isRegularFile(file) ? read(file) : null;
        }, directory.toString());
    }

    private static byte[] read(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException unreadable) {
            throw new TableRefused(
                    CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code(),
                    "读不动 " + file.getFileName() + ": " + unreadable.getMessage());
        }
    }

    /** 统一加载入口：{@code resources} 给出「相对键 → 字节」，读不到返回 null。 */
    static PatchProvenance load(Function<String, byte[]> resources, String where) {
        byte[] manifestBytes = resources.apply(MANIFEST_RESOURCE);
        if (manifestBytes == null) {
            return absent(Refusals.MAPPING_TABLE_ABSENT,
                    "发行件里没有 " + MANIFEST_RESOURCE + "（" + where + "）：这次分发没带预检表，"
                            + "归因退回映射表推断");
        }
        Properties manifest = new Properties();
        try (InputStream input = new ByteArrayInputStream(manifestBytes)) {
            manifest.load(new java.io.InputStreamReader(input, StandardCharsets.UTF_8));
        } catch (IOException unreadable) {
            throw new TableRefused(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code(),
                    "清单 " + where + " 读不动: " + unreadable.getMessage());
        }
        String format = manifest.getProperty("format", "");
        if (!FORMAT.equals(format)) {
            return mismatch("清单格式是 " + format + "，本版只认 " + FORMAT);
        }
        String name = manifest.getProperty("table." + THREE_SOURCE + ".name", "");
        String sha256 = manifest.getProperty("table." + THREE_SOURCE + ".sha256", "");
        String bytes = manifest.getProperty("table." + THREE_SOURCE + ".bytes", "");
        if (name.isBlank() || sha256.isBlank() || bytes.isBlank()) {
            return mismatch("清单里 table." + THREE_SOURCE + " 的 name/sha256/bytes 不全："
                    + "缺一项就说不清这份表是哪一份");
        }
        byte[] stored = resources.apply("META-INF/unimute-tables/" + name);
        if (stored == null) {
            return mismatch("清单写着 table." + THREE_SOURCE + ".name=" + name + "，容器里没有这个条目");
        }
        byte[] body = "gzip".equals(manifest.getProperty("table." + THREE_SOURCE + ".compression"))
                ? gunzipOrRefuse(name, stored)
                : stored;
        String actual = CacheKey.sha256Hex(body);
        if (!sha256.equals(actual)) {
            return mismatch("表 " + name + " 的正文哈希是 " + actual + "，清单记的是 " + sha256
                    + "——拿一份与清单不符的表去答「这个成员来自哪儿」，答案会集体指向错的那一处");
        }
        if (!bytes.equals(Integer.toString(stored.length))) {
            return mismatch("表 " + name + " 的字节数是 " + stored.length + "，清单记的是 " + bytes);
        }
        String tableFormat = manifest.getProperty("table." + THREE_SOURCE + ".format", "");
        if (!ThreeSourceDiff.FORMAT.equals(tableFormat)) {
            return mismatch("表的格式是 " + tableFormat + "，本版只认 " + ThreeSourceDiff.FORMAT);
        }
        java.util.Map<String, String> provenance = new TreeMap<>();
        provenance.put("format", tableFormat);
        provenance.put("table.sha256", sha256);
        provenance.put("compression", manifest.getProperty("table." + THREE_SOURCE + ".compression", "none"));
        provenance.put("version", manifest.getProperty("table." + THREE_SOURCE + ".version", "?"));
        provenance.put("source", manifest.getProperty("table." + THREE_SOURCE + ".source", "?"));
        ThreeSourceDiff diff = ThreeSourceDiff.readVerified(name, body, provenance);

        String yarnName = manifest.getProperty("table." + YARN_ALIAS + ".name", "");
        String yarnSha = manifest.getProperty("table." + YARN_ALIAS + ".sha256", "");
        boolean yarnPresent = false;
        if (!yarnName.isBlank() && !yarnSha.isBlank()) {
            byte[] yarnBytes = resources.apply("META-INF/unimute-tables/" + yarnName);
            if (yarnBytes == null) {
                return mismatch("清单写着 table." + YARN_ALIAS + ".name=" + yarnName + "，容器里没有这个条目");
            }
            String yarnActual = CacheKey.sha256Hex(yarnBytes);
            if (!yarnSha.equals(yarnActual)) {
                return mismatch("yarn 对照表 " + yarnName + " 的哈希是 " + yarnActual + "，清单记的是 " + yarnSha);
            }
            yarnPresent = true;
        }
        return new PatchProvenance(
                State.PRESENT,
                "",
                "",
                name,
                sha256,
                bytes,
                manifest.getProperty("table." + THREE_SOURCE + ".source", "?"),
                manifest.getProperty("table." + THREE_SOURCE + ".license", "?"),
                manifest.getProperty("table." + THREE_SOURCE + ".version", "?"),
                diff,
                yarnPresent,
                yarnName,
                yarnSha);
    }

    /**
     * 解压；解不开就**带码拒**（不是返回一个「反正也不对」的状态）。
     *
     * <p>为什么这一档必须是拒而不是三态之一：容器坏掉说明这份字节根本不是那张表，读下去只会读到垃圾；
     * 而「清单说一份、字节是另一份」（哈希不符）是另一种形态——那份字节仍是合法表，只是不是清单描述的
     * 那一份，所以那一档走 {@link State#MISMATCH}，由归因侧拒绝使用它。
     */
    private static byte[] gunzipOrRefuse(String name, byte[] stored) {
        try {
            return ThreeSourceDiff.gunzip(stored);
        } catch (IOException brokenGzip) {
            throw new TableRefused(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code(),
                    "表 " + name + " 解压不开: " + brokenGzip.getMessage());
        }
    }

    private static PatchProvenance absent(String code, String detail) {
        return new PatchProvenance(State.ABSENT, code, detail, "", "", "", "", "", "", null, false, "", "");
    }

    private static PatchProvenance mismatch(String detail) {
        return new PatchProvenance(
                State.MISMATCH,
                CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code(),
                detail,
                "",
                "",
                "",
                "",
                "",
                "",
                null,
                false,
                "",
                "");
    }

    public State state() {
        return state;
    }

    /** 三来源表（只在 {@link State#PRESENT} 时给出）：缺了/坏了就是空，调用方必须看 {@link #state()}。 */
    public Optional<ThreeSourceDiff> table() {
        return Optional.ofNullable(table);
    }

    /**
     * 一行自述（加载期印一次）：状态、码、表的 sha 与规模，以及这一份分发没带表时归因怎么办。
     *
     * <p>三态都要能读：{@code present} 印 sha 与来源，{@code absent} 印码与「退回推断」，
     * {@code mismatch} 印码与「拒绝用它作答」。行里没有「不知道」这种值。
     */
    public String line() {
        String yarn = yarnPresent ? "yarn-alias=" + yarnName + " sha256=" + yarnSha256 : "yarn-alias=absent";
        return switch (state) {
            case PRESENT -> "patch-provenance state=present table=" + tableName
                    + " sha256=" + tableSha256
                    + " bytes=" + tableBytes
                    + " version=" + version
                    + " source=" + sourceOfTables
                    + " license=" + license
                    + " rows={" + table.summary() + "}"
                    + " " + yarn;
            case ABSENT -> "patch-provenance state=absent code=" + code + " detail=" + detail
                    + " attribution=falls-back-to-mapping-table-inference " + yarn;
            case MISMATCH -> "patch-provenance state=mismatch code=" + code + " detail=" + detail
                    + " attribution=refused-never-blames-the-mod " + yarn;
        };
    }

    /**
     * 一个成员坐标的来处。
     *
     * <p>表不在或对不上时一律 {@link Fact.Unknown}（带码）：这一档的调用方必须把归因落回加载器侧未完成项，
     * 因为「加载器没带表」不是模组写错成员。
     */
    public Fact factOf(String className, String memberText) {
        if (state == State.PRESENT) {
            Optional<MemberSource> exact = table.exactSourceOf(className, memberText);
            if (exact.isPresent()) {
                return new Fact.Declared(exact.get(), "三来源表 " + tableName + " 标注为 " + exact.get().label());
            }
            // 「补丁面见过这个坐标、但说不出它从哪来」——这一档**不是** Absent。
            // 真实误杀：{@code @Accessor("openSound")}（Forge 打在 FenceGateBlock 上的字段）被判成
            // MOD_DEFECT/CLS-005，因为这里把「标不出来」折成了「三处都没有」。Absent 是一句关于世界的断言，
            // 只有在「那个类被完整快照覆盖过、且没有任何一行说它存在」时才成立。
            Optional<ThreeSourceDiff.UnlabeledRow> unlabelled = table.unlabeledOf(className, memberText);
            if (unlabelled.isPresent()) {
                ThreeSourceDiff.UnlabeledRow row = unlabelled.get();
                return new Fact.Unknown(row.code(),
                        "三来源表 " + tableName + " 对 " + MemberSnapshot.normalizeClass(className) + "#"
                                + row.memberText() + " **没有结论**：" + row.detail()
                                + "（补丁面见过这个坐标，说不出来源 ⇒ 归因必须落回加载器侧）");
            }
            if (table.coversClass(className) && table.patchSurfaceCovered(className)) {
                return new Fact.Absent("三来源表 " + tableName + " 里 " + MemberSnapshot.normalizeClass(className)
                        + " 已覆盖（补丁面也读过这一类），三个来源都没有 " + memberText);
            }
            if (table.coversClass(className)) {
                // 类被看过，但**补丁面没读过这一类**：这时「原版里没有它」不构成 Absent——
                // Forge 的补丁会往原版类上加成员，只读未打补丁的字节得出的「不存在」是错的（真实误杀：
                // {@code @Accessor("openSound")}）。这一档归 Unknown，责任落我们。
                return new Fact.Unknown(CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code(),
                        "三来源表里 " + MemberSnapshot.normalizeClass(className)
                                + " 只有原版快照的行，没有补丁面的行：判不了「补丁有没有加 " + memberText
                                + "」，不许拿未打补丁的字节当「不存在」的证据");
            }
            return new Fact.Unknown(CapabilityGapCodes.Code.MIXIN_TARGET_COVERAGE_UNPROVEN.code(),
                    "三来源表里没有类 " + MemberSnapshot.normalizeClass(className) + "，判不了这一坐标的来处");
        }
        return new Fact.Unknown(code, detail);
    }

    /**
     * 「补丁面见过这个坐标、但说不出它从哪来」的原因（{@link ThreeSourceDiff.UnlabeledRow} 那一档）。
     *
     * <p>给宿主形状判定用：{@code ForgeVanillaPatchTable} 只收了我们逐行核过的那 19 条，剩下的补丁追加成员
     * 在这一档里——把「表知道它在、标不出来源」当成「模组写错了」是最贵的那种错（模组是对的）。
     * 返回空表示这一档没有证据，调用方不得据此下任何结论。
     */
    public Optional<String> unlabeledEvidence(String className, String memberText) {
        if (state != State.PRESENT) {
            return Optional.empty();
        }
        return table.unlabeledOf(className, memberText)
                .map(row -> "三来源表的补丁面把它记作「补丁追加、来源未标出」：" + row.detail()
                        + "（码 " + row.code() + "）");
    }

    /**
     * 要求表在场且自证成立——打包自检、CLI 这类「没有表就不该继续」的地方走它。
     *
     * @throws TableRefused 表缺失（{@code MAPPING_TABLE_ABSENT}）或与清单不符（{@code PATCH_PROVENANCE_MISMATCH}）
     */
    public ThreeSourceDiff requireTable() {
        return table().orElseThrow(() -> new TableRefused(code, detail));
    }

    /** 懒加载的一份：第一次用到才读，读完只印一行。 */
    private static final class Shared {

        private static final PatchProvenance INSTANCE = loadFromOwnClasspath();

        private static PatchProvenance loadFromOwnClasspath() {
            ClassLoader loader = PatchProvenance.class.getClassLoader();
            PatchProvenance loaded = load(
                    key -> {
                        try (InputStream input = loader.getResourceAsStream(key)) {
                            return input == null ? null : input.readAllBytes();
                        } catch (IOException unreadable) {
                            throw new TableRefused(
                                    CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code(),
                                    "读不动 " + key + ": " + unreadable.getMessage());
                        }
                    },
                    "classpath:" + MANIFEST_RESOURCE);
            System.out.println(loaded.line());
            return loaded;
        }
    }
}
