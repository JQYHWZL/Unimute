package dev.unimute.host;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;

/**
 * 客户端声明读数：**stdout 摘要行与 {@code unimute-report.json} 的同一份数据**。
 *
 * <p>一把尺子两处用：{@link HostRunner#clientSummary} 打的那一行与这里的 JSON 字段一一对应，
 * 值都由同一次 {@link ClientModelScanner.Scan} 取出——报告侧不许重算，两处算同一件事迟早分叉。
 *
 * <p>两个语义必须分开，不许折：
 * <ul>
 *   <li>{@code closure} 四态互斥：{@code complete} / {@code none} / {@code partial,nested-unscanned=N} /
 *       {@code unscanned}。{@code none} 是「全读了、确实没有 blockstates」，{@code unscanned} 是「没扫」；
 *       有没看过的嵌套 jar 时只能是 {@code partial}。</li>
 *   <li>{@code modelUnreferenced} 未扫描时写 {@code N/A(unscanned)}，**不许写 0**——「没测到」与「真为 0」
 *       在报表上必须长得不一样（0 的语义取决于分母）。</li>
 * </ul>
 */
public record ClientDeclarationsReport(List<ModClientDeclarations> mods) {

    /** 一件制品的客户端读数；字段名与 stdout 行的键逐字一致。 */
    public record ModClientDeclarations(
            String name,
            int scanned,
            int subscriberClasses,
            int hookClasses,
            int registrations,
            int modelFiles,
            int simpleModels,
            String modelUnreferenced,
            int unmapped,
            String closure) {}

    public ClientDeclarationsReport {
        mods = List.copyOf(mods);
    }

    public static ClientDeclarationsReport empty() {
        return new ClientDeclarationsReport(List.of());
    }

    /**
     * 从**同一次扫描结果**做一条读数。调用点必须与打 stdout 行的是同一批对象
     * （{@link HostRunner#clientSummary} 的参数就是这一批）。
     */
    static ModClientDeclarations entryOf(
            String modId,
            int scanned,
            int subscriberClasses,
            int hookClasses,
            int registrations,
            ClientModelScanner.Scan models,
            int unmapped) {
        return new ModClientDeclarations(
                modId,
                scanned,
                subscriberClasses,
                hookClasses,
                registrations,
                models.scannedFiles(),
                models.mapped().size(),
                models.scanned() ? String.valueOf(models.unreferencedModels()) : "N/A(unscanned)",
                unmapped,
                models.closure());
    }

    /** JSON 形状：{@code clientDeclarations.mods[]}，键与 stdout 行一一对应。 */
    public ObjectNode toJson() {
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode root = mapper.createObjectNode();
        ArrayNode array = root.putArray("mods");
        for (ModClientDeclarations mod : mods) {
            ObjectNode node = array.addObject();
            node.put("name", mod.name());
            node.put("scanned", mod.scanned());
            node.put("subscriberClasses", mod.subscriberClasses());
            node.put("hookClasses", mod.hookClasses());
            node.put("registrations", mod.registrations());
            node.put("modelFiles", mod.modelFiles());
            node.put("simpleModels", mod.simpleModels());
            node.put("modelUnreferenced", mod.modelUnreferenced());
            node.put("unmapped", mod.unmapped());
            node.put("closure", mod.closure());
        }
        return root;
    }
}
