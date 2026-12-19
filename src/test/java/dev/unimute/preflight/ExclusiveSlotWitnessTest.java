package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.testsupport.IrFixtures;
import dev.unimute.testsupport.ModJarBuilder;
import dev.unimute.testsupport.Pipeline;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 排他冲突的判据收窄之后，**见证必须能自己说话**：谁、在哪个 Mixin 类、声明位置是哪一格。
 *
 * <p>CREW 23 把「同方法即冲突」这一档删掉了——两家往同一个方法里注入是常态，按顺序依次应用即可。
 * 留下的唯一一种模组间拒绝是「无法顺序叠加」：两家都要求整段替换同一个方法体（{@code @Overwrite}），
 * 后一家会把前一家整段丢掉。这一档仍然归 {@code MIXIN_SLOT_EXCLUSIVE_CONFLICT}，但语义收窄成了
 * 「互斥且无法叠加」，所以见证也必须跟着换成能证明「无法叠加」的形态：并排贴两家的声明原文。
 */
class ExclusiveSlotWitnessTest {

    @Test
    void theWitnessNamesBothDeclarationsNotJustTheModIds(@TempDir Path directory) throws IOException {
        Path first = ModJarBuilder.minimalFabricMod(directory);
        Path second = ModJarBuilder.otherMod(directory);
        InjectionTargetRegistry registry =
                IrFixtures.registryContaining(IrFixtures.slot(IrFixtures.MINECRAFT, IrFixtures.TICK));

        LoadRefusal refusal = Pipeline.refusalOf(Pipeline.convertAndPreflight(List.of(first, second), registry));

        assertEquals(FailureKind.MOD_CONFLICT, refusal.kind());
        assertEquals("MIXIN_SLOT_EXCLUSIVE_CONFLICT", refusal.code());
        assertTrue(refusal.detail().contains("无法按顺序叠加"),
                "见证要说明为什么不能叠加（整段替换会把前一家丢掉）：" + refusal.detail());
        assertTrue(refusal.detail().contains("declaredBy="),
                "见证要并排贴两家的声明原文：" + refusal.detail());
        assertTrue(refusal.detail().contains("examplemod") && refusal.detail().contains("othermod"),
                "两家都要在声明原文里出现：" + refusal.detail());
        // 断言**只对声明段**：产品的解释句里会出现「@Inject/@Redirect 落在同一方法上是可以依次应用」这句
        // 反例说明，按整串找 @Inject 会命中那句解释而不是声明原文（旧口径与解释句长得一样，正是要区分的两件事）。
        String declaration = refusal.detail().contains("声明原文")
                ? refusal.detail().substring(refusal.detail().indexOf("声明原文"))
                : refusal.detail();
        assertFalse(declaration.contains("@Inject"),
                "这一档只该在「整段替换」上出现；声明段里出现可叠加的注入就是旧口径：" + refusal.detail());

        Attribution.ConflictWitness witness = (Attribution.ConflictWitness) refusal.attribution();
        assertEquals(List.of("examplemod", "othermod"), witness.minimalConflictSet(),
                "最小冲突集仍然是两家，且按 id 升序（同一输入两次运行逐字相同）");
    }
}
