package dev.unimute.preflight.host;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 模组字节投影要用的**成套**表：类与描述符那一半（{@code mojmap → intermediary}）之外，
 * 还必须带上成员名那一半（{@code srg → intermediary}）与拼写那一半（{@code mojmap → srg}）。
 *
 * <h2>为什么成套取，而不是只取启动命令行给的那一张</h2>
 *
 * <p>Forge / NeoForge 制品在运行期用的是「官方类名 + SRG 成员名」这套混合写法：类名 {@code Registries}
 * 是可以投的，成员名 {@code f_279569_} 只有 SRG 表认识。启动行只给一张
 * {@code official-mojmap-intermediary-*.tiny} 时，类名与描述符都换过去了、字段名留在 SRG，
 * 运行期就是 {@code NoSuchFieldError: Class net.minecraft.class_7924 does not have member field
 * 'net.minecraft.class_5321 f_279569_'}——**一半投影**比完全不投更难查，因为报错指向模组。
 *
 * <h2>另外两张从哪儿取</h2>
 *
 * <p>只从 {@link MappingTables} 取（classpath 优先、文件系统只在显式开发开关下）：启动行那张表
 * 由调用方给路径，其余两张必须来自发行物本身，否则「表在包里却没人读」会再发生一次。
 *
 * <p>取不到时**不留白**：缺哪一张写一条 {@code notes}，带码 {@link MappingTables#ABSENT_CODE} 与查过的位置。
 */
public final class ModProjectionTables {

    private static final String MOJMAP = "mojmap";

    private static final String SRG = "srg";

    private static final String INTERMEDIARY = "intermediary";

    private ModProjectionTables() {
    }

    /**
     * 一次装配的结果。
     *
     * @param projectionTables 按查找顺序排列：先 {@code mojmap → intermediary}，再 {@code srg → intermediary}
     * @param spelling         拼写表（{@code mojmap → srg}）；缺它是缺一张表，不是「不需要」
     * @param notes            诊断行，两类共存：**缺口**行带 {@code code=}（`PROJECTION_SET_INCOMPLETE` /
     *                         `PROJECTION_SET_AMBIGUOUS`），**说明**行以 {@code projection-set} 开头
     *                         （本次选中的主表与它的内容指纹、配套表来自发行物时的来源）。
     *                         判「有没有缺口」按 {@code code=} 判，判「选的是哪几张」按 {@code projection-set} 判——
     *                         两种行混在一个通道里是有意的：{@code Assembled} 只暴露这一个诊断出口，
     *                         而「本次到底用了哪三张表」正是缺口判定要一起读的上下文。
     */
    public record Assembled(
            List<HostNameMappings> projectionTables, Optional<HostNameMappings> spelling, List<String> notes) {

        public Assembled {
            projectionTables = List.copyOf(projectionTables);
            notes = List.copyOf(notes);
        }
    }

    /**
     * 给出一张启动行里的映射表，组装出整套投影表。
     *
     * @throws IOException 给定的表读不出来（那是我们自己的数据问题，不许降级成「没有表」）
     */
    public static Assembled assemble(Path mappingsTiny) throws IOException {
        List<String> notes = new ArrayList<>();
        List<String> namespaces = headerNamespaces(mappingsTiny);
        HostNameMappings primary = HostNameMappings.fromTinyV2AllPairs(mappingsTiny)
                .pair(MOJMAP, INTERMEDIARY)
                .orElse(null);
        boolean primaryIsSrg = !namespaces.isEmpty() && SRG.equals(namespaces.get(0));
        if (primary == null) {
            // 老口径：第一列做键、目标 intermediary。二列表（srg → intermediary）走到这里仍然正确，
            // 三列表没命中 mojmap 对时这就是唯一还能用的读法——但它自己会被 notes 记下来。
            primary = HostNameMappings.fromTinyV2(INTERMEDIARY, mappingsTiny);
            notes.add("primary pair=" + MOJMAP + "->" + INTERMEDIARY + " absent namespaces=" + namespaces
                    + " fallback=first-column->" + INTERMEDIARY);
        }
        List<HostNameMappings> tables = new ArrayList<>();
        tables.add(primary);
        Optional<HostNameMappings> memberTable = primaryIsSrg
                // 启动行给的本来就是 SRG 表：成员名那一半已经在 tables 里，别装第二份。
                ? Optional.empty()
                : companion(mappingsTiny, "srg-intermediary-", SRG, INTERMEDIARY, notes);
        memberTable.ifPresent(tables::add);
        Optional<HostNameMappings> spelling = companion(mappingsTiny, "mojmap-srg-", MOJMAP, SRG, notes);
        // 自证行：把**实际选中的**表名与内容指纹一起打出来。没有这一行，「三张表是不是同一版本」
        // 只能靠读者相信调用方传对了路径——读数混版时报表上完全看不出来。
        // 版本目录声明了成套表时，配套表必须成套：notes 是给人看的，硬拒是给流水线的（145 2026-12-18 裁）。
        // 判据是「这个目录声明了成套版本」，不是「缺表就一定拒」——显式只给一张表的老形态仍然合法：
        // 那说明调用方本来就只要一张，不是我们没配齐。
        Path manifest = manifestOf(mappingsTiny);
        if (manifest != null) {
            List<String> missingSet = new ArrayList<>();
            if (memberTable.isEmpty() && !primaryIsSrg) {
                missingSet.add("srg-intermediary-");
            }
            if (spelling.isEmpty()) {
                missingSet.add("mojmap-srg-");
            }
            if (!missingSet.isEmpty()) {
                throw new IllegalStateException("code=PROJECTION_SET_INCOMPLETE version-set="
                        + manifest.getFileName() + " missing=" + missingSet + " directory="
                        + manifest.toAbsolutePath().getParent()
                        + " —— 这个目录声明了成套投影表，缺一张就不装配：混版读数比缺表更难查");
            }
        }
        // 进 notes()：`ModProjectionTablesDirectoryScopeTest#theChosenSetCarriesItsOwnFingerprint`
        // 要求「有且只有一条自证行」——这一行就是它。
        notes.add("projection-set primary=" + describe(mappingsTiny));
        return new Assembled(tables, spelling, notes);
    }

    /**
     * 取一张成套表。
     *
     * @param sourceNamespace 这张表的**源列**必须是什么命名空间（{@code srg} 或 {@code mojmap}）
     * @param targetNamespace 解析时取哪一列当目标（成员名表是 {@code intermediary}，拼写表是 {@code srg}）
     */
    private static Optional<HostNameMappings> companion(
            Path primary, String prefix, String sourceNamespace, String targetNamespace, List<String> notes)
            throws IOException {
        // 只在**给定表所在的目录**里找成套表：全局前缀搜索（MappingTables.find）在「同时存在两个版本的
        // 表」时必然混版——把启动行指到 1.21.1 那套，它仍会去 libs/maps 下取 1.20.1 那张，
        // 读数与不指定完全一样，而报表看不出来。这里宁可「找不到就报缺」，也不跨目录猜。
        Path directory = primary.toAbsolutePath().getParent();
        List<Path> candidates = new ArrayList<>();
        if (directory != null && Files.isDirectory(directory)) {
            try (java.util.stream.Stream<Path> listing = Files.list(directory)) {
                listing.filter(candidate -> {
                            String fileName = candidate.getFileName().toString();
                            return fileName.startsWith(prefix) && fileName.endsWith(".tiny");
                        })
                        .sorted()
                        .forEach(candidates::add);
            }
        }
        if (candidates.size() > 1) {
            notes.add("code=PROJECTION_SET_AMBIGUOUS prefix=" + prefix + " directory=" + directory
                    + " candidates=" + candidates.stream().map(candidate -> candidate.getFileName().toString()).toList()
                    + " —— 同一目录里有多份同名前缀的表，不猜哪一份是对的");
            return Optional.empty();
        }
        if (candidates.isEmpty()) {
            // 发行物形态：配套表不在主表那个**文件系统目录**里，而在加载器 jar 的
            // `META-INF/unimute/maps/` 下（`scripts/loader-dist.sh` 打的就是那一层）。
            // 只有「目录里一份都没有」才走这条路——目录里有就用目录那份，
            // 「同目录成套、不跨目录混版」那条判据不变。
            //
            // 这条兜底**只认发行物**（{@link MappingTables#findInDistribution}），不认开发目录：
            // 走 `MappingTables.find` 时，开发机的 `-Dunimute.repoRoot` 会把 `libs/maps` 里的表当
            // 「兜底」交上来——于是「启动行指向 1.21.1 那套、配套表从 1.20.1 借」这一形态在读数上
            // 与「三张齐全」一模一样，正是这条判据要防的混版（200 事故）。发行物那一份是同一个 jar、
            // 同一份清单、同一版，才配当「别处的那一份」。
            MappingTables.Resolution packaged = MappingTables.findInDistribution(prefix);
            if (packaged instanceof MappingTables.Resolution.Hit hit) {
                String text = new String(hit.found().content(), java.nio.charset.StandardCharsets.UTF_8);
                String label = hit.found().label();
                // 进 notes()：`SrgMemberNameProjectionTest` 要求「两张配套表都来自发行物 jar 时，每张一条
                // 来源自证行」——这一行就是那份自证（prefix + 具体表 + 来源）。
                notes.add("projection-set-source=packaged prefix=" + prefix + " label=" + label
                        + " source=" + hit.found().source());
                requireDirection(namespacesOf(text), sourceNamespace, label);
                return Optional.of(HostNameMappings.fromTinyV2(targetNamespace, text, label));
            }
        }
        if (candidates.isEmpty()) {
            notes.add("code=PROJECTION_SET_INCOMPLETE missing=" + prefix + " directory=" + directory
                    + " —— 缺这一张时模组字节里的"
                    + (SRG.equals(sourceNamespace) ? " SRG 成员名" : " mojmap 描述符拼写")
                    + "翻不过去，运行期会以 NoSuchFieldError/NoSuchMethodError 出现在模组身上；"
                    + "不退回全局搜索（两个版本的表同时存在时那条路必然混版）");
            return Optional.empty();
        }
        Path found = candidates.get(0);
        String text = Files.readString(found, java.nio.charset.StandardCharsets.UTF_8);
        String label = found.toString();
        requireDirection(namespacesOf(text), sourceNamespace, label);
        return Optional.of(HostNameMappings.fromTinyV2(targetNamespace, text, label));
    }

    /** 目录里声明了成套版本清单就返回它；没有就是老形态单表，不按成套口径判。 */
    private static Path manifestOf(Path primary) {
        Path directory = primary.toAbsolutePath().getParent();
        Path manifest = directory == null ? null : directory.resolve("manifest.json");
        return manifest != null && Files.isRegularFile(manifest) ? manifest : null;
    }

    /** 一张表的自证形态：文件名 + 内容 sha8（读不出来就报读不出来，不编指纹）。 */
    private static String describe(Path table) throws IOException {
        byte[] bytes = Files.readAllBytes(table);
        java.security.MessageDigest digest;
        try {
            digest = java.security.MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException absent) {
            throw new IllegalStateException("这个 JVM 没有 SHA-256：投影表自证无法生成", absent);
        }
        byte[] hash = digest.digest(bytes);
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < 4; index++) {
            text.append(Character.forDigit((hash[index] >> 4) & 0xF, 16))
                    .append(Character.forDigit(hash[index] & 0xF, 16));
        }
        return table.getFileName() + " sha8=" + text;
    }

    /** 一张表的命名空间列表（第一个是源、最后是目标）；读不出来就是坏表，显式失败。给 host 装配判源列用。 */
    public static List<String> headerNamespaces(Path table) throws IOException {
        return namespacesOf(Files.readString(table, java.nio.charset.StandardCharsets.UTF_8));
    }

    private static List<String> namespacesOf(String text) {
        Optional<String> header = text.lines().findFirst();
        if (header.isEmpty()) {
            throw new IllegalArgumentException("映射表是空的：没有任何行，连表头都没有");
        }
        String[] cells = header.get().split("\t", -1);
        if (cells.length < 5 || !"tiny".equals(cells[0]) || !"2".equals(cells[1])) {
            throw new IllegalArgumentException("不是 tiny v2 表头（需为 tiny\\t2\\t0\\t<命名空间>…）: "
                    + header.get().replace('\t', '|'));
        }
        List<String> namespaces = new ArrayList<>();
        for (int index = 3; index < cells.length; index++) {
            namespaces.add(cells[index]);
        }
        return List.copyOf(namespaces);
    }

    /**
     * 方向判据：成员名表必须以 {@code srg} 起头（这样字节里的 SRG 名才是键），
     * 拼写表必须以 {@code mojmap} 起头。方向错了名字会整批翻不到——而日志上看起来「表已装上」。
     */
    private static void requireDirection(List<String> namespaces, String sourceNamespace, String label) {
        if (namespaces.isEmpty() || !sourceNamespace.equals(namespaces.get(0))) {
            throw new IllegalStateException("映射表方向不对：" + label + " 的命名空间是 " + namespaces
                    + "，这张位置要的是源列 = " + sourceNamespace + "（表头形如 tiny\\t2\\t0\\t"
                    + sourceNamespace + "\\tintermediary）");
        }
    }
}
