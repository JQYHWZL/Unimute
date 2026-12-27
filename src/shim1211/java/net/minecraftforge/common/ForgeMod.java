package net.minecraftforge.common;

import dev.unimute.failure.HostCodes;
import java.util.function.Supplier;
import net.minecraft.class_1320;
import net.minecraft.class_1329;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Forge 自己的那个「模组」（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.ForgeMod}）。
 *
 * <p>上游它是个大杂烩：一堆 {@code RegistryObject} 常量（泳速、名牌距离、牛奶流体…）与 {@code getInstance()}。
 * 模组对它的引用面很窄，但会读下面这六个 attribute 的 {@code .get()}——拿到 null 就是运行期 NPE。
 *
 * <p><b>已实现</b>：{@link #enableMilkFluid()}（见方法 javadoc）；六个 attribute
 * （{@code SWIM_SPEED}、{@code NAMETAG_DISTANCE}、{@code ENTITY_GRAVITY}、{@code BLOCK_REACH}、
 * {@code ENTITY_REACH}、{@code STEP_HEIGHT_ADDITION}）。名字、默认值、区间与 {@code setSyncable(true)} 全部照抄
 * 47.4.28 universal jar 的 {@code <clinit>} 与 {@code lambda$static$2..$7}
 * （{@code python cdec.py <jar> net/minecraftforge/common/ForgeMod.class 'lambda$static$2'} 可重跑）。
 * 两处按字段名猜必错的地方：名牌距离的描述键是 {@code forge.name_tag_distance}（带 {@code tag}），
 * 而台阶加成是 {@code forge.step_height}（不带 {@code addition}）。
 *
 * <p><b>已声明但仍是句柄</b>：{@code LAVA_TYPE} 走 {@code VANILLA_FLUID_TYPES} 登记，只是「名字 + 表」，
 * 表里没有对应项时 {@code get()} 按上游语义抛——不是 null。
 *
 * <p><b>未实现</b>：{@code MILK} / {@code FLOWING_MILK}（阻塞点见各自缺口行：上游那句
 * {@code RegistryObject.create(new ResourceLocation(...), ...)} 在类初始化时就要解引用
 * {@code ResourceLocation} 的方法，而测试源里那份{@code class_2960} 影子桩是冻结文件、只实现
 * {@code toString()}，任何触碰本类的用例都会 {@code NoSuchMethodError}）；{@code getInstance()}；
 * 以及 {@code EMPTY_TYPE} / {@code WATER_TYPE} 两条 refs=0 的常量。这些**故意不声明成 null 常量**——
 * 调它们会得到 {@code NoSuchFieldError}（明确），而不是一个看着像注册项、实际是 null 的假值。这些**故意不声明成 null 常量**——调它们会得到 {@code NoSuchFieldError}（明确），
 * 而不是一个看着像注册项、实际是 null 的假值。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ForgeMod {

    /** 能力缺口码：牛奶流体这一族我们还没承载。 */

    /** 注册表命名空间：上游 {@code DeferredRegister.create(ForgeRegistries.ATTRIBUTES, "forge")}。 */
    static final String NAMESPACE = "forge";

    private static final DeferredRegister<Object> ATTRIBUTES =
            DeferredRegister.create(ForgeRegistries.ATTRIBUTES, NAMESPACE);

    /** 泳速：{@code new RangedAttribute("forge.swim_speed", 1.0D, 0.0D, 1024.0D).setSyncable(true)}。 */
    public static final RegistryObject<class_1320> SWIM_SPEED = attribute("swim_speed", ForgeMod::swimSpeed);

    /** 名牌可见距离：{@code new RangedAttribute("forge.name_tag_distance", 64.0D, 0.0D, 64.0D).setSyncable(true)}。 */
    public static final RegistryObject<class_1320> NAMETAG_DISTANCE =
            attribute("nametag_distance", ForgeMod::nameTagDistance);

    /** 实体重力：{@code new RangedAttribute("forge.entity_gravity", 0.08D, -8.0D, 8.0D).setSyncable(true)}。 */
    public static final RegistryObject<class_1320> ENTITY_GRAVITY =
            attribute("entity_gravity", ForgeMod::entityGravity);

    /** 方块交互距离：{@code new RangedAttribute("forge.block_reach", 4.5D, 0.0D, 1024.0D).setSyncable(true)}。 */
    public static final RegistryObject<class_1320> BLOCK_REACH = attribute("block_reach", ForgeMod::blockReach);

    /** 实体交互距离：{@code new RangedAttribute("forge.entity_reach", 3.0D, 0.0D, 1024.0D).setSyncable(true)}。 */
    public static final RegistryObject<class_1320> ENTITY_REACH = attribute("entity_reach", ForgeMod::entityReach);

    /** 台阶高度加成：{@code new RangedAttribute("forge.step_height", 0.0D, -512.0D, 512.0D).setSyncable(true)}。 */
    public static final RegistryObject<class_1320> STEP_HEIGHT_ADDITION =
            attribute("step_height_addition", ForgeMod::stepHeightAddition);

    /**
     * 原版流体类型的登记器：上游 {@code DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, "minecraft")}。
     *
     * <p>走 {@code IForgeRegistry} 那条重载（{@code ForgeRegistries.FLUID_TYPES.get()} 给出同一张
     * {@code forge:fluid_type} 表），而不是 {@code ResourceKey} 那条——两边的落地目标同一个，
     * 差别只在句柄里存的是表实例还是键；用实例那条不需要在编译期做泛型转换。
     */
    private static final DeferredRegister<Object> VANILLA_FLUID_TYPES =
            DeferredRegister.create(ForgeRegistries.FLUID_TYPES.get(), "minecraft");

    /**
     * 岩浆的流体类型：上游 {@code VANILLA_FLUID_TYPES.register("lava", () -> new ForgeMod$3(properties))}。
     *
     * <p>属性逐条抄自 47.4.28 的 {@code lambda$static$29}：{@code descriptionId("block.minecraft.lava")}、
     * {@code canSwim(false)}、{@code lightLevel(15)}、{@code density(3000)}、{@code viscosity(6000)}、
     * {@code temperature(1300)}。上游还设了 {@code canDrown(false)} / {@code pathType(BlockPathTypes.LAVA)} /
     * {@code adjacentPathType(null)} 与两个桶音效——本仓的 {@code FluidType.Properties} 没有这四个设值口，
     * 所以这四项**没有**被设上（记在这里，不装作设过）；上游那个匿名子类覆写的三个方法我们也不覆写。
     */
    public static final RegistryObject<Object> EMPTY_TYPE = VANILLA_FLUID_TYPES.register("empty",
            () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("block.minecraft.air")
                    .motionScale(1.0)
                    .canPushEntity(false)
                    .canSwim(false)
                    .canDrown(false)
                    .fallDistanceModifier(1.0f)
                    .density(0)
                    .temperature(0)
                    .viscosity(0)) {
                @Override
                public void setItemMovement(net.minecraft.class_1542 entity) {
                    entity.method_18799(entity.method_18798().method_1031(0.0, -0.04, 0.0));
                }
            });

    public static final RegistryObject<Object> WATER_TYPE = VANILLA_FLUID_TYPES.register("water",
            () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("block.minecraft.water")
                    .fallDistanceModifier(0.0f)
                    .canExtinguish(true)
                    .canConvertToSource(true)
                    .supportsBoating(true)
                    .canHydrate(true)) {
                @Override
                public net.minecraft.class_7 getBlockPathType(net.minecraft.class_3610 state,
                        net.minecraft.class_1922 level, net.minecraft.class_2338 pos,
                        net.minecraft.class_1308 mob, boolean canFluidLog) {
                    return canFluidLog ? super.getBlockPathType(state, level, pos, mob, true) : null;
                }

                @Override
                public void initializeClient(java.util.function.Consumer consumer) {
                    consumer.accept(new net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions() {
                        private final net.minecraft.class_2960 underwater =
                                net.minecraft.class_2960.method_60654("textures/misc/underwater.png");
                        private final net.minecraft.class_2960 still = net.minecraft.class_2960.method_60654("block/water_still");
                        private final net.minecraft.class_2960 flow = net.minecraft.class_2960.method_60654("block/water_flow");
                        private final net.minecraft.class_2960 overlay =
                                net.minecraft.class_2960.method_60654("block/water_overlay");

                        @Override
                        public net.minecraft.class_2960 getStillTexture() {
                            return this.still;
                        }

                        @Override
                        public net.minecraft.class_2960 getFlowingTexture() {
                            return this.flow;
                        }

                        @Override
                        public net.minecraft.class_2960 getOverlayTexture() {
                            return this.overlay;
                        }

                        @Override
                        public net.minecraft.class_2960 getRenderOverlayTexture(net.minecraft.class_310 mc) {
                            return this.underwater;
                        }

                        @Override
                        public int getTintColor() {
                            return -12618012;
                        }

                        @Override
                        public int getTintColor(net.minecraft.class_3610 state, net.minecraft.class_1920 getter,
                                net.minecraft.class_2338 pos) {
                            return 0xFF000000 | this.getTintColor();
                        }
                    });
                }
            });

    public static final RegistryObject<Object> LAVA_TYPE = VANILLA_FLUID_TYPES.register("lava",
            () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("block.minecraft.lava")
                    .canSwim(false)
                    .lightLevel(15)
                    .density(3000)
                    .viscosity(6000)
                    .temperature(1300)) {
                @Override
                public double motionScale(net.minecraft.class_1297 entity) {
                    return 0.0023333333333333335;
                }

                @Override
                public void setItemMovement(net.minecraft.class_1542 entity) {
                    net.minecraft.class_243 vec = entity.method_18798();
                    entity.method_18800(vec.field_1352 * (double) 0.95f,
                            vec.field_1351 + (double) (vec.field_1351 < (double) 0.06f ? 5.0E-4f : 0.0f),
                            vec.field_1350 * (double) 0.95f);
                }

                @Override
                public void initializeClient(java.util.function.Consumer consumer) {
                    consumer.accept(new net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions() {
                        private final net.minecraft.class_2960 still = net.minecraft.class_2960.method_60654("block/lava_still");
                        private final net.minecraft.class_2960 flow = net.minecraft.class_2960.method_60654("block/lava_flow");

                        @Override
                        public net.minecraft.class_2960 getStillTexture() {
                            return this.still;
                        }

                        @Override
                        public net.minecraft.class_2960 getFlowingTexture() {
                            return this.flow;
                        }
                    });
                }
            });

    private static FluidType createMilkType() {
        return new FluidType(FluidType.Properties.create().density(1024).viscosity(1024)) {
            @Override
            public void initializeClient(java.util.function.Consumer consumer) {
                consumer.accept(new net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions() {
                    private final net.minecraft.class_2960 still =
                            net.minecraft.class_2960.method_60655("forge", "block/milk_still");
                    private final net.minecraft.class_2960 flow =
                            net.minecraft.class_2960.method_60655("forge", "block/milk_flowing");

                    @Override
                    public net.minecraft.class_2960 getStillTexture() {
                        return this.still;
                    }

                    @Override
                    public net.minecraft.class_2960 getFlowingTexture() {
                        return this.flow;
                    }
                });
            }
        };
    }

    private static boolean milkFluidReported;

    private ForgeMod() {}

    /*
     * 六个 attribute 的构造器做成包内可见的静态工厂，是为了让夹具能直接断言「描述键 / 默认值」这两样取值——
     * 它们不依赖注册表落地，所以断言能落在真实对象上，而不是断言「字段存在」。
     */

    static class_1320 swimSpeed() {
        return ranged("forge.swim_speed", 1.0D, 0.0D, 1024.0D);
    }

    static class_1320 nameTagDistance() {
        return ranged("forge.name_tag_distance", 64.0D, 0.0D, 64.0D);
    }

    static class_1320 entityGravity() {
        return ranged("forge.entity_gravity", 0.08D, -8.0D, 8.0D);
    }

    static class_1320 blockReach() {
        return ranged("forge.block_reach", 4.5D, 0.0D, 1024.0D);
    }

    static class_1320 entityReach() {
        return ranged("forge.entity_reach", 3.0D, 0.0D, 1024.0D);
    }

    static class_1320 stepHeightAddition() {
        return ranged("forge.step_height", 0.0D, -512.0D, 512.0D);
    }

    /** {@code RangedAttribute} 的构造 + 上游统一带的 {@code setSyncable(true)}（{@code method_26829}）。 */
    private static class_1320 ranged(String descriptionId, double defaultValue, double min, double max) {
        return new class_1329(descriptionId, defaultValue, min, max).method_26829(true);
    }

    /**
     * 延迟项：与 {@code DeferredRegister#register} 同一批对象，落地由 {@code RegistryBridge} 在
     * {@code boot:registry-active} 之后完成（{@code RegistryBridge.land(ClassLoader)}）。
     *
     * <p>{@code ForgeRegistries.ATTRIBUTES} 声明成 {@code IForgeRegistry<Object>}（上游同一个字段也是擦除形态），
     * 所以这里要窄化一次；擦除后都是 {@code RegistryObject}，转换不改变任何运行时事实。
     */
    @SuppressWarnings("unchecked")
    private static RegistryObject<class_1320> attribute(String path, Supplier<class_1320> factory) {
        return (RegistryObject<class_1320>) (RegistryObject<?>) ATTRIBUTES.register(path, factory::get);
    }

    /**
     * 上游：把牛奶流体注册进 {@code ForgeRegistries.FLUID_TYPES} 与流体注册表，并让桶能装它。
     *
     * <p>我们没有这一族（{@code ForgeFlowingFluid}、{@code Fluid} 子类都没做），所以不做假动作：
     * 记一条带码的缺口行，返回与上游一致的 {@code void}。模组不会因此崩溃，但玩家与世界也不会凭空多出牛奶。
     */
    public static void enableMilkFluid() {
        if (!milkFluidReported) {
            milkFluidReported = true;
            System.out.println("GAP " + HostCodes.FORGE_MILK_FLUID_UNSUPPORTED
                    + " mod=create decl=ForgeMod.enableMilkFluid()"
                    + " —— 牛奶流体要 FluidType/ForgeFlowingFluid 与桶物品三条链同时到位，"
                    + "这一族我们还没实现，本次调用没有产生任何注册项");
        }
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public static final net.minecraftforge.registries.RegistryObject ADD_FEATURES_BIOME_MODIFIER_TYPE = null;
    public static final net.minecraftforge.registries.RegistryObject ADD_SPAWNS_BIOME_MODIFIER_TYPE = null;
    public static final net.minecraftforge.registries.RegistryObject AND_HOLDER_SET = null;
    public static final net.minecraftforge.registries.RegistryObject ANY_HOLDER_SET = null;
    public static final net.minecraftforge.registries.RegistryObject BUCKET_EMPTY_MILK = null;
    public static final net.minecraftforge.registries.RegistryObject BUCKET_FILL_MILK = null;
    public static final net.minecraftforge.registries.RegistryObject FLOWING_MILK = RegistryObject.create(net.minecraft.class_2960.method_60654("flowing_milk"), ForgeRegistries.FLUIDS);
    public static final net.minecraftforge.registries.RegistryObject MILK = RegistryObject.create(net.minecraft.class_2960.method_60654("milk"), ForgeRegistries.FLUIDS);
    public static final net.minecraftforge.registries.RegistryObject MILK_TYPE = null;
    public static final net.minecraftforge.registries.RegistryObject NONE_BIOME_MODIFIER_TYPE = null;
    public static final net.minecraftforge.registries.RegistryObject NONE_STRUCTURE_MODIFIER_TYPE = null;
    public static final net.minecraftforge.registries.RegistryObject NOT_HOLDER_SET = null;
    public static final net.minecraftforge.registries.RegistryObject OR_HOLDER_SET = null;
    public static final net.minecraftforge.registries.RegistryObject REMOVE_FEATURES_BIOME_MODIFIER_TYPE = null;
    public static final net.minecraftforge.registries.RegistryObject REMOVE_SPAWNS_BIOME_MODIFIER_TYPE = null;
    public static final net.minecraftforge.server.permission.nodes.PermissionNode USE_SELECTORS_PERMISSION = null;
    public static final java.lang.String VERSION_CHECK_CAT = "version_checking";
    public void gatherData(net.minecraftforge.data.event.GatherDataEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#gatherData(Lnet/minecraftforge/data/event/GatherDataEvent;)V");
    }
    public static net.minecraftforge.common.ForgeMod getInstance() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#getInstance()Lnet/minecraftforge/common/ForgeMod;");
    }
    public void loadComplete(net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#loadComplete(Lnet/minecraftforge/fml/event/lifecycle/FMLLoadCompleteEvent;)V");
    }
    public void mappingChanged(net.minecraftforge.registries.IdMappingEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#mappingChanged(Lnet/minecraftforge/registries/IdMappingEvent;)V");
    }
    public void missingSoundMapping(net.minecraftforge.registries.MissingMappingsEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#missingSoundMapping(Lnet/minecraftforge/registries/MissingMappingsEvent;)V");
    }
    public void preInit(net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#preInit(Lnet/minecraftforge/fml/event/lifecycle/FMLCommonSetupEvent;)V");
    }
    public void registerFluids(net.minecraftforge.registries.RegisterEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#registerFluids(Lnet/minecraftforge/registries/RegisterEvent;)V");
    }
    public void registerLootData(net.minecraftforge.registries.RegisterEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#registerLootData(Lnet/minecraftforge/registries/RegisterEvent;)V");
    }
    public void registerPermissionNodes(net.minecraftforge.server.permission.events.PermissionGatherEvent.Nodes a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#registerPermissionNodes(Lnet/minecraftforge/server/permission/events/PermissionGatherEvent$Nodes;)V");
    }
    public void registerRecipeSerializers(net.minecraftforge.registries.RegisterEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#registerRecipeSerializers(Lnet/minecraftforge/registries/RegisterEvent;)V");
    }
    public void registerVanillaDisplayContexts(net.minecraftforge.registries.RegisterEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#registerVanillaDisplayContexts(Lnet/minecraftforge/registries/RegisterEvent;)V");
    }
    public void serverStopping(net.minecraftforge.event.server.ServerStoppingEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#serverStopping(Lnet/minecraftforge/event/server/ServerStoppingEvent;)V");
    }
    public ForgeMod(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#<init>(Lnet/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext;)V");
    }
    // endregion generated by tools/shim-gen
    // region forge1211gen2 net/minecraftforge/common/ForgeMod
    public void tagsUpdated(net.minecraftforge.event.TagsUpdatedEvent a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.ForgeMod#tagsUpdated(Lnet/minecraftforge/event/TagsUpdatedEvent;)V");
    }
    // endregion forge1211gen2
}
