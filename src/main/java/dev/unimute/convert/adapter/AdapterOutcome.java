package dev.unimute.convert.adapter;

import dev.unimute.convert.GapLedger;
import dev.unimute.failure.CapabilityGap;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import java.util.List;

/**
 * 一次格式适配的**归一结果**：公共路径只认这一对形态，不认任何具体格式的转换器类型。
 *
 * <p>为什么要有这一层：三种格式各自有一套 {@code Outcome} 密封接口（{@code FabricConverter.Outcome}、
 * {@code NeoForgeConverter.Outcome}、{@code ForgeConverter.Outcome}），装配层为了读它们写了三段
 * {@code instanceof} 链，于是「加一种格式」等于改装配层的分派，「删一种格式」等于改装配层的编译单元。
 * 适配器在单元内部把自家结果折成这一对形态，装配层只认两种结局：{@link Converted} 或 {@link Refused}。
 *
 * <p>粒度是**模组**不是制品：一个制品可以声明多个模组（Forge 的 {@code [[mods]]} 多段、Fabric 的
 * {@code META-INF/jars/} 多模块），每个模组一份 {@link Converted}。折成「一个制品一份」会把其余 modId
 * 在装载集里抹掉，依赖它们的人被判「没装」。
 *
 * <p>拒绝不许折成空值：那是把「这一层被拒绝」静默成「这条不是模组」，装配层会以为少的是随包库
 * （判据见 {@link dev.unimute.convert.NestedModules}）。
 */
public sealed interface AdapterOutcome {

    /**
     * 一个模组转换成功。
     *
     * @param ir          中间表示
     * @param gaps        能力缺口记录表（债，不是通过）
     * @param observations 制品没声明的观测项（不进缺口桶）
     * @param source      {@code FRESH} 表示这次真的转换了，{@code CACHE} 表示复用缓存
     * @param surface     逐段对账的分母；没有它就无法回答「哪一段没被核对」
     */
    record Converted(
            UmIr.Mod ir,
            List<CapabilityGap> gaps,
            List<UmIr.UnmappedDeclaration> observations,
            String source,
            GapLedger.DeclarationSurface surface) implements AdapterOutcome {

        public Converted {
            source = source == null || source.isBlank() ? "FRESH" : source;
            gaps = List.copyOf(gaps);
            observations = List.copyOf(observations == null ? List.of() : observations);
        }

        /** 逐段对账：原件条数 vs 承载 + 缺口 + 留痕，差一条就抛（判据见 {@link GapLedger#reconcile}）。 */
        public GapLedger.Reconciliation reconciliation() {
            return GapLedger.reconcile(ir, gaps, surface);
        }

        /** 这个模组的对账分母。 */
        public GapLedger.DeclarationSurface declarationSurface() {
            return surface;
        }
    }

    /** 转换被拒绝：带码、带证据、带归因。 */
    record Refused(LoadRefusal refusal) implements AdapterOutcome {

        public Refused {
            if (refusal == null) {
                throw new IllegalArgumentException("适配器拒绝必须携带拒绝记录，禁止折成空值");
            }
        }
    }
}
