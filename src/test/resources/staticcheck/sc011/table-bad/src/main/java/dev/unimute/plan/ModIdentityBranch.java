package dev.unimute.plan;

/**
 * SC011 的正例（路径与真表同形）：表条目缺来源指纹、以及绕过表直接按名字判。
 *
 * <p>「新族出现时随手加一个名字」正是这条规则要红的那一下：名字在、证据不在。
 */
public final class ModIdentityBranch {

    public record Entry(String modId, String artifact, String artifactSha256, String evidence) {}

    /** 第一条：没有发布制品 sha256，只有一句「据说」。 */
    /** 第二条：sha256 写了，但证据太短，等于没说清是哪份字节的哪一处。 */
    public static final java.util.List<Entry> RENDER_PIPELINE_REPLACING = java.util.List.of(
            new Entry( // expect: SC011
                    "sodium",
                    "sodium-fabric-0.5.13+mc1.20.1.jar",
                    "据说替换了渲染管线",
                    "样本：这个条目没有可复核的指纹，只有一句话的名字，读者无从判断它是不是照着某次崩溃猜的"),
            new Entry( // expect: SC011
                    "iris",
                    "iris-1.7.6+mc1.20.1.jar",
                    "9eb15e563e0c9ae6eff15b7863f8432dd290cf9f724c7373e9b15b14aa829ed5",
                    "样本：证据过短"));

    /** 表条目之外直接按名字判：绕过了表。 */
    static boolean escaped(String modId) {
        return modId.equals("embeddium"); // expect: SC011
    }

    private ModIdentityBranch() {}
}
