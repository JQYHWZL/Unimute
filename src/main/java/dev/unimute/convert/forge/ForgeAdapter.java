package dev.unimute.convert.forge;

import dev.unimute.convert.LoaderClaims;
import dev.unimute.convert.NeoForgeIdentityReferences;
import dev.unimute.convert.ForgeLineGap;
import dev.unimute.convert.SourceJar;
import dev.unimute.convert.TargetProjection;
import dev.unimute.convert.adapter.AdapterOutcome;
import dev.unimute.convert.adapter.ModFormatAdapter;
import dev.unimute.depend.ForgeModsToml;
import dev.unimute.failure.Refusals;
import dev.unimute.host.EntrypointArgumentProvider;
import dev.unimute.host.ForgeEntrypointArguments;
import dev.unimute.preflight.host.MappingProfile;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Forge（{@code META-INF/mods.toml}）格式的适配器单元：入口、能力声明、拒绝码都在这里。
 *
 * <p>它把 {@link ForgeConverter} 的多模组结果折成装配层认得的 {@link AdapterOutcome}，并补上只有 Forge 线
 * 才产出的证据行（身份分不清那条）。公共路径不 import 本包的任何类型，所以「把本包整体摘掉」之后
 * 装配层仍然编译（见 {@code scripts/adapter-removal.sh} 与 CI 的 {@code adapters-removable} 作业）。
 *
 * <p>本单元由 {@code dev.unimute.convert.adapter.AdapterRegistry#DECLARED} 的一行登记，此外没有第二处。
 */
public final class ForgeAdapter implements ModFormatAdapter {

    /**
     * 只有本单元会产出的拒绝码：摘掉本单元，这些码在整棵源码里就没有产出点了。
     *
     * <p>取值方式是可复核的：{@code grep -oh 'Refusals\.[A-Z_]*' src/main/java/dev/unimute/convert/forge/*.java
     * | sort -u}，再减去在别的文件里也有产出点的码。改动这份清单必须同时改产出点，反之亦然。
     */
    private static final Set<String> CODES = Set.of(
            Refusals.FORGE_MOD_METADATA_INVALID,
            Refusals.FORGE_MOD_METADATA_MISSING_FIELD,
            Refusals.FORGE_MOD_VERSION_PLACEHOLDER_UNRESOLVED,
            Refusals.FORGE_MOD_VERSION_PLACEHOLDER_UNSUPPORTED,
            Refusals.FORGE_MOD_CLASS_UNREADABLE,
            Refusals.FORGE_MANIFEST_MALFORMED,
            Refusals.FORGE_MANIFEST_MIXIN_CONFIGS_INVALID,
            Refusals.FORGE_ENTRYPOINT_AMBIGUOUS,
            Refusals.FORGE_ENTRYPOINT_MOD_ID_MISMATCH,
            Refusals.FORGE_ENTRYPOINT_CONSTRUCTOR_NOT_UNIQUE,
            Refusals.NOT_A_FORGE_MOD_ARTIFACT);

    private final ForgeConverter converter;

    /** 注册表按这个签名反射构造（见 {@link dev.unimute.convert.adapter.AdapterRegistry}）。 */
    public ForgeAdapter(MappingProfile profile, TargetProjection targetProjection) {
        this.converter = new ForgeConverter(profile, targetProjection);
    }

    @Override
    public LoaderClaims.Format format() {
        return LoaderClaims.Format.FORGE;
    }

    @Override
    public String descriptorEntry() {
        return ForgeModsToml.PATH;
    }

    @Override
    public List<AdapterOutcome> convert(SourceJar jar) throws IOException {
        ForgeConverter.Outcome outcome = converter.convert(jar);
        if (outcome instanceof ForgeConverter.Outcome.Converted converted) {
            List<AdapterOutcome.Converted> normalized = new ArrayList<>();
            for (UmIr.Mod ir : converted.irs()) {
                normalized.add(new AdapterOutcome.Converted(
                        ir,
                        converted.gaps(),
                        converted.observations(),
                        converted.source(),
                        converted.surfaceFor(ir)));
            }
            // 多模组制品（`mods.toml` 多段 `[[mods]]`）按 modId 排序，与「一个模组一份结果」的确定性一致。
            normalized.sort(java.util.Comparator.comparing(entry -> entry.ir().mod().id()));
            return List.copyOf(normalized);
        }
        if (outcome instanceof ForgeConverter.Outcome.Refused refused) {
            // 拒绝期的那份部分 IR（`auditIr`）留在单元内：装配层从没有读过它，带出去只会变成第二条通道。
            return List.of(new AdapterOutcome.Refused(refused.refusal()));
        }
        throw new IllegalStateException("Forge 转换器返回了未登记的结果类型: " + outcome.getClass().getName());
    }

    /**
     * Forge 线的入口点实参能力：{@code FMLJavaModLoadingContext} / {@code IEventBus} / {@code ModContainer}
     * 由我们自己的垫片提供。判据面只带声明、不带类加载器（构造对象要等加载器就绪）。
     */
    @Override
    public EntrypointArgumentProvider entrypointArguments() {
        return ForgeEntrypointArguments.declared();
    }

    @Override
    public Set<String> declaredCodes() {
        return CODES;
    }

    /**
     * 1.20.1 的 Forge 与 NeoForge 共用 {@code mods.toml}，身份只能靠编号信号判：制品真的引用了
     * {@code net/neoforged/**} 时记一条债（按引用计，不说「确实会问」）。产出点在本单元内。
     */
    @Override
    public List<String> evidenceNotes(SourceJar jar, LoaderClaims.Chosen chosen, String origin)
            throws IOException {
        java.util.Optional<String> line =
                ForgeLineGap.lineFor(chosen, NeoForgeIdentityReferences.scan(jar), origin);
        return line.map(List::of).orElse(List.of());
    }
}
