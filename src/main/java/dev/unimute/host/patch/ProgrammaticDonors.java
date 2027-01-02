package dev.unimute.host.patch;

import static dev.unimute.boot.ForgeBackportAnchors.CREATIVE_MODE_TAB;
import static dev.unimute.boot.ForgeBackportAnchors.CREATIVE_MODE_TAB_BUILDER_OF_ROW;
import static dev.unimute.boot.ForgeBackportAnchors.CREATIVE_MODE_TAB_BUILDER_OF_ROW_DESC;
import static dev.unimute.boot.ForgeBackportAnchors.CREATIVE_MODE_TAB_ROW;
import static dev.unimute.boot.ForgeBackportAnchors.CREATIVE_MODE_TAB_ROW_DESC;
import static dev.unimute.boot.ForgeBackportAnchors.CREATIVE_MODE_TAB_ROW_TOP;
import static dev.unimute.boot.ForgeBackportAnchors.HOLDER;
import static dev.unimute.boot.ForgeBackportAnchors.HOLDER_IS;
import static dev.unimute.boot.ForgeBackportAnchors.HOLDER_REFERENCE;
import static dev.unimute.boot.ForgeBackportAnchors.HOLDER_REFERENCE_TYPE_DESC;
import static dev.unimute.boot.ForgeBackportAnchors.HOLDER_TAGS;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_KEY;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_KEY_DESC;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_LOCATION;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_LOCATION_ASSERT_VALID_PATH;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_LOCATION_BY_CHAR;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_LOCATION_COMPARE_TO;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_LOCATION_CTOR_DESC;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_LOCATION_DESC;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_LOCATION_IS_VALID_NAMESPACE;
import static dev.unimute.boot.ForgeBackportAnchors.RESOURCE_LOCATION_IS_VALID_PATH;
import static dev.unimute.boot.ForgeBackportAnchors.TAG_KEY_DESC;

import java.util.List;
import java.util.Optional;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 程序化生成的 donor：字节由我们按 ASM 造，<b>仍然走既有那条解析路径</b>（标签 → 字节），只是字节的来源
 * 不是入口 jar 里的条目。
 *
 * <p><b>为什么需要一档「程序化」。</b>补丁表里绝大多数行的体是从 Forge 的补丁字节里机械搬过来的，所以那批
 * donor 由 {@code preflight/host/ForgePatchDonorMain} 在构建期派生、随入口 jar 发布，名字写在产物自己的名表
 * {@code META-INF/unimute-patch-donors.map} 里。但有一条不是这样：
 * {@code net/minecraft/class_1886}（{@code EnchantmentCategory}）在 Forge 47.4.28 的 universal jar 里
 * <b>没有字节</b>（它只存在于 Forge 的补丁段，不随 universal jar 分发），派生器无从搬。这条只能由我们按
 * 签名把体写出来。
 *
 * <p><b>为什么不在运行期另开一条只给它走的路径。</b>另开一条路的后果是「表里有一行、补丁机制却不知道它从哪
 * 取字节」——症状与「这一行本来不用补」完全一样。这里的做法是：标签照样由 {@link ForgePatchMembers} 按名字
 * 解析，名表里有就从 jar 取，名表里没有就问本类；两种来源在同一次 {@code apply} 里汇合，调用方只看见
 * 「标签 → 字节」。
 *
 * <p><b>签名从哪来（如实写，别写成按上游 javap 核实）。</b>目标类与签名来自两条：
 * <ol>
 *   <li>真机的 {@code NoSuchMethodError} 错误串
 *       {@code net.minecraft.class_1886.create(java.lang.String, java.util.function.Predicate)}；</li>
 *   <li>本仓的 {@code libs/maps/mojmap-intermediary-a577a487.tiny} 里
 *       {@code net/minecraft/world/item/enchantment/EnchantmentCategory} ↔ {@code net/minecraft/class_1886}。
 *       交接文字里把它写成 {@code net.minecraft.world.item.Tier} 是<b>错的</b>：同一份映射表里
 *       {@code Tier} 不是这个 id，而且 {@code Tier} 在 1.20.1 上没有任何 {@code create}。</li>
 * </ol>
 * 体的语义按 ForgeJavaDocs（1.20.1，{@code EnchantmentCategory} 页）的方法表推断：Forge 给这个枚举补了
 * {@code private Predicate delegate} 字段与 {@code static create(String, Predicate<Item>)}，实例走
 * {@code canEnchant} 时用那个 delegate。<b>未按上游 javap 核实</b>——universal jar 里没有这份字节，
 * 我们读到的是 javadoc 的形状；真机复跑之前这条签名都算「待补核」。
 *
 * <p><b>为什么需要三个成员而不只是 {@code create}。</b>原版 {@code class_1886} 是
 * {@code ACC_ABSTRACT} 的枚举（14 个常量各带 body），基类的 {@code method_8177}（{@code canEnchant}）是
 * {@code ACC_ABSTRACT}——只补 {@code create} 的话，拿到的实例一调 {@code canEnchant} 就是
 * {@code AbstractMethodError}，症状出现在游戏里、指向模组。所以这一份 donor 同时给出：
 * <ul>
 *   <li>{@code delegate} 字段（delegate 存哪儿）；</li>
 *   <li>{@code <init>(String,int,Predicate)}（造实例要一条能设 delegate 的构造器）；</li>
 *   <li>{@code create}（造实例）；</li>
 *   <li>{@code method_8177} 的具体实现（替换基类那条抽象方法，读 {@code delegate}）。</li>
 * </ul>
 * 常量自己 override 了 {@code method_8177}，所以这次替换对 14 个既有常量没有影响。
 *
 * <p><b>目标类必须先摘掉 {@code ACC_ABSTRACT}（类级），{@code method_8177} 必须先摘掉
 * {@code ACC_ABSTRACT}（方法级）。</b>前者见 {@code host/ClassTransforms} 的白名单第一条，后者由
 * {@code ClassPatchAppender} 在「用有体的实现替换一条抽象方法」时自动摘除。两处都摘掉之后这份字节才是
 * 可定义的具体类。
 */
public final class ProgrammaticDonors {

    /** 目标原版类内部名：{@code EnchantmentCategory}（intermediary 名）。 */
    static final String ENCHANTMENT_CATEGORY_TARGET = "net/minecraft/class_1886";

    /** 这份 donor 的标签，与 {@code ForgeVanillaPatchTable} 该行的 {@code donorClass()} 逐字一致。 */
    public static final String ENCHANTMENT_CATEGORY = "dev/unimute/patch/donor/EnchantmentCategoryPatchDonor";

    /** 成员名与描述符：与补丁表那一行共用同一组常量，不许两边各写一份。 */
    static final String CREATE = "create";
    static final String CREATE_DESCRIPTOR =
            "(Ljava/lang/String;Ljava/util/function/Predicate;)Lnet/minecraft/class_1886;";
    static final String CAN_ENCHANT = "method_8177";
    static final String CAN_ENCHANT_DESCRIPTOR = "(Lnet/minecraft/class_1792;)Z";
    static final String DELEGATE = "delegate";
    static final String DELEGATE_DESCRIPTOR = "Ljava/util/function/Predicate;";
    static final String CONSTRUCTOR_DESCRIPTOR = "(Ljava/lang/String;ILjava/util/function/Predicate;)V";

    /** 目标原版类内部名：{@code LootContext}（intermediary 名）。 */
    static final String LOOT_CONTEXT_TARGET = "net/minecraft/class_47";

    /** 这份 donor 的标签，与 {@code ForgeVanillaPatchTable} 该行的 {@code donorClass()} 逐字一致。 */
    public static final String LOOT_CONTEXT = "dev/unimute/patch/donor/LootContextPatchDonor";

    static final String QUERIED_LOOT_TABLE_ID = "queriedLootTableId";
    static final String QUERIED_LOOT_TABLE_ID_DESCRIPTOR = RESOURCE_LOCATION_DESC;
    static final String GET_QUERIED_LOOT_TABLE_ID = "getQueriedLootTableId";
    static final String GET_QUERIED_LOOT_TABLE_ID_DESCRIPTOR = "()" + RESOURCE_LOCATION_DESC;
    static final String SET_QUERIED_LOOT_TABLE_ID = "setQueriedLootTableId";
    static final String SET_QUERIED_LOOT_TABLE_ID_DESCRIPTOR = "(" + RESOURCE_LOCATION_DESC + ")V";

    /** 空值兜底的来源：{@code LootTableIdCondition.UNKNOWN_LOOT_TABLE}（由补丁面的另一族提供）。 */
    static final String UNKNOWN_LOOT_TABLE_OWNER = "net/minecraftforge/common/loot/LootTableIdCondition";
    static final String UNKNOWN_LOOT_TABLE = "UNKNOWN_LOOT_TABLE";

    /** 目标原版类内部名：{@code ItemPredicate}（intermediary 名）。 */
    static final String ITEM_PREDICATE_TARGET = "net/minecraft/class_2073";

    /** 这份 donor 的标签，与 {@code ForgeVanillaPatchTable} 该行的 {@code donorClass()} 逐字一致。 */
    public static final String ITEM_PREDICATE = "dev/unimute/patch/donor/ItemPredicatePatchDonor";

    static final String ITEM_PREDICATE_REGISTER = "register";
    static final String ITEM_PREDICATE_REGISTER_DESCRIPTOR =
            "(Lnet/minecraft/class_2960;Ljava/util/function/Function;)V";
    static final String ITEM_PREDICATE_GET_PREDICATES = "getPredicates";
    static final String ITEM_PREDICATE_GET_PREDICATES_DESCRIPTOR = "()Ljava/util/Map;";
    static final String ITEM_PREDICATE_CUSTOM_PREDICATES = "custom_predicates";
    static final String ITEM_PREDICATE_UNMOD_PREDICATES = "unmod_predicates";
    static final String ITEM_PREDICATE_MAP_DESCRIPTOR = "Ljava/util/Map;";

    /** 目标原版类内部名：{@code Item$Properties}（intermediary 名，带 {@code $} 的嵌套类）。 */
    static final String ITEM_PROPERTIES_TARGET = "net/minecraft/class_1792$class_1793";

    /** 这份 donor 的标签，与 {@code ForgeVanillaPatchTable} 该行的 {@code donorClass()} 逐字一致。 */
    public static final String ITEM_PROPERTIES = "dev/unimute/patch/donor/ItemPropertiesPatchDonor";

    static final String CAN_REPAIR = "canRepair";
    static final String CAN_REPAIR_DESCRIPTOR = "Z";
    static final String SET_NO_REPAIR = "setNoRepair";
    static final String SET_NO_REPAIR_DESCRIPTOR = "()Lnet/minecraft/class_1792$class_1793;";

    /** 全部程序化 donor 的标签，顺序稳定。 */
    /** 目标原版类内部名：{@code ArgumentTypeInfos}（intermediary 名）。 */
    static final String ARGUMENT_TYPE_INFOS_TARGET = "net/minecraft/class_2316";

    /** 这份 donor 的标签，与 {@code ForgeVanillaPatchTable} 该行的 {@code donorClass()} 逐字一致。 */
    public static final String ARGUMENT_TYPE_INFOS = "dev/unimute/patch/donor/ArgumentTypeInfosPatchDonor";

    /** 原版已有的静态表：{@code ArgumentTypeInfos.BY_CLASS}（{@code private static final Map}）。 */
    static final String BY_CLASS = "field_10921";
    static final String BY_CLASS_DESCRIPTOR = "Ljava/util/Map;";

    static final String REGISTER_BY_CLASS = "registerByClass";
    static final String REGISTER_BY_CLASS_DESCRIPTOR =
            "(Ljava/lang/Class;Lnet/minecraft/class_2314;)Lnet/minecraft/class_2314;";

    /** 全部程序化 donor 的标签，顺序稳定。 */
    /** 目标原版类内部名：{@code MinecraftServer}（这一类在 1.20.1 里没有混淆名）。 */
    static final String SERVER_TARGET = "net/minecraft/server/MinecraftServer";

    /** 这份 donor 的标签，与 {@code ForgeVanillaPatchTable} 该行的 {@code donorClass()} 逐字一致。 */
    public static final String SERVER_TICK_TIME = "dev/unimute/patch/donor/MinecraftServerTickTimeDonor";

    /**
     * {@code MinecraftServer#getTickTime(Lnet/minecraft/class_5321;)[J}：上游按维度各一份计时数组，
     * 而原版 {@code MinecraftServer} 只有**一个** {@code public final long[] field_4573}。
     *
     * <p>体的处置（Captain 2026-12-17 批的 (a) 案）：**返回那唯一一个数组**，并在启动摘要打一行说明
     * 「对所有维度返回同一份」。理由：语料 0 引用，玩家拿到一份可用数组比拿到异常有用；但语义差必须响亮，
     * 不许静默——那一行由 {@code TickTimeMemberPatchTest} 钉住。
     */
    static final String GET_TICK_TIME = "getTickTime";
    static final String GET_TICK_TIME_DESCRIPTOR = "(" + RESOURCE_KEY_DESC + ")[J";
    /** 原版那唯一一个计时数组（{@code javap -p} 于 {@code libs/minecraft-1.20.1-intermediary.jar}）。 */
    static final String TICK_TIMES = "field_4573";
    static final String TICK_TIMES_DESCRIPTOR = "[J";

    /** 目标原版类内部名：{@code HopperBlockEntity}（{@code class_2614}）。 */
    static final String HOPPER_TARGET = "net/minecraft/class_2614";

    /** 这份 donor 的标签，与 {@code ForgeVanillaPatchTable} 该行的 {@code donorClass()} 逐字一致。 */
    public static final String HOPPER_LAST_UPDATE = "dev/unimute/patch/donor/HopperLastUpdateTimeDonor";

    /**
     * {@code HopperBlockEntity#getLastUpdateTime()J}。
     *
     * <p><b>落点是 {@code class_2614} 不是 {@code BlockEntity}（{@code class_2586}）</b>：交接清单写的是
     * BlockEntity，实测不是——Forge 产物面（`libs/forge-47.4.28-surface-*.tsv`，两代生成器一致）把这一行
     * 记在 `class_2614`，而 `class_2586` 上没有任何可读的 long 字段；补到 BlockEntity 只能凭空造值。
     */
    static final String GET_LAST_UPDATE_TIME = "getLastUpdateTime";
    static final String GET_LAST_UPDATE_TIME_DESCRIPTOR = "()J";
    /** 该类的 long 字段（{@code javap -p} 同一份产物）。 */
    static final String LAST_UPDATE_TIME = "field_12022";

    /** 能力成员（getCapability）三个族的 donor 标签：体是「取本实例的状态载体 + 转发」。 */
    public static final String CAPABILITY_ENTITY = "dev/unimute/patch/donor/CapabilityEntityDonor";
    public static final String CAPABILITY_BLOCK_ENTITY = "dev/unimute/patch/donor/CapabilityBlockEntityDonor";
    public static final String CAPABILITY_ITEM_STACK = "dev/unimute/patch/donor/CapabilityItemStackDonor";

    static final String CAPABILITY_STATE = "dev/unimute/host/patch/CapabilityMemberState";
    static final String CAPABILITY_PROVIDER = "Lnet/minecraftforge/common/capabilities/ICapabilityProvider;";
    static final String CAPABILITY_DESCRIPTOR = "Lnet/minecraftforge/common/capabilities/Capability;";
    static final String CAPABILITY_FACING = "Lnet/minecraft/class_2350;";
    static final String CAPABILITY_LAZY = "Lnet/minecraftforge/common/util/LazyOptional;";
    static final String PROVIDER_OWNER = "net/minecraftforge/common/capabilities/ICapabilityProvider";

    /** 目标原版类内部名：{@code Player}（{@code class_1657}）。 */
    static final String PLAYER_TARGET = "net/minecraft/class_1657";

    /**
     * 字段补丁的 donor 标签，与 {@code ForgeVanillaPatchTable} 该行的 {@code donorClass()} 逐字一致。
     *
     * <p><b>这一档的 donor 里只有字段、没有方法体</b>：上游补的是
     * {@code private net.minecraft.world.entity.Pose forcedPose}，字段没有体可搬，
     * 装配就是把「名字 + 描述符 + 上游那份访问标志」照抄到目标类上。
     */
    public static final String PLAYER_FORCED_POSE = "dev/unimute/patch/donor/PlayerForcedPoseDonor";

    /** 上游那个字段的名字与描述符（{@code net.minecraft.world.entity.Pose} ↔ {@code class_4050}）。 */
    static final String FORCED_POSE = "forcedPose";
    static final String FORCED_POSE_DESCRIPTOR = "Lnet/minecraft/class_4050;";

    /** 目标原版类内部名：{@code ExperienceOrb}（{@code class_1303}）。 */
    static final String EXPERIENCE_ORB_TARGET = "net/minecraft/class_1303";

    /**
     * 字段<b>替换</b>的 donor 标签：同一个槽、同一个描述符，只是把声明换成上游那份。
     *
     * <p>Forge 会放宽原版字段的访问标志（这里是 {@code private int} → {@code public int}），
     * 而在我们宿主里 {@code private} 那条照样在类上——不放宽，模组按 Forge 编译的 {@code GETFIELD}
     * 在第一次访问就是 {@code IllegalAccessError}。字段没有体，「替换」换的就是访问标志/签名/常量值。
     */
    public static final String EXPERIENCE_ORB_EXPERIENCE = "dev/unimute/patch/donor/ExperienceOrbExperienceFieldDonor";

    /** 上游那个字段的名字与描述符，以及上游放宽后的访问标志（{@code public}）。 */
    static final String EXPERIENCE = "field_6159";
    static final String EXPERIENCE_DESCRIPTOR = "I";
    static final int EXPERIENCE_ACCESS = Opcodes.ACC_PUBLIC;

    /** 上游补丁给 {@code ResourceLocation}（{@code class_2960}）新增的 6 个工厂/比较方法 donor 标签。 */
    public static final String RESOURCE_LOCATION_BACKPORTS =
            "dev/unimute/patch/donor/ResourceLocationBackportsDonor";

    /** 上游补丁给 {@code ResourceKey}（{@code class_5321}）新增的 {@code compareTo} 与 {@code equals} donor 标签。 */
    public static final String RESOURCE_KEY_COMPARABLE =
            "dev/unimute/patch/donor/ResourceKeyComparableDonor";

    /** 上游补丁给 {@code Holder}（{@code class_6880}）新增的 3 个 default 方法 donor 标签。 */
    public static final String HOLDER_SUPPLIER_DEFAULTS =
            "dev/unimute/patch/donor/HolderSupplierDefaultsDonor";

    /** 上游补丁给 {@code Holder.Reference}（{@code class_6880$class_6883}）新增 {@code getType()} 的 donor 标签。 */
    public static final String HOLDER_REFERENCE_TYPE =
            "dev/unimute/patch/donor/HolderReferenceTypeDonor";

    /**
     * 上游补丁给 {@code RecipeBookType}（{@code class_5421}）新增的 {@code create(String)} 与 {@code init()} 的
     * donor 标签。{@code create} 不照抄上游的 {@code throw new IllegalStateException("Enum not extended!")}：
     * 上游那行体由 Forge 的 {@code RuntimeEnumExtender} 在运行期整段改写成真正的「按名找/新建常量并登记」，
     * 本宿主没有插件流水线调它，所以这里生成的体直接调 {@code ExtensibleEnumSupport.create} 做同一件事。
     */
    public static final String RECIPE_BOOK_TYPE = "dev/unimute/patch/donor/RecipeBookTypePatchDonor";

    /** 上游补丁给 {@code RecipeBookSettings}（{@code class_5411}）新增的 {@code addTagsForType} 的 donor 标签。 */
    public static final String RECIPE_BOOK_SETTINGS = "dev/unimute/patch/donor/RecipeBookSettingsPatchDonor";

    /**
     * 上游补丁给 {@code CreativeModeTab}（{@code class_1761}）新增的 {@code public static Builder builder()}
     * 的 donor 标签。体走上游那一句 {@code new CreativeModeTab.Builder(Row.TOP, 0)}：原版两参工厂
     * {@code method_47307(Row, int)} 的字节体就是 {@code new Builder(row, pos)}，所以这里
     * {@code GETSTATIC Row.TOP(field_41049) → ICONST_0 → INVOKESTATIC method_47307 → ARETURN}，
     * 与原版类上直接 new Builder(Row.TOP, 0) 等价，不新增任何字段或构造器。
     */
    public static final String CREATIVE_MODE_TAB_BUILDER =
            "dev/unimute/patch/donor/CreativeModeTabBuilderDonor";

    /** 目标原版类内部名：{@code RecipeBookType}（intermediary 名）。 */
    static final String RECIPE_BOOK_TYPE_TARGET = "net/minecraft/class_5421";

    /** 目标原版类内部名：{@code RecipeBookSettings}（intermediary 名）。 */
    static final String RECIPE_BOOK_SETTINGS_TARGET = "net/minecraft/class_5411";

    /** 程序化 helper 的内部名：可扩展枚举运行期工厂（见 {@code dev.unimute.boot.ExtensibleEnumSupport}）。 */
    static final String EXTENSIBLE_ENUM_SUPPORT = "dev/unimute/boot/ExtensibleEnumSupport";

    /**
     * 「lambda 别名」两份 donor 的标签（成员名、描述符与体里引用的原版成员都在
     * {@link dev.unimute.inject.patch.ForgeVanillaPatchTable} 的 lambda 别名常量块里，本类只负责生成字节）。
     *
     * <p>体不是编的，是**照抄原版孪生方法**的指令：class_3898 的 {@code method_17219}（alias
     * {@code lambda$setViewDistance$0}，ForgeGradle 重编译编号所致）与 class_702 的
     * {@code method_18125}（alias {@code lambda$tick$8}）。落下去的是第二个名字、同一份体；
     * 原版调用链仍走孪生方法，模组的 mixin 注入到别名体上与注入到孪生体上等价。
     */
    public static final String CHUNK_MAP_VIEW_DISTANCE_LAMBDA =
            "dev/unimute/patch/donor/ChunkMapViewDistanceLambdaDonor";
    public static final String PARTICLE_ENGINE_TICK_LAMBDA =
            "dev/unimute/patch/donor/ParticleEngineTickLambdaDonor";

    /**
     * 上游补丁给 {@code LiquidBlock}（{@code class_2404}）新增的 Supplier 构造器、{@code getFluid()}、
     * {@code initFluidStateCache()} 与懒初始化版的 {@code getFluidState}（{@code method_9545}）的 donor 标签。
     *
     * <p>为什么必须补：Forge 47.4.28 的 {@code LiquidBlock.java.patch} 给原版类加了一条
     * {@code public LiquidBlock(Supplier<? extends FlowingFluid>, Properties)}（原版只有
     * {@code (FlowingFluid, Properties)} 一条），architectury-forge 的 {@code ArchitecturyLiquidBlock}
     * 与使用 Supplier 构造液态方块的 Forge 模组按它编译；缺这一条就是 {@code NoSuchMethodError}
     * （真机：create / Steam_Rails）。上游的构造器只存 supplier、{@code getFluid()} 返回
     * {@code supplier.get()}，{@code field_11279} 在 supplier 构造器里写 null；原版用旧构造器造的水/岩浆
     * 仍读 field_11279，所以这里 {@code getFluid()} 在 supplier 为空时回落读 field_11279（语义等价）。
     * {@code method_9545}（getFluidState）因原版构造器已经把 stateCache 填满、supplier 构造器留空，
     * 只在 stateCache 为空时懒初始化，而不是照抄上游客器 {@code fluidStateCacheInitialized} 的初值判定——
     * 否则旧构造器造出来的原版方块会因为标志恒假而把 9 个状态再追加一遍。
     */
    public static final String LIQUID_BLOCK = "dev/unimute/patch/donor/LiquidBlockPatchDonor";

    static final String LIQUID_BLOCK_TARGET_INTERNAL = "net/minecraft/class_2404";
    static final String LIQUID_BLOCK_BLOCK = "net/minecraft/class_2248";
    static final String LIQUID_BLOCK_FLUID = "field_11279";
    static final String LIQUID_BLOCK_FLUID_DESC = "Lnet/minecraft/class_3609;";
    static final String LIQUID_BLOCK_STATE_CACHE = "field_11276";
    static final String LIQUID_BLOCK_STATE_CACHE_DESC = "Ljava/util/List;";
    static final String LIQUID_BLOCK_LEVEL = "field_11278";
    static final String LIQUID_BLOCK_LEVEL_DESC = "Lnet/minecraft/class_2758;";
    static final String LIQUID_BLOCK_STATE_DEFINITION = "field_10647";
    static final String LIQUID_BLOCK_STATE_DEFINITION_DESC = "Lnet/minecraft/class_2689;";
    static final String LIQUID_BLOCK_PROPERTIES_DESC = "Lnet/minecraft/class_4970$class_2251;";
    static final String LIQUID_BLOCK_SUPPLIER = "supplier";
    static final String LIQUID_BLOCK_SUPPLIER_DESC = "Ljava/util/function/Supplier;";
    static final String LIQUID_BLOCK_CACHE_INITIALIZED = "fluidStateCacheInitialized";
    static final String LIQUID_BLOCK_SUPPLIER_CTOR_DESC =
            "(Ljava/util/function/Supplier;" + LIQUID_BLOCK_PROPERTIES_DESC + ")V";
    static final String LIQUID_BLOCK_GET_FLUID = "getFluid";
    static final String LIQUID_BLOCK_GET_FLUID_DESC = "()Lnet/minecraft/class_3609;";
    static final String LIQUID_BLOCK_GET_FLUID_STATE = "method_9545";
    static final String LIQUID_BLOCK_GET_FLUID_STATE_DESC =
            "(Lnet/minecraft/class_2680;)Lnet/minecraft/class_3610;";
    static final String LIQUID_BLOCK_INIT_CACHE = "initFluidStateCache";

    /** lambda 别名体的 EvictingQueue.create 描述符（1.20.1 原版字节实读，guava 随宿主装配）。 */
    static final String EVICTING_QUEUE_CREATE_DESCRIPTOR =
            "(I)Lcom/google/common/collect/EvictingQueue;";

    private static final List<String> LABELS = List.of(
            ENCHANTMENT_CATEGORY, LOOT_CONTEXT, ITEM_PROPERTIES, ITEM_PREDICATE, ARGUMENT_TYPE_INFOS,
            SERVER_TICK_TIME, HOPPER_LAST_UPDATE, PLAYER_FORCED_POSE, EXPERIENCE_ORB_EXPERIENCE,
            CAPABILITY_ENTITY, CAPABILITY_BLOCK_ENTITY, CAPABILITY_ITEM_STACK,
            RESOURCE_LOCATION_BACKPORTS, RESOURCE_KEY_COMPARABLE, HOLDER_SUPPLIER_DEFAULTS, HOLDER_REFERENCE_TYPE,
            RECIPE_BOOK_TYPE, RECIPE_BOOK_SETTINGS, CREATIVE_MODE_TAB_BUILDER,
            CHUNK_MAP_VIEW_DISTANCE_LAMBDA, PARTICLE_ENGINE_TICK_LAMBDA, LIQUID_BLOCK);

    private ProgrammaticDonors() {}

    /** 程序化 donor 的标签表：覆盖检查与自证行都读它，不各自写一份。 */
    public static List<String> labels() {
        return LABELS;
    }

    /**
     * 按标签取程序化字节。
     *
     * @param label 表里那一行的 {@code donorClass()}
     * @return 程序化字节；本类不认识这个标签时返回空（由调用方决定是「名表里有」还是「真的没有」）
     */
    public static Optional<byte[]> bytes(String label) {
        if (ENCHANTMENT_CATEGORY.equals(label)) {
            return Optional.of(enchantmentCategory());
        }
        if (LOOT_CONTEXT.equals(label)) {
            return Optional.of(lootContext());
        }
        if (ITEM_PROPERTIES.equals(label)) {
            return Optional.of(itemProperties());
        }
        if (ITEM_PREDICATE.equals(label)) {
            return Optional.of(itemPredicate());
        }
        if (ARGUMENT_TYPE_INFOS.equals(label)) {
            return Optional.of(argumentTypeInfos());
        }
        if (SERVER_TICK_TIME.equals(label)) {
            return Optional.of(serverTickTime());
        }
        if (HOPPER_LAST_UPDATE.equals(label)) {
            return Optional.of(hopperLastUpdateTime());
        }
        if (PLAYER_FORCED_POSE.equals(label)) {
            return Optional.of(playerForcedPose());
        }
        if (EXPERIENCE_ORB_EXPERIENCE.equals(label)) {
            return Optional.of(experienceOrbExperience());
        }
        if (CAPABILITY_ENTITY.equals(label)) {
            return Optional.of(capabilityDonor(CAPABILITY_ENTITY, "forEntity"));
        }
        if (CAPABILITY_BLOCK_ENTITY.equals(label)) {
            return Optional.of(capabilityDonor(CAPABILITY_BLOCK_ENTITY, "forBlockEntity"));
        }
        if (CAPABILITY_ITEM_STACK.equals(label)) {
            return Optional.of(capabilityDonor(CAPABILITY_ITEM_STACK, "forItemStack"));
        }
        if (RESOURCE_LOCATION_BACKPORTS.equals(label)) {
            return Optional.of(resourceLocationBackports());
        }
        if (RESOURCE_KEY_COMPARABLE.equals(label)) {
            return Optional.of(resourceKeyComparable());
        }
        if (HOLDER_SUPPLIER_DEFAULTS.equals(label)) {
            return Optional.of(holderSupplierDefaults());
        }
        if (HOLDER_REFERENCE_TYPE.equals(label)) {
            return Optional.of(holderReferenceType());
        }
        if (RECIPE_BOOK_TYPE.equals(label)) {
            return Optional.of(recipeBookType());
        }
        if (RECIPE_BOOK_SETTINGS.equals(label)) {
            return Optional.of(recipeBookSettings());
        }
        if (CREATIVE_MODE_TAB_BUILDER.equals(label)) {
            return Optional.of(creativeModeTabBuilder());
        }
        if (CHUNK_MAP_VIEW_DISTANCE_LAMBDA.equals(label)) {
            return Optional.of(chunkMapViewDistanceLambda());
        }
        if (PARTICLE_ENGINE_TICK_LAMBDA.equals(label)) {
            return Optional.of(particleEngineTickLambda());
        }
        if (LIQUID_BLOCK.equals(label)) {
            return Optional.of(liquidBlock());
        }
        return Optional.empty();
    }

    /**
     * {@code Holder.Reference#getType()} donor：上游 Holder.java.patch 内嵌类段新增
     * {@code public Type getType() { return this.type; }}。原版字段 {@code field_36451} 经 tiny 映射
     * （第 23131 行 f Lnet/minecraft/core/Holder$Reference$Type; type field_36451）核实即 {@code type}。
     */
    static byte[] holderReferenceType() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOLDER_REFERENCE_TYPE, null,
                "java/lang/Object", null);
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC, "getType",
                "()" + HOLDER_REFERENCE_TYPE_DESC, null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, HOLDER_REFERENCE, "field_36451",
                HOLDER_REFERENCE_TYPE_DESC);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static final String RL_TARGET = RESOURCE_LOCATION;
    private static final String RK_TARGET = RESOURCE_KEY;
    private static final String HOLDER_TARGET = HOLDER;
    private static final String RL_DESC = RESOURCE_LOCATION_DESC;
    private static final String STRING_DESC = "Ljava/lang/String;";

    /**
     * {@code ResourceLocation}（{@code class_2960}）的 6 个上游新增静态/实例方法 donor。
     *
     * <p>逐条对应上游 MinecraftForge 提交 {@code 732411cb9953fa28bf2a4c6bcd40963688d23a75} 的
     * {@code patches/minecraft/net/minecraft/resources/ResourceLocation.java.patch}：
     * {@code fromNamespaceAndPath} / {@code parse} / {@code withDefaultNamespace} / {@code bySeparator} /
     * {@code tryBySeparator} / {@code compareNamespaced}。只调原版类自身已有的字段、构造器与私有校验方法
     * （成员名已按 {@code minecraft-1.20.1-intermediary.jar} 逐个 javap 核对），不往类里加新字段。
     */
    static byte[] resourceLocationBackports() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, RESOURCE_LOCATION_BACKPORTS, null,
                "java/lang/Object", null);

        // public static ResourceLocation fromNamespaceAndPath(String namespace, String path)
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "fromNamespaceAndPath",
                "(" + STRING_DESC + STRING_DESC + ")" + RL_DESC, null, null);
        m.visitCode();
        m.visitTypeInsn(Opcodes.NEW, RL_TARGET);
        m.visitInsn(Opcodes.DUP);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, RL_TARGET, "<init>",
                "(" + STRING_DESC + STRING_DESC + ")V", false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        // public static ResourceLocation parse(String location)
        m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "parse",
                "(" + STRING_DESC + ")" + RL_DESC, null, null);
        m.visitCode();
        m.visitTypeInsn(Opcodes.NEW, RL_TARGET);
        m.visitInsn(Opcodes.DUP);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, RL_TARGET, "<init>", "(" + STRING_DESC + ")V", false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        // public static ResourceLocation withDefaultNamespace(String path)
        // 上游体：new ResourceLocation(DEFAULT_NAMESPACE, assertValidPath(DEFAULT_NAMESPACE, path), null)
        m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "withDefaultNamespace",
                "(" + STRING_DESC + ")" + RL_DESC, null, null);
        m.visitCode();
        m.visitTypeInsn(Opcodes.NEW, RL_TARGET);
        m.visitInsn(Opcodes.DUP);
        m.visitFieldInsn(Opcodes.GETSTATIC, RL_TARGET, "field_33381", STRING_DESC);
        m.visitFieldInsn(Opcodes.GETSTATIC, RL_TARGET, "field_33381", STRING_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, RL_TARGET, RESOURCE_LOCATION_ASSERT_VALID_PATH,
                "(" + STRING_DESC + STRING_DESC + ")" + STRING_DESC, false);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, RL_TARGET, "<init>",
                RESOURCE_LOCATION_CTOR_DESC, false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        // public static ResourceLocation bySeparator(String location, char separator)
        // 上游体：return of(location, separator);
        m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "bySeparator",
                "(" + STRING_DESC + "C)" + RL_DESC, null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, RL_TARGET, RESOURCE_LOCATION_BY_CHAR,
                "(" + STRING_DESC + "C)" + RL_DESC, false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        // public static ResourceLocation tryBySeparator(String location, char separator)
        // 每个跳转标签只有单一跳入源、跳转处操作数栈为空，F_FULL 局部变量槽与真实执行态一一对应：
        // slot0=location(String), slot1=separator(int), slot2=i(int), slot3=s(String), slot4=s1(String)。
        m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tryBySeparator",
                "(" + STRING_DESC + "C)" + RL_DESC, null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "indexOf", "(I)I", false);
        m.visitVarInsn(Opcodes.ISTORE, 2);

        Label noSeparator = new Label();
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitJumpInsn(Opcodes.IFLT, noSeparator);

        // i >= 0：String s = location.substring(i + 1);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IADD);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "substring",
                "(I)" + STRING_DESC, false);
        m.visitVarInsn(Opcodes.ASTORE, 3);

        // if (!isValidPath(s)) return null;
        Label pathValid = new Label();
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, RL_TARGET, RESOURCE_LOCATION_IS_VALID_PATH, "(" + STRING_DESC + ")Z", false);
        m.visitJumpInsn(Opcodes.IFNE, pathValid);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ARETURN);

        m.visitLabel(pathValid);
        m.visitFrame(Opcodes.F_FULL, 4, new Object[] {"java/lang/String", Opcodes.INTEGER, Opcodes.INTEGER,
                "java/lang/String"}, 0, new Object[0]);
        Label iNonZero = new Label();
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitJumpInsn(Opcodes.IFNE, iNonZero);

        // i == 0：return new ResourceLocation(DEFAULT_NAMESPACE, s, null);
        m.visitTypeInsn(Opcodes.NEW, RL_TARGET);
        m.visitInsn(Opcodes.DUP);
        m.visitFieldInsn(Opcodes.GETSTATIC, RL_TARGET, "field_33381", STRING_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, RL_TARGET, "<init>",
                RESOURCE_LOCATION_CTOR_DESC, false);
        m.visitInsn(Opcodes.ARETURN);

        m.visitLabel(iNonZero);
        m.visitFrame(Opcodes.F_FULL, 4, new Object[] {"java/lang/String", Opcodes.INTEGER, Opcodes.INTEGER,
                "java/lang/String"}, 0, new Object[0]);
        // String s1 = location.substring(0, i); if (!isValidNamespace(s1)) return null;
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "substring", "(II)" + STRING_DESC, false);
        m.visitVarInsn(Opcodes.ASTORE, 4);
        Label nsValid = new Label();
        m.visitVarInsn(Opcodes.ALOAD, 4);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, RL_TARGET, RESOURCE_LOCATION_IS_VALID_NAMESPACE, "(" + STRING_DESC + ")Z", false);
        m.visitJumpInsn(Opcodes.IFNE, nsValid);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ARETURN);

        m.visitLabel(nsValid);
        m.visitFrame(Opcodes.F_FULL, 5, new Object[] {"java/lang/String", Opcodes.INTEGER, Opcodes.INTEGER,
                "java/lang/String", "java/lang/String"}, 0, new Object[0]);
        // return new ResourceLocation(s1, s, null);
        m.visitTypeInsn(Opcodes.NEW, RL_TARGET);
        m.visitInsn(Opcodes.DUP);
        m.visitVarInsn(Opcodes.ALOAD, 4);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, RL_TARGET, "<init>",
                RESOURCE_LOCATION_CTOR_DESC, false);
        m.visitInsn(Opcodes.ARETURN);

        m.visitLabel(noSeparator);
        m.visitFrame(Opcodes.F_FULL, 2, new Object[] {"java/lang/String", Opcodes.INTEGER}, 0, new Object[0]);
        // i < 0：return isValidPath(location) ? new ResourceLocation(DEFAULT_NAMESPACE, location, null) : null;
        Label locPathValid = new Label();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, RL_TARGET, RESOURCE_LOCATION_IS_VALID_PATH, "(" + STRING_DESC + ")Z", false);
        m.visitJumpInsn(Opcodes.IFNE, locPathValid);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ARETURN);

        m.visitLabel(locPathValid);
        m.visitFrame(Opcodes.F_FULL, 2, new Object[] {"java/lang/String", Opcodes.INTEGER}, 0, new Object[0]);
        m.visitTypeInsn(Opcodes.NEW, RL_TARGET);
        m.visitInsn(Opcodes.DUP);
        m.visitFieldInsn(Opcodes.GETSTATIC, RL_TARGET, "field_33381", STRING_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, RL_TARGET, "<init>",
                RESOURCE_LOCATION_CTOR_DESC, false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        // public int compareNamespaced(ResourceLocation other)
        // 上游体：int ret = this.namespace.compareTo(other.namespace);
        //         return ret != 0 ? ret : this.path.compareTo(other.path);
        m = writer.visitMethod(Opcodes.ACC_PUBLIC, "compareNamespaced", "(" + RL_DESC + ")I", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, RL_TARGET, "field_13353", STRING_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, RL_TARGET, "field_13353", STRING_DESC);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "compareTo", "(" + STRING_DESC + ")I", false);
        m.visitVarInsn(Opcodes.ISTORE, 2);
        Label retNonZero = new Label();
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitJumpInsn(Opcodes.IFNE, retNonZero);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, RL_TARGET, "field_13355", STRING_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, RL_TARGET, "field_13355", STRING_DESC);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "compareTo", "(" + STRING_DESC + ")I", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(retNonZero);
        m.visitFrame(Opcodes.F_FULL, 3, new Object[] {RL_TARGET, RL_TARGET, Opcodes.INTEGER}, 0, new Object[0]);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code ResourceKey}（{@code class_5321}）的 {@code compareTo}（含桥方法）与 {@code equals} donor。
     *
     * <p>逐条对应上游 {@code patches/minecraft/net/minecraft/resources/ResourceKey.java.patch}（同一上游提交
     * {@code 732411cb9953fa28bf2a4c6bcd40963688d23a75}）。上游还给该类声明 {@code implements Comparable<ResourceKey<?>>}，
     * 接口注入由 {@code InterfaceInjection} 走接口名单（{@code declaredBy} 为该类自身），此处方法体只读原版已有的
     * {@code field_25137}（registryName）与 {@code field_25138}（location）两个字段。
     */
    static byte[] resourceKeyComparable() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, RESOURCE_KEY_COMPARABLE, null,
                "java/lang/Object", null);

        // public int compareTo(ResourceKey other)
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC, "compareTo",
                "(" + RK_DESC + ")I", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, RK_TARGET, "field_25137", RL_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, RK_TARGET, "field_25137", RL_DESC);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, RL_TARGET, RESOURCE_LOCATION_COMPARE_TO, "(" + RL_DESC + ")I", false);
        m.visitVarInsn(Opcodes.ISTORE, 2);
        Label useLocation = new Label();
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitJumpInsn(Opcodes.IFEQ, useLocation);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(useLocation);
        m.visitFrame(Opcodes.F_FULL, 3, new Object[] {RK_TARGET, RK_TARGET, Opcodes.INTEGER}, 0, new Object[0]);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, RK_TARGET, "field_25138", RL_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, RK_TARGET, "field_25138", RL_DESC);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, RL_TARGET, RESOURCE_LOCATION_COMPARE_TO, "(" + RL_DESC + ")I", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        // 桥方法：public synthetic bridge int compareTo(Object other)
        m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC, "compareTo",
                "(Ljava/lang/Object;)I", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitTypeInsn(Opcodes.CHECKCAST, RK_TARGET);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, RK_TARGET, "compareTo", "(" + RK_DESC + ")I", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        // public boolean equals(Object obj)
        m = writer.visitMethod(Opcodes.ACC_PUBLIC, "equals", "(Ljava/lang/Object;)Z", null, null);
        m.visitCode();
        Label sameRef = new Label();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitJumpInsn(Opcodes.IF_ACMPEQ, sameRef);
        Label isKey = new Label();
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitTypeInsn(Opcodes.INSTANCEOF, RK_TARGET);
        m.visitJumpInsn(Opcodes.IFNE, isKey);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.IRETURN);

        m.visitLabel(isKey);
        m.visitFrame(Opcodes.F_FULL, 2, new Object[] {RK_TARGET, "java/lang/Object"}, 0, new Object[0]);
        Label notEqual = new Label();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, RK_TARGET, "field_25138", RL_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitTypeInsn(Opcodes.CHECKCAST, RK_TARGET);
        m.visitFieldInsn(Opcodes.GETFIELD, RK_TARGET, "field_25138", RL_DESC);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "equals", "(Ljava/lang/Object;)Z", false);
        m.visitJumpInsn(Opcodes.IFEQ, notEqual);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, RK_TARGET, "field_25137", RL_DESC);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitTypeInsn(Opcodes.CHECKCAST, RK_TARGET);
        m.visitFieldInsn(Opcodes.GETFIELD, RK_TARGET, "field_25137", RL_DESC);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "equals", "(Ljava/lang/Object;)Z", false);
        m.visitInsn(Opcodes.IRETURN);

        m.visitLabel(notEqual);
        m.visitFrame(Opcodes.F_FULL, 2, new Object[] {RK_TARGET, "java/lang/Object"}, 0, new Object[0]);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.IRETURN);

        m.visitLabel(sameRef);
        m.visitFrame(Opcodes.F_FULL, 2, new Object[] {RK_TARGET, "java/lang/Object"}, 0, new Object[0]);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static final String RK_DESC = RESOURCE_KEY_DESC;

    /**
     * {@code Holder}（{@code class_6880}）的 3 个 default 方法 donor（上游 Holder.java.patch 新增在 Holder 自身）：
     * {@code get()}（同 {@code value()}）、{@code getTagKeys()}（同 {@code tags()}）、{@code containsTag(TagKey)}（同 {@code is(TagKey)}）。
     * 方法 access 为 {@code ACC_PUBLIC}（接口里非抽象非静态即有 Code 的 default 方法），原样由 ClassPatchAppender 拷入接口。
     */
    static byte[] holderSupplierDefaults() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOLDER_SUPPLIER_DEFAULTS, null,
                "java/lang/Object", null);

        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC, "containsTag", "(" + TAG_KEY_DESC + ")Z", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, HOLDER_TARGET, HOLDER_IS, "(" + TAG_KEY_DESC + ")Z", true);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        m = writer.visitMethod(Opcodes.ACC_PUBLIC, "getTagKeys", "()Ljava/util/stream/Stream;", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, HOLDER_TARGET, HOLDER_TAGS, "()Ljava/util/stream/Stream;", true);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        m = writer.visitMethod(Opcodes.ACC_PUBLIC, "get", "()Ljava/lang/Object;", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, HOLDER_TARGET, "comp_349", "()Ljava/lang/Object;", true);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code RecipeBookType}（{@code class_5421}）的 {@code create(String)} 与 {@code init()}：
     * 上游 patch 给这个枚举加了 {@code implements IExtensibleEnum}（接口注入表已登记）、
     * {@code static create(String)} 与 {@code init()}。
     *
     * <p>{@code create} 的体调 {@code ExtensibleEnumSupport.create}（按名找已有常量，没有就 new 一个并挂进
     * {@code $VALUES}、清枚举缓存、调 {@code init()}）；{@code init} 的体调
     * {@code ExtensibleEnumSupport.recipeBookInit} 把两个标签登记进 {@code RecipeBookSettings} 的标签表。
     */
    static byte[] recipeBookType() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, RECIPE_BOOK_TYPE, null,
                "java/lang/Object", null);

        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "create",
                "(Ljava/lang/String;)Lnet/minecraft/class_5421;", null, null);
        m.visitCode();
        m.visitLdcInsn(Type.getObjectType(RECIPE_BOOK_TYPE_TARGET));
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, EXTENSIBLE_ENUM_SUPPORT, "create",
                "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;", false);
        m.visitTypeInsn(Opcodes.CHECKCAST, RECIPE_BOOK_TYPE_TARGET);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        m = writer.visitMethod(Opcodes.ACC_PUBLIC, "init", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitLdcInsn(Type.getObjectType(RECIPE_BOOK_SETTINGS_TARGET));
        m.visitLdcInsn("field_25735");
        m.visitMethodInsn(Opcodes.INVOKESTATIC, EXTENSIBLE_ENUM_SUPPORT, "recipeBookInit",
                "(Ljava/lang/Object;Ljava/lang/Class;Ljava/lang/String;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code RecipeBookSettings}（{@code class_5411}）的 {@code addTagsForType(RecipeBookType, String, String)}：
     * 上游 patch 把静态标签表 {@code field_25735} 从 ImmutableMap 换成可变 HashMap 并加了这个静态方法。
     * 这里方法体调 {@code ExtensibleEnumSupport.addRecipeBookTags}——它在写入时把不可变表复制成可变表再换掉引用，
     * 所以不需要单独再生成一份字段替换 donor。
     */
    static byte[] recipeBookSettings() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, RECIPE_BOOK_SETTINGS, null,
                "java/lang/Object", null);

        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "addTagsForType",
                "(Lnet/minecraft/class_5421;Ljava/lang/String;Ljava/lang/String;)V", null, null);
        m.visitCode();
        m.visitLdcInsn(Type.getObjectType(RECIPE_BOOK_SETTINGS_TARGET));
        m.visitLdcInsn("field_25735");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitVarInsn(Opcodes.ALOAD, 2);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, EXTENSIBLE_ENUM_SUPPORT, "addRecipeBookTags",
                "(Ljava/lang/Class;Ljava/lang/String;Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code CreativeModeTab}（{@code class_1761}）的 {@code public static Builder builder()}：
     * 上游 Forge 47.4.28 的 {@code CreativeModeTab.java.patch} 把它加在类上，体是
     * {@code return new CreativeModeTab.Builder(Row.TOP, 0);}。
     *
     * <p>体不自己 {@code NEW class_1761$class_7913}：原版两参工厂 {@code method_47307(Row, int)} 的字节体
     * （{@code new Builder; dup; aload_0; iload_1; invokespecial <init>(Row,int); areturn}）就是
     * {@code new Builder(row, pos)}。所以这里 {@code GETSTATIC Row.TOP → ICONST_0 →
     * INVOKESTATIC method_47307 → ARETURN}，语义与上游那一句逐项相同，且只引用原版已有成员：
     * <ul>
     *   <li>{@code Row.TOP} = {@code class_1761$class_7915.field_41049}：枚举 {@code <clinit>} 里紧跟在
     *       {@code ldc "TOP"} 之后 {@code putstatic} 的那个字段（intermediary jar 反汇编实读）；</li>
     *   <li>{@code method_47307(CreativeModeTab$Row, int)CreativeModeTab$Builder}：javap 实读的静态方法。</li>
     * </ul>
     *
     * <p>成员名 {@code builder} 是 Forge 后加的、没有 intermediary/SRG 名，保持原名（模组字节引用的就是它）；
     * 描述符的返回类型是 {@code class_1761$class_7913}（{@code CreativeModeTab$Builder}），与原版
     * {@code method_47307} 的返回类型同一个类。访问标志 {@code public static} 照上游声明抄。
     * 体线性无分支，不需要显式帧。
     */
    static byte[] creativeModeTabBuilder() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                CREATIVE_MODE_TAB_BUILDER, null, "java/lang/Object", null);
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                ForgeVanillaPatchTable.CREATIVE_MODE_TAB_BUILDER_NAME,
                ForgeVanillaPatchTable.CREATIVE_MODE_TAB_BUILDER_DESCRIPTOR, null, null);
        m.visitCode();
        m.visitFieldInsn(Opcodes.GETSTATIC, CREATIVE_MODE_TAB_ROW, CREATIVE_MODE_TAB_ROW_TOP,
                CREATIVE_MODE_TAB_ROW_DESC);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, CREATIVE_MODE_TAB, CREATIVE_MODE_TAB_BUILDER_OF_ROW,
                CREATIVE_MODE_TAB_BUILDER_OF_ROW_DESC, false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code ChunkMap}（{@code class_3898}）的 lambda 别名 donor：成员 {@code lambda$setViewDistance$0}，
     * 体逐指令照抄原版孪生方法 {@code method_17219}（acc=4098，private|synthetic 实例方法）。
     *
     * <p>体的指令序列（反汇编实读，成员名取 {@link ForgeVanillaPatchTable} 的 lambda 别名常量块）：
     * {@code SectionPos sp = player.getLastSectionPos();
     * boolean wasLoaded = isChunkInRange(pos.x, pos.z, sp.x(), sp.z(), viewDistance);
     * boolean stillLoaded = isChunkInRange(pos.x, pos.z, sp.x(), sp.z(), this.viewDistance);
     * this.updateChunkTracking(player, pos, packetCache, wasLoaded, stillLoaded);}
     *
     * <p>体是线性的（没有任何跳转），按 {@link dev.unimute.inject.patch.ClassPatchAppender} 的帧策略
     * 不需要显式 {@code visitFrame}。局部变量槽与描述符一一对应：slot0=this、slot1=pos、slot2=viewDistance、
     * slot3=packetCache、slot4=player、slot5=sp、slot6/slot7=两次判定。访问标志照孪生方法那份抄——
     * mixin 注入器对 private synthetic 目标的注入形态与 Forge 运行时一致。
     */
    static byte[] chunkMapViewDistanceLambda() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                CHUNK_MAP_VIEW_DISTANCE_LAMBDA, null, "java/lang/Object", null);
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC,
                ForgeVanillaPatchTable.VIEW_DISTANCE_LAMBDA_ALIAS,
                ForgeVanillaPatchTable.VIEW_DISTANCE_LAMBDA_ALIAS_DESCRIPTOR, null, null);
        m.visitCode();
        // SectionPos sp = player.getLastSectionPos();
        m.visitVarInsn(Opcodes.ALOAD, 4);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ForgeVanillaPatchTable.SERVER_PLAYER_INTERNAL,
                ForgeVanillaPatchTable.GET_LAST_SECTION_POS,
                ForgeVanillaPatchTable.GET_LAST_SECTION_POS_DESCRIPTOR, false);
        m.visitVarInsn(Opcodes.ASTORE, 5);
        // boolean wasLoaded = isChunkInRange(pos.x, pos.z, sp.x(), sp.z(), viewDistance);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, ForgeVanillaPatchTable.CHUNK_POS_INTERNAL,
                ForgeVanillaPatchTable.CHUNK_POS_X, "I");
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, ForgeVanillaPatchTable.CHUNK_POS_INTERNAL,
                ForgeVanillaPatchTable.CHUNK_POS_Z, "I");
        m.visitVarInsn(Opcodes.ALOAD, 5);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ForgeVanillaPatchTable.SECTION_POS_INTERNAL,
                ForgeVanillaPatchTable.SECTION_POS_GET_X, "()I", false);
        m.visitVarInsn(Opcodes.ALOAD, 5);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ForgeVanillaPatchTable.SECTION_POS_INTERNAL,
                ForgeVanillaPatchTable.SECTION_POS_GET_Z, "()I", false);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, ForgeVanillaPatchTable.CHUNK_MAP_INTERNAL,
                ForgeVanillaPatchTable.IS_CHUNK_IN_RANGE, "(IIIII)Z", false);
        m.visitVarInsn(Opcodes.ISTORE, 6);
        // boolean stillLoaded = isChunkInRange(pos.x, pos.z, sp.x(), sp.z(), this.viewDistance);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, ForgeVanillaPatchTable.CHUNK_POS_INTERNAL,
                ForgeVanillaPatchTable.CHUNK_POS_X, "I");
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, ForgeVanillaPatchTable.CHUNK_POS_INTERNAL,
                ForgeVanillaPatchTable.CHUNK_POS_Z, "I");
        m.visitVarInsn(Opcodes.ALOAD, 5);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ForgeVanillaPatchTable.SECTION_POS_INTERNAL,
                ForgeVanillaPatchTable.SECTION_POS_GET_X, "()I", false);
        m.visitVarInsn(Opcodes.ALOAD, 5);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ForgeVanillaPatchTable.SECTION_POS_INTERNAL,
                ForgeVanillaPatchTable.SECTION_POS_GET_Z, "()I", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, ForgeVanillaPatchTable.CHUNK_MAP_INTERNAL,
                ForgeVanillaPatchTable.VIEW_DISTANCE_FIELD, "I");
        m.visitMethodInsn(Opcodes.INVOKESTATIC, ForgeVanillaPatchTable.CHUNK_MAP_INTERNAL,
                ForgeVanillaPatchTable.IS_CHUNK_IN_RANGE, "(IIIII)Z", false);
        m.visitVarInsn(Opcodes.ISTORE, 7);
        // this.updateChunkTracking(player, pos, packetCache, wasLoaded, stillLoaded);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 4);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitVarInsn(Opcodes.ILOAD, 6);
        m.visitVarInsn(Opcodes.ILOAD, 7);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ForgeVanillaPatchTable.CHUNK_MAP_INTERNAL,
                ForgeVanillaPatchTable.UPDATE_CHUNK_TRACKING,
                ForgeVanillaPatchTable.UPDATE_CHUNK_TRACKING_DESCRIPTOR, false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code ParticleEngine}（{@code class_702}）的 lambda 别名 donor：成员 {@code lambda$tick$8}，
     * 体逐指令照抄原版孪生方法 {@code method_18125}（acc=4106，private|static|synthetic，体 7 字节）：
     * {@code return EvictingQueue.create(16384);}
     *
     * <p>16384 是原版常量池里那条 {@code sipush} 的实读值；{@code EvictingQueue.create} 的描述符
     * 也按原版那条 {@code invokestatic} 逐字抄（返回的是 {@code EvictingQueue} 不是 {@code Queue}），
     * {@code ARETURN} 对着声明的 {@code Queue} 返回类型通过校验（guava 随宿主装配）。
     * 体线性、无跳转，不需要显式帧。
     */
    static byte[] particleEngineTickLambda() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                PARTICLE_ENGINE_TICK_LAMBDA, null, "java/lang/Object", null);
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                ForgeVanillaPatchTable.TICK_LAMBDA_ALIAS,
                ForgeVanillaPatchTable.TICK_LAMBDA_ALIAS_DESCRIPTOR, null, null);
        m.visitCode();
        m.visitIntInsn(Opcodes.SIPUSH, 16384);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "com/google/common/collect/EvictingQueue", "create",
                EVICTING_QUEUE_CREATE_DESCRIPTOR, false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code EnchantmentCategory} 这一条 donor 的字节。
     *
     * <p>每次调用重新生成：产物是纯函数的输出（没有时间戳、没有哈希表遍历序），重复生成逐字节相同，
     * 而缓存一份可变字节数组会给调用方留下「改了一半」的机会。
     */
    static byte[] enchantmentCategory() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                ENCHANTMENT_CATEGORY, null, "java/lang/Enum", null);
        writer.visitField(Opcodes.ACC_PRIVATE, DELEGATE, DELEGATE_DESCRIPTOR, null, null).visitEnd();
        constructor(writer);
        create(writer);
        canEnchant(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code <init>(String,int,Predicate)}：枚举的构造器必须先调 {@code java/lang/Enum.<init>(String,int)}，
     * 再把 delegate 存进字段。
     *
     * <p>{@code String}/{@code int} 两个参数是 {@code java.lang.Enum} 的约定（名字与序数）；被搬进目标类之后
     * 目标类自己的 {@code class_1886$N} 常量也走同一个父构造器，所以这条不需要任何额外变换。
     */
    private static void constructor(ClassWriter writer) {
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PRIVATE, "<init>", CONSTRUCTOR_DESCRIPTOR, null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitVarInsn(Opcodes.ALOAD, 1);
        ctor.visitVarInsn(Opcodes.ILOAD, 2);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Enum", "<init>",
                "(Ljava/lang/String;I)V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitVarInsn(Opcodes.ALOAD, 3);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, ENCHANTMENT_CATEGORY, DELEGATE, DELEGATE_DESCRIPTOR);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
    }

    /**
     * {@code static create(String name, Predicate<Item> delegate)}：
     * {@code new EnchantmentCategory(name, values().length, delegate)}。
     *
     * <p>序数取 {@code values().length} 而不是另存一个计数器：枚举里新加的常量不进 {@code $VALUES}
     * （Forge 的可扩展枚举也是这样），但序数至少不与既有 14 个常量撞。名字由 {@code Enum} 的构造器设成
     * 调用方给的那个串，所以 {@code name()} 读得回来——这是这条用例要断言的取值之一。
     */
    private static void create(ClassWriter writer) {
        MethodVisitor create = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                CREATE, CREATE_DESCRIPTOR, null, null);
        create.visitCode();
        create.visitTypeInsn(Opcodes.NEW, ENCHANTMENT_CATEGORY);
        create.visitInsn(Opcodes.DUP);
        create.visitVarInsn(Opcodes.ALOAD, 0);
        create.visitMethodInsn(Opcodes.INVOKESTATIC, ENCHANTMENT_CATEGORY, "values",
                "()[Lnet/minecraft/class_1886;", false);
        create.visitInsn(Opcodes.ARRAYLENGTH);
        create.visitVarInsn(Opcodes.ALOAD, 1);
        create.visitMethodInsn(Opcodes.INVOKESPECIAL, ENCHANTMENT_CATEGORY, "<init>", CONSTRUCTOR_DESCRIPTOR, false);
        create.visitInsn(Opcodes.ARETURN);
        create.visitMaxs(0, 0);
        create.visitEnd();
    }

    /**
     * {@code method_8177(Item)}：{@code return this.delegate.test(item)}。
     *
     * <p>替换基类那条抽象方法。既有 14 个常量各自 override 了它（按 {@code instanceof} 判），所以替换只
     * 影响 {@code create} 造出来的实例。
     */
    private static void canEnchant(ClassWriter writer) {
        MethodVisitor canEnchant = writer.visitMethod(Opcodes.ACC_PUBLIC, CAN_ENCHANT,
                CAN_ENCHANT_DESCRIPTOR, null, null);
        canEnchant.visitCode();
        canEnchant.visitVarInsn(Opcodes.ALOAD, 0);
        canEnchant.visitFieldInsn(Opcodes.GETFIELD, ENCHANTMENT_CATEGORY, DELEGATE, DELEGATE_DESCRIPTOR);
        canEnchant.visitVarInsn(Opcodes.ALOAD, 1);
        canEnchant.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/Predicate", "test",
                "(Ljava/lang/Object;)Z", true);
        canEnchant.visitInsn(Opcodes.IRETURN);
        canEnchant.visitMaxs(0, 0);
        canEnchant.visitEnd();
    }

    /**
     * {@code LootContext} 这一条 donor 的字节：Forge 给原版类补的 {@code queriedLootTableId} 三件套。
     *
     * <p>体照抄上游 47.4.28 client jar 的字节码（{@code fcf268af…}）：
     * getter 在字段为空时返回 {@code LootTableIdCondition.UNKNOWN_LOOT_TABLE}（**不是 null**），
     * setter 是「先写者胜」——已设过不覆盖、传 null 不写。
     *
     * <p><b>两条分支的帧必须在这里显式给出</b>：{@link dev.unimute.inject.patch.ClassPatchAppender} 用的是
     * {@code COMPUTE_MAXS}，搬过去的方法体帧由来源类原样带走（见该类 javadoc 的帧策略那段）。
     * 少写一个 {@code visitFrame}，补丁后的类在第一次加载时就是 {@code VerifyError}。
     */
    static byte[] lootContext() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                LOOT_CONTEXT, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, QUERIED_LOOT_TABLE_ID, QUERIED_LOOT_TABLE_ID_DESCRIPTOR,
                null, null).visitEnd();
        queriedLootTableIdGetter(writer);
        queriedLootTableIdSetter(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code getQueriedLootTableId()}：{@code queriedLootTableId == null ? UNKNOWN_LOOT_TABLE : queryLootTableId}。 */
    private static void queriedLootTableIdGetter(ClassWriter writer) {
        MethodVisitor get = writer.visitMethod(Opcodes.ACC_PUBLIC, GET_QUERIED_LOOT_TABLE_ID,
                GET_QUERIED_LOOT_TABLE_ID_DESCRIPTOR, null, null);
        get.visitCode();
        Label known = new Label();
        get.visitVarInsn(Opcodes.ALOAD, 0);
        get.visitFieldInsn(Opcodes.GETFIELD, LOOT_CONTEXT_TARGET, QUERIED_LOOT_TABLE_ID,
                QUERIED_LOOT_TABLE_ID_DESCRIPTOR);
        get.visitJumpInsn(Opcodes.IFNONNULL, known);
        get.visitFieldInsn(Opcodes.GETSTATIC, UNKNOWN_LOOT_TABLE_OWNER, UNKNOWN_LOOT_TABLE,
                QUERIED_LOOT_TABLE_ID_DESCRIPTOR);
        get.visitInsn(Opcodes.ARETURN);
        get.visitLabel(known);
        get.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        get.visitVarInsn(Opcodes.ALOAD, 0);
        get.visitFieldInsn(Opcodes.GETFIELD, LOOT_CONTEXT_TARGET, QUERIED_LOOT_TABLE_ID,
                QUERIED_LOOT_TABLE_ID_DESCRIPTOR);
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
    }

    /** {@code setQueriedLootTableId(ResourceLocation)}：只在「还没设过」且「新值非空」时写。 */
    private static void queriedLootTableIdSetter(ClassWriter writer) {
        MethodVisitor set = writer.visitMethod(Opcodes.ACC_PUBLIC, SET_QUERIED_LOOT_TABLE_ID,
                SET_QUERIED_LOOT_TABLE_ID_DESCRIPTOR, null, null);
        set.visitCode();
        Label done = new Label();
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitFieldInsn(Opcodes.GETFIELD, LOOT_CONTEXT_TARGET, QUERIED_LOOT_TABLE_ID,
                QUERIED_LOOT_TABLE_ID_DESCRIPTOR);
        set.visitJumpInsn(Opcodes.IFNONNULL, done);
        set.visitVarInsn(Opcodes.ALOAD, 1);
        set.visitJumpInsn(Opcodes.IFNULL, done);
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitVarInsn(Opcodes.ALOAD, 1);
        set.visitFieldInsn(Opcodes.PUTFIELD, LOOT_CONTEXT_TARGET, QUERIED_LOOT_TABLE_ID,
                QUERIED_LOOT_TABLE_ID_DESCRIPTOR);
        set.visitLabel(done);
        set.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        set.visitInsn(Opcodes.RETURN);
        set.visitMaxs(0, 0);
        set.visitEnd();
    }

    /**
     * {@code Item$Properties} 这一条 donor 的字节：Forge 给原版物品属性补的 {@code canRepair} 与
     * {@code setNoRepair()}。
     *
     * <p>体照抄上游 47.4.28 client jar 的字节码（{@code fcf268af…}）：
     * {@code aload_0; iconst_0; putfield Item$Properties.canRepair:Z; aload_0; areturn}——
     * 也就是 {@code this.canRepair = false; return this;}。返回的是 {@code this} 而不是 void，
     * 模组普遍写成 {@code new Item.Properties().setNoRepair()} 这样的链式调用；写成 void 的话
     * 编译期就通不过，运行期则是 {@code NoSuchMethodError}（描述符里带着返回类型）。
     *
     * <p>字段名是 {@code canRepair}（默认 true），<b>不是</b> {@code noRepair}：上游 patched 字节里没有
     * {@code noRepair} 这个字段，写成 {@code putfield noRepair:Z} 会在补丁后类第一次加载时
     * {@code NoSuchFieldError}。
     *
     * <p>体里没有分支，所以不需要显式帧（对照 {@link #lootContext()} 那两条带 IFNULL/IFNONNULL 的体）。
     *
     * <p><b>补丁体里的成员名规则</b>：{@code canRepair} 与 {@code setNoRepair} 是 Forge 后加的成员，
     * intermediary 与 SRG 里都没有它们的名字（原版 {@code class_1792$class_1793} 的 7 个字段里没有任何
     * repair 字段），所以两个名字都保持 mojmap 原名，<b>不许</b>写成 {@code field_*} / {@code method_*}——
     * 模组字节码引用的就是原名，改了就是链接期 {@code NoSuchMethodError}，而报错指向模组。
     * 反过来：一旦补丁体要碰<b>原版已有</b>的字段或方法，那一侧必须换成 intermediary 名，不能照抄 mojmap。
     */
    /**
     * {@code ItemPredicate} 这一条 donor 的字节：Forge 47.4.28 补上的自定义谓词注册面。
     *
     * <p>上游形态（{@code forge-1.20.1-47.4.28-client.jar} 反汇编，{@code net.minecraft.advancements.critereon.ItemPredicate}）：
     * <ul>
     *   <li>{@code private static final Map custom_predicates} 与
     *       {@code unmod_predicates = Collections.unmodifiableMap(custom_predicates)}；</li>
     *   <li>{@code register(ResourceLocation id, Function<JsonObject, ItemPredicate> fn)}：
     *       {@code custom_predicates.put(id, fn)}；</li>
     *   <li>{@code getPredicates()}：答 {@code unmod_predicates}（只读视图）。</li>
     * </ul>
     * 调用点：{@code SlashBlade.<init>}（True_POWER 的前置）→ {@code ItemPredicate.register}。
     *
     * <p><b>两个表不能照抄成 {@code static final} 再靠 {@code <clinit>} 初始化</b>：
     * {@code ClassPatchAppender} 只搬成员、不执行来源类的 {@code <clinit>}（原版的 {@code <clinit>}
     * 已经存在，往目标类里塞第二份是重复方法）。所以这里把初始化放进两条方法里做惰性初始化，
     * 字段声明成非 {@code final} 的 {@code private static Map}；对模组可见的语义不变
     * （模组只调 {@code register}/{@code getPredicates}，两个表都是 {@code private}）。
     */
    static byte[] itemPredicate() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                ITEM_PREDICATE, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, ITEM_PREDICATE_CUSTOM_PREDICATES,
                ITEM_PREDICATE_MAP_DESCRIPTOR, null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, ITEM_PREDICATE_UNMOD_PREDICATES,
                ITEM_PREDICATE_MAP_DESCRIPTOR, null, null).visitEnd();
        itemPredicateRegister(writer);
        itemPredicateGetPredicates(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code register(ResourceLocation, Function)}：{@code custom_predicates.put(id, fn)}。 */
    private static void itemPredicateRegister(ClassWriter writer) {
        MethodVisitor register = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, ITEM_PREDICATE_REGISTER,
                ITEM_PREDICATE_REGISTER_DESCRIPTOR, null, null);
        register.visitCode();
        Label ready = new Label();
        register.visitFieldInsn(Opcodes.GETSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_CUSTOM_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        register.visitJumpInsn(Opcodes.IFNONNULL, ready);
        register.visitTypeInsn(Opcodes.NEW, "java/util/HashMap");
        register.visitInsn(Opcodes.DUP);
        register.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false);
        register.visitFieldInsn(Opcodes.PUTSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_CUSTOM_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        register.visitLabel(ready);
        register.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        register.visitFieldInsn(Opcodes.GETSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_CUSTOM_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        register.visitVarInsn(Opcodes.ALOAD, 0);
        register.visitVarInsn(Opcodes.ALOAD, 1);
        register.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/Map", "put",
                "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true);
        register.visitInsn(Opcodes.POP);
        register.visitInsn(Opcodes.RETURN);
        register.visitMaxs(0, 0);
        register.visitEnd();
    }

    /** {@code getPredicates()}：惰性建表并返回 {@code Collections.unmodifiableMap(custom_predicates)}。 */
    private static void itemPredicateGetPredicates(ClassWriter writer) {
        MethodVisitor get = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, ITEM_PREDICATE_GET_PREDICATES,
                ITEM_PREDICATE_GET_PREDICATES_DESCRIPTOR, null, null);
        get.visitCode();
        Label haveView = new Label();
        Label buildCustom = new Label();
        get.visitFieldInsn(Opcodes.GETSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_UNMOD_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        get.visitJumpInsn(Opcodes.IFNONNULL, haveView);
        get.visitFieldInsn(Opcodes.GETSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_CUSTOM_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        get.visitJumpInsn(Opcodes.IFNONNULL, buildCustom);
        get.visitTypeInsn(Opcodes.NEW, "java/util/HashMap");
        get.visitInsn(Opcodes.DUP);
        get.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false);
        get.visitFieldInsn(Opcodes.PUTSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_CUSTOM_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        get.visitLabel(buildCustom);
        get.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        get.visitFieldInsn(Opcodes.GETSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_CUSTOM_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        get.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/Collections", "unmodifiableMap",
                "(Ljava/util/Map;)Ljava/util/Map;", false);
        get.visitFieldInsn(Opcodes.PUTSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_UNMOD_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        get.visitLabel(haveView);
        get.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        get.visitFieldInsn(Opcodes.GETSTATIC, ITEM_PREDICATE_TARGET,
                ITEM_PREDICATE_UNMOD_PREDICATES, ITEM_PREDICATE_MAP_DESCRIPTOR);
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
    }

    static byte[] itemProperties() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                ITEM_PROPERTIES, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, CAN_REPAIR, CAN_REPAIR_DESCRIPTOR, null, null).visitEnd();
        setNoRepair(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code setNoRepair()}：{@code this.canRepair = false; return this;}。 */
    private static void setNoRepair(ClassWriter writer) {
        MethodVisitor set = writer.visitMethod(Opcodes.ACC_PUBLIC, SET_NO_REPAIR,
                SET_NO_REPAIR_DESCRIPTOR, null, null);
        set.visitCode();
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitInsn(Opcodes.ICONST_0);
        set.visitFieldInsn(Opcodes.PUTFIELD, ITEM_PROPERTIES_TARGET, CAN_REPAIR, CAN_REPAIR_DESCRIPTOR);
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitInsn(Opcodes.ARETURN);
        set.visitMaxs(0, 0);
        set.visitEnd();
    }

    /**
     * {@code ArgumentTypeInfos} 这一条 donor 的字节：Forge 给原版命令参数类型登记表补的
     * {@code registerByClass(Class, ArgumentTypeInfo)}。
     *
     * <p><b>体是「写进原版那张表再把自己返回」</b>，上游 47.4.28 client jar 的字节（{@code fcf268af…}）逐条是：
     * {@code getstatic ArgumentTypeInfos.BY_CLASS Ljava/util/Map;; aload_0; aload_1;
     * invokeinterface java/util/Map.put(Object,Object)Object; pop; aload_1; areturn}——
     * 也就是 {@code BY_CLASS.put(clazz, serializer); return serializer;}。返回类型是
     * {@code ArgumentTypeInfo} 而不是 {@code void}，模组普遍写成
     * {@code ArgumentTypeInfos.registerByClass(X.class, XInfo.INSTANCE)} 再把这个返回值存进字段。
     *
     * <p><b>donor 只声明这一个方法，不声明字段</b>：{@code BY_CLASS} 是原版就有的
     * {@code private static final Map}（intermediary 名 {@code field_10921}），再声明一遍就是把已有字段塞第二
     * 份。体里对它的引用用 intermediary 名，因为这是原版成员。
     *
     * <p>体里没有分支，所以不需要显式帧。
     */
    static byte[] argumentTypeInfos() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                ARGUMENT_TYPE_INFOS, null, "java/lang/Object", null);
        registerByClass(writer);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code registerByClass(Class, ArgumentTypeInfo)}：{@code BY_CLASS.put(clazz, serializer); return serializer;}。 */
    private static void registerByClass(ClassWriter writer) {
        MethodVisitor register = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                REGISTER_BY_CLASS, REGISTER_BY_CLASS_DESCRIPTOR, null, null);
        register.visitCode();
        register.visitFieldInsn(Opcodes.GETSTATIC, ARGUMENT_TYPE_INFOS_TARGET, BY_CLASS, BY_CLASS_DESCRIPTOR);
        register.visitVarInsn(Opcodes.ALOAD, 0);
        register.visitVarInsn(Opcodes.ALOAD, 1);
        register.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/Map", "put",
                "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true);
        register.visitInsn(Opcodes.POP);
        register.visitVarInsn(Opcodes.ALOAD, 1);
        register.visitInsn(Opcodes.ARETURN);
        register.visitMaxs(0, 0);
        register.visitEnd();
    }

    /**
     * {@code MinecraftServer#getTickTime} 这一条 donor 的字节：{@code return this.field_4573;}。
     *
     * <p>不复制数组：上游也是把内部数组交出去（调用方按约定只读），复制一份会让「模组看到的计时」永远停在
     * 第一次取到的快照上，那比共享更难查。
     */
    static byte[] serverTickTime() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                SERVER_TICK_TIME, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, GET_TICK_TIME,
                GET_TICK_TIME_DESCRIPTOR, null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.GETFIELD, SERVER_TARGET, TICK_TIMES, TICK_TIMES_DESCRIPTOR);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code HopperBlockEntity#getLastUpdateTime} 这一条 donor 的字节：{@code return this.field_12022;}。 */
    static byte[] hopperLastUpdateTime() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                HOPPER_LAST_UPDATE, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, GET_LAST_UPDATE_TIME,
                GET_LAST_UPDATE_TIME_DESCRIPTOR, null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitFieldInsn(Opcodes.GETFIELD, HOPPER_TARGET, LAST_UPDATE_TIME, "J");
        method.visitInsn(Opcodes.LRETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 字段补丁 donor：只声明上游那个字段，不声明任何方法。
     *
     * <p>访问标志照上游那份字节抄（{@code private}）：落地后原版类上多出来的就是这个形态。
     * 这份 donor 里没有任何方法，是**有意**的——字段行的判据只有「名字 + 描述符 + 访问标志」，
     * 多写一条方法只会让这一行的失败原因变成两件事。
     */
    static byte[] playerForcedPose() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                PLAYER_FORCED_POSE, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, FORCED_POSE, FORCED_POSE_DESCRIPTOR, null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 字段替换 donor：声明上游那份访问标志，字段名与描述符与目标类里那条逐字相同。
     *
     * <p>装配器只按「名字 + 描述符」找到目标类里那条既有字段，再把声明换成这里的——<b>不会新增一个槽</b>。
     */
    static byte[] experienceOrbExperience() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                EXPERIENCE_ORB_EXPERIENCE, null, "java/lang/Object", null);
        writer.visitField(EXPERIENCE_ACCESS, EXPERIENCE, EXPERIENCE_DESCRIPTOR, null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 能力成员 donor：两条配方（1 参 = 2 参传 {@code null}，上游 {@code ICapabilityProvider} 的默认体语义）。
     *
     * <p>体只有一句「取本实例的状态载体 + 转发」：`ALOAD 0 → CapabilityMemberState.forX(Object) →
     * 压能力与方向 → INVOKEINTERFACE getCapability`。不加字段、不改构造器。
     *
     * @param label  本份 donor 的内部名（与表里那一行的 {@code donorClass()} 逐字一致）
     * @param attach {@code CapabilityMemberState} 里该族的入口名（按类选，不许共用一张表）
     */
    static byte[] capabilityDonor(String label, String attach) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                label, null, "java/lang/Object", null);
        capabilityMember(writer, attach, false);
        capabilityMember(writer, attach, true);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void capabilityMember(ClassWriter writer, String attach, boolean withFacing) {
        String descriptor = "(" + CAPABILITY_DESCRIPTOR + (withFacing ? CAPABILITY_FACING : "")
                + ")" + CAPABILITY_LAZY;
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "getCapability", descriptor, null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, CAPABILITY_STATE, attach,
                "(Ljava/lang/Object;)" + CAPABILITY_PROVIDER, false);
        method.visitVarInsn(Opcodes.ALOAD, 1);
        if (withFacing) {
            method.visitVarInsn(Opcodes.ALOAD, 2);
        } else {
            method.visitInsn(Opcodes.ACONST_NULL);
        }
        method.visitMethodInsn(Opcodes.INVOKEINTERFACE, PROVIDER_OWNER, "getCapability",
                "(" + CAPABILITY_DESCRIPTOR + CAPABILITY_FACING + ")" + CAPABILITY_LAZY, true);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    /**
     * {@code LiquidBlock}（{@code class_2404}）的 Forge 补丁成员 donor。
     *
     * <p>成员与体照 Forge 47.4.28 的 {@code LiquidBlock.java.patch}（client jar 反汇编）：
     * 新增 {@code supplier}/{@code fluidStateCacheInitialized} 字段、Supplier 构造器、
     * {@code getFluid()}、{@code initFluidStateCache()}，并把 {@code getFluidState}（{@code method_9545}）
     * 换成「缓存为空时先懒初始化」的版本。原版 {@code (FlowingFluid, Properties)} 构造器保持不动：
     * 它把 stateCache 填满，所以 {@code getFluid()} 的回落与 {@code getFluidState} 的「为空才补」两条
     * 对原版水/岩浆仍走原行为；supplier 构造器则留空缓存、由第一条 getFluidState 触发懒填充。
     *
     * <p>体里有分支与循环，帧由 {@code COMPUTE_FRAMES} 生成（{@link ClassPatchAppender} 按
     * {@code COMPUTE_MAXS} 写回时会把帧原样带进目标类）；类表里没有的类一律按 {@code Object} 兜底，
     * 因为这里要合并的局部类型只有本类与 {@code Supplier} 两种，不会用到更具体的公共父类。
     */
    static byte[] liquidBlock() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return type1.equals(type2) ? type1 : "java/lang/Object";
            }
        };
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                LIQUID_BLOCK, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, LIQUID_BLOCK_SUPPLIER, LIQUID_BLOCK_SUPPLIER_DESC, null, null)
                .visitEnd();
        writer.visitField(Opcodes.ACC_PRIVATE, LIQUID_BLOCK_CACHE_INITIALIZED, "Z", null, null).visitEnd();

        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>",
                LIQUID_BLOCK_SUPPLIER_CTOR_DESC, null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitVarInsn(Opcodes.ALOAD, 2);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, LIQUID_BLOCK_BLOCK, "<init>",
                "(" + LIQUID_BLOCK_PROPERTIES_DESC + ")V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitInsn(Opcodes.ICONST_0);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, LIQUID_BLOCK_TARGET_INTERNAL,
                LIQUID_BLOCK_CACHE_INITIALIZED, "Z");
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitInsn(Opcodes.ACONST_NULL);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_FLUID,
                LIQUID_BLOCK_FLUID_DESC);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESTATIC, "com/google/common/collect/Lists", "newArrayList",
                "()Ljava/util/ArrayList;", false);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_STATE_CACHE,
                LIQUID_BLOCK_STATE_CACHE_DESC);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_STATE_DEFINITION,
                LIQUID_BLOCK_STATE_DEFINITION_DESC);
        ctor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_2689", "method_11664",
                "()Lnet/minecraft/class_2688;", false);
        ctor.visitTypeInsn(Opcodes.CHECKCAST, "net/minecraft/class_2680");
        ctor.visitFieldInsn(Opcodes.GETSTATIC, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_LEVEL,
                LIQUID_BLOCK_LEVEL_DESC);
        ctor.visitInsn(Opcodes.ICONST_0);
        ctor.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                "(I)Ljava/lang/Integer;", false);
        ctor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_2680", "method_11657",
                "(Lnet/minecraft/class_2769;Ljava/lang/Comparable;)Ljava/lang/Object;", false);
        ctor.visitTypeInsn(Opcodes.CHECKCAST, "net/minecraft/class_2680");
        ctor.visitMethodInsn(Opcodes.INVOKEVIRTUAL, LIQUID_BLOCK_TARGET_INTERNAL, "method_9590",
                "(Lnet/minecraft/class_2680;)V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitVarInsn(Opcodes.ALOAD, 1);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_SUPPLIER,
                LIQUID_BLOCK_SUPPLIER_DESC);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        MethodVisitor fluid = writer.visitMethod(Opcodes.ACC_PUBLIC, LIQUID_BLOCK_GET_FLUID,
                LIQUID_BLOCK_GET_FLUID_DESC, null, null);
        fluid.visitCode();
        fluid.visitVarInsn(Opcodes.ALOAD, 0);
        fluid.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_SUPPLIER,
                LIQUID_BLOCK_SUPPLIER_DESC);
        fluid.visitVarInsn(Opcodes.ASTORE, 1);
        Label fallback = new Label();
        fluid.visitVarInsn(Opcodes.ALOAD, 1);
        fluid.visitJumpInsn(Opcodes.IFNULL, fallback);
        fluid.visitVarInsn(Opcodes.ALOAD, 1);
        fluid.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/function/Supplier", "get",
                "()Ljava/lang/Object;", true);
        fluid.visitTypeInsn(Opcodes.CHECKCAST, "net/minecraft/class_3609");
        fluid.visitInsn(Opcodes.ARETURN);
        fluid.visitLabel(fallback);
        fluid.visitVarInsn(Opcodes.ALOAD, 0);
        fluid.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_FLUID,
                LIQUID_BLOCK_FLUID_DESC);
        fluid.visitInsn(Opcodes.ARETURN);
        fluid.visitMaxs(0, 0);
        fluid.visitEnd();

        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PROTECTED | Opcodes.ACC_SYNCHRONIZED,
                LIQUID_BLOCK_INIT_CACHE, "()V", null, null);
        init.visitCode();
        Label done = new Label();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL,
                LIQUID_BLOCK_CACHE_INITIALIZED, "Z");
        init.visitJumpInsn(Opcodes.IFNE, done);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_STATE_CACHE,
                LIQUID_BLOCK_STATE_CACHE_DESC);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKEVIRTUAL, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_GET_FLUID,
                LIQUID_BLOCK_GET_FLUID_DESC, false);
        init.visitInsn(Opcodes.ICONST_0);
        init.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_3609", "method_15729",
                "(Z)Lnet/minecraft/class_3610;", false);
        init.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "add",
                "(Ljava/lang/Object;)Z", true);
        init.visitInsn(Opcodes.POP);
        init.visitInsn(Opcodes.ICONST_1);
        init.visitVarInsn(Opcodes.ISTORE, 1);
        Label loopHead = new Label();
        Label loopEnd = new Label();
        init.visitLabel(loopHead);
        init.visitVarInsn(Opcodes.ILOAD, 1);
        init.visitIntInsn(Opcodes.BIPUSH, 8);
        init.visitJumpInsn(Opcodes.IF_ICMPGE, loopEnd);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_STATE_CACHE,
                LIQUID_BLOCK_STATE_CACHE_DESC);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKEVIRTUAL, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_GET_FLUID,
                LIQUID_BLOCK_GET_FLUID_DESC, false);
        init.visitIntInsn(Opcodes.BIPUSH, 8);
        init.visitVarInsn(Opcodes.ILOAD, 1);
        init.visitInsn(Opcodes.ISUB);
        init.visitInsn(Opcodes.ICONST_0);
        init.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_3609", "method_15728",
                "(IZ)Lnet/minecraft/class_3610;", false);
        init.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "add",
                "(Ljava/lang/Object;)Z", true);
        init.visitInsn(Opcodes.POP);
        init.visitIincInsn(1, 1);
        init.visitJumpInsn(Opcodes.GOTO, loopHead);
        init.visitLabel(loopEnd);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_STATE_CACHE,
                LIQUID_BLOCK_STATE_CACHE_DESC);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKEVIRTUAL, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_GET_FLUID,
                LIQUID_BLOCK_GET_FLUID_DESC, false);
        init.visitIntInsn(Opcodes.BIPUSH, 8);
        init.visitInsn(Opcodes.ICONST_1);
        init.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_3609", "method_15728",
                "(IZ)Lnet/minecraft/class_3610;", false);
        init.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "add",
                "(Ljava/lang/Object;)Z", true);
        init.visitInsn(Opcodes.POP);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitInsn(Opcodes.ICONST_1);
        init.visitFieldInsn(Opcodes.PUTFIELD, LIQUID_BLOCK_TARGET_INTERNAL,
                LIQUID_BLOCK_CACHE_INITIALIZED, "Z");
        init.visitLabel(done);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor state = writer.visitMethod(Opcodes.ACC_PUBLIC, LIQUID_BLOCK_GET_FLUID_STATE,
                LIQUID_BLOCK_GET_FLUID_STATE_DESC, null, null);
        state.visitCode();
        state.visitVarInsn(Opcodes.ALOAD, 1);
        state.visitFieldInsn(Opcodes.GETSTATIC, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_LEVEL,
                LIQUID_BLOCK_LEVEL_DESC);
        state.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_2680", "method_11654",
                "(Lnet/minecraft/class_2769;)Ljava/lang/Comparable;", false);
        state.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
        state.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue", "()I", false);
        state.visitVarInsn(Opcodes.ISTORE, 2);
        Label filled = new Label();
        state.visitVarInsn(Opcodes.ALOAD, 0);
        state.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_STATE_CACHE,
                LIQUID_BLOCK_STATE_CACHE_DESC);
        state.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "isEmpty", "()Z", true);
        state.visitJumpInsn(Opcodes.IFEQ, filled);
        state.visitVarInsn(Opcodes.ALOAD, 0);
        state.visitMethodInsn(Opcodes.INVOKEVIRTUAL, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_INIT_CACHE,
                "()V", false);
        state.visitLabel(filled);
        state.visitVarInsn(Opcodes.ALOAD, 0);
        state.visitFieldInsn(Opcodes.GETFIELD, LIQUID_BLOCK_TARGET_INTERNAL, LIQUID_BLOCK_STATE_CACHE,
                LIQUID_BLOCK_STATE_CACHE_DESC);
        state.visitVarInsn(Opcodes.ILOAD, 2);
        state.visitIntInsn(Opcodes.BIPUSH, 8);
        state.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Math", "min", "(II)I", false);
        state.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/List", "get",
                "(I)Ljava/lang/Object;", true);
        state.visitTypeInsn(Opcodes.CHECKCAST, "net/minecraft/class_3610");
        state.visitInsn(Opcodes.ARETURN);
        state.visitMaxs(0, 0);
        state.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }
}
