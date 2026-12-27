package dev.unimute.preflight.host;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * 26.x（去混淆线）的模组名 → 官方名（mojmap）映射链：读 {@code <版本分区>/maps/} 里由
 * {@code tools/version-table/chain-to-official.py} 产出的 tiny v2 表。
 *
 * <h2>为什么不是原来的 {@code mojmap ↔ intermediary} 投影</h2>
 *
 * <p>26.1 起客户端 jar 不再混淆，版本表的命名空间就是 {@code mojmap}（官方名），上游也不再有
 * {@code client_mappings}；所以 26.x 上**没有 intermediary**，同版本的 {@code mojmap → intermediary}
 * 表不存在也没法造。而模组 jar 里的名字仍是旧版本的：Fabric 是 {@code intermediary}（{@code class_xxxx}）、
 * Forge/NeoForge 是 {@code srg}（{@code m_/f_} 数字名）、更老的是 {@code official}（混淆名）。
 *
 * <p>这条链因此是<b>跨版本</b>的两跳，逐条来自现成数据：
 *
 * <ol>
 *   <li>旧命名空间 → 旧版本 mojmap：旧版本自己的映射表（例如 1.21.1 的
 *       {@code official-mojmap-intermediary-*.tiny} 与 {@code mojmap-srg-*.tiny}）；</li>
 *   <li>旧版本 mojmap → 目标去混淆版本 mojmap：两张 mojmap 符号表的跨版本对上（同名 / 挪包 /
 *       成员形状；见 {@code tools/version-table/chain-to-official.py} 与 {docs/26x-mod-name-chain.md}）。</li>
 * </ol>
 *
 * <p>本类只负责<b>读</b>：每张表按 manifest 的 sha256 核对后才认，表头命名空间必须与 manifest 的
 * {@code from}/{@code to} 一致；哪个源命名空间没有表就返回空，不退回「猜一个」或 identity。
 * 双向都支持：{@code toOfficial}（模组名 → 官方名）与 {@code fromOfficial}（官方名 → 模组名）。
 */
public final class OfficialNameChain {

    /** 链的目标命名空间：26.x 起就是官方名。 */
    public static final String OFFICIAL_NAMESPACE = "mojmap";

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 源键（{@code <旧版本>/<源命名空间>}）→ 那张表的所有命名空间对视图（含正反两向）。 */
    private final Map<String, HostNameMappings.NamespaceViews> tables;

    private final Path directory;

    private OfficialNameChain(Map<String, HostNameMappings.NamespaceViews> tables, Path directory) {
        this.tables = Map.copyOf(tables);
        this.directory = directory;
    }

    /** 一张链表的源身份：旧版本键 + 源命名空间。 */
    public record SourceKey(String version, String namespace) {
        public SourceKey {
            if (version == null || version.isBlank()) {
                throw new IllegalArgumentException("旧版本键不得为空");
            }
            if (namespace == null || namespace.isBlank()) {
                throw new IllegalArgumentException("源命名空间不得为空");
            }
        }

        public String label() {
            return version + "/" + namespace;
        }
    }

    /**
     * 读一个版本分区 {@code maps/} 目录下的链表（{@code manifest.json} + 各 {@code *-mojmap-*.tiny}）。
     *
     * @throws IOException 文件读不出来，或 manifest 与字节自相矛盾（sha256 不符 / 命名空间不符）
     */
    public static OfficialNameChain load(Path mapsDirectory) throws IOException {
        Path manifestPath = mapsDirectory.resolve("manifest.json");
        if (!Files.isRegularFile(manifestPath)) {
            throw new IOException("映射链目录里没有 manifest.json：" + mapsDirectory);
        }
        JsonNode manifest = JSON.readTree(Files.readString(manifestPath, StandardCharsets.UTF_8));
        JsonNode entries = manifest.get("tables");
        if (entries == null || !entries.isArray() || entries.isEmpty()) {
            throw new IOException("映射链 manifest 没有 tables 数组：" + manifestPath);
        }
        Map<String, HostNameMappings.NamespaceViews> loaded = new LinkedHashMap<>();
        for (JsonNode entry : entries) {
            String fileName = requiredText(entry, "file", manifestPath);
            String declaredSha = requiredText(entry, "sha256", manifestPath);
            String sourceVersion = requiredText(entry, "sourceVersion", manifestPath);
            String from = requiredText(entry, "from", manifestPath);
            String to = requiredText(entry, "to", manifestPath);
            if (!OFFICIAL_NAMESPACE.equals(to)) {
                throw new IOException("映射链表 " + fileName + " 的目标命名空间是「" + to
                        + "」，这条链只接到 " + OFFICIAL_NAMESPACE + "（26.x 的官方名）");
            }
            Path file = mapsDirectory.resolve(fileName);
            if (!Files.isRegularFile(file)) {
                throw new IOException("manifest 登记的映射链表取不到：" + file);
            }
            byte[] bytes = Files.readAllBytes(file);
            String actualSha = sha256(bytes);
            if (!actualSha.equalsIgnoreCase(declaredSha)) {
                throw new IOException("映射链表 " + fileName + " 的 sha256=" + actualSha
                        + " 与 manifest 的 " + declaredSha + " 不一致：清单与字节对不上时算出的名字都不可信");
            }
            HostNameMappings.NamespaceViews views =
                    HostNameMappings.fromTinyV2AllPairs(new String(bytes, StandardCharsets.UTF_8), file.toString());
            List<String> namespaces = views.namespaces();
            if (namespaces.size() != 2 || !namespaces.get(0).equals(from) || !namespaces.get(1).equals(to)) {
                throw new IOException("映射链表 " + fileName + " 的表头命名空间是 " + namespaces
                        + "，manifest 写的是 [" + from + ", " + to + "]：方向或列序对不上");
            }
            String key = new SourceKey(sourceVersion, from).label();
            if (loaded.put(key, views) != null) {
                throw new IOException("映射链 manifest 里同一个源「" + key + "」出现两张表：不猜用哪一张");
            }
        }
        return new OfficialNameChain(loaded, mapsDirectory);
    }

    /** 本链覆盖的源身份（旧版本/源命名空间，排序，确定性输出）。 */
    public List<SourceKey> sources() {
        List<SourceKey> keys = new ArrayList<>();
        for (String key : new TreeSet<>(tables.keySet())) {
            int slash = key.indexOf('/');
            keys.add(new SourceKey(key.substring(0, slash), key.substring(slash + 1)));
        }
        return List.copyOf(keys);
    }

    /** 本链覆盖的旧版本键（排序）。 */
    public List<String> sourceVersions() {
        return List.copyOf(new TreeSet<>(sources().stream().map(SourceKey::version).toList()));
    }

    /** 某个旧版本键下覆盖的源命名空间（排序）；版本不在链里就抛，不返回空。 */
    public List<String> sourceNamespaces(String sourceVersion) {
        Set<String> namespaces = new TreeSet<>();
        for (SourceKey key : sources()) {
            if (key.version().equals(sourceVersion)) {
                namespaces.add(key.namespace());
            }
        }
        if (namespaces.isEmpty()) {
            throw new IllegalArgumentException("映射链里没有旧版本「" + sourceVersion + "」的表；本链覆盖 "
                    + sourceVersions());
        }
        return List.copyOf(namespaces);
    }

    /** 这张链的出处（诊断用）。 */
    public String describe() {
        return "official-name-chain dir=" + directory + " sources=" + sources().stream().map(SourceKey::label).toList()
                + " target=" + OFFICIAL_NAMESPACE;
    }

    /**
     * 模组名（源命名空间）→ 官方名（26.x）。
     *
     * @return 空 = 这张表里没有这一行（目标不存在或证据不足，生成器没有放行），不推断
     */
    public Optional<String> toOfficial(String sourceVersion, String sourceNamespace, String sourceClassInternalName) {
        HostNameMappings.NamespaceViews views = views(new SourceKey(sourceVersion, sourceNamespace));
        return views.projectClass(sourceNamespace, OFFICIAL_NAMESPACE, sourceClassInternalName);
    }

    /** 官方名（26.x）→ 模组名（源命名空间）：{@link #toOfficial} 的反向。 */
    public Optional<String> fromOfficial(String sourceVersion, String sourceNamespace, String officialClassInternalName) {
        HostNameMappings.NamespaceViews views = views(new SourceKey(sourceVersion, sourceNamespace));
        return views.projectClass(OFFICIAL_NAMESPACE, sourceNamespace, officialClassInternalName);
    }

    /**
     * 成员名：源命名空间坐标（owner/name/descriptor 都写源那一套）→ 官方名。
     * 描述符必须与表里记录的源命名空间写法一致（模组 jar 编译时那一版）。
     */
    public Optional<String> memberToOfficial(
            String sourceVersion,
            String sourceNamespace,
            String sourceOwner,
            String sourceMemberName,
            String sourceDescriptor,
            HostNameMappings.MemberKind kind) {
        requireKind(kind);
        return views(new SourceKey(sourceVersion, sourceNamespace))
                .projectMethod(sourceNamespace, OFFICIAL_NAMESPACE, sourceOwner, sourceMemberName, sourceDescriptor);
    }

    /** 成员名反向：官方坐标（owner/name/descriptor 都是 26.x 写法）→ 源命名空间里的名字。 */
    public Optional<String> memberFromOfficial(
            String sourceVersion,
            String sourceNamespace,
            String officialOwner,
            String officialMemberName,
            String officialDescriptor,
            HostNameMappings.MemberKind kind) {
        requireKind(kind);
        return views(new SourceKey(sourceVersion, sourceNamespace))
                .projectMethod(OFFICIAL_NAMESPACE, sourceNamespace, officialOwner, officialMemberName, officialDescriptor);
    }

    /**
     * 某个源的命名空间对视图（正反两向都在里面）。
     *
     * <p>给 {@code HostMemberProjection.fromChain} 这类消费方取同一份表——它们不该自己再解析一遍
     * 这些 tiny 文件，否则「投影认得、链认得」会分成两份判断。
     */
    public HostNameMappings.NamespaceViews views(String sourceVersion, String sourceNamespace) {
        return views(new SourceKey(sourceVersion, sourceNamespace));
    }

    private HostNameMappings.NamespaceViews views(SourceKey key) {
        HostNameMappings.NamespaceViews views = tables.get(key.label());
        if (views == null) {
            throw new IllegalArgumentException("映射链里没有源「" + key.label() + "」的表；本链覆盖 "
                    + sources().stream().map(SourceKey::label).toList() + " → " + OFFICIAL_NAMESPACE);
        }
        return views;
    }

    private static void requireKind(HostNameMappings.MemberKind kind) {
        if (kind == null) {
            throw new IllegalArgumentException("成员种类不得为空：方法与字段分开查，不能合并");
        }
    }

    private static String requiredText(JsonNode entry, String field, Path manifestPath) throws IOException {
        JsonNode value = entry.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IOException("映射链 manifest 的条目缺 " + field + "：" + manifestPath);
        }
        return value.asText();
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("这个 JVM 没有 SHA-256：映射链的指纹核对无法进行", absent);
        }
    }
}
