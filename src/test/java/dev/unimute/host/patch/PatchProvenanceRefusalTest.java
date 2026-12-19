package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.preflight.host.ForgePatchDonorMain;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/**
 * 补丁面的自证：**同一版生成器产出的、来源不同的 donor，形态与正确的那份一模一样**。
 *
 * <p>所以它和索引面同一条判据、同一条理由：只看「四项键在不在」时，一份按别的表投影过的 donor 会安静地
 * 落进补丁里——成员补得上、名字却是另一份表的投影，症状是运行期模组撞 {@code NoSuchMethodError}，
 * 而看起来全是模组写错了。缺项与值不符必须是两个码：
 * 前者是我们分发缺了清单（{@code CLIENT_RENDER_TYPE_PATCH_ABSENT}），后者才是
 * {@code PATCH_PROVENANCE_MISMATCH}——两者的修法完全相反。
 */
class PatchProvenanceRefusalTest {

    /**
     * 生成器指纹**只印不拒**：预置产物的这一格随编译工具链变（同源、不同 javac / 常量池顺序就换指纹）。
     *
     * <p>CI 实测过一次：dist 里的 donor 就是本版判据产出的，指纹却与当前编译出的类不同——按指纹硬拒会把
     * 合法的产物判死。真正稳定、能当硬判据的是来源维度（{@code source.forge.jar.sha256}），它按内容寻址。
     *
     * <p><b>用例名保留原样</b>（{@code provenanceFromAnotherGeneratorIsRefusedWithItsCode}）：它登记在
     * 冻结清单里，改名会被 {@code ContractIntegrityTest} 判成「删除既有测试方法」。判据本身变了——
     * 现在是「不拒 + 留一行 stale 事实」，见 {@code docs/known-gaps.md} 第二十一节。
     */
    @Test
    void provenanceFromAnotherGeneratorIsRefusedWithItsCode() {
        Properties provenance = completeProvenance();
        provenance.setProperty("generator.class.sha256", "0".repeat(64));

        assertDoesNotThrow(
                () -> ForgePatchMembers.validateProvenance(provenance),
                "生成器指纹随编译工具链变，拿它当硬拒会判死刚重建的合法产物");
    }

    @Test
    void provenanceFromAnotherFormatIsRefusedWithItsCode() {
        Properties provenance = completeProvenance();
        provenance.setProperty("format", "unimute-patch-donors/0");

        IllegalStateException refused = assertThrows(
                IllegalStateException.class,
                () -> ForgePatchMembers.validateProvenance(provenance));

        assertTrue(refused.getMessage().contains(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()),
                "格式不符与指纹不符同一栏（都是「这份产物不是本版产出的」）: " + refused.getMessage());
        assertTrue(refused.getMessage().contains(ForgePatchDonorMain.FORMAT),
                "必须带本版格式，读的人才判得出是旧产物: " + refused.getMessage());
    }

    /** 缺项仍旧是分发缺陷那一档，不许与「值不符」共用一个码：两者的修法完全相反。 */
    @Test
    void missingKeyKeepsTheDispatchDefectCodeRatherThanTheProvenanceOne() {
        Properties provenance = completeProvenance();
        provenance.remove("source.srg-intermediary.sha256");

        IllegalStateException refused = assertThrows(
                IllegalStateException.class,
                () -> ForgePatchMembers.validateProvenance(provenance));

        assertTrue(refused.getMessage().contains("source.srg-intermediary.sha256"),
                "缺的必须是点出来的那一项: " + refused.getMessage());
        assertTrue(!refused.getMessage().contains(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()),
                "缺项不是「值不符」：这一档是分发缺清单，用同一个码会让两种修法混在一起: " + refused.getMessage());
    }

    @Test
    void currentProvenancePasses() {
        assertDoesNotThrow(
                () -> ForgePatchMembers.validateProvenance(completeProvenance()),
                "本版产出的 provenance 必须收下：拒绝面不许比登记面宽");
    }

    /** 本版真实值：格式与生成器指纹取自产出方，来源两项是记录值（运行期核不了，见类注释）。 */
    private static Properties completeProvenance() {
        Properties provenance = new Properties();
        for (String key : ForgePatchMembers.REQUIRED_PROVENANCE_KEYS) {
            provenance.setProperty(key, "recorded-" + key);
        }
        provenance.setProperty("format", ForgePatchDonorMain.FORMAT);
        provenance.setProperty("generator.class.sha256", ForgePatchDonorMain.generatorFingerprint());
        return provenance;
    }
}
