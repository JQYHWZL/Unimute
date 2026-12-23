package net.minecraftforge.client;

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
}
