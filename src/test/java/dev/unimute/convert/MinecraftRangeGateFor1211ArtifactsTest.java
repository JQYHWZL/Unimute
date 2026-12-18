package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 真实 1.21.1 制品的**目标版本闸门**：它们声明的是 Maven **并列多区间**语法，不是单区间。
 *
 * <p>证据来自一次真实运行（2026-12-19，`LoaderMain`，制品见下），判决行原文：
 * {@code REFUSED jei-1.21.1-neoforge-19.76.1.484.jar code=TARGET_VERSION_MISMATCH}、
 * {@code refusal MOD_DEFECT/TARGET_VERSION_MISMATCH clause=CLS-006}，detail 是
 * 「制品声明 {@code minecraft [[1.21, 1.21.1)]}、modId=minecraft、我们支持 1.20.1」。
 *
 * <p>为什么这条必须单独钉：它守的是「**不许有人偷偷把身份表改成 1.21.1**」。我们答 1.20.1 时，
 * 1.21.1 制品被拒是正确行为；一旦有人把 {@code contracts/version-identity.json} 改成答 1.21.1
 * 而不改这里，这条用例立刻红——那正是「放开版本」这个动作最容易被无声做掉的地方。
 *
 * <p>与既有两条的分工（不重复）：{@code NeoForgeVersionLineGateTest} 钉的是 **neoforge 编号线**
 * （{@code [21.1,22)}）；{@code TargetVersionGateTest} 钉的是 Fabric 的 {@code >=1.21 <1.22} 写法。
 * 这条钉的是**双括号并列区间 + 目标是 minecraft**：真实 1.21.1 NeoForge 制品写的就是这个形态。
 */
class MinecraftRangeGateFor1211ArtifactsTest {

    private static final String TARGET = "1.20.1";

    /** 与真实制品同形：minecraft 用 {@code [[a, b)]}，neoforge 另写一条且本来就满足我们的答案。 */
    private static final String JEI_SHAPED_TOML = """
            modLoader="javafml"
            loaderVersion="[1,)"
            license="MIT"

            [[mods]]
            modId="rangemod"
            version="19.76.1.484"
            displayName="Range 1.21.1 Mod"

            [[dependencies.rangemod]]
            modId="neoforge"
            type="required"
            versionRange="[1,)"

            [[dependencies.rangemod]]
            modId="minecraft"
            type="required"
            versionRange="[[1.21, 1.21.1)]"
            """;

    @Test
    void aRealisticOneTwoOneOneMinecraftRangeIsRefusedWhileWeAnswerOneTwentyOne(
            @TempDir Path directory) throws IOException {
        // 必须带 @Mod 类：不带的话转换器先报入口点缺失，版本闸还没轮上——测的就不是闸门了。
        Path jar = ModJarBuilder.neoForge("rangemod-19.76.1.484.jar", JEI_SHAPED_TOML)
                .modClass("com.example.mod.RangeMod", "rangemod", true)
                .write(directory.resolve("mods"));

        NeoForgeConverter.Outcome.Refused refused =
                assertInstanceOf(NeoForgeConverter.Outcome.Refused.class, new NeoForgeConverter().convert(jar));

        assertEquals("TARGET_VERSION_MISMATCH", refused.refusal().code(),
                "1.21.1 制品在我们答 1.20.1 时必须走目标版本闸门");
        assertEquals(FailureKind.MOD_DEFECT, refused.refusal().kind(),
                "声明了我们不支持的 MC 版本是制品侧的问题，不是加载器缺陷");
        assertEquals("CLS-006", refused.refusal().clause(),
                "这条拒绝挂的条款是 CLS-006（与真实运行同一 clause）");
        String detail = refused.refusal().detail();
        assertTrue(detail.contains("1.21"), "detail 必须带出制品自己声明的范围，实际：" + detail);
        assertTrue(detail.contains(TARGET), "detail 必须带出我们支持的版本，实际：" + detail);
        assertTrue(detail.contains("minecraft"), "detail 要点名是哪个依赖的约束被违反，实际：" + detail);
    }
}
