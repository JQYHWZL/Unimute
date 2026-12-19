package dev.unimute.plan;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 按模组身份分支的<b>唯一合法定义处</b>：一张带来源指纹的数据表。
 *
 * <h2>为什么这张表存在，以及为什么它必须带指纹</h2>
 *
 * <p>项目的判定红线是「只按宿主形状判断，不按模组身份判断」：产品匹配路径里出现模组 id / 模组名的字面量
 * 即构建失败（{@code SC011}）。唯一被允许的身份分支形态是<b>这张表</b>——因为它把「我认出这是谁」
 * 与「我为什么认为它是谁」放在同一行里：每个条目都带发布制品的 sha256 与一段可复核的字节证据。
 * 没有指纹的身份名单只是一份传说，读者无从判断它是不是照着某次崩溃猜出来的。
 *
 * <h2>为什么已知名单收在同族上（known-only）</h2>
 *
 * <p>渲染管线替换者的唯一正面特征不在描述符里：{@code fabric.mod.json} 的 {@code provides}
 * 对它们恒空（实测 sodium 0.5.13 与 iris 1.7.6 两件都是 {@code provides=None}），
 * 所以「它替换了管线」这件事只能由字节证据（注入/覆写落在宿主渲染类上）或同族关系给出。
 * 这一份覆盖不全<b>是我们的选择</b>，摘要里固定带 {@code coverage=known-only} 一行。
 *
 * <h2>新条目怎么写（三条都必填，缺一条 SC011 与构造器都会拒绝）</h2>
 *
 * <ol>
 *   <li>{@code artifact} + {@code artifactSha256}：<b>发布制品</b>的名字与 sha256（不是重打包 jar 的，
 *       那份字节是我们自己造的）；</li>
 *   <li>{@code evidence}：一行能独立复核的证据——哪个描述符的哪个键、或哪个类的哪条注解落在宿主哪个类上；</li>
 *   <li>同一个 id 出现在多件制品里时要逐件登记：跨加载器重复与 {@code provides} 冒充都是真实形态。</li>
 * </ol>
 */
public final class ModIdentityBranch {

    /** sha256 的形态：64 位小写十六进制。指纹写成别的形态等于没有指纹。 */
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    /** 证据的最小长度：短于这个值只能写「据说」。 */
    private static final int MIN_EVIDENCE_LENGTH = 32;

    /**
     * 一条身份分支的来源记录。
     *
     * @param modId         模组 id（描述符里那个值，逐字）
     * @param artifact      发布制品文件名
     * @param artifactSha256 该发布制品的 sha256
     * @param evidence     字节证据：哪个描述符的哪个键，或哪个类的哪条注解落在宿主哪个类上
     */
    public record Entry(String modId, String artifact, String artifactSha256, String evidence) {
        public Entry {
            requireText(modId, "entry.modId");
            requireText(artifact, "entry.artifact");
            requireText(evidence, "entry.evidence");
            if (!SHA256.matcher(String.valueOf(artifactSha256)).matches()) {
                throw new IllegalArgumentException(
                        "身份分支必须带发布制品的 sha256（64 位小写十六进制），实际: " + artifactSha256
                                + "（modId=" + modId + "）");
            }
            if (evidence.length() < MIN_EVIDENCE_LENGTH) {
                throw new IllegalArgumentException(
                        "身份分支的证据必须是可复核的一条（≥ " + MIN_EVIDENCE_LENGTH + " 字），实际: " + evidence);
            }
        }
    }

    /**
     * 已知会替换渲染管线的模组（known-only，逐条带指纹）。
     *
     * <p>语料现状：sodium / iris / embeddium / oculus 四件在语料里；<b>rubidium 没有独立制品</b>，
     * 它的 id 由 embeddium 自己的 {@code mods.toml} 第二段 {@code [[mods]]} 提供（兼容桩），
     * 证据就记在那一条上。
     */
    public static final List<Entry> RENDER_PIPELINE_REPLACING = List.of(
            new Entry(
                    "sodium",
                    "sodium-fabric-0.5.13+mc1.20.1.jar",
                    "688c26029ce69f0b1f7cf936866656ca6723228ac46c4aef5b5f793b1e6abd22",
                    "fabric.mod.json 的 id=sodium；"
                            + "me/jellysquid/mods/sodium/mixin/core/render/world/WorldRendererMixin 类级注解 "
                            + "@Mixin(Lnet/minecraft/class_761;)（class_761=LevelRenderer）并以 @Overwrite 替换 "
                            + "method_3281（javap -v 常量池 #8=@Mixin、#10=Lnet/minecraft/class_761;）"),
            new Entry(
                    "iris",
                    "iris-1.7.6+mc1.20.1.jar",
                    "9eb15e563e0c9ae6eff15b7863f8432dd290cf9f724c7373e9b15b14aa829ed5",
                    "fabric.mod.json 的 id=iris，depends.sodium=[\"0.5.x\"]，mixins 列表含 "
                            + "mixins.iris.compat.sodium.json 与 mixins.iris.compat.indium.json"
                            + "（在 sodium 管线上挂注入，自己提供 provides=None）"),
            new Entry(
                    "embeddium",
                    "embeddium-0.3.31+mc1.20.1.jar",
                    "eed3d1325f2acc2fd4e69bb495e5ccb91d962126ac5330f0582ebc2a3daf47fb",
                    "META-INF/mods.toml 第一段 [[mods]] modId=\"embeddium\"，description 自述 "
                            + "\"fork of Rubidium, a fork of Sodium\"；embeddium.mixins.json 的 package 为 "
                            + "me.jellysquid.mods.sodium.mixin（与 sodium 同一套注入包）"),
            new Entry(
                    "rubidium",
                    "embeddium-0.3.31+mc1.20.1.jar",
                    "eed3d1325f2acc2fd4e69bb495e5ccb91d962126ac5330f0582ebc2a3daf47fb",
                    "META-INF/mods.toml 第二段 [[mods]] modId=\"rubidium\"，description 写 "
                            + "\"Stub, to allow mods detecting Rubidium to function as expected\""
                            + "（语料里没有独立的 rubidium 制品，id 由这件兼容桩承载）"),
            new Entry(
                    "oculus",
                    "oculus-mc1.20.1-1.8.0.jar",
                    "0945df0cba0f62b3901dd80c3268e5311b770ece78c78037a45db12ac0425fef",
                    "META-INF/mods.toml modId=\"oculus\"，provides=[\"iris\"]，description 写 "
                            + "\"Unofficial Fork of Iris, made to work with FML\"；"
                            + "同目录 oculus-batched-entity-rendering.mixins.json 存在"));

    private ModIdentityBranch() {}

    /** 替换渲染管线的模组 id 集合；顺序固定为表里的登记顺序。 */
    public static Set<String> renderPipelineReplacingIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (Entry entry : RENDER_PIPELINE_REPLACING) {
            ids.add(entry.modId());
        }
        return Collections.unmodifiableSet(ids);
    }

    /** 表里登记的 id 与指纹的条数（摘要里印，读者不必去数表）。 */
    public static int size() {
        return RENDER_PIPELINE_REPLACING.size();
    }

    private static void requireText(String value, String field) {
        Objects.requireNonNull(value, "身份分支字段不得为空: " + field);
        if (value.isBlank()) {
            throw new IllegalArgumentException("身份分支字段不得为空白: " + field);
        }
    }
}
