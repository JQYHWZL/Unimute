package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 版本桶的判据：**一个版本键只解释一次**，缺桶带码拒绝、绝不跨版本放行。
 *
 * <p>这三条各自对应一次真实事故的形态：
 *
 * <ol>
 *   <li><b>桶清单要说得出「现有桶=[…]」</b>——缺桶时读者得知道该加哪个桶，否则消息等于没说；</li>
 *   <li><b>沙箱版本与制品声明不同桶时必须拒绝</b>——拿 1.20.1 的身份放行 1.21.1 的制品是「假绿」，
 *       放行之后在运行期崩，账还会记到模组头上；</li>
 *   <li><b>「没声明」不是「不同桶」</b>——无约束的制品在任何桶里都合法放行（既有口径，不许被这次改动收紧）。</li>
 * </ol>
 */
class VersionBucketTest {

    @Test
    void bucketsAreTheVersionsWeCanActuallyServe() {
        List<String> buckets = VersionBucket.buckets();
        assertTrue(buckets.contains("1.20.1"), "1.20.1 必须在桶里（它是唯一能端到端服务的版本）：" + buckets);
        assertTrue(buckets.contains("1.21.1"),
                "1.21.1 必须在桶里：它有版本档案与映射表目录，只是还不能端到端服务：" + buckets);
        assertEquals(buckets, buckets.stream().sorted().toList(), "桶清单必须有序（确定性）");
    }

    @Test
    void aMissingBucketIsRefusedAndNamesTheBucketsWeHave() {
        VersionBucket.MissingBucket missing = assertThrows(VersionBucket.MissingBucket.class,
                () -> VersionBucket.require("0.0-nonexistent"));
        assertEquals(VersionBucket.MISSING_BUCKET, VersionBucket.MISSING_BUCKET);
        assertTrue(missing.getMessage().contains("0.0-nonexistent"), "消息要点名缺的是哪一版：" + missing.getMessage());
        assertTrue(missing.getMessage().contains("现有桶=["),
                "消息必须列出「现有桶=[…]」，否则读者看不出该加哪个桶：" + missing.getMessage());
        assertTrue(missing.getMessage().contains("1.20.1"),
                "现有桶清单里要有真实键（不是空表）：" + missing.getMessage());
        assertEquals("0.0-nonexistent", missing.versionKey());
        assertFalse(missing.buckets().isEmpty(), "现有桶不许是空表：空表等于「我们一版都不服务」");
    }

    @Test
    void crossVersionIsNeverAllowed() throws IOException {
        assertTrue(VersionBucket.shared("1.21.1", "1.21.1").isPresent(),
                "同桶必须放行");
        assertEquals(Optional.empty(), VersionBucket.shared("1.21.1", "1.20.1"),
                "1.21.1 沙箱 + 1.20.1 声明必须判不同桶——跨版本放行会在运行期崩，账还记到模组头上");
        assertEquals(Optional.empty(), VersionBucket.shared("1.20.1", "1.21.1"),
                "反方向同理：1.20.1 沙箱不许接 1.21.1 的制品");
    }

    @Test
    void anUndeclaredVersionIsNotADifferentBucket() throws IOException {
        assertTrue(VersionBucket.shared("1.21.1", "").isPresent(),
                "「没声明」= 无约束 = 合法放行；把它当成「不同桶」会把正常制品判死");
        assertTrue(VersionBucket.shared("1.21.1", null).isPresent(), "null 与空串同一结局");
    }
}
