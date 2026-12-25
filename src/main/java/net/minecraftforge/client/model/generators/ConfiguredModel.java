package net.minecraftforge.client.model.generators;

import java.util.Objects;

/**
 * 一个「已配置的模型」（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.model.generators.ConfiguredModel}）。
 *
 * <p>模组用它拼方块状态：{@code ConfiguredModel.builder().modelFile(f).rotationY(90).build()}。
 * 上游的 {@code builder()} 返回一个 {@code Builder}，{@code build()} 返回 {@code ConfiguredModel[]}。
 *
 * <p><b>实现范围</b>：{@code modelFile}/{@code rotationX}/{@code rotationY}/{@code uvLock}/{@code build}
 * 六个成员——它们只记录参数并产出一个数组，**不写文件、不碰资源**（我们没有数据生成器的输出端）。
 * 未实现的上游成员（{@code rotationX} 之外的 weight 那一套等）不声明，调用即 {@code NoSuchMethodError}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ConfiguredModel {

    public final ModelFile model;
    public final int rotationX;
    public final int rotationY;
    public final boolean uvLock;

    public ConfiguredModel(ModelFile model, int rotationX, int rotationY, boolean uvLock) {
        this.model = model;
        this.rotationX = rotationX;
        this.rotationY = rotationY;
        this.uvLock = uvLock;
    }

    /**
     * 绕 Y 轴四个朝向（0/90/180/270）各来一个模型，权重取上游 {@code DEFAULT_WEIGHT = 1}。
     *
     * <p>上游三参版本是四参 {@code allYRotations(model, rotationX, uvLock, 1)} 的转发（字节码
     * {@code iconst_1} + {@code invokestatic}）；我们没有 {@code weight} 字段（零引用成员），
     * 所以直接按四个朝向造出来——产出的四个模型与上游逐字段相同：同一个 {@code model}、
     * 同一个 {@code rotationX}、{@code rotationY} 依次 0/90/180/270、同一个 {@code uvLock}。
     */
    public static ConfiguredModel[] allYRotations(ModelFile model, int rotationX, boolean uvLock) {
        Objects.requireNonNull(model, "model");
        return new ConfiguredModel[] {
            new ConfiguredModel(model, rotationX, 0, uvLock),
            new ConfiguredModel(model, rotationX, 90, uvLock),
            new ConfiguredModel(model, rotationX, 180, uvLock),
            new ConfiguredModel(model, rotationX, 270, uvLock)
        };
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * 上游的另一个入口：{@code ConfiguredModel.builder(MultiPartBlockStateBuilder)}。
     *
     * <p>多段方块状态里，这些模型要落到 {@code part()} 开出的那一段上——所以这个建造器记着宿主，
     * {@link Builder#addModel()} 才有地方可挂。{@code builder()} 那个无参入口仍然造独立模型
     * （{@code build()} 交数组），两者不互相顶替。
     *
     * <p><b>可见性是包私有，照上游</b>（{@code javap -p} 原文是 {@code static …builder(MultiPartBlockStateBuilder)}，
     * 没有 {@code public}）。此前我们写成 {@code public static}，那会让模组写出**上游编译不过**的代码：
     * 在我们这儿能过、换回真 Forge 就红——**我们比上游宽松同样是缺陷**（2026-12-18 按
     * {@code reports/upstream-static-audit.md} 第二条改回）。
     */
    static Builder builder(MultiPartBlockStateBuilder multipart) {
        return new Builder(Objects.requireNonNull(multipart, "multipart"));
    }

    /** 上游的链式建造器：每个方法都返回自己，{@code build()} 产出一个元素的数组。 */
    public static class Builder {

        /** 多段方块状态的宿主：非空时 {@link #addModel()} 才有落点。 */
        private final MultiPartBlockStateBuilder multipart;

        private ModelFile modelFile;
        private int rotationX;
        private int rotationY;
        private boolean uvLock;
        private ConfiguredModel lastBuilt;

        /** 独立模型的建造器（{@code ConfiguredModel.builder()} 那条路）。 */
        Builder() {
            this.multipart = null;
        }

        Builder(MultiPartBlockStateBuilder multipart) {
            this.multipart = multipart;
        }

        public Builder modelFile(ModelFile modelFile) {
            this.modelFile = Objects.requireNonNull(modelFile, "modelFile");
            return this;
        }

        public Builder rotationX(int rotationX) {
            this.rotationX = rotationX;
            return this;
        }

        public Builder rotationY(int rotationY) {
            this.rotationY = rotationY;
            return this;
        }

        public Builder uvLock(boolean uvLock) {
            this.uvLock = uvLock;
            return this;
        }

        /**
         * 上游 {@code ConfiguredModel.Builder#addModel()}：把当前配好的模型挂到 {@code part()} 开出的那一段上。
         *
         * <p>返回类型在模组字节码里是擦除后的 {@code Object}（{@code addModel()Ljava/lang/Object;}），
         * 紧接着一条 {@code checkcast PartBuilder}——所以这里交回去的**必须**是那一段本身，
         * 交一个别的东西会在模组侧抛 {@code ClassCastException}。
         */
        public Object addModel() {
            if (multipart == null) {
                throw new IllegalStateException(
                        "ConfiguredModel.Builder.addModel()：这个建造器不是 MultiPartBlockStateBuilder.part() 开的，"
                                + "没有可落定的那一段（独立模型请用 build()）");
            }
            ConfiguredModel built = single();
            this.lastBuilt = built;
            return multipart.attachModel(built);
        }

        /**
         * 上游 {@code buildLast()}：回看刚由 {@link #addModel()} 落定的那一个模型。
         *
         * @throws IllegalStateException 还没落定过——返回 null 会让调用方在下一句才炸，且看不出是哪一步
         */
        public ConfiguredModel buildLast() {
            if (lastBuilt == null) {
                throw new IllegalStateException("ConfiguredModel.Builder.buildLast()：之前没有 addModel()，没有可回看的模型");
            }
            return lastBuilt;
        }

        /** 当前参数的单一模型；没有模型文件就抛（与 {@link #build()} 同一条判据）。 */
        private ConfiguredModel single() {
            if (modelFile == null) {
                throw new IllegalStateException("ConfiguredModel.Builder 没有 modelFile 就落定："
                        + "产出一个没有模型的方块状态，会让方块渲染成空气");
            }
            return new ConfiguredModel(modelFile, rotationX, rotationY, uvLock);
        }

        /** 没有模型文件就抛：产出一个「没有模型」的配置等于让方块渲染成空气，而日志上什么都没有。 */
        public ConfiguredModel[] build() {
            if (modelFile == null) {
                throw new IllegalStateException("ConfiguredModel.builder() 没有 modelFile 就 build()："
                        + "产出一个没有模型的方块状态，会让方块渲染成空气");
            }
            return new ConfiguredModel[] {single()};
        }

        /**
         * 上游 {@code ConfiguredModel.Builder#nextModel()}：落定当前模型并交回一个「带累积模型的新建造器」
         * （字节码 {@code new Builder(this.callback, Arrays.asList(this.build()))}）。
         *
         * <p>上游这一支依赖 {@code callback}/{@code models} 两个字段与一个 {@code (Function, List)} 构造器；
         * 我们的建造器是「记录参数 + 单模型数组」的简化形态，没有 callback 与累积模型。返回一个语义不同、
         * 却长得一样的建造器，会让下游模组以为模型已累积、实际丢失——所以带码抛，而不是造一个假建造器。
         */
        public Builder nextModel() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 ConfiguredModel.Builder#nextModel：上游依赖 callback 与累积模型字段，本垫片的建造器是单模型形态，交回同形建造器会让累积模型静默丢失");
        }
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code allRotations(Lnet/minecraftforge/client/model/generators/ModelFile;Z)[Lnet/minecraftforge/client/model/generators/ConfiguredModel;}；未实现，调用即抛。 */
    public static net.minecraftforge.client.model.generators.ConfiguredModel[] allRotations(net.minecraftforge.client.model.generators.ModelFile a0, boolean a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.model.generators.ConfiguredModel member=allRotations capability=stub");
    }

    /** 上游成员 {@code allRotations(Lnet/minecraftforge/client/model/generators/ModelFile;ZI)[Lnet/minecraftforge/client/model/generators/ConfiguredModel;}；未实现，调用即抛。 */
    public static net.minecraftforge.client.model.generators.ConfiguredModel[] allRotations(net.minecraftforge.client.model.generators.ModelFile a0, boolean a1, int a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.model.generators.ConfiguredModel member=allRotations capability=stub");
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public static final int DEFAULT_WEIGHT = 1;
    public int weight;
    public ConfiguredModel(net.minecraftforge.client.model.generators.ModelFile a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.generators.ConfiguredModel#<init>(Lnet/minecraftforge/client/model/generators/ModelFile;)V");
    }
    public ConfiguredModel(net.minecraftforge.client.model.generators.ModelFile a0, int a1, int a2, boolean a3, int a4) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.generators.ConfiguredModel#<init>(Lnet/minecraftforge/client/model/generators/ModelFile;IIZI)V");
    }
    // endregion generated by tools/shim-gen
}
