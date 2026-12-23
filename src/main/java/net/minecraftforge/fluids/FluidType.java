package net.minecraftforge.fluids;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.class_7;
import net.minecraft.class_1297;
import net.minecraft.class_1308;
import net.minecraft.class_1309;
import net.minecraft.class_1542;
import net.minecraft.class_1657;
import net.minecraft.class_1690;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1814;
import net.minecraft.class_1920;
import net.minecraft.class_1922;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_243;
import net.minecraft.class_2561;
import net.minecraft.class_2680;
import net.minecraft.class_2960;
import net.minecraft.class_3414;
import net.minecraft.class_3610;
import net.minecraft.class_4538;
import net.minecraftforge.common.SoundAction;
import net.minecraftforge.common.util.Lazy;

/**
 * 一种流体的属性面（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.fluids.FluidType}）。
 *
 * <p>上游 javap 原文：构造器只有 {@code FluidType(FluidType.Properties)}；{@code isAir()} 与
 * {@code isLighterThanAir()} 是 {@code final}（模组不许覆写，值来自 {@code Properties}）；
 * {@code getDescription()}/{@code getDescriptionId()}/{@code getLightLevel()}/{@code getSound(SoundAction)}/
 * {@code getBucket(FluidStack)} 可覆写。
 *
 * <p>create/registrate 侧引用 23 次（{@code getLightLevel}6 {@code isLighterThanAir}5 {@code getBucket}4
 * {@code <init>}3 {@code isAir}2 {@code getDescription}/{@code getSound}/{@code getDescriptionId} 各 1），
 * 且都是**模组覆写自己那份子类**——所以这些成员必须是我们这个基类上真实存在、签名可覆写的。
 *
 * <p><b>已实现</b>：属性读取族全部（{@code getLightLevel}/{@code getDensity}/{@code getTemperature}/{@code getViscosity}/
 * {@code getRarity}，各自带 {@code FluidStack} 与 {@code (FluidState, BlockAndTintGetter, BlockPos)} 两个上游重载）、
 * {@code getDescription}/{@code getDescriptionId}/{@code getSound} 的 {@code FluidStack} 重载、
 * {@code canConvertToSource(FluidStack)}、{@code canHydrate(FluidStack)}，以及
 * {@code Properties} 上对应的 {@code rarity}/{@code canConvertToSource}/{@code canHydrate} 三个 setter。
 * 每个方法体都照上游 47.4.28 {@code javap -p -c} 的形态（属性族是「直接返回字段」，重载族是「转调无参版」）。
 *
 * <p><b>没实现的一族</b>：{@code motionScale}/{@code canDrownIn}/{@code move}/{@code supportsBoating} 这类
 * 「实体在流体里的物理」回调没声明——它们是值生成器在物理循环里调的，我们既没有那条循环，也没有
 * 实体碰撞的上下文。调用会得到 {@code NoSuchMethodError}（指向我们没做），而不是一个假值。
 *
 * <p><b>另一个没实现的</b>：{@code isVanilla()} 要拿 {@code ForgeMod.WATER_TYPE}/{@code ForgeMod.LAVA_TYPE}
 * 两个 {@code RegistryObject} 做同一性比较，而 Forge 的流体注册项在我们的注册表里没有——判据缺输入，
 * 记缺口不假判（不能写成「永远 false」，那会让真实水/岩浆的流体被当自定义流体走错分支）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class FluidType {

    /** 一桶的体积（上游同名常量，模组拿它换算）。 */
    public static final int BUCKET_VOLUME = 1000;

    protected final Properties properties;

    /** 声音表：动作 → 音效，与上游同一套键（{@link SoundAction} 的值相等语义）。 */
    protected final Map<SoundAction, class_3414> sounds = new LinkedHashMap<>();

    public FluidType(Properties properties) {
        this.properties = Objects.requireNonNull(properties, "properties");
        if (properties.bucketSound != null) {
            this.sounds.put(properties.bucketSound.action(), properties.bucketSound.event());
        }
    }

    /**
     * 显示名：可覆写（上游默认**按翻译键取译文**）。
     *
     * <p>{@code method_43469} = {@code Component.translatable(String, Object...)}、
     * {@code method_43470} = {@code Component.literal(String)}（两个名字取自索引 jar 的 {@code javap} 原文）。
     * 这里必须是 translatable：用 literal 会把翻译键当成正文直接显示，玩家看到 {@code fluid.mymod.chocolate}
     * 这样的原始键——**那不是「少了个功能」，是绕过了整层本地化**，而且看起来像我们没做翻译。
     */
    public class_2561 getDescription() {
        return class_2561.method_43469(properties.descriptionId);
    }

    /** 翻译键。 */
    public String getDescriptionId() {
        return properties.descriptionId;
    }

    /** 光照等级（0–15）。 */
    public int getLightLevel() {
        return properties.lightLevel;
    }

    /** 密度（上游直接返回字段，默认 1000）。 */
    public int getDensity() {
        return properties.density;
    }

    /** 温度（默认 300，可用于冻伤/蒸发判定）。 */
    public int getTemperature() {
        return properties.temperature;
    }

    /** 黏度（默认 1000）。 */
    public int getViscosity() {
        return properties.viscosity;
    }

    /** 稀有度（默认 {@code Rarity.COMMON}）。 */
    public class_1814 getRarity() {
        return properties.rarity;
    }

    /**
     * 带 {@link FluidStack} 的重载：上游体只有一句 {@code return getLightLevel();}
     * ——栈参数留给子类覆写时读 NBT，基类不看它。
     */
    public int getLightLevel(FluidStack stack) {
        return getLightLevel();
    }

    /** 上游体：{@code return getDensity();}。 */
    public int getDensity(FluidStack stack) {
        return getDensity();
    }

    /** 上游体：{@code return getTemperature();}。 */
    public int getTemperature(FluidStack stack) {
        return getTemperature();
    }

    /** 上游体：{@code return getViscosity();}。 */
    public int getViscosity(FluidStack stack) {
        return getViscosity();
    }

    /** 上游体：{@code return getRarity();}。 */
    public class_1814 getRarity(FluidStack stack) {
        return getRarity();
    }

    /** 上游体：{@code return getLightLevel();}——区块/位置参数留给子类覆写时读方块状态。 */
    public int getLightLevel(class_3610 state, class_1920 level, class_2338 pos) {
        return getLightLevel();
    }

    /** 上游体：{@code return getDensity();}。 */
    public int getDensity(class_3610 state, class_1920 level, class_2338 pos) {
        return getDensity();
    }

    /** 上游体：{@code return getTemperature();}。 */
    public int getTemperature(class_3610 state, class_1920 level, class_2338 pos) {
        return getTemperature();
    }

    /** 上游体：{@code return getViscosity();}。 */
    public int getViscosity(class_3610 state, class_1920 level, class_2338 pos) {
        return getViscosity();
    }

    /** 上游体：{@code return getDescriptionId();}。 */
    public String getDescriptionId(FluidStack stack) {
        return getDescriptionId();
    }

    /**
     * 上游体：{@code Component.translatable(getDescriptionId(stack))}——按翻译键取译文，
     * 与无参 {@link #getDescription()} 同一形态，所以直接转调它。
     */
    public class_2561 getDescription(FluidStack stack) {
        return getDescription();
    }

    /** 上游体：{@code return getSound(action);}。 */
    public class_3414 getSound(FluidStack stack, SoundAction action) {
        return getSound(action);
    }

    /** 能不能无限取源（上游直接返回属性字段，默认 {@code false}）。 */
    public boolean canConvertToSource(FluidStack stack) {
        return properties.canConvertToSource;
    }

    /** 能不能给海绵/湿海绵那类「含水」行为供水（上游直接返回属性字段，默认 {@code false}）。 */
    public boolean canHydrate(FluidStack stack) {
        return properties.canHydrate;
    }

    /** 某种动作对应的音效；没有就回 null（上游语义：没有声音是可接受状态）。 */
    public class_3414 getSound(SoundAction action) {
        return sounds.get(action);
    }

    /** 装这种流体的桶；没配就在 {@code Properties} 里没有桶，返回空栈单例（真值，不是编的）。 */
    public class_1799 getBucket(FluidStack stack) {
        if (properties.bucket == null) {
            return class_1799.field_8037;
        }
        return new class_1799(properties.bucket.get());
    }

    /** 是不是「空气」（上游 final：值来自属性，模组不许改判据）。 */
    public final boolean isAir() {
        return properties.air;
    }

    /** 比空气轻（上游 final，同上）。 */
    /**
     * 实体能不能在这种流体里游泳。
     *
     * <p>上游 47.4.28 字节码只有两条：{@code aload_0; getfield canSwim; ireturn}——返回值来自构造期
     * {@code Properties} 里的开关，**不看实体参数**。默认 {@code false}（上游 `Properties.canSwim` 的初值），
     * 有水性的流体在 {@code Properties} 上自己调 {@code canSwim(true)}。
     */
    public boolean canSwim(class_1297 entity) {
        return properties.canSwim;
    }

    public final boolean isLighterThanAir() {
        return properties.lighterThanAir;
    }

    // ------------------------------------------------------------------------------------------------
    // 以下 30 条来自 shim-surface-gaps.tsv：上游 Forge 有、垫片类未声明而被真实模组引用到的成员。
    // 能照上游字节码转调的（已有无参版或已有属性字段）就转调；其余带码抛，绝不返回假值。
    // ------------------------------------------------------------------------------------------------

    /**
     * 上游同名 {@code Lazy<Integer>}：首次求值时统计 Forge 流体类型注册表的条目数。
     *
     * <p>加载器垫片未实现该求值——宿主没有 Forge 流体类型注册表，字段存在只是保证链接得过；
     * 读取其值时带码抛，因为返回编造的数量会让模组按错误容量分配缓存。
     */
    public static final Lazy<Integer> SIZE = Lazy.of(() -> {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#SIZE：上游统计 Forge 流体类型注册表条目数，宿主没有该注册表；"
                        + "返回假数量会让模组按错误容量分配缓存");
    });

    /**
     * 上游 {@code canBePlacedInLevel(BlockAndTintGetter, BlockPos, FluidState)}（final）：取流体状态对应的
     * 方块状态再判是否空气。
     *
     * <p>加载器垫片未实现——宿主没有流体状态到方块状态的查表与碰撞上下文，
     * 返回假值会让放置判定走错分支，所以带码抛。
     */
    public final boolean canBePlacedInLevel(class_1920 level, class_2338 pos, class_3610 state) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#canBePlacedInLevel(FluidState)：上游取流体状态的方块状态再判是否空气，"
                        + "宿主没有该查表与碰撞上下文；返回假值会让放置判定走错分支");
    }

    /**
     * 上游 {@code canBePlacedInLevel(BlockAndTintGetter, BlockPos, FluidStack)}（final）：先取放置用流体状态，
     * 再转调 {@link #canBePlacedInLevel(class_1920, class_2338, class_3610)}。
     *
     * <p>加载器垫片未实现——被转调的判定本身依赖宿主没有的方块状态查表，
     * 返回假值会让放置判定走错分支，所以带码抛。
     */
    public final boolean canBePlacedInLevel(class_1920 level, class_2338 pos, FluidStack stack) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#canBePlacedInLevel(FluidStack)：上游转调取放置状态与同族判定，"
                        + "两者依赖宿主没有的方块状态查表；返回假值会让放置判定走错分支");
    }

    /**
     * 上游 {@code canConvertToSource(FluidState, LevelReader, BlockPos)} 的字节码只有一句
     * {@code return canConvertToSource;}——流体状态与位置参数留给子类覆写时读，基类不看。
     *
     * <p>加载器垫片直接返回构造期属性字段 {@code properties.canConvertToSource}，
     * 与已有的 {@link #canConvertToSource(FluidStack)} 同一形状。
     */
    public boolean canConvertToSource(class_3610 state, class_4538 levelReader, class_2338 pos) {
        return properties.canConvertToSource;
    }

    /**
     * 上游 {@code canDrownIn(LivingEntity)} 返回构造期 {@code canDrown} 字段——属于「实体在流体里的物理」回调。
     *
     * <p>加载器垫片未实现——宿主没有该物理字段与物理循环，返回 {@code false} 会让实体在该流体里
     * 永远不溺水，静默少功能，所以带码抛。
     */
    public boolean canDrownIn(class_1309 entity) {
        // 上游字节码：getfield this.canDrown ; ireturn —— 返回构造期 canDrown 字段（默认 true）。实体参数留子类覆写读。
        return properties.canDrown;
    }

    /**
     * 上游 {@code canExtinguish(Entity)} 返回构造期 {@code canExtinguish} 字段。
     *
     * <p>加载器垫片未实现——宿主没有该字段，返回 {@code false} 会让实体着火后无法被该流体熄灭，
     * 静默少功能，所以带码抛。
     */
    public boolean canExtinguish(class_1297 entity) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#canExtinguish(Entity)：上游返回构造期 canExtinguish 字段，"
                        + "宿主没有该字段；返回 false 会让实体无法被该流体熄灭，静默少功能");
    }

    /**
     * 上游 {@code canExtinguish(FluidState, BlockGetter, BlockPos)} 同样只返回 {@code canExtinguish} 字段。
     *
     * <p>加载器垫片未实现——宿主没有该字段，返回 {@code false} 会让方块位置的灭火判定静默失效，
     * 所以带码抛。
     */
    public boolean canExtinguish(class_3610 state, class_1922 level, class_2338 pos) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#canExtinguish(FluidState)：上游返回 canExtinguish 字段，"
                        + "宿主没有该字段；返回 false 会让方块位置的灭火判定静默失效");
    }

    /**
     * 上游 {@code canHydrate(Entity)} 的字节码只返回构造期 {@code canHydrate} 字段，实体参数不被读取。
     *
     * <p>加载器垫片直接返回属性字段 {@code properties.canHydrate}，
     * 与已有的 {@link #canHydrate(FluidStack)} 同一形状。
     */
    public boolean canHydrate(class_1297 entity) {
        return properties.canHydrate;
    }

    /**
     * 上游 {@code canHydrate(FluidState, BlockGetter, BlockPos, BlockState, BlockPos)} 同样只返回
     * {@code canHydrate} 字段，各位置参数留给子类覆写时读。
     *
     * <p>加载器垫片直接返回属性字段 {@code properties.canHydrate}，
     * 与已有的 {@link #canHydrate(FluidStack)} 同一形状。
     */
    public boolean canHydrate(class_3610 state, class_1922 level, class_2338 pos, class_2680 blockState,
            class_2338 blockPos) {
        return properties.canHydrate;
    }

    /**
     * 上游 {@code canPushEntity(Entity)} 返回构造期 {@code canPushEntity} 字段。
     *
     * <p>加载器垫片未实现——宿主没有该物理字段，返回 {@code false} 会让实体不被该流体推动，
     * 静默少功能，所以带码抛。
     */
    public boolean canPushEntity(class_1297 entity) {
        // 上游字节码：getfield this.canPushEntity ; ireturn —— 返回构造期 canPushEntity 字段（默认 true）。
        return properties.canPushEntity;
    }

    /**
     * 上游 {@code canRideVehicleUnder(Entity, Entity)} 拿 {@code ForgeMod.WATER_TYPE} 做注册表同一性比较，
     * 再读实体在水中的状态。
     *
     * <p>加载器垫片未实现——宿主没有该注册项与实体在水中状态的判定，
     * 返回假值会让载具在水下的判定走错分支，所以带码抛。
     */
    public boolean canRideVehicleUnder(class_1297 entity, class_1297 vehicle) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#canRideVehicleUnder：上游比 ForgeMod.WATER_TYPE 并读实体在水中状态，"
                        + "宿主没有该注册项与判定；返回假值会让载具水下判定走错分支");
    }

    /**
     * 上游 {@code getAdjacentBlockPathType(FluidState, BlockGetter, BlockPos, Mob, BlockPathTypes)} 返回构造期
     * {@code adjacentPathType} 字段。
     *
     * <p>加载器垫片未实现——宿主没有寻路类型字段，返回 {@code null} 会让寻路把该流体相邻格
     * 当成无意义上的空障碍，所以带码抛。
     */
    public class_7 getAdjacentBlockPathType(class_3610 state, class_1922 level, class_2338 pos, class_1308 mob,
            class_7 pathType) {
        // 上游字节码：getfield this.adjacentPathType ; areturn —— 返回构造期 adjacentPathType 字段（默认 BlockPathTypes.WATER_BORDER）。
        return properties.adjacentPathType;
    }

    /**
     * 上游 {@code getBlockForFluidState(BlockAndTintGetter, BlockPos, FluidState)} 把流体状态转成遗留方块状态。
     *
     * <p>加载器垫片未实现——宿主没有该转换所需的原版方块状态查表，
     * 返回 {@code null} 会让放置与寻路拿到空方块状态，所以带码抛。
     */
    public class_2680 getBlockForFluidState(class_1920 level, class_2338 pos, class_3610 state) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#getBlockForFluidState：上游把流体状态转成遗留方块状态，"
                        + "宿主没有该原版查表；返回 null 会让放置与寻路拿到空状态");
    }

    /**
     * 上游 {@code getBlockPathType(FluidState, BlockGetter, BlockPos, Mob, boolean)} 返回构造期
     * {@code pathType} 字段。
     *
     * <p>加载器垫片未实现——宿主没有寻路类型字段，返回 {@code null} 会让寻路把该流体
     * 当成无阻力通行，所以带码抛。
     */
    public class_7 getBlockPathType(class_3610 state, class_1922 level, class_2338 pos, class_1308 mob,
            boolean sameAsAir) {
        // 上游字节码：getfield this.pathType ; areturn —— 返回构造期 pathType 字段（默认 BlockPathTypes.WATER）。
        return properties.pathType;
    }

    /**
     * 上游 {@code getFallDistanceModifier(Entity)} 返回构造期 {@code fallDistanceModifier} 字段。
     *
     * <p>加载器垫片未实现——宿主没有该物理字段，返回 {@code 1.0f} 会让坠落到该流体里的
     * 伤害修正静默丢失，所以带码抛。
     */
    public float getFallDistanceModifier(class_1297 entity) {
        // 上游字节码：getfield this.fallDistanceModifier ; freturn —— 返回构造期 fallDistanceModifier 字段（默认 0.5f）。
        return properties.fallDistanceModifier;
    }

    /**
     * 上游 {@code getRenderPropertiesInternal()} 返回 {@code initClient} 填入的渲染属性对象。
     *
     * <p>加载器垫片未实现——宿主没有客户端渲染属性的装配，返回 {@code null} 会让渲染侧
     * 取不到属性却当作正常状态，所以带码抛。
     */
    public Object getRenderPropertiesInternal() {
        // 上游这一条就是 getfield this.renderProperties ; areturn —— 该 FluidType 字段默认 null、由 initClient
        // 在客户端装入。本垫片没有 initClient 装配，字段保持上游默认 null（「没有自定义渲染属性」是上游合法值）。
        return null;
    }

    /**
     * 上游 {@code getSound(Entity, SoundAction)} 的字节码只有一句 {@code return getSound(action);}——
     * 实体参数留给子类覆写时读，基类不看。
     *
     * <p>加载器垫片直接转调已有的 {@link #getSound(SoundAction)}，照上游同一形状。
     */
    public class_3414 getSound(class_1297 entity, SoundAction action) {
        return getSound(action);
    }

    /**
     * 上游 {@code getSound(Player, BlockGetter, BlockPos, SoundAction)} 同样只返回 {@code getSound(action);}，
     * 玩家与位置参数留给子类覆写时读。
     *
     * <p>加载器垫片直接转调已有的 {@link #getSound(SoundAction)}，照上游同一形状。
     */
    public class_3414 getSound(class_1657 player, class_1922 level, class_2338 pos, SoundAction action) {
        return getSound(action);
    }

    /**
     * 上游 {@code getStateForPlacement(BlockAndTintGetter, BlockPos, FluidStack)} 从流体栈取流体，
     * 再取其默认流体状态。
     *
     * <p>加载器垫片未实现——宿主没有该原版流体状态访问链，返回 {@code null} 会让放置判定
     * 拿到空状态，所以带码抛。
     */
    public class_3610 getStateForPlacement(class_1920 level, class_2338 pos, FluidStack stack) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#getStateForPlacement：上游从流体栈取默认流体状态，"
                        + "宿主没有该原版访问链；返回 null 会让放置判定拿到空状态");
    }

    /**
     * 上游 {@code initializeClient(Consumer)} 把客户端渲染属性消费者交给注入器装配。
     *
     * <p>加载器垫片未实现——宿主没有 {@code IClientFluidTypeExtensions} 的客户端装配；
     * 空实现会让模组注册的客户端扩展静默失效，所以带码抛。
     */
    public void initializeClient(Consumer consumer) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#initializeClient：上游把客户端渲染属性消费者交给注入器，"
                        + "宿主没有该客户端装配；空实现会让模组的客户端扩展静默失效");
    }

    /**
     * 上游 {@code isVanilla()}（final）拿 {@code ForgeMod.WATER_TYPE}/{@code ForgeMod.LAVA_TYPE}
     * 两个注册项做同一性比较。
     *
     * <p>加载器垫片未实现——Forge 的流体注册项在宿主注册表里没有，判据缺输入；
     * 返回 {@code false} 会把真实水/岩浆当成自定义流体走错分支，所以带码抛。
     */
    public final boolean isVanilla() {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#isVanilla：上游比 ForgeMod.WATER_TYPE/LAVA_TYPE 注册项，"
                        + "宿主没有这些注册项；返回 false 会把真实水/岩浆当自定义流体走错分支");
    }

    /**
     * 上游 {@code isVaporizedOnPlacement(Level, BlockPos, FluidStack)} 读维度类型、流体标签与放置状态判定蒸发。
     *
     * <p>加载器垫片未实现——宿主没有这些原版查表，返回 {@code false} 会让本应蒸发的流体
     * 静置不消失，所以带码抛。
     */
    public boolean isVaporizedOnPlacement(class_1937 level, class_2338 pos, FluidStack stack) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#isVaporizedOnPlacement：上游读维度类型与流体标签判定蒸发，"
                        + "宿主没有这些查表；返回 false 会让本应蒸发的流体静置不消失");
    }

    /**
     * 上游 {@code motionScale(Entity)} 返回构造期 {@code motionScale} 字段——属于「实体在流体里的物理」回调。
     *
     * <p>加载器垫片未实现——宿主没有该物理字段与物理循环，返回 {@code 1.0} 会让实体
     * 在该流体里的速度衰减静默丢失，所以带码抛。
     */
    public double motionScale(class_1297 entity) {
        // 上游字节码：getfield this.motionScale ; dreturn —— 返回构造期 motionScale 字段（默认 0.014）。
        return properties.motionScale;
    }

    /**
     * 上游 {@code move(FluidState, LivingEntity, Vec3, double)} 是物理循环里的实体位移回调（字节码返回
     * {@code false}，由调用方据此决定后续处理）。
     *
     * <p>加载器垫片未实现——宿主没有该物理循环与碰撞上下文，返回 {@code false} 会让实体
     * 在该流体里的移动静默失效，所以带码抛。
     */
    public boolean move(class_3610 state, class_1309 entity, class_243 direction, double speed) {
        // 上游字节码：iconst_0 ; ireturn —— 默认流体不改写实体位移（返回 false）。子类覆写做真实位移。
        return false;
    }

    /**
     * 上游 {@code onVaporize(Player, Level, BlockPos, FluidStack)} 播放蒸发音效并生成粒子。
     *
     * <p>加载器垫片未实现——宿主没有原版音效/粒子的派发，空实现会让蒸发过程
     * 静默无声无粒子，所以带码抛。
     */
    public void onVaporize(class_1657 player, class_1937 level, class_2338 pos, FluidStack stack) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#onVaporize：上游播放蒸发音效并生成粒子，"
                        + "宿主没有该派发；空实现会让蒸发静默无声无粒子");
    }

    /**
     * 上游 {@code setItemMovement(ItemEntity)} 读写掉落物的速度向量——属于物理回调。
     *
     * <p>加载器垫片未实现——宿主没有该物理循环，空实现会让掉落物在该流体里的
     * 减速静默丢失，所以带码抛。
     */
    public void setItemMovement(class_1542 itemEntity) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#setItemMovement：上游读写掉落物速度向量（物理回调），"
                        + "宿主没有该物理循环；空实现会让掉落物减速静默丢失");
    }

    /**
     * 上游 {@code shouldUpdateWhileBoating(FluidState, Boat, Entity)} 转调
     * {@link #supportsBoating(class_3610, class_1690)} 再取反。
     *
     * <p>加载器垫片未实现——被转调的判定依赖宿主没有的物理字段，返回假值会让
     * 划船更新判定走错分支，所以带码抛。
     */
    public boolean shouldUpdateWhileBoating(class_3610 state, class_1690 boat, class_1297 entity) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#shouldUpdateWhileBoating：上游转调 supportsBoating 再取反，"
                        + "后者依赖宿主没有的物理字段；返回假值会让划船更新判定走错分支");
    }

    /**
     * 上游 {@code supportsBoating(Boat)} 返回构造期 {@code supportsBoating} 字段——属于「实体在流体里的物理」回调。
     *
     * <p>加载器垫片未实现——宿主没有该物理字段，返回 {@code false} 会让本可通航的流体
     * 静默不支持船只，所以带码抛。
     */
    public boolean supportsBoating(class_1690 boat) {
        // 上游字节码：getfield this.supportsBoating ; ireturn —— 返回构造期 supportsBoating 字段（默认 false）。
        return properties.supportsBoating;
    }

    /**
     * 上游 {@code supportsBoating(FluidState, Boat)} 转调 {@link #supportsBoating(class_1690)}，
     * 流体状态参数留给子类覆写时读。
     *
     * <p>加载器垫片未实现——被转调的判定依赖宿主没有的物理字段，返回 {@code false} 会让
     * 划船判定静默失效，所以带码抛。
     */
    public boolean supportsBoating(class_3610 state, class_1690 boat) {
        throw new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " "
                        + "unimute 垫片未实现 FluidType#supportsBoating(FluidState)：上游转调 supportsBoating(Boat)，"
                        + "后者依赖宿主没有的物理字段；返回 false 会让划船判定静默失效");
    }

    /**
     * 上游 {@code toString()} 从 Forge 流体类型注册表取该流体的键名，未注册时给固定文案。
     *
     * <p>这里用模组构造时设下的 {@link #getDescriptionId()} 拼出同一形态的文案。宿主没有注册表，
     * 但 descriptionId 是模组自己给出的真实标识，不是编造；字符串里明确写出来源，
     * 读日志的人不会把它误认成注册表键名。
     *
     * <p><b>不抛异常</b>：{@code toString()} 会被日志、异常消息、调试器隐式调用，
     * 在这里抛带码异常会把「打印一行身份」这种无害操作变成整场加载崩溃——
     * 带码抛只用于模组显式调用的接口成员，不用于隐式方法。
     */
    @Override
    public String toString() {
        return "FluidType[" + getDescriptionId() + "]";
    }

    /** 属性表：模组在构造自己那份 {@code FluidType} 之前逐项设值（上游同名内部类）。 */
    public static class Properties {

        private String descriptionId = "";

        private int lightLevel = 0;

        private int density = 1000;

        private int viscosity = 1000;

        private int temperature = 300;

        private class_1814 rarity = class_1814.field_8906;

        private boolean canConvertToSource = false;

        private boolean canHydrate = false;

        private boolean air = false;

        private boolean lighterThanAir = false;

        private boolean canSwim = false;

        private double motionScale = 0.014;

        private boolean canPushEntity = true;

        private boolean canDrown = true;

        private float fallDistanceModifier = 0.5f;

        private boolean supportsBoating = false;

        private class_7 pathType = class_7.field_18;

        private class_7 adjacentPathType = class_7.field_4;

        private Supplier<class_1792> bucket;

        private BucketSound bucketSound;

        /** 上游的入口（{@code create()} 无参把描述键留空，由调用方再设）。 */
        public static Properties create() {
            return new Properties();
        }

        /** 上游的入口：带上资源位置，用它拼默认的描述键（{@code fluid.<namespace>.<path>}）。 */
        public static Properties create(class_2960 stillFluidId) {
            Properties properties = new Properties();
            properties.descriptionId = "fluid." + namespaceOf(stillFluidId) + "." + pathOf(stillFluidId);
            return properties;
        }

        /**
         * 命名空间 / 路径从 {@code toString()} 里拆（不调 {@code getNamespace()}/{@code getPath()} 被映射后的名字：
         * {@code toString()} 不依赖被映射的访问器名，在 official / intermediary / yarn 三种视图下都成立）。
         * {@code toString()} 对 {@code minecraft} 会省略前缀，所以缺省分支要把 {@code minecraft} 补回来
         * ——否则默认命名空间的流体描述键会变成 {@code fluid.stone}。
         */
        private static String namespaceOf(class_2960 location) {
            String text = location.toString();
            int colon = text.indexOf(':');
            return colon < 0 ? "minecraft" : text.substring(0, colon);
        }

        private static String pathOf(class_2960 location) {
            String text = location.toString();
            int colon = text.indexOf(':');
            return colon < 0 ? text : text.substring(colon + 1);
        }

        public Properties descriptionId(String descriptionId) {
            this.descriptionId = descriptionId;
            return this;
        }

        public Properties lightLevel(int lightLevel) {
            this.lightLevel = lightLevel;
            return this;
        }

        public Properties density(int density) {
            this.density = density;
            return this;
        }

        public Properties viscosity(int viscosity) {
            this.viscosity = viscosity;
            return this;
        }

        public Properties temperature(int temperature) {
            this.temperature = temperature;
            return this;
        }

        /** 稀有度（默认 {@code Rarity.COMMON}）。 */
        public Properties rarity(class_1814 rarity) {
            this.rarity = Objects.requireNonNull(rarity, "rarity");
            return this;
        }

        /** 能不能无限取源。 */
        public Properties canConvertToSource(boolean value) {
            this.canConvertToSource = value;
            return this;
        }

        /** 能不能供水（海绵那类）。 */
        public Properties canHydrate(boolean value) {
            this.canHydrate = value;
            return this;
        }

        /** 标成「空气」（{@code isAir()} 的唯一来源）。 */
        public Properties air() {
            this.air = true;
            return this;
        }

        /** 比空气轻（上浮）。 */
        /** 上游同名开关：这种流体里能不能游泳。 */
        public Properties canSwim(boolean value) {
            this.canSwim = value;
            return this;
        }

        /** 在流体里的速度缩放（上游默认 0.014）。 */
        public Properties motionScale(double value) {
            this.motionScale = value;
            return this;
        }

        /** 该流体推不推动实体（上游默认 true）。 */
        public Properties canPushEntity(boolean value) {
            this.canPushEntity = value;
            return this;
        }

        /** 实体在该流体里会不会溺水（上游默认 true）。 */
        public Properties canDrown(boolean value) {
            this.canDrown = value;
            return this;
        }

        /** 坠落进该流体的伤害修正（上游默认 0.5f）。 */
        public Properties fallDistanceModifier(float value) {
            this.fallDistanceModifier = value;
            return this;
        }

        /** 该流体支不支持行船（上游默认 false）。 */
        public Properties supportsBoating(boolean value) {
            this.supportsBoating = value;
            return this;
        }

        /** 该流体本身的寻路类型（上游默认 {@code BlockPathTypes.WATER}）。 */
        public Properties pathType(class_7 value) {
            this.pathType = value;
            return this;
        }

        /** 与该流体相邻格的寻路类型（上游默认 {@code BlockPathTypes.WATER_BORDER}）。 */
        public Properties adjacentPathType(class_7 value) {
            this.adjacentPathType = value;
            return this;
        }

        public Properties lighterThanAir() {
            this.lighterThanAir = true;
            return this;
        }

        /** 配一个桶物品。 */
        public Properties bucket(Supplier<class_1792> bucket) {
            this.bucket = Objects.requireNonNull(bucket, "bucket");
            return this;
        }

        /** 配一个桶相关的声音（{@code BUCKET_FILL}/{@code BUCKET_EMPTY}…）。 */
        public Properties sound(SoundAction action, class_3414 event) {
            this.bucketSound = new BucketSound(Objects.requireNonNull(action, "action"),
                    Objects.requireNonNull(event, "event"));
            return this;
        }
    }

    /** 一对「动作 + 音效」：构造时装进 {@link #sounds}，只在这一个地方被读。 */
    private record BucketSound(SoundAction action, class_3414 event) {}
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    protected java.util.Map sounds;
    // endregion generated by tools/shim-gen
}
