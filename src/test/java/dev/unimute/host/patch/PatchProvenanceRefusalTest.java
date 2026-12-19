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

    @Test
    void provenanceFromAnotherGeneratorIsRefusedWithItsCode() {
        Properties provenance = completeProvenance();
        provenance.setProperty("generator.class.sha256", "0".repeat(64));

        IllegalStateException refused = assertThrows(
                IllegalStateException.class,
                () -> ForgePatchMembers.validateProvenance(provenance),
                "另一版生成器的 provenance 不许当本次分发用");

        assertTrue(refused.getMessage().contains(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()),
                "必须是登记在册的码，不许是裸字符串: " + refused.getMessage());
        assertTrue(refused.getMessage().contains(ForgePatchDonorMain.generatorFingerprint()),
                "必须带期望的生成器指纹，读的人才知道该用哪一版重建: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("0".repeat(64)),
                "必须带产物里记的实际值: " + refused.getMessage());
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
