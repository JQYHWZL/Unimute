package dev.unimute.depend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 版本限定符的归一：「编给哪个 MC 版本」与「自家语义的后缀」必须分开。
 *
 * <p>来由是真实误杀：fabric 组 20 件被判 `DEPENDENCY_CONFLICT`，触发点是 sodium 的
 * {@code breaks supplementaries "<=1.20-2.7.32"} 对上了批里的 {@code supplementaries 1.20-3.1.45}。
 * 但 `1.20-3.1.45` 并**不**满足 `<=1.20-2.7.32`（3 > 2）——误判的根因是归一器把 {@code -3.1.45}
 * 当成「编给 MC 的版本后缀」整段丢了，于是两个不同版本都变成 `1.20` 发行版、比较结果恒等。
 *
 * <p>判据收窄：只有**MC 形态**（首段为 `1.`）的点分后缀才当平台标记丢弃（`1.0.6-1.20.1` 这类真·后缀）；
 * 其余点分数字后缀按 Maven 的数值预发布参与比较（`1.20-3.1.45` = 1.20 的预发布 №3）。
 *
 * <p>两个方向同钉：改完之后①那条误判不再成立，②journeymap 那种真后缀仍然被正确当作平台标记。
 */
class VersionQualifierPlatformTagTest {

    @Test
    void aNonMcNumericQualifierParticipatesInComparison() {
        assertEquals(
                VersionRange.Match.DOES_NOT_MATCH,
                VersionRange.evaluate("<=1.20-2.7.32", "1.20-3.1.45"),
                "1.20-3.1.45 的预发布序号 3 大于 2，不满足 <=1.20-2.7.32（误判正是从这里来的）");
        assertEquals(
                VersionRange.Match.MATCHES,
                VersionRange.evaluate("<=1.20-2.7.32", "1.20-2.7.32"),
                "边界值本身必须仍然满足——收窄判据不许把边界也判掉");
        assertEquals(
                VersionRange.Match.MATCHES,
                VersionRange.evaluate("<=1.20-2.7.32", "1.20-2.7.31"),
                "更早的预发布必须仍然满足");
    }

    @Test
    void anMcShapedQualifierIsStillTreatedAsThePlatformTag() {
        // journeymap 的真实写法：`<模组版本>-<MC 版本>`，那段 1.20.1 是「编给哪个游戏版本」。
        assertEquals(
                VersionRange.Match.MATCHES,
                VersionRange.evaluate("[1.0.5,)", "1.0.6-1.20.1"),
                "MC 形态后缀必须仍然被丢弃，否则 journeymap 的必需依赖会整件被拒");
        assertEquals(
                VersionRange.Match.MATCHES,
                VersionRange.evaluate("[1.0.5,1.0.6]", "1.0.6-1.20.1"),
                "丢弃之后它就是 1.0.6 发行版，上界也要能命中");
    }
}
