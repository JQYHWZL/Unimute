package dev.unimute.convert;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Mixin 配置键 {@code overwrites}（{@code conformVisibility} / {@code requireAnnotations}）的读法。
 *
 * <h2>上游语义（逐个字段可查）</h2>
 *
 * <p>上游 {@code MixinConfig} 把 {@code overwrites} 反序列化成 {@code OverwriteOptions}
 * （{@code org/spongepowered/asm/mixin/transformer/MixinConfig.java:398} 的 {@code @SerializedName("overwrites")}，
 * 字段见同文件 {@code static class OverwriteOptions}）：只有两个布尔字段，缺省都是 {@code false}——
 *
 * <ul>
 *   <li>{@code conformVisibility} → {@code conformAccessModifiers}（{@code MixinConfig#conformAccessModifiers:1098}）。
 *       消费点是 {@code MixinPreProcessorStandard#conformVisibility:474}：覆写方法的可见性<b>窄于</b>目标方法时，
 *       这个开关为 {@code false} 会让 {@code @Overwrite} 直接抛 {@code InvalidMixinException}，为 {@code true}
 *       则不再抛，并把 private 的处理器升级到目标方法的可见性；</li>
 *   <li>{@code requireAnnotations} → {@code requireOverwriteAnnotations}（{@code MixinConfig:1108}）。
 *       消费点是 {@code MixinApplicatorStandard#mergeMethod:575}：为 {@code true} 时，<b>没有</b> {@code @Overwrite}
 *       的方法与目标成员撞名会抛 {@code InvalidMixinException}（「…because @Overwrite is required by the parent
 *       configuration」）；为 {@code false} 时未注解的方法被当作隐式覆写直接合入。</li>
 * </ul>
 *
 * <h2>本加载器的裁决：读取 + 校验 + 两个字段在「true 档」上由实现行为满足，不是缺口</h2>
 *
 * <p>白名单的判据是「有读取点」——本类就是那个读取点（形态与类型校验、未知子键逐条点名）。两个字段的语义落在
 * 覆写落地那一层（{@code inject/overwrite/OverwriteTransform}），本轮的实现行为是：
 *
 * <ul>
 *   <li>覆写<b>只</b>认 {@code @Overwrite} 注解的方法（{@code MixinClassReader} 的 {@code SELF_SELECTING}）——
 *       未注解的方法在本加载器里从来不是覆写。这正好是 {@code requireAnnotations=true} 要求的那一档；</li>
 *   <li>覆写落地时宿主方法<b>保留自己的访问标志</b>（{@code OverwritingClassVisitor#visitMethod} 用宿主方法的
 *       {@code access}，只换方法体），所以覆写永远不会把宿主方法变窄。这正好是 {@code conformVisibility=true}
 *       结论里的那一半（宿主可见性保持为目标方法的可见性）。</li>
 * </ul>
 *
 * <p>语料实测（1.20.1，45 件）里这一族只出现 {@code conformVisibility: true}（embeddium、iris、oculus、sodium、
 * supplementaries、modernfix、c2me）与 {@code requireAnnotations: true}（fabric-tag-api-v1）两种写法——
 * 也就是说制品要求的那一档，本加载器无条件就在做。把这两个键记成「未承载声明」等于给 12 件正常制品记一条
 * 永远清不掉的账（{@code METADATA_KEY_UNSUPPORTED}），而 ({@code --strict}) 还会把正常制品拒掉。
 *
 * <h2>写清楚没做到的那两半（不是「已经支持」）</h2>
 *
 * <ul>
 *   <li>{@code conformVisibility=false}（含不写）：上游会让「更窄的 {@code @Overwrite}」直接报错，
 *       本加载器不施加这道报错（沿用宿主可见性）。这是「我们比上游宽」，不是「我们照它做了」；</li>
 *   <li>{@code requireAnnotations=false}（含不写）：上游会把未注解的同名方法当隐式覆写合入，
 *       本加载器不实现隐式覆写（只有 {@code @Overwrite} 才进改写计划）。这是**隐式覆写**能力的缺口，
 *       与这个开关取什么值无关。</li>
 * </ul>
 *
 * <p>要做到逐字复刻这两档，需要 IR 给 {@code MixinConfig} 加两个布尔槽位并由
 * {@code inject/overwrite/OverwriteTransform}（及合入层）消费——那是跨组的改动，本层不擅自扩 IR；
 * 这两句写在交付说明里，不藏在注释里。
 */
public final class MixinOverwriteOptions {

    /** 配置键名。 */
    public static final String KEY = "overwrites";

    private static final String CONFORM_VISIBILITY = "conformVisibility";

    private static final String REQUIRE_ANNOTATIONS = "requireAnnotations";

    /** 上游 {@code OverwriteOptions} 的全部字段（名字与 {@code MixinConfig.java} 的 {@code @SerializedName} 逐字一致）。 */
    private static final List<String> SUBKEYS = List.of(CONFORM_VISIBILITY, REQUIRE_ANNOTATIONS);

    /**
     * 一条读出来的结论。
     *
     * @param declaration 缺口台账里的声明名（未映射清单的身份，见 {@code GapLedger#codeOf} 的 {@code metadataKeys}）
     * @param pointer     制品内的位置
     * @param detail      人话理由
     * @param malformed   {@code true} = 配置写坏（按制品缺陷拒绝）；{@code false} = 读得懂但本加载器不承载（进缺口台账）
     */
    public record Finding(String declaration, String pointer, String detail, boolean malformed) {}

    private MixinOverwriteOptions() {}

    /**
     * 读一份 Mixin 配置里的 {@code overwrites}。
     *
     * <p>没有这个键 = 制品没声明，返回空结论：既不是缺口也不留痕（与 {@code required} 没写就是 {@code false} 同一口径）。
     *
     * @param config      Mixin 配置的根对象
     * @param configEntry 配置在制品里的路径（写进声明名与指针）
     */
    public static List<Finding> read(JsonNode config, String configEntry) {
        return Optional.ofNullable(config.get(KEY))
                .map(declared -> classify(declared, configEntry))
                .orElse(List.of());
    }

    /** 真的读了 {@code overwrites} 那一节点之后的分类。 */
    private static List<Finding> classify(JsonNode declared, String configEntry) {
        List<Finding> findings = new ArrayList<>();
        if (!declared.isObject()) {
            findings.add(new Finding(
                    "mixinConfig." + KEY + " (" + configEntry + ")",
                    configEntry + "#/" + KEY,
                    "Mixin 配置 " + configEntry + " 的 " + KEY + " 必须是对象：上游把它反序列化成 OverwriteOptions，"
                            + "字段只有 " + SUBKEYS + " 两个布尔值，实际是 " + declared.getNodeType(),
                    true));
            return List.copyOf(findings);
        }
        Map<String, JsonNode> declaredSubkeys = new LinkedHashMap<>();
        declared.fields().forEachRemaining(entry -> declaredSubkeys.put(entry.getKey(), entry.getValue()));
        for (String name : SUBKEYS) {
            if (!declaredSubkeys.containsKey(name)) {
                continue;
            }
            JsonNode value = declaredSubkeys.get(name);
            if (value.isBoolean()) {
                // 布尔值与缺省都是合法形态：字段语义见类注释的裁决——true 那一档由本加载器的覆写行为满足，
                // 不是「认了没搬运」，因此也不进 ignoredKeys（那一栏的语义是「我们放弃了什么」）。
                continue;
            }
            findings.add(new Finding(
                    "mixinConfig." + KEY + "." + name + " (" + configEntry + ")",
                    configEntry + "#/" + KEY + "/" + name,
                    "Mixin 配置 " + configEntry + " 的 " + KEY + "." + name + " 必须是布尔值（上游 OverwriteOptions 是"
                            + " boolean 字段，Gson 遇到非布尔会直接抛），实际是 " + value.getNodeType(),
                    true));
        }
        for (Map.Entry<String, JsonNode> entry : declaredSubkeys.entrySet()) {
            if (SUBKEYS.contains(entry.getKey())) {
                continue;
            }
            findings.add(new Finding(
                    "mixinConfig." + KEY + "." + entry.getKey() + " (" + configEntry + ")",
                    configEntry + "#/" + KEY + "/" + entry.getKey(),
                    "不认识的 " + KEY + " 子键：上游 OverwriteOptions 只有 " + SUBKEYS + " 两个字段，多出来的键"
                            + "我们无法判定它对覆写语义的影响（不猜它没影响）",
                    false));
        }
        return List.copyOf(findings);
    }
}
