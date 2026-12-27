package net.minecraftforge.client;
import net.minecraft.class_1059;
import net.minecraft.class_1657;
import net.minecraft.class_2338;
import net.minecraft.class_2680;
import net.minecraft.class_310;
import net.minecraft.class_4730;
import net.minecraft.class_572;
import net.minecraft.class_5819;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.class_1087;
import net.minecraft.class_1088;
import net.minecraft.class_1092;
import net.minecraft.class_1297;
import net.minecraft.class_1304;
import net.minecraft.class_1309;
import net.minecraft.class_1324;
import net.minecraft.class_1799;
import net.minecraft.class_1921;
import net.minecraft.class_2960;
import net.minecraft.class_327;
import net.minecraft.class_332;
import net.minecraft.class_4184;
import net.minecraft.class_437;
import net.minecraft.class_4587;
import net.minecraft.class_4604;
import net.minecraft.class_5601;
import net.minecraft.class_761;
import net.minecraft.class_811;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;

/**
 * Forge 客户端钩子（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.ForgeHooksClient}，上游源码
 * {@code MCForge-1.20.1/src/main/java/net/minecraftforge/client/ForgeHooksClient.java}）。
 *
 * <p>为什么由我们提供：模组的字节码里直接带着这个类型名——一类是 {@code @Mixin(ForgeHooksClient.class)}
 * 打进这些钩子点（journeymap、modernfix），一类是调用静态成员。上游 jar 不进运行期 classpath，
 * 所以这些成员必须由宿主作答。
 *
 * <p><b>已实现（逐条对上游行号）</b>：
 * <ul>
 *   <li>{@code onRegisterAdditionalModels}:960 —— 把 id 集合交给
 *       {@link ModelEvent.RegisterAdditional} 并 {@code post} 到 {@link MinecraftForge#EVENT_BUS}。</li>
 *   <li>{@code onModifyBakingResult}:470 —— {@code post} {@link ModelEvent.ModifyBakingResult}，
 *       原样交出调用方那张可写 map（不复制：复制会让模组的替换静默丢掉）。</li>
 *   <li>{@code onModelBake}:475 —— {@code post} {@link ModelEvent.BakingCompleted}。
 *       派发时把 {@code ModelManager}/{@code models}/{@code ModelBakery} 原样带进事件（见 {@code ModelEvent}）。</li>
 * </ul>
 *
 * <p><b>未实现、因此抛 {@link UnsupportedOperationException}</b>：
 * {@code drawScreen}:413 —— 上游先跑 {@code ScreenEvent.Render.Pre/Post} 再决定是否
 * {@code screen.renderWithTooltip(...)}；我们的客户端还没有屏幕渲染管线与这两个事件类型。
 * 抛而不是空转：空转会让「模组挂的渲染事件一次都没触发」表现成画面少东西，却没有任何一行证据。
 * 这段能力缺口已登记进本轮报告，等待 L5 的屏幕事件面落地后改真实现。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ForgeHooksClient {

    public ForgeHooksClient() {
    }

    /** 上游:960：把模组想追加的模型 id 交给 {@code ModelEvent.RegisterAdditional}。 */
    public static void onRegisterAdditionalModels(Set<class_2960> additionalModels) {
        MinecraftForge.EVENT_BUS.post(new ModelEvent.RegisterAdditional(additionalModels));
    }

    /** 上游:470：烘焙结果可改的时刻（模组在这里替换自己的模型）。 */
    public static void onModifyBakingResult(
            Map<class_2960, class_1087> models, class_1088 modelBakery) {
        MinecraftForge.EVENT_BUS.post(new ModelEvent.ModifyBakingResult(models, modelBakery));
    }

    /**
     * 上游:475：烘焙完成，把三个入参原样带进事件。
     *
     * <p>此前这里只是 {@code post(new BakingCompleted())}——事件没有访问器，三个入参收到后丢掉。
     * 现在 {@code BakingCompleted} 有了上游那三个字段，这里就必须真把值交出去：
     * 否则模组订阅了、拿到了事件，{@code getModels()} 却答不出来。
     */
    public static void onModelBake(
            class_1092 modelManager, Map<class_2960, class_1087> models, class_1088 modelBakery) {
        MinecraftForge.EVENT_BUS.post(new ModelEvent.BakingCompleted(modelManager, models, modelBakery));
    }

    /**
     * 上游:965 附近——模组把自己的模型层定义登记进来（{@code EntityRenderersEvent.RegisterLayerDefinitions}
     * 那一族最终落到这里）。
     *
     * <p>上游字节就是一句 {@code layerDefinitions.put(location, supplier)}：一张静态表，登记的时候不解析。
     * 我们照做——表真实持有 supplier，等到有实体渲染管线时按 {@code location} 取。没有渲染管线时这张表
     * 没人读，但登记本身是事实，不能靠「反正没人读」把它吞掉：模组在客户端初始化时调它，吞了等于静默丢定义。
     */
    public static void registerLayerDefinition(class_5601 location, Supplier<?> supplier) {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(supplier, "supplier");
        synchronized (LAYER_DEFINITIONS) {
            LAYER_DEFINITIONS.put(location, supplier);
        }
    }

    /** 上游 {@code private static final Map<ModelLayerLocation, Supplier<LayerDefinition>> layerDefinitions}。 */
    private static final Map<class_5601, Supplier<?>> LAYER_DEFINITIONS = new LinkedHashMap<>();

    /**
     * 上游:1300 附近——护甲贴图名。
     *
     * <p>上游两步：先问 {@code Item#getArmorTexture(stack, entity, slot, type)} 的覆盖值，为 {@code null}
     * 才用调用方给的 {@code fallback}。本仓的 1.20.1 编译视图（{@code libs/minecraft-1.20.1-intermediary.jar}）
     * 里没有那条原版成员，索引里也没有它的映射名，所以这里只能给 {@code fallback}，并记一条带码的缺口。
     * 记缺口而不是静默：否则「我们读不到覆盖值」会表现成「这个模组的护甲用了默认贴图」，两者在日志里必须可分。
     */
    public static String getArmorTexture(
            class_1297 entity, class_1799 stack, String type, class_1304 slot, String fallback) {
        if (!armorTextureGapReported) {
            armorTextureGapReported = true;
            System.out.println("GAP " + dev.unimute.failure.HostCodes.SHIM_MEMBER_UNIMPLEMENTED
                    + " member=ForgeHooksClient#getArmorTexture@minecraft"
                    + " —— Item#getArmorTexture 的覆盖值读不到（编译视图与映射表都没有这条原版成员），"
                    + "护甲贴图一律回落到调用方给的默认名");
        }
        return fallback;
    }

    /** 这条缺口只需说一次（贴图每帧都问，逐帧打印会把日志淹掉）。 */
    private static boolean armorTextureGapReported;

    /**
     * 上游:1340 附近——名牌是否在渲染距离内。
     *
     * <p>上游两条分支：实体是 {@code LivingEntity} 且拿得到 {@code forge:nametag_distance}
     * 属性实例时，用该属性值的平方当上限（默认 64 → 4096）；否则一律 4096。两支都是上游真实取值，
     * 这里照抄——属性缺席不等于「模组没设」，它是「这个实体没有这条属性」，上游同样回落。
     */
    public static boolean isNameplateInRenderDistance(class_1297 entity, double distance) {
        Optional<class_1324> instance = entity instanceof class_1309 living
                ? Optional.ofNullable(living.method_5996(ForgeMod.NAMETAG_DISTANCE.get()))
                : Optional.empty();
        return instance.map(attribute -> distance <= attribute.method_6194() * attribute.method_6194())
                .orElse(distance <= 4096.0D);
    }

    /**
     * 上游:1210 附近——UI 远平面。
     *
     * <p>上游式子是 {@code 1000.0F + 10000.0F * (1 + guiLayers.size())}，{@code guiLayers} 是
     * 「当前压着的 GUI 层」栈。我们没有屏幕渲染管线（见 {@link #drawScreen}），栈恒空，
     * 所以取值恒为 {@code 11000.0F}——那是上游在「一层都没压」时的真实返回值，不是编出来的数。
     * 等 GUI 层栈落地，这里改成读栈，式子照抄。
     */
    public static float getGuiFarPlane() {
        return GUI_FAR_PLANE_EMPTY_STACK;
    }

    /** 上游 {@code 1000 + 10000 * (1 + 0)}：GUI 层栈为空时的 UI 远平面。 */
    private static final float GUI_FAR_PLANE_EMPTY_STACK = 11000.0F;

    /**
     * 上游:1000 附近——按渲染类型派发渲染阶段事件（{@code RenderType} 那条重载）。
     *
     * <p>上游先把 {@code RenderType} 翻成 {@code RenderLevelStageEvent$Stage}
     * （{@code Stage.fromRenderType}），翻不出来就什么也不做，翻出来再转调 Stage 那条重载。
     * {@code Stage} 这个类型我们整个缺席（缺口表里是类级 absent-class），所以这里带码抛：
     * 翻不出来时「什么都不做」与「我们没有这个类型」在调用方看来必须可分。
     */
    public static void dispatchRenderStage(class_1921 renderType, class_761 levelRenderer, class_4587 poseStack,
            org.joml.Matrix4f projectionMatrix, int renderTick, class_4184 camera, class_4604 frustum) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.client.ForgeHooksClient#dispatchRenderStage"
                        + "(RenderType, LevelRenderer, PoseStack, Matrix4f, int, Camera, Frustum)："
                        + "上游先用 RenderLevelStageEvent$Stage.fromRenderType 把渲染类型翻成阶段，"
                        + "而 Stage 这个类型我们还没有（类级缺口，等按包补垫片类那一步）；"
                        + "这是加载器的能力缺口（我方债），不是模组写错。看到本异常说明有代码直接调了这个钩子");
    }

    /**
     * 上游:1690 附近——收集 tooltip 的文本/组件元素并量宽（带 {@code Optional<TooltipComponent>} 的那条重载）。
     *
     * <p>上游先派生 {@code gatherTooltipComponentsFromElements}，再在 {@code RenderTooltipEvent.GatherComponents}
     * 上派发——那个事件类型我们没有（{@code RenderTooltipEvent$GatherComponents} 缺席），也就没有
     * 「模组把 tooltip 元素改掉」这条路径。所以带码抛：给一个照原样量宽的空实现会让模组以为自己的
     * tooltip 处理器跑过了，而实际上一次都没跑。
     */
    @SuppressWarnings("rawtypes")
    public static List gatherTooltipComponents(class_1799 stack, List tooltipElements, Optional tooltipComponent,
            int mouseX, int screenWidth, int screenHeight, class_327 font) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.client.ForgeHooksClient#gatherTooltipComponents"
                        + "(ItemStack, List, Optional, int, int, int, Font)："
                        + "上游在这里派发 RenderTooltipEvent.GatherComponents，而那个事件类型我们还没有；"
                        + "这是加载器的能力缺口（我方债），不是模组写错。看到本异常说明有代码直接调了这个钩子");
    }

    /**
     * 上游:1030 附近——应用物品模型的相机变换。
     *
     * <p>上游字节只有一句：{@code model.applyTransform(displayContext, poseStack, leftHand)}，返回它的结果。
     * 本仓编译视图里的 {@code class_1087}（BakedModel）没有 {@code applyTransform}（逐类扫过整份
     * intermediary jar，0 命中，{@code libs/maps} 里也没有它的映射名），所以这里带码抛而不是返回
     * 原模型冒充「变换已应用」：后者会让所有手持物品画在错误的位置上，且日志里什么都没有。
     */
    public static class_1087 handleCameraTransforms(
            class_4587 poseStack, class_1087 model, class_811 displayContext, boolean leftHand) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.client.ForgeHooksClient#handleCameraTransforms"
                        + "(PoseStack, BakedModel, ItemDisplayContext, boolean)："
                        + "上游转调 BakedModel#applyTransform，而本仓编译视图里的 BakedModel 没有这条成员"
                        + "（索引缺格，映射表也没有它的 intermediary 名）。这是加载器的能力缺口（我方债），不是模组写错；"
                        + "看到本异常说明有代码直接调了这个钩子");
    }

    /** 上游:413：每帧画屏幕。未实现——详见类注释（缺 {@code ScreenEvent.Render} 与渲染管线）。 */
    public static void drawScreen(
            class_437 screen, class_332 guiGraphics, int mouseX, int mouseY, float partialTick) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 垫片未实现 net.minecraftforge.client.ForgeHooksClient#drawScreen(Screen, GuiGraphics, int, int, float)："
                        + "上游要先派发 ScreenEvent.Render.Pre/Post 再按返回值决定是否 screen.renderWithTooltip(...)，"
                        + "而我们的客户端还没有屏幕渲染管线与这两个事件类型。这是加载器的能力缺口（我方债），不是模组写错；"
                        + "看到本异常说明有代码直接调了这个钩子");
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----
    /** 上游成员 {@code resizeGuiLayers(Lnet/minecraft/client/Minecraft;II)V}；未实现，调用即抛。 */
    public static void resizeGuiLayers(net.minecraft.class_310 a0, int a1, int a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=resizeGuiLayers capability=stub");
    }

    /** 上游成员 {@code clearGuiLayers(Lnet/minecraft/client/Minecraft;)V}；未实现，调用即抛。 */
    public static void clearGuiLayers(net.minecraft.class_310 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=clearGuiLayers capability=stub");
    }

    /** 上游成员 {@code onDrawHighlight(Lnet/minecraft/client/renderer/LevelRenderer;Lnet/minecraft/client/Camera;Lnet/minecraft/world/phys/HitResult;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;)Z}；未实现，调用即抛。 */
    public static boolean onDrawHighlight(net.minecraft.class_761 a0, net.minecraft.class_4184 a1, net.minecraft.class_239 a2, float a3, net.minecraft.class_4587 a4, net.minecraft.class_4597 a5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onDrawHighlight capability=stub");
    }

    /** 上游成员 {@code dispatchRenderStage(Lnet/minecraftforge/client/event/RenderLevelStageEvent$Stage;Lnet/minecraft/client/renderer/LevelRenderer;Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;ILnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;)V}；未实现，调用即抛。 */
    public static void dispatchRenderStage(net.minecraftforge.client.event.RenderLevelStageEvent.Stage a0, net.minecraft.class_761 a1, net.minecraft.class_4587 a2, org.joml.Matrix4f a3, int a4, net.minecraft.class_4184 a5, net.minecraft.class_4604 a6) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=dispatchRenderStage capability=stub");
    }

    /** 上游成员 {@code renderSpecificFirstPersonHand(Lnet/minecraft/world/InteractionHand;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IFFFFLnet/minecraft/world/item/ItemStack;)Z}；未实现，调用即抛。 */
    public static boolean renderSpecificFirstPersonHand(net.minecraft.class_1268 a0, net.minecraft.class_4587 a1, net.minecraft.class_4597 a2, int a3, float a4, float a5, float a6, float a7, net.minecraft.class_1799 a8) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=renderSpecificFirstPersonHand capability=stub");
    }

    /** 上游成员 {@code renderSpecificFirstPersonArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/world/entity/HumanoidArm;)Z}；未实现，调用即抛。 */
    public static boolean renderSpecificFirstPersonArm(net.minecraft.class_4587 a0, net.minecraft.class_4597 a1, int a2, net.minecraft.class_742 a3, net.minecraft.class_1306 a4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=renderSpecificFirstPersonArm capability=stub");
    }

    /** 上游成员 {@code onTextureStitchedPost(Lnet/minecraft/client/renderer/texture/TextureAtlas;)V}；未实现，调用即抛。 */
    public static void onTextureStitchedPost(net.minecraft.class_1059 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onTextureStitchedPost capability=stub");
    }

    /** 上游成员 {@code onBlockColorsInit(Lnet/minecraft/client/color/block/BlockColors;)V}；未实现，调用即抛。 */
    public static void onBlockColorsInit(net.minecraft.class_324 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onBlockColorsInit capability=stub");
    }

    /** 上游成员 {@code onItemColorsInit(Lnet/minecraft/client/color/item/ItemColors;Lnet/minecraft/client/color/block/BlockColors;)V}；未实现，调用即抛。 */
    public static void onItemColorsInit(net.minecraft.class_325 a0, net.minecraft.class_324 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onItemColorsInit capability=stub");
    }

    /** 上游成员 {@code getArmorModel(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/client/model/HumanoidModel;)Lnet/minecraft/client/model/Model;}；未实现，调用即抛。 */
    public static net.minecraft.class_3879 getArmorModel(net.minecraft.class_1309 a0, net.minecraft.class_1799 a1, net.minecraft.class_1304 a2, net.minecraft.class_572 a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getArmorModel capability=stub");
    }

    /** 上游成员 {@code fixDomain(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;}；未实现，调用即抛。 */
    public static java.lang.String fixDomain(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=fixDomain capability=stub");
    }

    /** 上游成员 {@code getFieldOfViewModifier(Lnet/minecraft/world/entity/player/Player;F)F}；未实现，调用即抛。 */
    public static float getFieldOfViewModifier(net.minecraft.class_1657 a0, float a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getFieldOfViewModifier capability=stub");
    }

    /** 上游成员 {@code getFieldOfView(Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/Camera;DDZ)D}；未实现，调用即抛。 */
    public static double getFieldOfView(net.minecraft.class_757 a0, net.minecraft.class_4184 a1, double a2, double a3, boolean a4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getFieldOfView capability=stub");
    }

    /** 上游成员 {@code renderMainMenu(Lnet/minecraft/client/gui/screens/TitleScreen;Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;III)V}；未实现，调用即抛。 */
    public static void renderMainMenu(net.minecraft.class_442 a0, net.minecraft.class_332 a1, net.minecraft.class_327 a2, int a3, int a4, int a5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=renderMainMenu capability=stub");
    }

    /** 上游成员 {@code playSound(Lnet/minecraft/client/sounds/SoundEngine;Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/resources/sounds/SoundInstance;}；未实现，调用即抛。 */
    public static net.minecraft.class_1113 playSound(net.minecraft.class_1140 a0, net.minecraft.class_1113 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=playSound capability=stub");
    }

    /** 上游成员 {@code getFogColor(Lnet/minecraft/client/Camera;FLnet/minecraft/client/multiplayer/ClientLevel;IFFFF)Lorg/joml/Vector3f;}；未实现，调用即抛。 */
    public static org.joml.Vector3f getFogColor(net.minecraft.class_4184 a0, float a1, net.minecraft.class_638 a2, int a3, float a4, float a5, float a6, float a7) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getFogColor capability=stub");
    }

    /** 上游成员 {@code onFogRender(Lnet/minecraft/client/renderer/FogRenderer$FogMode;Lnet/minecraft/world/level/material/FogType;Lnet/minecraft/client/Camera;FFFFLcom/mojang/blaze3d/shaders/FogShape;)V}；未实现，调用即抛。 */
    public static void onFogRender(net.minecraft.class_758.class_4596 a0, net.minecraft.class_5636 a1, net.minecraft.class_4184 a2, float a3, float a4, float a5, float a6, net.minecraft.class_6854 a7) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onFogRender capability=stub");
    }

    /** 上游成员 {@code getFluidSprites(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/FluidState;)[Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;}；未实现，调用即抛。 */
    public static net.minecraft.class_1058[] getFluidSprites(net.minecraft.class_1920 a0, net.minecraft.class_2338 a1, net.minecraft.class_3610 a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getFluidSprites capability=stub");
    }

    /** 上游成员 {@code fillNormal([ILnet/minecraft/core/Direction;)V}；未实现，调用即抛。 */
    public static void fillNormal(int[] a0, net.minecraft.class_2350 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=fillNormal capability=stub");
    }

    /** 上游成员 {@code fillNormal([ILnet/minecraft/core/Direction;Z)V}；未实现，调用即抛。 */
    public static void fillNormal(int[] a0, net.minecraft.class_2350 a1, boolean a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=fillNormal capability=stub");
    }

    /** 上游成员 {@code calculateFaceWithoutAO(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/client/renderer/block/model/BakedQuad;Z[F[I)Z}；未实现，调用即抛。 */
    public static boolean calculateFaceWithoutAO(net.minecraft.class_1920 a0, net.minecraft.class_2680 a1, net.minecraft.class_2338 a2, net.minecraft.class_777 a3, boolean a4, float[] a5, int[] a6) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=calculateFaceWithoutAO capability=stub");
    }

    /** 上游成员 {@code loadEntityShader(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/GameRenderer;)V}；未实现，调用即抛。 */
    public static void loadEntityShader(net.minecraft.class_1297 a0, net.minecraft.class_757 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=loadEntityShader capability=stub");
    }

    /** 上游成员 {@code shouldCauseReequipAnimation(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;I)Z}；未实现，调用即抛。 */
    public static boolean shouldCauseReequipAnimation(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, int a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=shouldCauseReequipAnimation capability=stub");
    }

    /** 上游成员 {@code onScreenshot(Lcom/mojang/blaze3d/platform/NativeImage;Ljava/io/File;)Lnet/minecraftforge/client/event/ScreenshotEvent;}；未实现，调用即抛。 */
    public static net.minecraftforge.client.event.ScreenshotEvent onScreenshot(net.minecraft.class_1011 a0, java.io.File a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenshot capability=stub");
    }

    /** 上游成员 {@code onClientChangeGameType(Lnet/minecraft/client/multiplayer/PlayerInfo;Lnet/minecraft/world/level/GameType;Lnet/minecraft/world/level/GameType;)V}；未实现，调用即抛。 */
    public static void onClientChangeGameType(net.minecraft.class_640 a0, net.minecraft.class_1934 a1, net.minecraft.class_1934 a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onClientChangeGameType capability=stub");
    }

    /** 上游成员 {@code onMovementInputUpdate(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/client/player/Input;)V}；未实现，调用即抛。 */
    public static void onMovementInputUpdate(net.minecraft.class_1657 a0, net.minecraft.class_744 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onMovementInputUpdate capability=stub");
    }

    /** 上游成员 {@code onScreenMouseClickedPre(Lnet/minecraft/client/gui/screens/Screen;DDI)Z}；未实现，调用即抛。 */
    public static boolean onScreenMouseClickedPre(net.minecraft.class_437 a0, double a1, double a2, int a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenMouseClickedPre capability=stub");
    }

    /** 上游成员 {@code onScreenMouseClickedPost(Lnet/minecraft/client/gui/screens/Screen;DDIZ)Z}；未实现，调用即抛。 */
    public static boolean onScreenMouseClickedPost(net.minecraft.class_437 a0, double a1, double a2, int a3, boolean a4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenMouseClickedPost capability=stub");
    }

    /** 上游成员 {@code onScreenMouseReleasedPre(Lnet/minecraft/client/gui/screens/Screen;DDI)Z}；未实现，调用即抛。 */
    public static boolean onScreenMouseReleasedPre(net.minecraft.class_437 a0, double a1, double a2, int a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenMouseReleasedPre capability=stub");
    }

    /** 上游成员 {@code onScreenMouseReleasedPost(Lnet/minecraft/client/gui/screens/Screen;DDIZ)Z}；未实现，调用即抛。 */
    public static boolean onScreenMouseReleasedPost(net.minecraft.class_437 a0, double a1, double a2, int a3, boolean a4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenMouseReleasedPost capability=stub");
    }

    /** 上游成员 {@code onScreenMouseDragPre(Lnet/minecraft/client/gui/screens/Screen;DDIDD)Z}；未实现，调用即抛。 */
    public static boolean onScreenMouseDragPre(net.minecraft.class_437 a0, double a1, double a2, int a3, double a4, double a5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenMouseDragPre capability=stub");
    }

    /** 上游成员 {@code onScreenMouseDragPost(Lnet/minecraft/client/gui/screens/Screen;DDIDD)V}；未实现，调用即抛。 */
    public static void onScreenMouseDragPost(net.minecraft.class_437 a0, double a1, double a2, int a3, double a4, double a5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenMouseDragPost capability=stub");
    }

    /** 上游成员 {@code onScreenMouseScrollPre(Lnet/minecraft/client/MouseHandler;Lnet/minecraft/client/gui/screens/Screen;D)Z}；未实现，调用即抛。 */
    public static boolean onScreenMouseScrollPre(net.minecraft.class_312 a0, net.minecraft.class_437 a1, double a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenMouseScrollPre capability=stub");
    }

    /** 上游成员 {@code onScreenMouseScrollPost(Lnet/minecraft/client/MouseHandler;Lnet/minecraft/client/gui/screens/Screen;D)V}；未实现，调用即抛。 */
    public static void onScreenMouseScrollPost(net.minecraft.class_312 a0, net.minecraft.class_437 a1, double a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenMouseScrollPost capability=stub");
    }

    /** 上游成员 {@code onScreenKeyPressedPre(Lnet/minecraft/client/gui/screens/Screen;III)Z}；未实现，调用即抛。 */
    public static boolean onScreenKeyPressedPre(net.minecraft.class_437 a0, int a1, int a2, int a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenKeyPressedPre capability=stub");
    }

    /** 上游成员 {@code onScreenKeyPressedPost(Lnet/minecraft/client/gui/screens/Screen;III)Z}；未实现，调用即抛。 */
    public static boolean onScreenKeyPressedPost(net.minecraft.class_437 a0, int a1, int a2, int a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenKeyPressedPost capability=stub");
    }

    /** 上游成员 {@code onScreenKeyReleasedPre(Lnet/minecraft/client/gui/screens/Screen;III)Z}；未实现，调用即抛。 */
    public static boolean onScreenKeyReleasedPre(net.minecraft.class_437 a0, int a1, int a2, int a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenKeyReleasedPre capability=stub");
    }

    /** 上游成员 {@code onScreenKeyReleasedPost(Lnet/minecraft/client/gui/screens/Screen;III)Z}；未实现，调用即抛。 */
    public static boolean onScreenKeyReleasedPost(net.minecraft.class_437 a0, int a1, int a2, int a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenKeyReleasedPost capability=stub");
    }

    /** 上游成员 {@code onScreenCharTypedPre(Lnet/minecraft/client/gui/screens/Screen;CI)Z}；未实现，调用即抛。 */
    public static boolean onScreenCharTypedPre(net.minecraft.class_437 a0, char a1, int a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenCharTypedPre capability=stub");
    }

    /** 上游成员 {@code onScreenCharTypedPost(Lnet/minecraft/client/gui/screens/Screen;CI)V}；未实现，调用即抛。 */
    public static void onScreenCharTypedPost(net.minecraft.class_437 a0, char a1, int a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onScreenCharTypedPost capability=stub");
    }

    /** 上游成员 {@code onRecipesUpdated(Lnet/minecraft/world/item/crafting/RecipeManager;)V}；未实现，调用即抛。 */
    public static void onRecipesUpdated(net.minecraft.class_1863 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onRecipesUpdated capability=stub");
    }

    /** 上游成员 {@code onMouseButtonPre(III)Z}；未实现，调用即抛。 */
    public static boolean onMouseButtonPre(int a0, int a1, int a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onMouseButtonPre capability=stub");
    }

    /** 上游成员 {@code onMouseButtonPost(III)V}；未实现，调用即抛。 */
    public static void onMouseButtonPost(int a0, int a1, int a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onMouseButtonPost capability=stub");
    }

    /** 上游成员 {@code onMouseScroll(Lnet/minecraft/client/MouseHandler;D)Z}；未实现，调用即抛。 */
    public static boolean onMouseScroll(net.minecraft.class_312 a0, double a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onMouseScroll capability=stub");
    }

    /** 上游成员 {@code onKeyInput(IIII)V}；未实现，调用即抛。 */
    public static void onKeyInput(int a0, int a1, int a2, int a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onKeyInput capability=stub");
    }

    /** 上游成员 {@code renderPistonMovedBlocks(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;ZILnet/minecraft/client/renderer/block/BlockRenderDispatcher;)V}；未实现，调用即抛。 */
    public static void renderPistonMovedBlocks(net.minecraft.class_2338 a0, net.minecraft.class_2680 a1, net.minecraft.class_4587 a2, net.minecraft.class_4597 a3, net.minecraft.class_1937 a4, boolean a5, int a6, net.minecraft.class_776 a7) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=renderPistonMovedBlocks capability=stub");
    }

    /** 上游成员 {@code shouldRenderEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z}；未实现，调用即抛。 */
    public static boolean shouldRenderEffect(net.minecraft.class_1293 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=shouldRenderEffect capability=stub");
    }

    /** 上游成员 {@code loadSpriteContents(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/server/packs/resources/Resource;Lnet/minecraft/client/resources/metadata/animation/FrameSize;Lcom/mojang/blaze3d/platform/NativeImage;Lnet/minecraft/client/resources/metadata/animation/AnimationMetadataSection;)Lnet/minecraft/client/renderer/texture/SpriteContents;}；未实现，调用即抛。 */
    public static net.minecraft.class_7764 loadSpriteContents(net.minecraft.class_2960 a0, net.minecraft.class_3298 a1, net.minecraft.class_7771 a2, net.minecraft.class_1011 a3, net.minecraft.class_1079 a4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=loadSpriteContents capability=stub");
    }

    /** 上游成员 {@code loadTextureAtlasSprite(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/renderer/texture/SpriteContents;IIIII)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;}；未实现，调用即抛。 */
    public static net.minecraft.class_1058 loadTextureAtlasSprite(net.minecraft.class_2960 a0, net.minecraft.class_7764 a1, int a2, int a3, int a4, int a5, int a6) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=loadTextureAtlasSprite capability=stub");
    }

    /** 上游成员 {@code loadLayerDefinitions(Lcom/google/common/collect/ImmutableMap$Builder;)V}；未实现，调用即抛。 */
    public static void loadLayerDefinitions(com.google.common.collect.ImmutableMap.Builder a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=loadLayerDefinitions capability=stub");
    }

    /** 上游成员 {@code processForgeListPingData(Lnet/minecraft/network/protocol/status/ServerStatus;Lnet/minecraft/client/multiplayer/ServerData;)V}；未实现，调用即抛。 */
    public static void processForgeListPingData(net.minecraft.class_2926 a0, net.minecraft.class_642 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=processForgeListPingData capability=stub");
    }

    /** 上游成员 {@code drawForgePingInfo(Lnet/minecraft/client/gui/screens/multiplayer/JoinMultiplayerScreen;Lnet/minecraft/client/multiplayer/ServerData;Lnet/minecraft/client/gui/GuiGraphics;IIIII)V}；未实现，调用即抛。 */
    public static void drawForgePingInfo(net.minecraft.class_500 a0, net.minecraft.class_642 a1, net.minecraft.class_332 a2, int a3, int a4, int a5, int a6, int a7) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=drawForgePingInfo capability=stub");
    }

    /** 上游成员 {@code handleClientLevelClosing(Lnet/minecraft/client/multiplayer/ClientLevel;)V}；未实现，调用即抛。 */
    public static void handleClientLevelClosing(net.minecraft.class_638 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=handleClientLevelClosing capability=stub");
    }

    /** 上游成员 {@code firePlayerLogin(Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/network/Connection;)V}；未实现，调用即抛。 */
    public static void firePlayerLogin(net.minecraft.class_636 a0, net.minecraft.class_746 a1, net.minecraft.class_2535 a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=firePlayerLogin capability=stub");
    }

    /** 上游成员 {@code firePlayerLogout(Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;Lnet/minecraft/client/player/LocalPlayer;)V}；未实现，调用即抛。 */
    public static void firePlayerLogout(net.minecraft.class_636 a0, net.minecraft.class_746 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=firePlayerLogout capability=stub");
    }

    /** 上游成员 {@code firePlayerRespawn(Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/network/Connection;)V}；未实现，调用即抛。 */
    public static void firePlayerRespawn(net.minecraft.class_636 a0, net.minecraft.class_746 a1, net.minecraft.class_746 a2, net.minecraft.class_2535 a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=firePlayerRespawn capability=stub");
    }

    /** 上游成员 {@code onRegisterParticleProviders(Lnet/minecraft/client/particle/ParticleEngine;)V}；未实现，调用即抛。 */
    public static void onRegisterParticleProviders(net.minecraft.class_702 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onRegisterParticleProviders capability=stub");
    }

    /** 上游成员 {@code onRegisterKeyMappings(Lnet/minecraft/client/Options;)V}；未实现，调用即抛。 */
    public static void onRegisterKeyMappings(net.minecraft.class_315 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onRegisterKeyMappings capability=stub");
    }

    /** 上游成员 {@code onClientChat(Lnet/minecraft/network/chat/ChatType$Bound;Lnet/minecraft/network/chat/Component;Ljava/util/UUID;)Lnet/minecraft/network/chat/Component;}；未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientChat(net.minecraft.class_2556.class_7602 a0, net.minecraft.class_2561 a1, java.util.UUID a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onClientChat capability=stub");
    }

    /** 上游成员 {@code onClientPlayerChat(Lnet/minecraft/network/chat/ChatType$Bound;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/PlayerChatMessage;Ljava/util/UUID;)Lnet/minecraft/network/chat/Component;}；未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientPlayerChat(net.minecraft.class_2556.class_7602 a0, net.minecraft.class_2561 a1, net.minecraft.class_7471 a2, java.util.UUID a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onClientPlayerChat capability=stub");
    }

    /** 上游成员 {@code onClientSystemChat(Lnet/minecraft/network/chat/Component;Z)Lnet/minecraft/network/chat/Component;}；未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientSystemChat(net.minecraft.class_2561 a0, boolean a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onClientSystemChat capability=stub");
    }

    /** 上游成员 {@code onClientSendMessage(Ljava/lang/String;)Ljava/lang/String;}；未实现，调用即抛。 */
    public static java.lang.String onClientSendMessage(java.lang.String a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onClientSendMessage capability=stub");
    }

    /** 上游成员 {@code getEntityRenderType(Lnet/minecraft/client/renderer/RenderType;Z)Lnet/minecraft/client/renderer/RenderType;}；未实现，调用即抛。 */
    public static net.minecraft.class_1921 getEntityRenderType(net.minecraft.class_1921 a0, boolean a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getEntityRenderType capability=stub");
    }

    /** 上游成员 {@code getTooltipFont(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/gui/Font;)Lnet/minecraft/client/gui/Font;}；未实现，调用即抛。 */
    public static net.minecraft.class_327 getTooltipFont(net.minecraft.class_1799 a0, net.minecraft.class_327 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getTooltipFont capability=stub");
    }

    /** 上游成员 {@code onRenderTooltipPre(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/gui/GuiGraphics;IIIILjava/util/List;Lnet/minecraft/client/gui/Font;Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;)Lnet/minecraftforge/client/event/RenderTooltipEvent$Pre;}；未实现，调用即抛。 */
    public static net.minecraftforge.client.event.RenderTooltipEvent.Pre onRenderTooltipPre(net.minecraft.class_1799 a0, net.minecraft.class_332 a1, int a2, int a3, int a4, int a5, java.util.List a6, net.minecraft.class_327 a7, net.minecraft.class_8000 a8) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onRenderTooltipPre capability=stub");
    }

    /** 上游成员 {@code gatherTooltipComponents(Lnet/minecraft/world/item/ItemStack;Ljava/util/List;IIILnet/minecraft/client/gui/Font;)Ljava/util/List;}；未实现，调用即抛。 */
    public static java.util.List gatherTooltipComponents(net.minecraft.class_1799 a0, java.util.List a1, int a2, int a3, int a4, net.minecraft.class_327 a5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=gatherTooltipComponents capability=stub");
    }

    /** 上游成员 {@code gatherTooltipComponentsFromElements(Lnet/minecraft/world/item/ItemStack;Ljava/util/List;IIILnet/minecraft/client/gui/Font;)Ljava/util/List;}；未实现，调用即抛。 */
    public static java.util.List gatherTooltipComponentsFromElements(net.minecraft.class_1799 a0, java.util.List a1, int a2, int a3, int a4, net.minecraft.class_327 a5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=gatherTooltipComponentsFromElements capability=stub");
    }

    /** 上游成员 {@code makeParticleRenderTypeComparator(Ljava/util/List;)Ljava/util/Comparator;}；未实现，调用即抛。 */
    public static java.util.Comparator makeParticleRenderTypeComparator(java.util.List a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=makeParticleRenderTypeComparator capability=stub");
    }

    /** 上游成员 {@code onToastAdd(Lnet/minecraft/client/gui/components/toasts/Toast;)Z}；未实现，调用即抛。 */
    public static boolean onToastAdd(net.minecraft.class_368 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onToastAdd capability=stub");
    }

    /** 上游成员 {@code createWorldConfirmationScreen(Ljava/lang/Runnable;)V}；未实现，调用即抛。 */
    public static void createWorldConfirmationScreen(java.lang.Runnable a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=createWorldConfirmationScreen capability=stub");
    }

    /** 上游成员 {@code renderFireOverlay(Lnet/minecraft/world/entity/player/Player;Lcom/mojang/blaze3d/vertex/PoseStack;)Z}；未实现，调用即抛。 */
    public static boolean renderFireOverlay(net.minecraft.class_1657 a0, net.minecraft.class_4587 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=renderFireOverlay capability=stub");
    }

    /** 上游成员 {@code renderWaterOverlay(Lnet/minecraft/world/entity/player/Player;Lcom/mojang/blaze3d/vertex/PoseStack;)Z}；未实现，调用即抛。 */
    public static boolean renderWaterOverlay(net.minecraft.class_1657 a0, net.minecraft.class_4587 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=renderWaterOverlay capability=stub");
    }

    /** 上游成员 {@code getMaxMipmapLevel(II)I}；未实现，调用即抛。 */
    public static int getMaxMipmapLevel(int a0, int a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getMaxMipmapLevel capability=stub");
    }

    /** 上游成员 {@code getShaderImportLocation(Ljava/lang/String;ZLjava/lang/String;)Lnet/minecraft/resources/ResourceLocation;}；未实现，调用即抛。 */
    public static net.minecraft.class_2960 getShaderImportLocation(java.lang.String a0, boolean a1, java.lang.String a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getShaderImportLocation capability=stub");
    }

    /** 上游成员 {@code onCreativeModeTabBuildContents(Lnet/minecraft/world/item/CreativeModeTab;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/item/CreativeModeTab$DisplayItemsGenerator;Lnet/minecraft/world/item/CreativeModeTab$ItemDisplayParameters;Lnet/minecraft/world/item/CreativeModeTab$Output;)V}；未实现，调用即抛。 */
    public static void onCreativeModeTabBuildContents(net.minecraft.class_1761 a0, net.minecraft.class_5321 a1, net.minecraft.class_1761.class_7914 a2, net.minecraft.class_1761.class_8128 a3, net.minecraft.class_1761.class_7704 a4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=onCreativeModeTabBuildContents capability=stub");
    }

    /** 上游成员 {@code getNearestStable(FFF)Lnet/minecraft/core/Direction;}；未实现，调用即抛。 */
    public static net.minecraft.class_2350 getNearestStable(float a0, float a1, float a2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=getNearestStable capability=stub");
    }

    /** 上游成员 {@code initClientHooks(Lnet/minecraft/client/Minecraft;Lnet/minecraft/server/packs/resources/ReloadableResourceManager;)V}；未实现，调用即抛。 */
    public static void initClientHooks(net.minecraft.class_310 a0, net.minecraft.class_3304 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.ForgeHooksClient member=initClientHooks capability=stub");
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public static java.lang.String forgeStatusLine;
    public static net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles onCameraSetup(net.minecraft.class_757 a0, net.minecraft.class_4184 a1, float a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onCameraSetup(Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/Camera;F)Lnet/minecraftforge/client/event/ViewportEvent$ComputeCameraAngles;");
    }
    public static net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered onClickInput(int a0, net.minecraft.class_304 a1, net.minecraft.class_1268 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onClickInput(ILnet/minecraft/client/KeyMapping;Lnet/minecraft/world/InteractionHand;)Lnet/minecraftforge/client/event/InputEvent$InteractionKeyMappingTriggered;");
    }
    public static net.minecraftforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress onCustomizeBossEventProgress(net.minecraft.class_332 a0, net.minecraft.class_1041 a1, net.minecraft.class_345 a2, int a3, int a4, int a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onCustomizeBossEventProgress(Lnet/minecraft/client/gui/GuiGraphics;Lcom/mojang/blaze3d/platform/Window;Lnet/minecraft/client/gui/components/LerpingBossEvent;III)Lnet/minecraftforge/client/event/CustomizeGuiOverlayEvent$BossEventProgress;");
    }
    public static net.minecraftforge.client.event.RenderTooltipEvent.Color onRenderTooltipColor(net.minecraft.class_1799 a0, net.minecraft.class_332 a1, int a2, int a3, net.minecraft.class_327 a4, java.util.List a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onRenderTooltipColor(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/client/gui/Font;Ljava/util/List;)Lnet/minecraftforge/client/event/RenderTooltipEvent$Color;");
    }
    public static net.minecraftforge.client.event.ScreenEvent.RenderInventoryMobEffects onScreenPotionSize(net.minecraft.class_437 a0, int a1, boolean a2, int a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onScreenPotionSize(Lnet/minecraft/client/gui/screens/Screen;IZI)Lnet/minecraftforge/client/event/ScreenEvent$RenderInventoryMobEffects;");
    }
    public static class ClientEvents {
        public static net.minecraft.class_5944 getEntityTranslucentUnlitShader() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient.ClientEvents#getEntityTranslucentUnlitShader()Lnet/minecraft/client/renderer/ShaderInstance;");
        }
        public static void registerShaders(net.minecraftforge.client.event.RegisterShadersEvent a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient.ClientEvents#registerShaders(Lnet/minecraftforge/client/event/RegisterShadersEvent;)V");
        }
        public ClientEvents() {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient.ClientEvents#<init>()V");
        }
    }
    // endregion generated by tools/shim-gen

    /** GUI 层栈（上游 {@code ForgeHooksClient#guiLayers}）。 */
    private static final java.util.Deque<class_437> guiLayers = new java.util.ArrayDeque<>();

    public static void pushGuiLayer(class_310 minecraft, class_437 screen) {
        if (minecraft.field_1755 != null) {
            guiLayers.push(minecraft.field_1755);
        }
        minecraft.field_1755 = java.util.Objects.requireNonNull(screen);
        screen.method_25423(minecraft, minecraft.method_22683().method_4486(), minecraft.method_22683().method_4502());
        minecraft.method_44713().method_37015(screen.method_25435());
    }

    public static void popGuiLayer(class_310 minecraft) {
        if (guiLayers.isEmpty()) {
            minecraft.method_1507(null);
            return;
        }
        minecraft.method_1507(guiLayers.pop());
        if (minecraft.field_1755 != null) {
            minecraft.method_44713().method_37015(minecraft.field_1755.method_25435());
        }
    }

    public static <T extends class_1309> void copyModelProperties(class_572<T> original, class_572<?> replacement) {
        ((net.minecraft.class_572) original).method_2818(replacement);
        replacement.field_3398.field_3665 = original.field_3398.field_3665;
        replacement.field_3394.field_3665 = original.field_3394.field_3665;
        replacement.field_3391.field_3665 = original.field_3391.field_3665;
        replacement.field_3401.field_3665 = original.field_3401.field_3665;
        replacement.field_27433.field_3665 = original.field_27433.field_3665;
        replacement.field_3392.field_3665 = original.field_3392.field_3665;
        replacement.field_3397.field_3665 = original.field_3397.field_3665;
    }

    public static class_4730 getBlockMaterial(class_2960 loc) {
        return new class_4730(class_1059.field_5275, loc);
    }

    public static boolean isBlockInSolidLayer(class_2680 state) {
        class_1087 model = class_310.method_1551().method_1541().method_3349(state);
        return model.getRenderTypes(state, class_5819.method_43047(), net.minecraftforge.client.model.data.ModelData.EMPTY)
                .contains(class_1921.method_23577());
    }

    public static boolean renderBlockOverlay(class_1657 player, class_4587 mat,
            net.minecraftforge.client.event.RenderBlockScreenEffectEvent.OverlayType type, class_2680 block, class_2338 pos) {
        return net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.client.event.RenderBlockScreenEffectEvent(player, mat, type, block, pos));
    }
    // region forge1211gen net/minecraftforge/client/ForgeHooksClient
    public  static boolean onClientDisconnect(net.minecraft.class_2535 a0, net.minecraft.class_310 a1, net.minecraft.class_437 a2, net.minecraft.class_2561 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onClientDisconnect(Lnet/minecraft/class_2535;Lnet/minecraft/class_310;Lnet/minecraft/class_437;Lnet/minecraft/class_2561;)Z");
    }
    public  static net.minecraft.class_2561 onClientSystemMessage(net.minecraft.class_2561 a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onClientSystemMessage(Lnet/minecraft/class_2561;Z)Lnet/minecraft/class_2561;");
    }
    public  static void onCustomizeChatEvent(net.minecraft.class_332 a0, net.minecraft.class_338 a1, net.minecraft.class_1041 a2, int a3, int a4, int a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onCustomizeChatEvent(Lnet/minecraft/class_332;Lnet/minecraft/class_338;Lnet/minecraft/class_1041;III)V");
    }
    public  static void onCustomizeDebugEvent(net.minecraft.class_332 a0, net.minecraft.class_1041 a1, float a2, java.util.List a3, boolean a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onCustomizeDebugEvent(Lnet/minecraft/class_332;Lnet/minecraft/class_1041;FLjava/util/List;Z)V");
    }
    public  static boolean onScreenCharTyped(net.minecraft.class_437 a0, char a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onScreenCharTyped(Lnet/minecraft/class_437;CI)Z");
    }
    public  static void onScreenKeyPressed(boolean[] a0, net.minecraft.class_437 a1, int a2, int a3, int a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onScreenKeyPressed([ZLnet/minecraft/class_437;III)V");
    }
    public  static void onScreenKeyReleased(boolean[] a0, net.minecraft.class_437 a1, int a2, int a3, int a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onScreenKeyReleased([ZLnet/minecraft/class_437;III)V");
    }
    public  static void onScreenMouseDrag(net.minecraft.class_437 a0, double a1, double a2, int a3, double a4, double a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onScreenMouseDrag(Lnet/minecraft/class_437;DDIDD)V");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/client/ForgeHooksClient
    public  static void dispatchRenderStage(net.minecraft.class_1921 a0, net.minecraft.class_761 a1, org.joml.Matrix4f a2, org.joml.Matrix4f a3, int a4, net.minecraft.class_4184 a5, net.minecraft.class_4604 a6) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#dispatchRenderStage(Lnet/minecraft/class_1921;Lnet/minecraft/class_761;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;ILnet/minecraft/class_4184;Lnet/minecraft/class_4604;)V");
    }
    public  static net.minecraft.class_7764 loadSpriteContents(net.minecraft.class_2960 a0, net.minecraft.class_3298 a1, net.minecraft.class_7771 a2, net.minecraft.class_1011 a3, net.minecraft.class_7368 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#loadSpriteContents(Lnet/minecraft/class_2960;Lnet/minecraft/class_3298;Lnet/minecraft/class_7771;Lnet/minecraft/class_1011;Lnet/minecraft/class_7368;)Lnet/minecraft/class_7764;");
    }
    public  static void onClientPauseChangePost(boolean a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onClientPauseChangePost(Z)V");
    }
    public  static boolean onClientPauseChangePre(boolean a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.ForgeHooksClient#onClientPauseChangePre(Z)Z");
    }
    // endregion forge1211gen2
}
