package dev.unimute.plan;

import java.util.Set;

/**
 * SC011 的反例（路径与真表同形）：身份分支写在带来源指纹的数据表里，规则放行。
 *
 * <p>这个样本放在 `src/test/resources/staticcheck/sc011/table/src/main/java/…` 下，
 * 是因为 SC011 的放行条件是<b>路径</b>（{@code …/dev/unimute/plan/ModIdentityBranch.java}）：
 * 判据要能对真表放行，就必须在同一相对路径上验一次。
 */
public final class ModIdentityBranch {

    public record Entry(String modId, String artifact, String artifactSha256, String evidence) {}

    public static final java.util.List<Entry> RENDER_PIPELINE_REPLACING = java.util.List.of(
            new Entry(
                    "sodium",
                    "sodium-fabric-0.5.13+mc1.20.1.jar",
                    "688c26029ce69f0b1f7cf936866656ca6723228ac46c4aef5b5f793b1e6abd22",
                    "样本：fabric.mod.json 的 id=sodium，且 WorldRendererMixin 以 @Mixin 指向 class_761"));

    private ModIdentityBranch() {}

    public static Set<String> renderPipelineReplacingIds() {
        Set<String> ids = new java.util.LinkedHashSet<>();
        for (Entry entry : RENDER_PIPELINE_REPLACING) {
            ids.add(entry.modId());
        }
        return java.util.Collections.unmodifiableSet(ids);
    }
}
