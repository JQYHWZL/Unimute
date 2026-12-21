package dev.unimute.host;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 「同一个 mod id 有几份不同字节的副本，用哪一份」的玩家选择：落盘 + 界面接缝。
 *
 * <p><b>为什么这一档要问玩家而不是替玩家挑</b>：四件制品各带一份 {@code fabric-api-base}，字节不同、版本不同
 * （{@code 0.92.12} / {@code 0.4.29} / …）。运行期容器按 mod id 只有一个，所以「谁生效」是一个真实的二选一，
 * 而两支 API 面并不相同——替玩家挑一份等于替他决定哪些调用会 {@code NoSuchMethodError}。按既定口径
 * 「冲突的结局是玩家选择」，这里只做接线与落盘，不做判断。
 *
 * <p><b>三条不许</b>（与 {@link LaunchChoice} 同一套，含同一条旧事故）：
 *
 * <ol>
 *   <li>没有可用界面（无头启动）→ 不给默认值，调用方按带码拒绝处理；</li>
 *   <li>玩家关窗/Esc（返回 -1）→ 同上，不替玩家挑边；</li>
 *   <li>{@code --strict} → 直接拒绝，连问都不问（严格模式下不引入新的交互点）。</li>
 * </ol>
 *
 * <p><b>落盘</b>：{@code <游戏目录>/config/unimute/container-choices.json}，**与成员改名那份 store 各写各的**
 * （那份记的是「改哪个类的哪个成员」，这份记的是「用哪一份副本」，混在一起会让两边的失效判据互相污染）。
 * 记录的有效性按 payload 集合判：当前这几份字节的 sha 集合与落盘时不同（换版本、多装一件），选择就作废、重新问。
 * 文件里没有时间戳、键按字典序，同一输入两次写出同一份内容。
 */
final class ContainerChoices {

    /** 落盘文件（相对游戏目录）。 */
    static final String FILE = "config/unimute/container-choices.json";

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 一次裁决的输入：问玩家用哪一份副本。{@code decide} 返回空 = 「没有选择」，调用方按拒绝处理。 */
    interface Choice {

        Optional<String> decide(String modId, List<UmIr.Mod> units);
    }

    private final Path file;

    private final Map<String, String> chosen;

    private final Map<String, String> payloads;

    private ContainerChoices(Path file, Map<String, String> chosen, Map<String, String> payloads) {
        this.file = file;
        this.chosen = chosen;
        this.payloads = payloads;
    }

    /**
     * 读落盘的选择；文件不在、读坏了都**不抛**：这两件事的后果都是「没有可用的历史选择」，由玩家再选一次
     * 或按拒绝处理即可。读坏时回一行说明，不静默（静默会让「文件坏了」与「没选过」长得一样）。
     */
    static ContainerChoices load(Path gameDir) throws IOException {
        Path file = gameDir.resolve(FILE);
        Map<String, String> chosen = new LinkedHashMap<>();
        Map<String, String> payloads = new LinkedHashMap<>();
        if (!Files.isRegularFile(file)) {
            return new ContainerChoices(file, chosen, payloads);
        }
        JsonNode root = JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
        for (Map.Entry<String, JsonNode> row : iterable(root.path("choices"))) {
            String modId = row.getKey();
            JsonNode value = row.getValue();
            String picked = value.path("chosen").asText("");
            List<String> shas = new ArrayList<>();
            value.path("payloads").forEach(node -> shas.add(node.asText("")));
            if (picked.isEmpty() || shas.isEmpty()) {
                // 半份记录不是记录：不沿用，也不把它当「选过」。读到这里说明文件被人改坏过，
                // 由调用方按「没选过」重新问——这一行同时是给读日志的人的证据。
                HostJournal.out().println("container-choice-ignored id=" + modId
                        + " reason=落盘记录缺 chosen/payloads 字段，按「没选过」处理");
                continue;
            }
            chosen.put(modId, picked);
            payloads.put(modId, String.join(",", new TreeSet<>(shas)));
        }
        return new ContainerChoices(file, chosen, payloads);
    }

    /** 落盘里对**当前这几份字节**的选择；空串表示「没有可复用的历史选择」（没选过 / 这一批变了）。 */
    String rememberedOrEmpty(String modId, List<UmIr.Mod> units) {
        String picked = chosen.getOrDefault(modId, "");
        if (picked.isEmpty()) {
            return "";
        }
        String recorded = payloads.getOrDefault(modId, "");
        String current = payloadKey(units);
        if (!current.equals(recorded)) {
            HostJournal.out().println("container-choice-stale id=" + modId + " recorded=" + recorded + " current=" + current
                    + " —— 这一批的副本字节与落盘时不同，按「没选过」重新问");
            return "";
        }
        boolean exists = units.stream().anyMatch(unit -> unit.artifact().fileName().equals(picked));
        if (!exists) {
            HostJournal.out().println("container-choice-stale id=" + modId + " recorded=" + picked
                    + " —— 落盘选中的那一份已经不在这一批里，按「没选过」重新问");
            return "";
        }
        return picked;
    }

    /** 写回一份选择（读-改-写，保留其它 id 的记录；键排序，内容里没有时间戳）。 */
    void remember(String modId, List<UmIr.Mod> units, String artifact) throws IOException {
        chosen.put(modId, artifact);
        payloads.put(modId, payloadKey(units));
        ObjectNode root = JSON.createObjectNode();
        root.put("schemaVersion", 1);
        ObjectNode rows = root.putObject("choices");
        for (String id : new TreeSet<>(chosen.keySet())) {
            ObjectNode row = rows.putObject(id);
            row.put("chosen", chosen.get(id));
            var shas = row.putArray("payloads");
            for (String sha : new TreeSet<>(List.of(payloads.get(id).split(",")))) {
                shas.add(sha);
            }
        }
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, JSON.writerWithDefaultPrettyPrinter().writeValueAsString(root),
                StandardCharsets.UTF_8);
    }

    /**
     * 装成 {@link Choice}：先看落盘、再（非严格且有界面时）问玩家、选了就落盘。
     *
     * <p>界面只用 {@link LaunchChoice} 那一个接缝（{@code ask(title, lines, count)}），不 import 界面实现；
     * 选项正文在这里成形，于是「选项读不读得出来」是这一处的责任。
     */
    static Choice resolver(Path gameDir, Optional<LaunchChoice> ui, boolean strict) {
        return (modId, units) -> {
            ContainerChoices store;
            try {
                store = load(gameDir);
            } catch (IOException unreadable) {
                // 不沿用半份记录、也不替玩家决定：这份文件是我们自己写的，读不出来就是我们的状态坏了。
                throw new Unreadable(gameDir.resolve(FILE), unreadable);
            }
            String remembered = store.rememberedOrEmpty(modId, units);
            if (!remembered.isEmpty()) {
                HostJournal.out().println("container-choice-reused id=" + modId + " artifact=" + remembered
                        + " file=" + store.file);
                return Optional.of(remembered);
            }
            if (strict) {
                HostJournal.out().println("container-choice-skipped id=" + modId
                        + " reason=--strict：严格模式下不引入交互点，直接按带码拒绝处理");
                return Optional.empty();
            }
            if (ui.isEmpty()) {
                // 无头启动：没有界面就不许替玩家挑边，交给调用方带码拒绝（并印全四份来源）。
                HostJournal.out().println("container-choice-headless id=" + modId
                        + " reason=没有可用的选择界面；加载器不替玩家挑边");
                return Optional.empty();
            }
            List<UmIr.Mod> sorted = new ArrayList<>(units);
            sorted.sort(java.util.Comparator.comparing(unit -> unit.artifact().fileName()));
            List<String> lines = new ArrayList<>();
            for (UmIr.Mod unit : sorted) {
                lines.add(optionLine(unit));
            }
            int picked = ui.get().ask("Duplicate mod id: " + modId,
                    linesWithHeader(modId, lines), sorted.size());
            if (picked < 0 || picked >= sorted.size()) {
                HostJournal.out().println("container-choice-none id=" + modId
                        + " picked=" + picked + " —— 玩家关窗/没有选择，不替玩家挑边");
                return Optional.empty();
            }
            String artifact = sorted.get(picked).artifact().fileName();
            try {
                store.remember(modId, units, artifact);
            } catch (IOException unwritable) {
                // 选择落不了盘，下一次启动还会问同一个问题——那等于「玩家做的决定被丢了」。
                // 不吞：折成带码拒绝，让调用方把路径与原因原样印出来。
                throw new Unreadable(store.file, unwritable);
            }
            return Optional.of(artifact);
        };
    }

    /** 选项正文：一行一份，读得出来「哪件制品 / 版本 / 指纹前 8 位」。 */
    static String optionLine(UmIr.Mod unit) {
        String sha = unit.artifact().sha256();
        String shortSha = sha.length() > 8 ? sha.substring(0, 8) : sha;
        return unit.mod().version() + "  sha8=" + shortSha + "  " + unit.artifact().fileName();
    }

    /** 界面正文的第一行：说明这是同一个 mod id 的多份副本、只能装一份。 */
    static List<String> linesWithHeader(String modId, List<String> options) {
        List<String> lines = new ArrayList<>();
        lines.add("mod id \"" + modId + "\" ships " + options.size()
                + " different copies (different bytes). Only one container can exist per mod id.");
        lines.add("Pick the copy to load; the others are skipped for this launch.");
        lines.add("");
        lines.addAll(options);
        return List.copyOf(lines);
    }

    /**
     * 选择记录读不出来或写不进去：我们自己的状态坏了，不沿用半份记录、也不替玩家决定。
     *
     * <p>它不在这条异常里折成「没选过」继续跑——那会让玩家上次的决定静默失效；
     * 由接缝层折成带码拒绝，并把文件路径原样印出来（删掉它就能重来）。
     */
    static final class Unreadable extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final Path file;

        Unreadable(Path file, Throwable cause) {
            super("玩家选择记录 " + file + " 读不出来或写不进去（" + cause.getClass().getSimpleName() + ": "
                    + cause.getMessage() + "）；删掉该文件会重新问一次，不沿用半份记录", cause);
            this.file = file;
        }

        Path file() {
            return file;
        }
    }

    /** payload 集合的判据：sha 去重后排序再拼，与件数无关 —— 两份同字节算一次。 */
    private static String payloadKey(List<UmIr.Mod> units) {
        List<String> shas = new ArrayList<>();
        for (UmIr.Mod unit : units) {
            shas.add(unit.artifact().sha256());
        }
        return String.join(",", new TreeSet<>(shas));
    }

    private static List<Map.Entry<String, JsonNode>> iterable(JsonNode node) {
        List<Map.Entry<String, JsonNode>> rows = new ArrayList<>();
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> rows.add(Map.entry(entry.getKey(), entry.getValue())));
            rows.sort(Map.Entry.comparingByKey());
        }
        return rows;
    }
}
