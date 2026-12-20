package dev.unimute.convert.neoforge;

import dev.unimute.convert.ForgeLineGap;
import dev.unimute.convert.LoaderClaims;
import dev.unimute.convert.NeoForgeConverter;
import dev.unimute.convert.NeoForgeIdentityReferences;
import dev.unimute.convert.SourceJar;
import dev.unimute.convert.TargetProjection;
import dev.unimute.convert.adapter.AdapterOutcome;
import dev.unimute.convert.adapter.ModFormatAdapter;
import dev.unimute.depend.NeoForgeModsToml;
import dev.unimute.failure.Refusals;
import dev.unimute.host.EntrypointArgumentProvider;
import dev.unimute.host.NeoForgeEntrypointArguments;
import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * NeoForge（{@code META-INF/neoforge.mods.toml}）格式的适配器单元。
 *
 * <p>与 Forge 单元并列，是两条**主适配线**之一：它只依赖公共路径（{@code convert/} 下的中间表示与
 * 共享工具、{@code depend/} 的元数据模型），不依赖 Forge 单元的任何实现类——CI 的
 * {@code adapters-removable} 作业各跑一次「摘 Forge」「摘 NeoForge」，用来证明这两条线互不依赖。
 *
 * <p>本单元由 {@code dev.unimute.convert.adapter.AdapterRegistry#DECLARED} 的一行登记，此外没有第二处。
 */
public final class NeoForgeAdapter implements ModFormatAdapter {

    /** 只有本单元会产出的拒绝码（取值方式与 Forge 单元一致：按 {@code Refusals.} 引用面去重）。 */
    private static final Set<String> CODES = Set.of(
            Refusals.NEOFORGE_MOD_METADATA_INVALID,
            Refusals.NEOFORGE_MOD_METADATA_MISSING_FIELD,
            Refusals.NEOFORGE_MOD_VERSION_PLACEHOLDER_UNRESOLVED,
            Refusals.NEOFORGE_MOD_VERSION_PLACEHOLDER_UNSUPPORTED,
            Refusals.NEOFORGE_MANIFEST_INVALID,
            Refusals.NEOFORGE_ENTRYPOINT_AMBIGUOUS,
            Refusals.NEOFORGE_ENTRYPOINT_MOD_ID_MISMATCH,
            Refusals.NEOFORGE_ENTRYPOINT_CONSTRUCTOR_NOT_UNIQUE,
            Refusals.NOT_A_NEOFORGE_MOD_ARTIFACT);

    private final MappingProfile profile;
    private final TargetProjection targetProjection;

    /** 注册表按这个签名反射构造（见 {@link dev.unimute.convert.adapter.AdapterRegistry}）。 */
    public NeoForgeAdapter(MappingProfile profile, TargetProjection targetProjection) {
        this.profile = profile;
        this.targetProjection = targetProjection;
    }

    /**
     * 按制品里**实际有的那一份元数据**选转换器：{@code neoforge.mods.toml}（1.20.2+）优先，
     * 否则读 {@code META-INF/mods.toml}（1.20.1 的 NeoForge 47.x 沿用 Forge 的条目名）。
     *
     * <p>这个选择属于单元内部：公共路径只问「按 neoforge 转」，不问用哪个文件。
     * 走到这里而两份都没有时，转换器会按「缺少元数据」给出带码拒绝——那是制品的问题，不是我们的。
     */
    private NeoForgeConverter converterFor(SourceJar jar) {
        if (jar.has(NeoForgeModsToml.PATH)) {
            return new NeoForgeConverter(profile, targetProjection);
        }
        return NeoForgeConverter.legacyDescriptor(profile, targetProjection);
    }

    @Override
    public LoaderClaims.Format format() {
        return LoaderClaims.Format.NEOFORGE;
    }

    @Override
    public String descriptorEntry() {
        return NeoForgeModsToml.PATH;
    }

    @Override
    public List<AdapterOutcome> convert(SourceJar jar) throws IOException {
        return normalize(List.of(converterFor(jar).convert(jar)));
    }

    /** {@code META-INF/jarjar/} 里每个带 {@code neoforge.mods.toml} 的内嵌 jar 是独立的模组载荷。 */
    @Override
    public List<AdapterOutcome> convertWithNested(SourceJar jar) throws IOException {
        return normalize(converterFor(jar).convertAll(jar));
    }

    private static List<AdapterOutcome> normalize(List<NeoForgeConverter.Outcome> outcomes) {
        List<AdapterOutcome> normalized = new ArrayList<>();
        for (NeoForgeConverter.Outcome outcome : outcomes) {
            if (outcome instanceof NeoForgeConverter.Outcome.Converted converted) {
                normalized.add(new AdapterOutcome.Converted(
                        converted.ir(),
                        converted.gaps(),
                        converted.observations(),
                        converted.source(),
                        converted.surface()));
            } else if (outcome instanceof NeoForgeConverter.Outcome.Refused refused) {
                normalized.add(new AdapterOutcome.Refused(refused.refusal()));
            } else {
                throw new IllegalStateException(
                        "NeoForge 转换器返回了未登记的结果类型: " + outcome.getClass().getName());
            }
        }
        return List.copyOf(normalized);
    }

    /** NeoForge 线的入口点实参能力：由我们自己的垫片提供同一批类型名，判据面只带声明。 */
    @Override
    public EntrypointArgumentProvider entrypointArguments() {
        return NeoForgeEntrypointArguments.declared();
    }

    @Override
    public Set<String> declaredCodes() {
        return CODES;
    }

    /**
     * 本单元同样在 Forge 线上产身份证据行：1.20.1 的 NeoForge 制品也有「Forge / NeoForge 分不清」的形态，
     * 判据是同一个 {@link ForgeLineGap}（公共路径），产出点按制品线落在各自单元里。
     */
    @Override
    public List<String> evidenceNotes(SourceJar jar, LoaderClaims.Chosen chosen, String origin)
            throws IOException {
        java.util.Optional<String> line =
                ForgeLineGap.lineFor(chosen, NeoForgeIdentityReferences.scan(jar), origin);
        return line.map(List::of).orElse(List.of());
    }
}
