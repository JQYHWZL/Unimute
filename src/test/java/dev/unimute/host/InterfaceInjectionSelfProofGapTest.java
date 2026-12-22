package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.HostCodes;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 自证发现「视图说这个类在、字节里取不到」时，**不许抛成加载器崩溃**，只许记一条带码的缺口并继续。
 *
 * <h2>为什么这条必须存在（真机事故）</h2>
 *
 * <p>2026-12-22 真实制品批（`client.jar` + `architectury` + `fabric-api`）：
 * {@code InterfaceInjection.selfProof} 抛 {@code INTERNAL_DEFECT}，整个进程以「加载器自身崩溃」退出——
 * **一件模组的视图不一致把同批其余件全打死了**。用户点名的禁止形态就是这一种：
 * 观测不成立是可归因的缺口，不是加载器崩溃。
 *
 * <h2>怎么造出「视图说有、字节没有」</h2>
 *
 * <p>不造真加载器（那需要真原版 jar）：直接喂自证的核心入口两个替身——
 * {@code claimsPresent} 一律答「在」，{@code probe} 一律抛 {@code ClassNotFoundException}。
 * 生产走的 {@code selfProof(HostClassLoader)} 只是把这两路换成 {@code loader::supplies} 与
 * {@code Class.forName(..., loader)}，判据在同一个方法里，所以这条用例验的是产品那条路。
 */
class InterfaceInjectionSelfProofGapTest {

    /**
     * 装表前先清掉宿主加载器句柄：{@code InterfaceInjection.install} 的判据是「本次加载是否已经开始」
     * （句柄登记过就是开始了），同 JVM 里前一条用例留下的句柄会让这里带码拒。
     */
    @BeforeEach
    void clearLoaderHandle() {
        HostLoaderHandle.reset();
    }

    @Test
    void aViewThatClaimsAClassItCannotLoadBecomesACodedGap() {
        InterfaceInjection.install(Map.of(
                "net/minecraft/class_1799",
                new InterfaceInjection.Row(
                        List.of("net/minecraftforge/common/extensions/IForgeItemStack"), null)));

        InterfaceInjection.ClassProbe absent = name -> {
            throw new ClassNotFoundException(name);
        };

        String line = InterfaceInjection.selfProof(name -> true, absent);

        assertTrue(line.contains("ok=no"),
                "视图说有、加载不到：这是失败的自证，不是「没有可证的对象」: " + line);
        assertTrue(line.contains(CapabilityGapCodes.Code.INTERFACE_INJECTION_REFERENCE_UNREACHED.code()),
                "缺口要挂在已登记的码上（不许新造码）: " + line);
        assertTrue(line.contains("view-says-present-bytes-absent"),
                "要写清是哪一种不一致，读的人才知道去查视图还是查字节: " + line);
        assertTrue(line.contains(HostCodes.INTERFACE_INJECTION_SELF_PROOF_FAILED),
                "诊断名保留旧码，按它 grep 历史日志的人仍搜得到: " + line);
    }

    @Test
    void theSameFailureIsRecordedAsOurGapSoTheSummaryCanSayWhatWasGivenUp() {
        InterfaceInjection.install(Map.of(
                "net/minecraft/class_1799",
                new InterfaceInjection.Row(
                        List.of("net/minecraftforge/common/extensions/IForgeItemStack"), null)));
        InterfaceInjection.ClassProbe absent = name -> {
            throw new ClassNotFoundException(name);
        };

        // 只数条数，不碰元素类型：判据是「多记了一条缺口」，不是「缺口长什么样」
        // （元素的形态由 HostBridge 那边的用例钉，这里再取一遍字段就是第二份判断）。
        int before = dev.unimute.host.HostBridge.gaps().size();
        InterfaceInjection.selfProof(name -> true, absent);
        int after = dev.unimute.host.HostBridge.gaps().size();

        assertTrue(after > before,
                "只打一行日志不够：本次启动「放弃了什么」那一节要读得到这一条");
    }

    @Test
    void whenBothTheFactAndTheViewSayAbsentItStaysNotApplicable() {
        InterfaceInjection.install(Map.of(
                "net/minecraft/class_1799",
                new InterfaceInjection.Row(
                        List.of("net/minecraftforge/common/extensions/IForgeItemStack"), null)));
        InterfaceInjection.ClassProbe absent = name -> {
            throw new ClassNotFoundException(name);
        };

        String line = InterfaceInjection.selfProof(name -> false, absent);

        assertTrue(line.contains("not-applicable"),
                "事实与视图一致地说没有这个类（夹具宿主就是这样）：没有可证的对象，不该记缺口: " + line);
        assertFalse(line.contains("ok=no"),
                "这不是失败的自证，别把它记成缺口: " + line);
    }
}
