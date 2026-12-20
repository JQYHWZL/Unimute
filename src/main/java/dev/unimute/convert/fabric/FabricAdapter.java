package dev.unimute.convert.fabric;

import dev.unimute.convert.FabricConverter;
import dev.unimute.convert.LoaderClaims;
import dev.unimute.convert.SourceJar;
import dev.unimute.convert.TargetProjection;
import dev.unimute.convert.adapter.AdapterOutcome;
import dev.unimute.convert.adapter.ModFormatAdapter;
import dev.unimute.failure.Refusals;
import dev.unimute.host.EntrypointArgumentProvider;
import dev.unimute.host.ForgeEntrypointArguments;
import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Fabric（{@code fabric.mod.json}）格式的适配器单元：主适配线之一。
 *
 * <p>它只依赖公共路径（{@code convert/} 的中间表示与共享工具、{@code preflight/host} 的版本档案），
 * 不依赖另外两个单元的任何一个类。
 *
 * <p>本单元由 {@code dev.unimute.convert.adapter.AdapterRegistry#DECLARED} 的一行登记，此外没有第二处。
 */
public final class FabricAdapter implements ModFormatAdapter {

    /** 只有本单元会产出的拒绝码（取值方式：按 {@code Refusals.} 引用面去重）。 */
    private static final Set<String> CODES = Set.of(
            Refusals.ACCESS_WIDENER_INVALID,
            Refusals.ENTRYPOINT_CLASS_ABSENT,
            Refusals.ENTRYPOINT_METHOD_REFERENCE_UNSUPPORTED,
            Refusals.MOD_METADATA_INVALID,
            Refusals.MOD_METADATA_MISSING_FIELD,
            Refusals.MOD_METADATA_ROOT_NOT_OBJECT);

    private final FabricConverter converter;

    /** 注册表按这个签名反射构造（见 {@link dev.unimute.convert.adapter.AdapterRegistry}）。 */
    public FabricAdapter(MappingProfile profile, TargetProjection targetProjection) {
        this.converter = new FabricConverter(profile, targetProjection);
    }

    @Override
    public LoaderClaims.Format format() {
        return LoaderClaims.Format.FABRIC;
    }

    @Override
    public String descriptorEntry() {
        return LoaderClaims.FABRIC_DESCRIPTOR;
    }

    @Override
    public List<AdapterOutcome> convert(SourceJar jar) throws IOException {
        return normalize(List.of(converter.convert(jar)));
    }

    /** {@code META-INF/jars/} 里每个带 {@code fabric.mod.json} 的内嵌 jar 是独立的模组载荷。 */
    @Override
    public List<AdapterOutcome> convertWithNested(SourceJar jar) throws IOException {
        return normalize(converter.convertAll(jar));
    }

    private static List<AdapterOutcome> normalize(List<FabricConverter.Outcome> outcomes) {
        List<AdapterOutcome> normalized = new ArrayList<>();
        for (FabricConverter.Outcome outcome : outcomes) {
            if (outcome instanceof FabricConverter.Outcome.Converted converted) {
                normalized.add(new AdapterOutcome.Converted(
                        converted.ir(),
                        converted.gaps(),
                        converted.observations(),
                        converted.source(),
                        converted.surface()));
            } else if (outcome instanceof FabricConverter.Outcome.Refused refused) {
                normalized.add(new AdapterOutcome.Refused(refused.refusal()));
            } else {
                throw new IllegalStateException(
                        "Fabric 转换器返回了未登记的结果类型: " + outcome.getClass().getName());
            }
        }
        return List.copyOf(normalized);
    }

    /**
     * 入口点实参能力：<b>今天借的是 Forge 垫片那张表</b>（与本次改动前装配层的口径逐字一致）。
     *
     * <p>Fabric 的 {@code main}/{@code client} 入口在语料里都是无参构造，所以这张表在 Fabric 制品上
     * 实际不被问到；借表这件事是既有事实，不是本单元想要的形态——它已记进耦合清单，
     * 要改成 Fabric 自己的表就得先给出一份「Fabric 侧到底提供哪些类型」的真实依据。
     */
    @Override
    public EntrypointArgumentProvider entrypointArguments() {
        return ForgeEntrypointArguments.declared();
    }

    @Override
    public Set<String> declaredCodes() {
        return CODES;
    }
}
