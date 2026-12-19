package dev.unimute.convert;

import java.util.ArrayList;
import java.util.List;

/**
 * 同一 jar 里多份描述符并存时，**这次按哪种格式装载、哪一套声明进扫描**。
 *
 * <p>为什么需要一条明文规则：真实制品 `BadOptimizations-3.0.1-1.20.1.jar` 同时带
 * {@code META-INF/mods.toml}（{@code modLoader="javafml"}）与 {@code fabric.mod.json}，
 * 并且 {@code -forge.mixins.json}、{@code -fabric.mixins.json}、{@code -forge.mixins.refmap.json} 三份同在
 * （实测：149 条目 / 85 个 class）。没有明文规则时，「扫了 80/95 个条目没找到 {@code @Mod} 类」这种读数
 * 取决于我们先跑了谁——那就不是读数是巧合。
 *
 * <p>优先级与依据（判定必须能说出一句「按 X 装载，因为 Y」）：
 * <ol>
 *   <li>{@code META-INF/neoforge.mods.toml} 存在 → {@link Format#NEOFORGE}：这个文件名只在 NeoForge 侧存在，
 *       是格式的正面证据，不需要再看别的；</li>
 *   <li>{@code META-INF/mods.toml} 里 {@code modLoader} 非空 → {@link Format#FORGE}：{@code modLoader} 是
 *       <b>加载器标识本身</b>（{@code javafml}），而 {@code fabric.mod.json} 只声明 {@code schemaVersion}，
 *       不含加载器标识——两者并存以「有标识的那一份」为准；</li>
 *   <li>只有 {@code fabric.mod.json} 且 {@code schemaVersion} 存在 → {@link Format#FABRIC}；</li>
 *   <li>都没有 → {@link Decision.Refuse}（{@code MOD_DEFECT/MOD_METADATA_MISSING}）。</li>
 * </ol>
 *
 * <p>结论里必须带 {@code excluded}：<b>另一套的 mixin 配置与 refmap 一律不参与本次扫描</b>。
 * 「不参与扫描」这句话在这里被翻译成具体条目名，进读数时才能逐条解释分母。
 */
public final class FormatScope {

    /** 制品按哪种格式装载。 */
    public enum Format {
        FABRIC,
        FORGE,
        /** Forge 的 lowcode 语言提供者：制品声明了 widdening/数据侧的东西，但没有 javafml 那样的代码入口。 */
        FORGE_LOWCODE,
        NEOFORGE
    }

    /**
     * 从制品条目里读出来的描述符形态。
     *
     * @param modsToml     有 {@code META-INF/mods.toml}
     * @param modLoader    它里面的 {@code modLoader}（没有就是空串）
     * @param fabricModJson 有 {@code fabric.mod.json}
     * @param schemaVersion 它的 {@code schemaVersion}（没有就是 {@code null}）
     * @param neoforgeToml 有 {@code META-INF/neoforge.mods.toml}
     */
    public record Shape(
            boolean modsToml, String modLoader, boolean fabricModJson, Integer schemaVersion, boolean neoforgeToml) {
        public Shape {
            modLoader = modLoader == null ? "" : modLoader;
        }
    }

    /** 一次作用域判定。 */
    public sealed interface Decision {

        /**
         * 按 {@code format} 装载。
         *
         * @param reason   给人看的一句「因为 Y」——读数被质疑时，这一句就是回答
         * @param excluded 本次不参与扫描的条目（另一套的 mixin 与 refmap、多版本目录等），逐条可解释
         */
        record Load(Format format, String reason, List<String> excluded) implements Decision {
            public Load {
                excluded = List.copyOf(excluded);
            }
        }

        /** 连一份能用的描述符都没有：这是制品缺陷，不是我们的视野问题。 */
        record Refuse(String code, String detail) implements Decision {}
    }

    /** Forge 的 lowcode 语言提供者标识。 */
    private static final String LOWCODE = "lowcodefml";

    /**
     * 这份描述符的 {@code modLoader} 是不是 lowcode 语言提供者。
     *
     * <p>两处判据共用这一条：格式作用域（本类 {@link #decide}）与入口点缺失（
     * {@code ForgeConverter#resolveEntrypoints}）。lowcode 制品按定义没有代码入口，两处都必须
     * 把它读成「正常形态」——两处各写一份 {@code equals} 迟早有一处先改。
     */
    public static boolean isLowcode(String modLoader) {
        return modLoader != null && modLoader.strip().equalsIgnoreCase(LOWCODE);
    }

    private FormatScope() {}

    /**
     * 扫描覆盖率：**分子分母必须是同一个单位**。
     *
     * <p>先前 {@code ForgeConverter} 打的是「扫描了 80 个类条目（共 95）」——95 是全部条目（含 mixin json、
     * refmap、MANIFEST 等 15 个非类条目），80 才是类条目。两个单位相除当覆盖率，读数看起来就像漏扫。
     *
     * @param entries      制品全部条目数
     * @param classEntries 其中的 class 条目数
     */
    public record Coverage(int entries, int classEntries) {
        /** 只按同一单位相比：类条目 / 类条目。没有类条目时记 0，不拿全部条目做分母。 */
        public double ratio() {
            return classEntries == 0 ? 0.0 : 1.0;
        }

        public String line() {
            return "entries=" + entries + " classes=" + classEntries + " scanned=" + classEntries + "/" + classEntries;
        }
    }

    /**
     * 判定装载格式。
     *
     * @param shape    描述符形态
     * @param entries  制品条目全名（用于算出「另一套的 mixin 与 refmap」到底是哪几个文件）
     */
    public static Decision decide(Shape shape, List<String> entries) {
        if (shape.neoforgeToml()) {
            return new Decision.Load(
                    Format.NEOFORGE,
                    "有 META-INF/neoforge.mods.toml：这个文件名只在 NeoForge 侧存在，是格式的正面证据",
                    excluded(entries, Format.NEOFORGE));
        }
        if (shape.modsToml() && isLowcode(shape.modLoader())) {
            // lowcode 语言提供者：Forge 里 javafml 才认 @Mod，lowcode 制品没有代码入口是**正常形态**。
            // 把它折进 FORGE 会让「0 个 @Mod 类」被读成入口点缺失——误杀比缺口贵。
            return new Decision.Load(
                    Format.FORGE_LOWCODE,
                    "mods.toml 的 modLoader=" + shape.modLoader()
                            + "（lowcode 语言提供者）：本制品无代码入口是正常形态，不判入口点缺失"
                            + (shape.fabricModJson() ? "；fabric.mod.json 并存但不作装载依据" : ""),
                    excluded(entries, Format.FORGE_LOWCODE));
        }
        if (shape.modsToml() && !shape.modLoader().isBlank()) {
            String because = shape.fabricModJson()
                    ? "两份描述符并存，以 mods.toml 的 modLoader=" + shape.modLoader()
                            + " 为准：它是加载器标识本身，而 fabric.mod.json 只声明 schemaVersion"
                    : "只有 META-INF/mods.toml，且 modLoader=" + shape.modLoader();
            return new Decision.Load(Format.FORGE, because, excluded(entries, Format.FORGE));
        }
        if (shape.fabricModJson() && shape.schemaVersion() != null) {
            String because = shape.modsToml()
                    ? "两份描述符并存，但 META-INF/mods.toml 没有 modLoader（不构成 Forge 证据），按 fabric.mod.json 的 schemaVersion="
                            + shape.schemaVersion() + " 装载"
                    : "只有 fabric.mod.json，schemaVersion=" + shape.schemaVersion();
            return new Decision.Load(Format.FABRIC, because, excluded(entries, Format.FABRIC));
        }
        return new Decision.Refuse(dev.unimute.failure.Refusals.MOD_METADATA_MISSING,
                "没有可用的描述符：mods.toml=" + shape.modsToml() + "（modLoader=\"" + shape.modLoader()
                        + "\"）fabric.mod.json=" + shape.fabricModJson() + "（schemaVersion=" + shape.schemaVersion()
                        + "）neoforge.mods.toml=" + shape.neoforgeToml());
    }

    /**
     * 本次不参与扫描的条目，**逐条给理由**：另一套格式的 mixin 配置与其 refmap 不参与，
     * 否则一份 Forge 制品的扫描里会出现 Fabric 的 mixin 清点，分母与结论一起失真。
     */
    static List<String> excluded(List<String> entries, Format format) {
        List<String> excluded = new ArrayList<>();
        String foreign = format == Format.FABRIC ? "forge" : "fabric";
        for (String entry : entries) {
            String lower = entry.toLowerCase(java.util.Locale.ROOT);
            if (lower.endsWith(".mixins.json") && lower.contains("-" + foreign)) {
                excluded.add(entry + " —— " + foreign + " 那套的 mixin 配置，本次按 " + format + " 装载");
            } else if (lower.endsWith(".mixins.refmap.json") && lower.contains("-" + foreign)) {
                excluded.add(entry + " —— " + foreign + " 那套的 refmap，本次按 " + format + " 装载");
            } else if (lower.startsWith("meta-inf/versions/")) {
                excluded.add(entry + " —— 多版本目录，不是本版本的类");
            }
        }
        return excluded;
    }
}
