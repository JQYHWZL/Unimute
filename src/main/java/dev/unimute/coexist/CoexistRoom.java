package dev.unimute.coexist;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 共存房间：<b>一件制品的一间房</b>，里面放着它的多个加载器变体。
 *
 * <p>不是「每个加载器各一间房」：同一间房只有一个 {@link RoomClassLoader}（共享 API 索引）与每个变体
 * 一个 {@link VariantClassLoader}；变体之间经共享 API 索引互通；所有变体拿到同一个 {@link RoomInput}；
 * 所有变体的输出进同一张表，由 {@link OutputGate} 这同一个闸门审。
 *
 * <p><b>默认关闭</b>：{@link #open} 在 {@link CoexistMode#enabled()} 为假时直接拒绝，
 * 默认行为仍是「由用户选择一种加载器」。
 */
public final class CoexistRoom {

    private final String artifact;

    private final CoexistMode mode;

    private final RoomInput input;

    private final List<CoexistVariant> variants;

    private final RoomClassLoader roomLoader;

    private final Map<String, VariantClassLoader> variantLoaders;

    private final List<OutputClaim> outputs;

    private final CoexistAlert alert;

    private CoexistRoom(
            String artifact,
            CoexistMode mode,
            RoomInput input,
            List<CoexistVariant> variants,
            RoomClassLoader roomLoader,
            Map<String, VariantClassLoader> variantLoaders,
            List<OutputClaim> outputs,
            CoexistAlert alert) {
        this.artifact = artifact;
        this.mode = mode;
        this.input = input;
        this.variants = variants;
        this.roomLoader = roomLoader;
        this.variantLoaders = variantLoaders;
        this.outputs = outputs;
        this.alert = alert;
    }

    /**
     * 为一间房建起同一批类加载器与同一份输入。
     *
     * @param artifact 制品文件名（房间里所有变体都必须是这件制品）
     * @param mode     显式开关；未开启时拒绝
     * @param input    所有变体共享的同一份输入（同一批制品 / 同一份声明数据）
     * @param variants 这件制品的多个加载器变体
     * @param alert    冲突时弹窗的接缝（宿主/界面在启动早期装好）
     */
    public static CoexistRoom open(
            String artifact,
            CoexistMode mode,
            RoomInput input,
            List<CoexistVariant> variants,
            CoexistAlert alert) {
        String roomArtifact = CoexistKeys.requireText(artifact, "room.artifact");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(variants, "variants");
        Objects.requireNonNull(alert, "alert");
        if (!mode.enabled()) {
            throw new IllegalStateException("共存模式是实验功能且默认关闭：需显式设置 " + CoexistMode.ENV
                    + "=1 或传入 " + CoexistMode.FLAG + "；默认仍由用户选择一种加载器");
        }
        if (variants.isEmpty()) {
            throw new IllegalArgumentException("房间 " + roomArtifact + " 至少需要一个加载器变体");
        }
        Map<String, CoexistVariant> byId = new LinkedHashMap<>();
        List<OutputClaim> allOutputs = new ArrayList<>();
        for (CoexistVariant variant : variants) {
            if (byId.put(variant.variantId(), variant) != null) {
                throw new IllegalArgumentException("房间 " + roomArtifact + " 里变体标识重复："
                        + variant.variantId());
            }
            if (!roomArtifact.equals(variant.artifact())) {
                throw new IllegalArgumentException("变体 " + variant.variantId() + " 属于制品 "
                        + variant.artifact() + "，不属于本房间的 " + roomArtifact);
            }
            for (OutputClaim claim : variant.outputs()) {
                if (!variant.variantId().equals(claim.variant())) {
                    throw new IllegalArgumentException("变体 " + variant.variantId()
                            + " 的输出带着别的变体名：" + claim.variant());
                }
                allOutputs.add(claim);
            }
        }
        ClassLoader parent = Optional.ofNullable(Thread.currentThread().getContextClassLoader())
                .orElse(CoexistRoom.class.getClassLoader());
        RoomClassLoader roomLoader = new RoomClassLoader(parent, variants);
        Map<String, VariantClassLoader> loaders = new LinkedHashMap<>();
        for (CoexistVariant variant : variants) {
            loaders.put(variant.variantId(), new VariantClassLoader(roomLoader, variant));
        }
        return new CoexistRoom(
                roomArtifact,
                mode,
                input,
                List.copyOf(variants),
                roomLoader,
                Collections.unmodifiableMap(loaders),
                List.copyOf(allOutputs),
                alert);
    }

    /** 未显式给出弹窗接缝时：用全局装好的 {@link CoexistAlert}，没有就退回无界面接缝。 */
    public static CoexistRoom open(
            String artifact, CoexistMode mode, RoomInput input, List<CoexistVariant> variants) {
        return open(artifact, mode, input, variants,
                CoexistAlert.installed().orElse(CoexistAlert.noDisplay()));
    }

    public String artifact() {
        return artifact;
    }

    public CoexistMode mode() {
        return mode;
    }

    /** 所有变体收到的同一份输入（同一个实例）。 */
    public RoomInput sharedInput() {
        return input;
    }

    public List<CoexistVariant> variants() {
        return variants;
    }

    /** 全房间唯一的共享类加载器。 */
    public RoomClassLoader roomLoader() {
        return roomLoader;
    }

    public Map<String, VariantClassLoader> variantLoaders() {
        return variantLoaders;
    }

    public VariantClassLoader loaderFor(String variantId) {
        VariantClassLoader loader = variantLoaders.get(variantId);
        if (loader == null) {
            throw new IllegalArgumentException("房间 " + artifact + " 里没有这个变体：" + variantId);
        }
        return loader;
    }

    /** 某个 API 类由哪个变体提供（经共享索引可见）。 */
    public Optional<String> apiProvider(String internalName) {
        return roomLoader.providerOf(internalName);
    }

    /** 审一遍房间的全部输出，不抛异常（供无头判定与测试）。 */
    public OutputGate.Result evaluateOutputs() {
        return OutputGate.apply(outputs);
    }

    /**
     * 审一遍房间的全部输出；有冲突立即弹窗并抛出（停止游戏），否则返回应用表。
     *
     * <p>冲突分支**不替玩家挑一个**：{@code CoexistConflictException} 带着结构化错误行
     * （码 + 双方 + 冲突键 + 最小见证）。
     */
    public OutputGate.Result.Applied applyOutputsOrStop() {
        OutputGate.Result result = evaluateOutputs();
        if (result instanceof OutputGate.Result.Stopped stopped) {
            CoexistStop stop = stopped.stops().get(0);
            alert.show(stop.line());
            throw new CoexistConflictException(stop);
        }
        return (OutputGate.Result.Applied) result;
    }
}
