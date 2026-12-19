package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.StaticMemberPatch;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * donor 的**名字**只认产物自己的名表（{@code META-INF/unimute-patch-donors.map}），provenance 四项要齐；
 * 缺一行、缺一项、格式坏掉，都必须带码拒绝，不许「跳过也算装上」。
 *
 * <p><b>为什么这条非有不可。</b>补丁表里写的是标签（{@code dev/unimute/patch/donor/PlayerDataStoragePatchDonor}），
 * 产物里条目叫什么只有产物自己说得清（生成器可以按标签写，也可以按映射后的类名写，历史上两种都出现过）。
 * 按「标签 + .class」猜，猜错时的症状是「来源类没装配进来」——**和「这一行本来不用补」听起来一样**，
 * 而前者是我们的分发缺陷、后者是表多了一行，两种病修法相反。
 *
 * <p>夹具全合成：不读 {@code libs/patch-donors/**}、不依赖任何真实产物。
 */
class DonorMapCoverageTest {

    /** 与真实产物同形的五行名表（列：标签、条目名、来源类）。 */
    private static final String REAL_SHAPED_MAP = String.join("\n",
            "# 标签\t条目名\t来源类",
            "dev/unimute/patch/donor/BrainPatchDonor\tdev/unimute/patch/donor/BrainPatchDonor.class"
                    + "\tnet/minecraft/world/entity/ai/Brain",
            "dev/unimute/patch/donor/PlayerDataStoragePatchDonor"
                    + "\tdev/unimute/patch/donor/PlayerDataStoragePatchDonor.class"
                    + "\tnet/minecraft/world/level/storage/PlayerDataStorage",
            "dev/unimute/patch/donor/ItemPatchDonor\tdev/unimute/patch/donor/ItemPatchDonor.class"
                    + "\tnet/minecraftforge/common/extensions/IForgeItem",
            "dev/unimute/patch/donor/BlockPatchDonor\tdev/unimute/patch/donor/BlockPatchDonor.class"
                    + "\tnet/minecraftforge/common/extensions/IForgeBlock",
            "dev/unimute/patch/donor/BlockStateBasePatchDonor"
                    + "\tdev/unimute/patch/donor/BlockStateBasePatchDonor.class"
                    + "\tnet/minecraftforge/common/extensions/IForgeBlock");

    @Test
    void theRealShapedMapCoversEveryTableRow() {
        Map<String, String> map = ForgePatchMembers.parseDonorMap(REAL_SHAPED_MAP);

        assertEquals(5, map.size(), "五行名表要被逐行读进来，注释行不算: " + map);
        assertTrue(ForgePatchMembers.coverageProblems(map).isEmpty(),
                "真实产物形态下补丁表每一行都必须被覆盖，实际缺: " + ForgePatchMembers.coverageProblems(map));
    }

    @Test
    void aMissingRowIsNamedWithItsTargetClassInsteadOfBeingSkipped() {
        Map<String, String> map = new LinkedHashMap<>(ForgePatchMembers.parseDonorMap(REAL_SHAPED_MAP));
        // 夹具取样：补丁表按目标类排序，首行可能是**程序化 donor**（那几行本来就不该出现在名表里，
        // 见 ForgePatchMembers.coverageProblems），删它只会验到「正确跳过」。所以要挑第一条真正来自名表的行。
        ForgeVanillaPatchTable.Entry sampled = ForgeVanillaPatchTable.entries().stream()
                .filter(entry -> ProgrammaticDonors.bytes(entry.donorClass()).isEmpty())
                .findFirst()
                .orElseThrow(() -> new AssertionError("补丁表里没有任何一行来自 donor 名表：这条用例的前提没了"));
        String dropped = sampled.donorClass();
        map.remove(dropped);

        List<String> problems = ForgePatchMembers.coverageProblems(map);

        assertEquals(1, problems.size(), "少一行就只该报一行，多报说明判据在数别的东西: " + problems);
        assertTrue(problems.get(0).contains(dropped),
                "缺的那一行必须点名它是哪一份 donor，否则读日志的人不知道补哪个: " + problems);
        assertTrue(problems.get(0).contains(sampled.targetClass()),
                "同时要说清它补的是哪个原版类: " + problems);
    }

    @Test
    void theLookupTakesTheEntryNameFromTheMapNotFromTheLabel() {
        Map<String, String> map = Map.of("dev/unimute/patch/donor/BrainPatchDonor", "some/other/Brains.class");
        List<String> asked = new ArrayList<>();
        Function<String, byte[]> resource = entry -> {
            asked.add(entry);
            return new byte[] {1};
        };

        byte[] bytes = ForgePatchMembers.lookupFrom(map, resource).apply("dev/unimute/patch/donor/BrainPatchDonor");

        assertEquals(List.of("some/other/Brains.class"), asked,
                "取的是名表里写的条目名，不是「标签 + .class」——后者正是猜错时那句假缺口的来源");
        assertEquals(1, bytes.length, "字节要原样交出去");
    }

    @Test
    void anEntryMissingFromTheArchiveIsRefusedWithTheCodeNotSkipped() {
        // 名表说有条目、归档里没有：产品路径由 readResource 抛，这里用同样形态的函数证明判据在位。
        Function<String, byte[]> resource = entry -> {
            throw new IllegalStateException(StaticMemberPatch.CLIENT_RENDER_TYPE_PATCH_ABSENT
                    + ": 入口 jar 里没有 " + entry);
        };
        Map<String, String> map = Map.of("label", "missing/Entry.class");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> ForgePatchMembers.lookupFrom(map, resource).apply("label"));

        assertTrue(refused.getMessage().contains(StaticMemberPatch.CLIENT_RENDER_TYPE_PATCH_ABSENT),
                "缺条目必须是这一枚码，不许返回 null 让上游记成「来源没装配进来」: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("missing/Entry.class"),
                "理由里要有条目名，否则查不出漏的是哪一份: " + refused.getMessage());
    }

    @Test
    void aMalformedMapLineIsRefusedInsteadOfBeingDropped() {
        String broken = "dev/unimute/patch/donor/BrainPatchDonor\tonly\\two\\columns";

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> ForgePatchMembers.parseDonorMap(broken));

        assertTrue(refused.getMessage().contains(StaticMemberPatch.CLIENT_RENDER_TYPE_PATCH_ABSENT),
                "格式坏掉要带码拒，不许静默丢行——静默丢行会让「没覆盖」变成「本来不用补」: "
                        + refused.getMessage());
    }

    @Test
    void provenanceMissingARequiredKeyIsRefused() {
        Properties provenance = new Properties();
        provenance.setProperty("format", "unimute-patch-donors/1");
        provenance.setProperty("source.forge.jar.sha256", "fcf268af");
        provenance.setProperty("source.srg-intermediary.sha256", "a11f5271");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> ForgePatchMembers.validateProvenance(provenance));

        assertTrue(refused.getMessage().contains("generator.class.sha256"),
                "缺的必须是点出来的那一项: " + refused.getMessage());
    }

    @Test
    void completeProvenancePassesWithoutComplaint() {
        Properties provenance = new Properties();
        for (String key : ForgePatchMembers.REQUIRED_PROVENANCE_KEYS) {
            provenance.setProperty(key, "value-for-" + key);
        }
        // 判据补上「值也要对」之后（见 PatchProvenanceRefusalTest），夹具必须写本版真实的值，
        // 否则它验的是「拒绝面比登记面宽」这件不相干的事。来源两项仍用占位值：它们由清单自己的
        // sha 决定，运行期核不了（加载期手上没有那只 Forge jar）。
        provenance.setProperty("format", dev.unimute.preflight.host.ForgePatchDonorMain.FORMAT);
        provenance.setProperty(
                "generator.class.sha256", dev.unimute.preflight.host.ForgePatchDonorMain.generatorFingerprint());

        // 先判夹具不是空转：必需键清单若被清空，这条用例会以「什么都没核」的方式变绿。
        assertTrue(ForgePatchMembers.REQUIRED_PROVENANCE_KEYS.size() >= 3,
                "必需 provenance 键少得可疑（" + ForgePatchMembers.REQUIRED_PROVENANCE_KEYS + "）：夹具会把下面那条判成空转");
        assertDoesNotThrow(
                () -> ForgePatchMembers.validateProvenance(provenance),
                "照必需键逐条填好、值也取自本版的 provenance 被拒了——拒绝面比登记面宽");
    }
}
