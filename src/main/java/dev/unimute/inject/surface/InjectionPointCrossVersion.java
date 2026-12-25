package dev.unimute.inject.surface;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 注入点面的跨版本映射：{@code (loader, from_version, row_id) -> to_row_id}。
 *
 * <p>跨版本判据只有一条：映射表里有且只有一行 {@code MAPPED}，就返回目标行；
 * 表里没有、或那行是 {@code UNMAPPED}，一律带码拒绝，**不按同名/同描述符去猜**。
 * 猜错的后果在注入层已经出现过：落点还在、记录表写着 APPLIED，实际打在同描述符的另一个成员上。
 */
public final class InjectionPointCrossVersion {

    public static final String FORMAT = "injection-point-surface-crossversion v1";
    public static final String UNMAPPED = "INJECTION_POINT_CROSSVERSION_UNMAPPED";

    private static final List<String> COLUMNS = List.of(
            "mapping_id", "loader", "from_version", "to_version", "from_row_id", "to_row_id",
            "status", "code", "evidence");

    public record Mapping(
            String mappingId,
            InjectionPointSurface.Loader loader,
            String fromVersion,
            String toVersion,
            String fromRowId,
            String toRowId,
            String status,
            String code,
            String evidence) {}

    /** 一次跨版本映射的结局。 */
    public sealed interface Result {
        record Mapped(String mappingId, String toRowId) implements Result {}
        record Refused(String code, String detail) implements Result {}
    }

    private final List<Mapping> mappings;
    private final Map<String, Mapping> bySource;

    private InjectionPointCrossVersion(List<Mapping> mappings) {
        this.mappings = List.copyOf(mappings);
        Map<String, Mapping> index = new HashMap<>();
        for (Mapping mapping : mappings) {
            String key = key(mapping.loader(), mapping.fromVersion(), mapping.toVersion(), mapping.fromRowId());
            if (index.put(key, mapping) != null) {
                throw new IllegalArgumentException("跨版本映射表里同一个源出现两次：" + key);
            }
        }
        this.bySource = Collections.unmodifiableMap(index);
    }

    public static InjectionPointCrossVersion load(Path tsv) throws IOException {
        List<String> lines = Files.readAllLines(tsv, StandardCharsets.UTF_8);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("跨版本注入点面文件为空：" + tsv);
        }
        String[] header = lines.get(0).split("\t", -1);
        Map<String, Integer> cols = new HashMap<>();
        for (int i = 0; i < header.length; i++) {
            cols.put(header[i], i);
        }
        for (String column : COLUMNS) {
            if (!cols.containsKey(column)) {
                throw new IllegalArgumentException("跨版本注入点面缺列 " + column + "：" + tsv);
            }
        }
        java.util.ArrayList<Mapping> parsed = new java.util.ArrayList<>();
        for (int n = 1; n < lines.size(); n++) {
            String line = lines.get(n);
            if (line.isEmpty()) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            if (cells.length != header.length) {
                throw new IllegalArgumentException("跨版本注入点面第 " + (n + 1) + " 行列数为 " + cells.length
                        + "，表头为 " + header.length + "：" + tsv);
            }
            String loaderText = cells[cols.get("loader")];
            var loader = InjectionPointSurface.Loader.byId(loaderText);
            if (loader.isEmpty()) {
                throw new IllegalArgumentException("跨版本注入点面第 " + (n + 1) + " 行 loader 不认识：" + loaderText);
            }
            parsed.add(new Mapping(
                    cells[cols.get("mapping_id")],
                    loader.get(),
                    cells[cols.get("from_version")],
                    cells[cols.get("to_version")],
                    cells[cols.get("from_row_id")],
                    cells[cols.get("to_row_id")],
                    cells[cols.get("status")],
                    cells[cols.get("code")],
                    cells[cols.get("evidence")]));
        }
        return new InjectionPointCrossVersion(parsed);
    }

    public List<Mapping> mappings() {
        return mappings;
    }

    /** 查一条注入点跨版本能不能映射到；不存在就带码拒绝，不猜。 */
    public Result map(InjectionPointSurface.Loader loader, String fromVersion, String toVersion, String fromRowId) {
        Objects.requireNonNull(loader, "crossVersion.loader");
        Mapping mapping = bySource.get(key(loader, fromVersion, toVersion, fromRowId));
        if (mapping == null) {
            return new Result.Refused(UNMAPPED,
                    "跨版本映射表里没有 " + loader.id() + " " + fromVersion + " -> " + toVersion + " 的 " + fromRowId);
        }
        if (!"MAPPED".equals(mapping.status())) {
            String code = mapping.code().isEmpty() ? UNMAPPED : mapping.code();
            return new Result.Refused(code,
                    fromRowId + " 在 " + toVersion + " 没有可映射的注入点：" + mapping.evidence());
        }
        return new Result.Mapped(mapping.mappingId(), mapping.toRowId());
    }

    private static String key(InjectionPointSurface.Loader loader, String fromVersion,
                              String toVersion, String fromRowId) {
        return loader.id() + "|" + fromVersion + "|" + toVersion + "|" + fromRowId;
    }
}
