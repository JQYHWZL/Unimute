package net.minecraftforge.client.model.generators;

import dev.unimute.failure.HostCodes;
import java.util.Objects;
import java.util.function.Function;

/**
 * 方块状态生成器骨架（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.model.generators.VariantBlockStateBuilder}）。
 *
 * <p>模组写 {@code getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()...)},
 * 两个重载都返回自己，便于继续链式调用。
 *
 * <p><b>我们必须说清的一件事</b>：这两个方法收下的函数**不会被调用**——我们没有数据生成的输出端，
 * 也没有把状态写进 jar 的那一步。这不是「跑过了但没效果」的模糊状态：第一次收到函数时打一行
 * {@code GAP BLOCKSTATE_GENERATION_UNSUPPORTED}，把「我们没做这件事」写进日志与台账的同一条线上。
 * 返回自己（而不是抛）是为了让模组的数据生成代码能继续执行完——那部分错误该由它自己的日志去说。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class VariantBlockStateBuilder implements IGeneratedBlockState {

    /** 上游这个构造器是包私有（只由同包的 BlockStateProvider 造）。 */
    VariantBlockStateBuilder() {
    }

    /** 能力缺口码：方块状态生成这一族我们还没承载。 */

    private static boolean generationReported;

    private int declaredStates;

    /** 所有状态用同一个函数生成。 */
    public VariantBlockStateBuilder forAllStates(Function<Object, ConfiguredModel[]> stateFunction) {
        Objects.requireNonNull(stateFunction, "stateFunction");
        declaredStates++;
        reportGenerationGap();
        return this;
    }

    /**
     * 除某几个属性外，其余状态用同一个函数生成。
     *
     * <p>可变参数的类型必须是 {@code Property<?>...}（上游描述符 {@code [Lnet/minecraft/class_2769;}）。
     * 之前写成 {@code Object...} 擦除成 {@code Object[]}，模组按 {@code (Function;[Lclass_2769;)V}
     * 调用就是 {@code NoSuchMethodError}——看起来像「我们没实现」，实际是我们签名写错了。
     */
    public VariantBlockStateBuilder forAllStatesExcept(
            Function<Object, ConfiguredModel[]> stateFunction, net.minecraft.class_2769<?>... ignoredProperties) {
        Objects.requireNonNull(stateFunction, "stateFunction");
        Objects.requireNonNull(ignoredProperties, "ignoredProperties");
        declaredStates++;
        reportGenerationGap();
        return this;
    }

    /**
     * 上游的逐状态构建入口：{@code partialState()} 交出一份「只描述了一部分属性」的状态描述。
     *
     * <p>上游返回值上还有 {@code with(...)}/{@code modelForAllStates(...)} 那一族，它们在本仓**零引用**
     * （这一批只做 refs>0 的成员），所以 {@link PartialBlockstate} 目前只有类型身份：拿到它再往下链
     * 得到的是 {@code NoSuchMethodError}，不是假值。方块状态生成本身仍未承载（{@link #HostCodes.BLOCKSTATE_GENERATION_UNSUPPORTED}）。
     */
    public PartialBlockstate partialState() {
        reportGenerationGap();
        return new PartialBlockstate(this);
    }

    /** 上游 {@code VariantBlockStateBuilder$PartialBlockstate} 的类型身份（成员见 {@link #partialState()}）。 */
    public static class PartialBlockstate implements java.util.function.Predicate<net.minecraft.class_2680> {

        private final VariantBlockStateBuilder owner;

        PartialBlockstate(VariantBlockStateBuilder owner) {
            this.owner = Objects.requireNonNull(owner, "owner");
        }

        /**
         * 上游: {@code Predicate<BlockState>} ——「这个方块状态算不算落在我这份 partial 描述里」。
         *
         * <p>上游的判据是「{@code setStates} 里钉住的每个属性都与给定状态相同」（空表上 {@code allMatch} 恒真）。
         * 我们这份 partial 描述<b>不记属性</b>（{@code with(...)} 没落地，见类注释：方块状态生成未承载），
         * 所以空表上的取值就是 {@code true}——那是上游同一公式在空表上的结果，不是我们编的默认值。
         */
        @Override
        public boolean test(net.minecraft.class_2680 state) {
            Objects.requireNonNull(state, "state");
            return true;
        }

        /**
         * 返回这份 partial 描述当前选中的模型构建器。
         *
         * <p>方块状态生成本身未承载，返回 {@code null} 会让模型构建链在下游静默断掉。
         */
        public ConfiguredModel.Builder modelForState() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 PartialBlockstate#modelForState：方块状态生成本身未承载，返回 null 会让模型构建链在下游静默断掉");
        }

        /**
         * 把一组模型设为这份 partial 描述的状态模型。
         *
         * <p>方块状态生成本身未承载，返回构建器会让模组以为模型已登记，实际没有输出端。
         */
        public VariantBlockStateBuilder setModels(ConfiguredModel[] models) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 PartialBlockstate#setModels：方块状态生成本身未承载，返回构建器会让模组以为模型已登记，实际没有输出端");
        }

        /**
         * 钉住一个属性与取值，收窄这份 partial 描述。
         *
         * <p>本垫片不记录 partial 属性，返回 {@code this} 会让「钉住的属性」静默丢失，{@link #test} 恒真把每个状态都判成匹配。
         */
        public PartialBlockstate with(net.minecraft.class_2769<?> property, Comparable<?> value) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 PartialBlockstate#with：本垫片不记录 partial 属性，返回 this 会让「钉住的属性」静默丢失，test 恒真把每个状态都判成匹配");
        }
    }

    /**
     * 整份 {@code variants} json：{@code {"variants": {"<state>": [model, …], …}}}。
     *
     * <p>上游把 {@code forAllStates}/{@code forAllStatesExcept} 收下的函数在这里逐状态求值再序列化。
     * 我们<b>没有数据生成的输出端</b>（见类注释），所以这里必须响亮：
     *
     * <ul>
     *   <li>一条状态都没声明：{@code IllegalStateException}——写出 {@code {"variants": {}}} 等于交付一份
     *       空方块状态（方块渲染成空气），日志上什么都没有；</li>
     *   <li>声明过、但我们没生成：同样抛，并带上缺口码 {@link HostCodes#BLOCKSTATE_GENERATION_UNSUPPORTED}。
     *       这是<b>我们</b>的债，不是模组写错；抛在这里让数据生成阶段当场停下并指向这一条。</li>
     * </ul>
     *
     * <p>与 {@link MultiPartBlockStateBuilder#toJson()} 同一条判据：宁可当场红，也不交付一份空形态。
     */
    public com.google.gson.JsonObject toJson() {
        if (declaredStates == 0) {
            throw new IllegalStateException(
                    "VariantBlockStateBuilder.toJson()：没有任何状态被声明过"
                            + "（forAllStates/forAllStatesExcept 一次都没调用）。写出空的 variants 数组等于交付一份空方块状态。");
        }
        throw new IllegalStateException("VariantBlockStateBuilder.toJson()：" + HostCodes.BLOCKSTATE_GENERATION_UNSUPPORTED
                + " —— 我们收到了 " + declaredStates + " 条状态生成声明，但没有数据生成的输出端，"
                + "方块状态不会真的写进 jar；这条缺口属于加载器侧（见类注释与 GAP 日志行）");
    }

    /** 本构建器收到过的状态生成声明数（诊断用；真正生成是另一件事）。 */
    public int declaredStates() {
        return declaredStates;
    }

    /**
     * 上游 {@code VariantBlockStateBuilder#getModels()}：当前已登记的状态 → 模型列表映射。
     *
     * <p>方块状态生成本身未承载（见类注释），返回空 {@code Map} 会让模组以为「没有状态要写」而静默产出空
     * 方块状态（方块渲染成空气），因此带码抛。
     */
    public java.util.Map<Object, Object> getModels() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 VariantBlockStateBuilder#getModels：方块状态生成本身未承载，返回空表会让模组以为没有状态要写");
    }

    private static void reportGenerationGap() {
        if (!generationReported) {
            generationReported = true;
            System.out.println("GAP " + HostCodes.BLOCKSTATE_GENERATION_UNSUPPORTED
                    + " decl=VariantBlockStateBuilder.forAllStates(...)"
                    + " —— 我们没有数据生成的输出端，方块状态不会真的写进 jar；"
                    + "模组的数据生成代码继续执行，缺口记在这里");
        }
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public net.minecraft.class_2248 getOwner() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.generators.VariantBlockStateBuilder#getOwner()Lnet/minecraft/world/level/block/Block;");
    }
    // endregion generated by tools/shim-gen
}
