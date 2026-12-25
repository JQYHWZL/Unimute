package dev.unimute.inject.surface;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;

/**
 * 注入点面：补丁在原版方法体里插入的调用位置，按 {@code loader + mc_version} 分开存。
 *
 * <p>它回答的问题与 API 面、补丁面不同：API 面回答「类型/成员在不在」，补丁面回答「原版类上有没有这个口子」，
 * 本面回答「补丁把这条调用插到了哪个原版方法的哪个位置」——模组的 Mixin 可能瞄准那条插入的调用。
 *
 * <p><b>Fabric 的这一面为空是设计如此</b>：Fabric 不补丁原版类，注入点由模组自己的 Mixin 带来，
 * 不存在「加载器预插的钩子」。查 Fabric 不是「没找到」，而是 {@link #LOADER_HAS_NO_SURFACE}。
 *
 * <p>每一行逐条带 {@code loader}、{@code mc_version}、{@code loader_version} 与可复算的来源
 * （字节码偏移或补丁文件行号）。解析失败一律抛 {@link IllegalArgumentException} 并点出第几行，
 * 不允许静默跳过畸形行——跳过会让「我们读坏了」变成「这条注入点不存在」。
 */
public final class InjectionPointSurface {

    public static final String FORMAT = "injection-point-surface v1";
    public static final String LOADER_HAS_NO_SURFACE = "INJECTION_POINT_LOADER_HAS_NO_SURFACE";
    public static final String VERSION_NOT_INDEXED = "INJECTION_POINT_VERSION_NOT_INDEXED";
    public static final String NOT_FOUND = "INJECTION_POINT_NOT_FOUND";

    private static final List<String> COLUMNS = List.of(
            "row_id", "loader", "mc_version", "loader_version",
            "target_class", "target_class_official", "target_method", "target_method_official",
            "target_descriptor", "position", "anchor", "anchor_ordinal", "byte_offset",
            "inserted_owner", "inserted_name", "inserted_descriptor",
            "inserted_owner_canonical", "inserted_name_canonical", "inserted_descriptor_canonical",
            "hook_family", "patch_evidence", "source_evidence", "canonical_patch");

    public enum Loader {
        FORGE("forge"),
        NEOFORGE("neoforge");

        private final String id;

        Loader(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public static Optional<Loader> byId(String text) {
            String wanted = text == null ? "" : text.trim();
            for (Loader loader : values()) {
                if (loader.id.equals(wanted)) {
                    return Optional.of(loader);
                }
            }
            return Optional.empty();
        }
    }

    /**
     * 一行注入点。
     *
     * @param targetClass           原版类内部名（intermediary），与宿主索引同一套命名
     * @param targetClassOfficial   同一类的官方名，供人读与模组侧 Mixin 对照
     * @param targetMethod          原版方法名（intermediary）
     * @param targetMethodOfficial  原版方法官方名
     * @param position              {@code HEAD} / {@code BEFORE_INVOKE} / {@code AFTER_INVOKE} / {@code BODY_LINE}
     * @param anchor                插入位置相邻的原版调用（canonical {@code owner#name+desc}），无则为空
     * @param anchorOrdinal         该相邻调用在同名调用中的序号；无锚点时 -1
     * @param byteOffset            补丁后方法体里的字节偏移；源码补丁抽取没有这个读数时为空
     * @param insertedOwner         插入的调用 owner（补丁侧命名）
     * @param insertedDescriptor    插入的调用描述符（补丁侧命名）
     * @param insertedOwnerCanonical 规范化后的插入调用 owner（原版类投到 intermediary，加载器类原样）
     * @param patchEvidence         上游补丁文件:行号，没有对上时为 {@code -}
     * @param sourceEvidence        可复算来源：字节差异或补丁行
     * @param canonicalPatch        UNIM-418 规范补丁功能 id；尚未归并时为空
     */
    public record Row(
            String rowId,
            Loader loader,
            String mcVersion,
            String loaderVersion,
            String targetClass,
            String targetClassOfficial,
            String targetMethod,
            String targetMethodOfficial,
            String targetDescriptor,
            String position,
            String anchor,
            int anchorOrdinal,
            OptionalInt byteOffset,
            String insertedOwner,
            String insertedName,
            String insertedDescriptor,
            String insertedOwnerCanonical,
            String insertedNameCanonical,
            String insertedDescriptorCanonical,
            String hookFamily,
            String patchEvidence,
            String sourceEvidence,
            String canonicalPatch) {

        public Row {
            Objects.requireNonNull(rowId, "row.rowId");
            Objects.requireNonNull(loader, "row.loader");
            Objects.requireNonNull(mcVersion, "row.mcVersion");
            Objects.requireNonNull(loaderVersion, "row.loaderVersion");
            Objects.requireNonNull(targetClass, "row.targetClass");
            Objects.requireNonNull(targetMethod, "row.targetMethod");
            Objects.requireNonNull(targetDescriptor, "row.targetDescriptor");
            Objects.requireNonNull(position, "row.position");
            Objects.requireNonNull(insertedOwner, "row.insertedOwner");
            Objects.requireNonNull(insertedName, "row.insertedName");
            Objects.requireNonNull(insertedDescriptor, "row.insertedDescriptor");
            Objects.requireNonNull(insertedOwnerCanonical, "row.insertedOwnerCanonical");
            Objects.requireNonNull(insertedNameCanonical, "row.insertedNameCanonical");
            Objects.requireNonNull(insertedDescriptorCanonical, "row.insertedDescriptorCanonical");
            Objects.requireNonNull(sourceEvidence, "row.sourceEvidence");
        }
    }

    /** 一次同版本查询的结局。 */
    public sealed interface LookupResult {
        record Found(List<Row> rows) implements LookupResult {}
        record Refused(String code, String detail) implements LookupResult {}
    }

    private final List<Row> rows;
    private final Map<String, List<Row>> byTarget;
    private final Map<String, Boolean> versions;

    private InjectionPointSurface(List<Row> rows) {
        this.rows = List.copyOf(rows);
        Map<String, List<Row>> grouped = new LinkedHashMap<>();
        Map<String, Boolean> seen = new TreeMap<>();
        for (Row row : this.rows) {
            grouped.computeIfAbsent(key(row.loader(), row.mcVersion(), row.targetClass(),
                    row.targetMethod(), row.targetDescriptor()), ignored -> new ArrayList<>()).add(row);
            seen.put(row.loader().id() + "@" + row.mcVersion(), Boolean.TRUE);
        }
        Map<String, List<Row>> frozen = new LinkedHashMap<>();
        for (Map.Entry<String, List<Row>> entry : grouped.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.byTarget = Collections.unmodifiableMap(frozen);
        this.versions = Collections.unmodifiableMap(seen);
    }

    /** 读一份按 loader/version 存放的 TSV；只读这一份，不跨文件合并 loader。 */
    public static InjectionPointSurface load(Path tsv) throws IOException {
        List<String> lines = Files.readAllLines(tsv, StandardCharsets.UTF_8);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("注入点面文件为空：" + tsv);
        }
        String[] header = lines.get(0).split("\t", -1);
        Map<String, Integer> index = new LinkedHashMap<>();
        for (int i = 0; i < header.length; i++) {
            index.put(header[i], i);
        }
        for (String column : COLUMNS) {
            if (!index.containsKey(column)) {
                throw new IllegalArgumentException("注入点面缺列 " + column + "：" + tsv);
            }
        }
        List<Row> parsed = new ArrayList<>();
        for (int n = 1; n < lines.size(); n++) {
            String line = lines.get(n);
            if (line.isEmpty()) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            if (cells.length != header.length) {
                throw new IllegalArgumentException("注入点面第 " + (n + 1) + " 行列数为 " + cells.length
                        + "，表头为 " + header.length + "：" + tsv);
            }
            parsed.add(parseRow(cells, index, n + 1, tsv));
        }
        return new InjectionPointSurface(parsed);
    }

    private static Row parseRow(String[] cells, Map<String, Integer> index, int lineNo, Path source) {
        String loaderText = cell(cells, index, "loader");
        Optional<Loader> loader = Loader.byId(loaderText);
        if (loader.isEmpty()) {
            throw new IllegalArgumentException("第 " + lineNo + " 行 loader 不认识：" + loaderText + "（" + source + "）");
        }
        int anchorOrdinal;
        try {
            anchorOrdinal = Integer.parseInt(cell(cells, index, "anchor_ordinal"));
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("第 " + lineNo + " 行 anchor_ordinal 不是整数（" + source + "）", failure);
        }
        String offsetText = cell(cells, index, "byte_offset");
        OptionalInt byteOffset = offsetText.isEmpty()
                ? OptionalInt.empty()
                : parseOffset(offsetText, lineNo, source);
        String canonicalPatch = cell(cells, index, "canonical_patch");
        return new Row(
                cell(cells, index, "row_id"),
                loader.get(),
                cell(cells, index, "mc_version"),
                cell(cells, index, "loader_version"),
                cell(cells, index, "target_class"),
                cell(cells, index, "target_class_official"),
                cell(cells, index, "target_method"),
                cell(cells, index, "target_method_official"),
                cell(cells, index, "target_descriptor"),
                cell(cells, index, "position"),
                cell(cells, index, "anchor"),
                anchorOrdinal,
                byteOffset,
                cell(cells, index, "inserted_owner"),
                cell(cells, index, "inserted_name"),
                cell(cells, index, "inserted_descriptor"),
                cell(cells, index, "inserted_owner_canonical"),
                cell(cells, index, "inserted_name_canonical"),
                cell(cells, index, "inserted_descriptor_canonical"),
                cell(cells, index, "hook_family"),
                cell(cells, index, "patch_evidence"),
                cell(cells, index, "source_evidence"),
                canonicalPatch);
    }

    private static OptionalInt parseOffset(String text, int lineNo, Path source) {
        try {
            return OptionalInt.of(Integer.parseInt(text));
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("第 " + lineNo + " 行 byte_offset 不是整数（" + source + "）", failure);
        }
    }

    private static String cell(String[] cells, Map<String, Integer> index, String column) {
        return cells[index.get(column)];
    }

    public List<Row> rows() {
        return rows;
    }

    public boolean hasVersion(Loader loader, String mcVersion) {
        return versions.containsKey(loader.id() + "@" + mcVersion);
    }

    public List<Row> pointsFor(Loader loader, String mcVersion, String targetClass,
                              String targetMethod, String targetDescriptor) {
        return byTarget.getOrDefault(key(loader, mcVersion, targetClass, targetMethod, targetDescriptor), List.of());
    }

    /**
     * 同版本查不查得到。三条判据里的第一条：查到就是 {@link LookupResult.Found}，
     * 查不到必须带码说明是「这一版没索引」还是「这一版里没有这条」；Fabric 的「没有」是设计如此。
     */
    public LookupResult lookup(String loaderText, String mcVersion, String targetClass,
                               String targetMethod, String targetDescriptor) {
        if ("fabric".equalsIgnoreCase(loaderText)) {
            return new LookupResult.Refused(LOADER_HAS_NO_SURFACE,
                    "Fabric 不补丁原版类，注入点面为空是设计如此（不是缺）");
        }
        Optional<Loader> loader = Loader.byId(loaderText);
        if (loader.isEmpty()) {
            return new LookupResult.Refused(LOADER_HAS_NO_SURFACE,
                    "loader 不认识：" + loaderText + "（目前只有 forge / neoforge 有这一面）");
        }
        if (!hasVersion(loader.get(), mcVersion)) {
            return new LookupResult.Refused(VERSION_NOT_INDEXED,
                    loader.get().id() + " " + mcVersion + " 没有注入点面索引");
        }
        List<Row> hit = pointsFor(loader.get(), mcVersion, targetClass, targetMethod, targetDescriptor);
        if (hit.isEmpty()) {
            return new LookupResult.Refused(NOT_FOUND,
                    "这一版里 " + targetClass + "#" + targetMethod + targetDescriptor + " 没有补丁插入的调用");
        }
        return new LookupResult.Found(hit);
    }

    private static String key(Loader loader, String mcVersion, String targetClass,
                              String targetMethod, String targetDescriptor) {
        return loader.id() + "|" + mcVersion + "|" + targetClass + "|" + targetMethod + "|" + targetDescriptor;
    }
}
