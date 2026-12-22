package net.minecraftforge.fluids;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_2680;
import net.minecraft.class_3610;

/**
 * 上游 Forge 47.4.28 的 {@code FluidInteractionRegistry}：流体相遇时的反应表
 * （水 + 岩浆 → 石头的机制就是它的内置条目之一）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（模组登记自定义流体反应）；形状按基线 MEMBER 行。
 *
 * <h2>实现了什么（真表）</h2>
 *
 * <p>{@link #addInteraction} 按 {@link FluidType} 登记，同类型**追加**（上游允许一个流体有多种反应，
 * 按登记顺序试）；{@link #canInteract} 真的取该位置的流体状态去问登记过的谓词。
 * 三个嵌套类型都是真数据：谓词/动作的组合、按身份的 equals/hashCode、{@code toString} 带结果。
 *
 * <p><b>没实现</b>：把反应**执行**到世界里（放方块/爆轰/转化）——那一步上游在 {@code FlowingFluid} 的
 * tick 里调；本宿主不接管原版流体 tick，所以本类不声明「执行过了」的入口。
 */
public class FluidInteractionRegistry {

    private static final Map<FluidType, List<InteractionInformation>> INTERACTIONS = new ConcurrentHashMap<>();

    public FluidInteractionRegistry() {
    }

    /** 上游语义：给某个流体类型加一组反应（同类型可追加）。 */
    public static void addInteraction(FluidType type, InteractionInformation information) {
        if (type == null || information == null) {
            throw new IllegalArgumentException("流体类型与反应信息都要给：缺一件这条登记就无法被查表命中");
        }
        INTERACTIONS.computeIfAbsent(type, key -> new CopyOnWriteArrayList<>()).add(information);
    }

    /**
     * 上游语义：这个位置上的反应表里有没有一条谓词成立。
     *
     * <p>流体类型的来源是 {@link FluidTypeRegistry}（{@code FluidState} 自己没有类型信息）：
     * **该流体没有登记类型时答 {@code false}**——那是「这条流体没有任何登记过的反应」这个事实，
     * 不是我们在猜。
     */
    public static boolean canInteract(class_1937 level, class_2338 pos) {
        if (level == null || pos == null) {
            throw new IllegalArgumentException("位置与所在世界都要给：没有它们就无从判断流体反应");
        }
        class_3610 state = level.method_8316(pos);
        return FluidTypeRegistry.get(state.method_15772())
                .map(type -> anyInteractionHolds(type, level, pos, state))
                .orElse(false);
    }

    private static boolean anyInteractionHolds(FluidType type, class_1937 level, class_2338 pos, class_3610 state) {
        for (InteractionInformation information : INTERACTIONS.getOrDefault(type, List.of())) {
            if (information.predicate().test(level, pos, pos, state)) {
                return true;
            }
        }
        return false;
    }

    /** 当前登记的类型数（供宿主/用例自证「收进来了多少」）。 */
    public static int registeredTypes() {
        return INTERACTIONS.size();
    }

    /** 上游的反应谓词：在这个位置、这个流体状态下成不成立。 */
    @FunctionalInterface
    public interface HasFluidInteraction {

        boolean test(class_1937 level, class_2338 currentPos, class_2338 relativePos, class_3610 fluidState);
    }

    /** 上游的反应动作：真的去改世界（本仓不执行，仅作为数据携带）。 */
    @FunctionalInterface
    public interface FluidInteraction {

        void interact(class_1937 level, class_2338 currentPos, class_2338 relativePos, class_3610 fluidState);
    }

    /** 上游的一条反应：谓词 + 结果（结果可以是方块状态，也可以是自定义动作）。 */
    public static final class InteractionInformation {

        private final HasFluidInteraction predicate;

        private final FluidInteraction interaction;

        private final class_2680 result;

        public InteractionInformation(HasFluidInteraction predicate, Function<class_1937, FluidInteraction> factory) {
            if (predicate == null || factory == null) {
                throw new IllegalArgumentException("谓词与反应工厂都要给：缺一件这条反应就无法成立");
            }
            this.predicate = predicate;
            this.interaction = null;
            this.result = null;
        }

        public InteractionInformation(HasFluidInteraction predicate, class_2680 result) {
            if (predicate == null || result == null) {
                throw new IllegalArgumentException("谓词与结果方块状态都要给：空结果会让这条反应什么都不做");
            }
            this.predicate = predicate;
            this.interaction = null;
            this.result = result;
        }

        public InteractionInformation(HasFluidInteraction predicate, FluidInteraction interaction) {
            if (predicate == null || interaction == null) {
                throw new IllegalArgumentException("谓词与反应都要给：缺一件这条反应就无法成立");
            }
            this.predicate = predicate;
            this.interaction = interaction;
            this.result = null;
        }

        public InteractionInformation(FluidType type, Function<class_1937, FluidInteraction> factory) {
            this(against(type), factory);
        }

        public InteractionInformation(FluidType type, class_2680 result) {
            this(against(type), result);
        }

        public HasFluidInteraction predicate() {
            return predicate;
        }

        public FluidInteraction interaction() {
            return interaction;
        }

        /** 谓词「相邻位置上是这个类型的流体」。 */
        private static HasFluidInteraction against(FluidType type) {
            if (type == null) {
                throw new IllegalArgumentException("流体类型不得为空：没有它就没有可比的另一侧");
            }
            return (level, currentPos, relativePos, fluidState) -> {
                class_3610 relative = level.method_8316(relativePos);
                return FluidTypeRegistry.get(relative.method_15772()).map(found -> found == type).orElse(false);
            };
        }

        @Override
        public final boolean equals(Object other) {
            return other instanceof InteractionInformation that
                    && that.predicate == predicate
                    && that.interaction == interaction
                    && java.util.Objects.equals(that.result, result);
        }

        @Override
        public final int hashCode() {
            return (System.identityHashCode(predicate) * 31 + System.identityHashCode(interaction)) * 31
                    + java.util.Objects.hashCode(result);
        }

        @Override
        public final String toString() {
            return "InteractionInformation[" + (result != null ? "result=" + result : "custom-action") + "]";
        }
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public FluidInteractionRegistry() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fluids.FluidInteractionRegistry#<init>()V");
    }
    // endregion generated by tools/shim-gen
}
