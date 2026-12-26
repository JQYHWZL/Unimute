package net.neoforged.neoforge.client;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.client.ClientHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/client/ClientHooks.java}。
 * <p>本类承载注入点面引用的 78 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class ClientHooks {
    private ClientHooks() {
    }

    /** 上游成员 {@code addAdditionalGeometry(Ljava/util/List;Ljava/util/function/Function;Lnet/minecraft/class_853;Lnet/minecraft/class_4587;)V}；语义未实现，调用即抛。 */
    public static void addAdditionalGeometry(java.util.List p0, java.util.function.Function p1, net.minecraft.class_853 p2, net.minecraft.class_4587 p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=addAdditionalGeometry(Ljava/util/List;Ljava/util/function/Function;Lnet/minecraft/class_853;Lnet/minecraft/class_4587;)V capability=stub");
    }

    /** 上游成员 {@code calculateFaceWithoutAO(Lnet/minecraft/class_1920;Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;Lnet/minecraft/class_777;Z[F[I)Z}；语义未实现，调用即抛。 */
    public static boolean calculateFaceWithoutAO(net.minecraft.class_1920 p0, net.minecraft.class_2680 p1, net.minecraft.class_2338 p2, net.minecraft.class_777 p3, boolean p4, float[] p5, int[] p6) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=calculateFaceWithoutAO(Lnet/minecraft/class_1920;Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;Lnet/minecraft/class_777;Z[F[I)Z capability=stub");
    }

    /** 上游成员 {@code clearGuiLayers(Lnet/minecraft/class_310;)V}；语义未实现，调用即抛。 */
    public static void clearGuiLayers(net.minecraft.class_310 p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=clearGuiLayers(Lnet/minecraft/class_310;)V capability=stub");
    }

    /** 上游成员 {@code drawScreen(Lnet/minecraft/class_437;Lnet/minecraft/class_332;IIF)V}；语义未实现，调用即抛。 */
    public static void drawScreen(net.minecraft.class_437 p0, net.minecraft.class_332 p1, int p2, int p3, float p4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=drawScreen(Lnet/minecraft/class_437;Lnet/minecraft/class_332;IIF)V capability=stub");
    }

    /** 上游成员 {@code fillNormal([ILnet/minecraft/class_2350;)V}；语义未实现，调用即抛。 */
    public static void fillNormal(int[] p0, net.minecraft.class_2350 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=fillNormal([ILnet/minecraft/class_2350;)V capability=stub");
    }

    /** 上游成员 {@code fireClientTickPost()V}；语义未实现，调用即抛。 */
    public static void fireClientTickPost() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientTickEvent.Post());
    }

    /** 上游成员 {@code fireClientTickPre()V}；语义未实现，调用即抛。 */
    public static void fireClientTickPre() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientTickEvent.Pre());
    }

    /** 上游成员 {@code firePlayerLogin(Lnet/minecraft/class_636;Lnet/minecraft/class_746;Lnet/minecraft/class_2535;)V}；语义未实现，调用即抛。 */
    public static void firePlayerLogin(net.minecraft.class_636 p0, net.minecraft.class_746 p1, net.minecraft.class_2535 p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=firePlayerLogin(Lnet/minecraft/class_636;Lnet/minecraft/class_746;Lnet/minecraft/class_2535;)V capability=stub");
    }

    /** 上游成员 {@code firePlayerLogout(Lnet/minecraft/class_636;Lnet/minecraft/class_746;)V}；语义未实现，调用即抛。 */
    public static void firePlayerLogout(net.minecraft.class_636 p0, net.minecraft.class_746 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=firePlayerLogout(Lnet/minecraft/class_636;Lnet/minecraft/class_746;)V capability=stub");
    }

    /** 上游成员 {@code firePlayerRespawn(Lnet/minecraft/class_636;Lnet/minecraft/class_746;Lnet/minecraft/class_746;Lnet/minecraft/class_2535;)V}；语义未实现，调用即抛。 */
    public static void firePlayerRespawn(net.minecraft.class_636 p0, net.minecraft.class_746 p1, net.minecraft.class_746 p2, net.minecraft.class_2535 p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=firePlayerRespawn(Lnet/minecraft/class_636;Lnet/minecraft/class_746;Lnet/minecraft/class_746;Lnet/minecraft/class_2535;)V capability=stub");
    }

    /** 上游成员 {@code fixItemModelSeams(Ljava/util/List;Lnet/minecraft/class_1058;)Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List fixItemModelSeams(java.util.List p0, net.minecraft.class_1058 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=fixItemModelSeams(Ljava/util/List;Lnet/minecraft/class_1058;)Ljava/util/List; capability=stub");
    }

    /** 上游成员 {@code gatherAdditionalRenderers(Lnet/minecraft/class_2338;Lnet/minecraft/class_1937;)Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List gatherAdditionalRenderers(net.minecraft.class_2338 p0, net.minecraft.class_1937 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=gatherAdditionalRenderers(Lnet/minecraft/class_2338;Lnet/minecraft/class_1937;)Ljava/util/List; capability=stub");
    }

    /** 上游成员 {@code getDetachedCameraDistance(Lnet/minecraft/class_4184;ZFF)F}；语义未实现，调用即抛。 */
    public static float getDetachedCameraDistance(net.minecraft.class_4184 p0, boolean p1, float p2, float p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=getDetachedCameraDistance(Lnet/minecraft/class_4184;ZFF)F capability=stub");
    }

    /** 上游成员 {@code getEffectTooltip(Lnet/minecraft/class_485;Lnet/minecraft/class_1293;Ljava/util/List;)Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List getEffectTooltip(net.minecraft.class_485 p0, net.minecraft.class_1293 p1, java.util.List p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=getEffectTooltip(Lnet/minecraft/class_485;Lnet/minecraft/class_1293;Ljava/util/List;)Ljava/util/List; capability=stub");
    }

    /** 上游成员 {@code getFieldOfView(Lnet/minecraft/class_757;Lnet/minecraft/class_4184;DDZ)D}；语义未实现，调用即抛。 */
    public static double getFieldOfView(net.minecraft.class_757 p0, net.minecraft.class_4184 p1, double p2, double p3, boolean p4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=getFieldOfView(Lnet/minecraft/class_757;Lnet/minecraft/class_4184;DDZ)D capability=stub");
    }

    /** 上游成员 {@code getFieldOfViewModifier(Lnet/minecraft/class_1657;F)F}；语义未实现，调用即抛。 */
    public static float getFieldOfViewModifier(net.minecraft.class_1657 p0, float p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=getFieldOfViewModifier(Lnet/minecraft/class_1657;F)F capability=stub");
    }

    /** 上游成员 {@code getFogColor(Lnet/minecraft/class_4184;FLnet/minecraft/class_638;IFFFF)Lorg/joml/Vector3f;}；语义未实现，调用即抛。 */
    public static org.joml.Vector3f getFogColor(net.minecraft.class_4184 p0, float p1, net.minecraft.class_638 p2, int p3, float p4, float p5, float p6, float p7) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=getFogColor(Lnet/minecraft/class_4184;FLnet/minecraft/class_638;IFFFF)Lorg/joml/Vector3f; capability=stub");
    }

    /** 上游成员 {@code getGuiFarPlane()F}；语义未实现，调用即抛。 */
    public static float getGuiFarPlane() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=getGuiFarPlane()F capability=stub");
    }

    /** 上游成员 {@code getMaxMipmapLevel(II)I}；语义未实现，调用即抛。 */
    public static int getMaxMipmapLevel(int p0, int p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=getMaxMipmapLevel(II)I capability=stub");
    }

    /** 上游成员 {@code getTurnPlayerValues(DZ)Lnet/neoforged/neoforge/client/event/CalculatePlayerTurnEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent getTurnPlayerValues(double p0, boolean p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=getTurnPlayerValues(DZ)Lnet/neoforged/neoforge/client/event/CalculatePlayerTurnEvent; capability=stub");
    }

    /** 上游成员 {@code handleCameraTransforms(Lnet/minecraft/class_4587;Lnet/minecraft/class_1087;Lnet/minecraft/class_811;Z)Lnet/minecraft/class_1087;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1087 handleCameraTransforms(net.minecraft.class_4587 p0, net.minecraft.class_1087 p1, net.minecraft.class_811 p2, boolean p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=handleCameraTransforms(Lnet/minecraft/class_4587;Lnet/minecraft/class_1087;Lnet/minecraft/class_811;Z)Lnet/minecraft/class_1087; capability=stub");
    }

    /** 上游成员 {@code initClientHooks(Lnet/minecraft/class_310;Lnet/minecraft/class_3304;)V}；语义未实现，调用即抛。 */
    public static void initClientHooks(net.minecraft.class_310 p0, net.minecraft.class_3304 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=initClientHooks(Lnet/minecraft/class_310;Lnet/minecraft/class_3304;)V capability=stub");
    }

    /** 上游成员 {@code isBlockEntityRendererVisible(Lnet/minecraft/class_824;Lnet/minecraft/class_2586;Lnet/minecraft/class_4604;)Z}；语义未实现，调用即抛。 */
    public static boolean isBlockEntityRendererVisible(net.minecraft.class_824 p0, net.minecraft.class_2586 p1, net.minecraft.class_4604 p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=isBlockEntityRendererVisible(Lnet/minecraft/class_824;Lnet/minecraft/class_2586;Lnet/minecraft/class_4604;)Z capability=stub");
    }

    /** 上游成员 {@code isNameplateInRenderDistance(Lnet/minecraft/class_1297;D)Z}；语义未实现，调用即抛。 */
    public static boolean isNameplateInRenderDistance(net.minecraft.class_1297 p0, double p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=isNameplateInRenderDistance(Lnet/minecraft/class_1297;D)Z capability=stub");
    }

    /** 上游成员 {@code loadEntityShader(Lnet/minecraft/class_1297;Lnet/minecraft/class_757;)V}；语义未实现，调用即抛。 */
    public static void loadEntityShader(net.minecraft.class_1297 p0, net.minecraft.class_757 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=loadEntityShader(Lnet/minecraft/class_1297;Lnet/minecraft/class_757;)V capability=stub");
    }

    /** 上游成员 {@code loadLayerDefinitions(Lcom/google/common/collect/ImmutableMap$Builder;)V}；语义未实现，调用即抛。 */
    public static void loadLayerDefinitions(com.google.common.collect.ImmutableMap.Builder p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=loadLayerDefinitions(Lcom/google/common/collect/ImmutableMap$Builder;)V capability=stub");
    }

    /** 上游成员 {@code onBlockColorsInit(Lnet/minecraft/class_324;)V}；语义未实现，调用即抛。 */
    public static void onBlockColorsInit(net.minecraft.class_324 p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onBlockColorsInit(Lnet/minecraft/class_324;)V capability=stub");
    }

    /** 上游成员 {@code onClickInput(ILnet/minecraft/class_304;Lnet/minecraft/class_1268;)Lnet/neoforged/neoforge/client/event/InputEvent$InteractionKeyMappingTriggered;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered onClickInput(int p0, net.minecraft.class_304 p1, net.minecraft.class_1268 p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onClickInput(ILnet/minecraft/class_304;Lnet/minecraft/class_1268;)Lnet/neoforged/neoforge/client/event/InputEvent$InteractionKeyMappingTriggered; capability=stub");
    }

    /** 上游成员 {@code onClientChangeGameType(Lnet/minecraft/class_640;Lnet/minecraft/class_1934;Lnet/minecraft/class_1934;)V}；语义未实现，调用即抛。 */
    public static void onClientChangeGameType(net.minecraft.class_640 p0, net.minecraft.class_1934 p1, net.minecraft.class_1934 p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onClientChangeGameType(Lnet/minecraft/class_640;Lnet/minecraft/class_1934;Lnet/minecraft/class_1934;)V capability=stub");
    }

    /** 上游成员 {@code onClientChat(Lnet/minecraft/class_2556$class_7602;Lnet/minecraft/class_2561;Ljava/util/UUID;)Lnet/minecraft/class_2561;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientChat(net.minecraft.class_2556.class_7602 p0, net.minecraft.class_2561 p1, java.util.UUID p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onClientChat(Lnet/minecraft/class_2556$class_7602;Lnet/minecraft/class_2561;Ljava/util/UUID;)Lnet/minecraft/class_2561; capability=stub");
    }

    /** 上游成员 {@code onClientPauseChangePost(Z)V}；语义未实现，调用即抛。 */
    public static void onClientPauseChangePost(boolean p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onClientPauseChangePost(Z)V capability=stub");
    }

    /** 上游成员 {@code onClientPauseChangePre(Z)Z}；语义未实现，调用即抛。 */
    public static boolean onClientPauseChangePre(boolean p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onClientPauseChangePre(Z)Z capability=stub");
    }

    /** 上游成员 {@code onClientPlayerChat(Lnet/minecraft/class_2556$class_7602;Lnet/minecraft/class_2561;Lnet/minecraft/class_7471;Ljava/util/UUID;)Lnet/minecraft/class_2561;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientPlayerChat(net.minecraft.class_2556.class_7602 p0, net.minecraft.class_2561 p1, net.minecraft.class_7471 p2, java.util.UUID p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onClientPlayerChat(Lnet/minecraft/class_2556$class_7602;Lnet/minecraft/class_2561;Lnet/minecraft/class_7471;Ljava/util/UUID;)Lnet/minecraft/class_2561; capability=stub");
    }

    /** 上游成员 {@code onClientSystemChat(Lnet/minecraft/class_2561;Z)Lnet/minecraft/class_2561;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientSystemChat(net.minecraft.class_2561 p0, boolean p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onClientSystemChat(Lnet/minecraft/class_2561;Z)Lnet/minecraft/class_2561; capability=stub");
    }

    /** 上游成员 {@code onCustomizeBossEventProgress(Lnet/minecraft/class_332;Lnet/minecraft/class_1041;Lnet/minecraft/class_345;III)Lnet/neoforged/neoforge/client/event/CustomizeGuiOverlayEvent$BossEventProgress;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress onCustomizeBossEventProgress(net.minecraft.class_332 p0, net.minecraft.class_1041 p1, net.minecraft.class_345 p2, int p3, int p4, int p5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onCustomizeBossEventProgress(Lnet/minecraft/class_332;Lnet/minecraft/class_1041;Lnet/minecraft/class_345;III)Lnet/neoforged/neoforge/client/event/CustomizeGuiOverlayEvent$BossEventProgress; capability=stub");
    }

    /** 上游成员 {@code onFogRender(Lnet/minecraft/class_758$class_4596;Lnet/minecraft/class_5636;Lnet/minecraft/class_4184;FFFFLnet/minecraft/class_6854;)V}；语义未实现，调用即抛。 */
    public static void onFogRender(net.minecraft.class_758.class_4596 p0, net.minecraft.class_5636 p1, net.minecraft.class_4184 p2, float p3, float p4, float p5, float p6, net.minecraft.class_6854 p7) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onFogRender(Lnet/minecraft/class_758$class_4596;Lnet/minecraft/class_5636;Lnet/minecraft/class_4184;FFFFLnet/minecraft/class_6854;)V capability=stub");
    }

    /** 上游成员 {@code onItemColorsInit(Lnet/minecraft/class_325;Lnet/minecraft/class_324;)V}；语义未实现，调用即抛。 */
    public static void onItemColorsInit(net.minecraft.class_325 p0, net.minecraft.class_324 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onItemColorsInit(Lnet/minecraft/class_325;Lnet/minecraft/class_324;)V capability=stub");
    }

    /** 上游成员 {@code onKeyInput(IIII)V}；语义未实现，调用即抛。 */
    public static void onKeyInput(int p0, int p1, int p2, int p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onKeyInput(IIII)V capability=stub");
    }

    /** 上游成员 {@code onModelBake(Lnet/minecraft/class_1092;Ljava/util/Map;Lnet/minecraft/class_1088;)V}；语义未实现，调用即抛。 */
    public static void onModelBake(net.minecraft.class_1092 p0, java.util.Map p1, net.minecraft.class_1088 p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onModelBake(Lnet/minecraft/class_1092;Ljava/util/Map;Lnet/minecraft/class_1088;)V capability=stub");
    }

    /** 上游成员 {@code onModifyBakingResult(Ljava/util/Map;Ljava/util/Map;Lnet/minecraft/class_1088;)V}；语义未实现，调用即抛。 */
    public static void onModifyBakingResult(java.util.Map p0, java.util.Map p1, net.minecraft.class_1088 p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onModifyBakingResult(Ljava/util/Map;Ljava/util/Map;Lnet/minecraft/class_1088;)V capability=stub");
    }

    /** 上游成员 {@code onMouseButtonPost(III)V}；语义未实现，调用即抛。 */
    public static void onMouseButtonPost(int p0, int p1, int p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onMouseButtonPost(III)V capability=stub");
    }

    /** 上游成员 {@code onMouseButtonPre(III)Z}；语义未实现，调用即抛。 */
    public static boolean onMouseButtonPre(int p0, int p1, int p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onMouseButtonPre(III)Z capability=stub");
    }

    /** 上游成员 {@code onMouseScroll(Lnet/minecraft/class_312;DD)Z}；语义未实现，调用即抛。 */
    public static boolean onMouseScroll(net.minecraft.class_312 p0, double p1, double p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onMouseScroll(Lnet/minecraft/class_312;DD)Z capability=stub");
    }

    /** 上游成员 {@code onMovementInputUpdate(Lnet/minecraft/class_1657;Lnet/minecraft/class_744;)V}；语义未实现，调用即抛。 */
    public static void onMovementInputUpdate(net.minecraft.class_1657 p0, net.minecraft.class_744 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onMovementInputUpdate(Lnet/minecraft/class_1657;Lnet/minecraft/class_744;)V capability=stub");
    }

    /** 上游成员 {@code onRecipesUpdated(Lnet/minecraft/class_1863;)V}；语义未实现，调用即抛。 */
    public static void onRecipesUpdated(net.minecraft.class_1863 p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onRecipesUpdated(Lnet/minecraft/class_1863;)V capability=stub");
    }

    /** 上游成员 {@code onRegisterAdditionalModels(Ljava/util/Set;)V}；语义未实现，调用即抛。 */
    public static void onRegisterAdditionalModels(java.util.Set p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onRegisterAdditionalModels(Ljava/util/Set;)V capability=stub");
    }

    /** 上游成员 {@code onRegisterParticleProviders(Lnet/minecraft/class_702;)V}；语义未实现，调用即抛。 */
    public static void onRegisterParticleProviders(net.minecraft.class_702 p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onRegisterParticleProviders(Lnet/minecraft/class_702;)V capability=stub");
    }

    /** 上游成员 {@code onRenderTooltipColor(Lnet/minecraft/class_1799;Lnet/minecraft/class_332;IILnet/minecraft/class_327;Ljava/util/List;)Lnet/neoforged/neoforge/client/event/RenderTooltipEvent$Color;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.RenderTooltipEvent.Color onRenderTooltipColor(net.minecraft.class_1799 p0, net.minecraft.class_332 p1, int p2, int p3, net.minecraft.class_327 p4, java.util.List p5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onRenderTooltipColor(Lnet/minecraft/class_1799;Lnet/minecraft/class_332;IILnet/minecraft/class_327;Ljava/util/List;)Lnet/neoforged/neoforge/client/event/RenderTooltipEvent$Color; capability=stub");
    }

    /** 上游成员 {@code onRenderTooltipPre(Lnet/minecraft/class_1799;Lnet/minecraft/class_332;IIIILjava/util/List;Lnet/minecraft/class_327;Lnet/minecraft/class_8000;)Lnet/neoforged/neoforge/client/event/RenderTooltipEvent$Pre;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.RenderTooltipEvent.Pre onRenderTooltipPre(net.minecraft.class_1799 p0, net.minecraft.class_332 p1, int p2, int p3, int p4, int p5, java.util.List p6, net.minecraft.class_327 p7, net.minecraft.class_8000 p8) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onRenderTooltipPre(Lnet/minecraft/class_1799;Lnet/minecraft/class_332;IIIILjava/util/List;Lnet/minecraft/class_327;Lnet/minecraft/class_8000;)Lnet/neoforged/neoforge/client/event/RenderTooltipEvent$Pre; capability=stub");
    }

    /** 上游成员 {@code onScreenCharTypedPost(Lnet/minecraft/class_437;CI)V}；语义未实现，调用即抛。 */
    public static void onScreenCharTypedPost(net.minecraft.class_437 p0, char p1, int p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenCharTypedPost(Lnet/minecraft/class_437;CI)V capability=stub");
    }

    /** 上游成员 {@code onScreenCharTypedPre(Lnet/minecraft/class_437;CI)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenCharTypedPre(net.minecraft.class_437 p0, char p1, int p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenCharTypedPre(Lnet/minecraft/class_437;CI)Z capability=stub");
    }

    /** 上游成员 {@code onScreenKeyPressedPost(Lnet/minecraft/class_437;III)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenKeyPressedPost(net.minecraft.class_437 p0, int p1, int p2, int p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenKeyPressedPost(Lnet/minecraft/class_437;III)Z capability=stub");
    }

    /** 上游成员 {@code onScreenKeyPressedPre(Lnet/minecraft/class_437;III)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenKeyPressedPre(net.minecraft.class_437 p0, int p1, int p2, int p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenKeyPressedPre(Lnet/minecraft/class_437;III)Z capability=stub");
    }

    /** 上游成员 {@code onScreenKeyReleasedPost(Lnet/minecraft/class_437;III)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenKeyReleasedPost(net.minecraft.class_437 p0, int p1, int p2, int p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenKeyReleasedPost(Lnet/minecraft/class_437;III)Z capability=stub");
    }

    /** 上游成员 {@code onScreenKeyReleasedPre(Lnet/minecraft/class_437;III)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenKeyReleasedPre(net.minecraft.class_437 p0, int p1, int p2, int p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenKeyReleasedPre(Lnet/minecraft/class_437;III)Z capability=stub");
    }

    /** 上游成员 {@code onScreenMouseClickedPost(Lnet/minecraft/class_437;DDIZ)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseClickedPost(net.minecraft.class_437 p0, double p1, double p2, int p3, boolean p4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenMouseClickedPost(Lnet/minecraft/class_437;DDIZ)Z capability=stub");
    }

    /** 上游成员 {@code onScreenMouseClickedPre(Lnet/minecraft/class_437;DDI)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseClickedPre(net.minecraft.class_437 p0, double p1, double p2, int p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenMouseClickedPre(Lnet/minecraft/class_437;DDI)Z capability=stub");
    }

    /** 上游成员 {@code onScreenMouseDragPost(Lnet/minecraft/class_437;DDIDD)V}；语义未实现，调用即抛。 */
    public static void onScreenMouseDragPost(net.minecraft.class_437 p0, double p1, double p2, int p3, double p4, double p5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenMouseDragPost(Lnet/minecraft/class_437;DDIDD)V capability=stub");
    }

    /** 上游成员 {@code onScreenMouseDragPre(Lnet/minecraft/class_437;DDIDD)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseDragPre(net.minecraft.class_437 p0, double p1, double p2, int p3, double p4, double p5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenMouseDragPre(Lnet/minecraft/class_437;DDIDD)Z capability=stub");
    }

    /** 上游成员 {@code onScreenMouseReleasedPost(Lnet/minecraft/class_437;DDIZ)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseReleasedPost(net.minecraft.class_437 p0, double p1, double p2, int p3, boolean p4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenMouseReleasedPost(Lnet/minecraft/class_437;DDIZ)Z capability=stub");
    }

    /** 上游成员 {@code onScreenMouseReleasedPre(Lnet/minecraft/class_437;DDI)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseReleasedPre(net.minecraft.class_437 p0, double p1, double p2, int p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenMouseReleasedPre(Lnet/minecraft/class_437;DDI)Z capability=stub");
    }

    /** 上游成员 {@code onScreenMouseScrollPost(Lnet/minecraft/class_312;Lnet/minecraft/class_437;DD)V}；语义未实现，调用即抛。 */
    public static void onScreenMouseScrollPost(net.minecraft.class_312 p0, net.minecraft.class_437 p1, double p2, double p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenMouseScrollPost(Lnet/minecraft/class_312;Lnet/minecraft/class_437;DD)V capability=stub");
    }

    /** 上游成员 {@code onScreenMouseScrollPre(Lnet/minecraft/class_312;Lnet/minecraft/class_437;DD)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseScrollPre(net.minecraft.class_312 p0, net.minecraft.class_437 p1, double p2, double p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenMouseScrollPre(Lnet/minecraft/class_312;Lnet/minecraft/class_437;DD)Z capability=stub");
    }

    /** 上游成员 {@code onScreenPotionSize(Lnet/minecraft/class_437;IZI)Lnet/neoforged/neoforge/client/event/ScreenEvent$RenderInventoryMobEffects;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.ScreenEvent.RenderInventoryMobEffects onScreenPotionSize(net.minecraft.class_437 p0, int p1, boolean p2, int p3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenPotionSize(Lnet/minecraft/class_437;IZI)Lnet/neoforged/neoforge/client/event/ScreenEvent$RenderInventoryMobEffects; capability=stub");
    }

    /** 上游成员 {@code onScreenshot(Lnet/minecraft/class_1011;Ljava/io/File;)Lnet/neoforged/neoforge/client/event/ScreenshotEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.ScreenshotEvent onScreenshot(net.minecraft.class_1011 p0, java.io.File p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onScreenshot(Lnet/minecraft/class_1011;Ljava/io/File;)Lnet/neoforged/neoforge/client/event/ScreenshotEvent; capability=stub");
    }

    /** 上游成员 {@code onTextureAtlasStitched(Lnet/minecraft/class_1059;)V}；语义未实现，调用即抛。 */
    public static void onTextureAtlasStitched(net.minecraft.class_1059 p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onTextureAtlasStitched(Lnet/minecraft/class_1059;)V capability=stub");
    }

    /** 上游成员 {@code onToastAdd(Lnet/minecraft/class_368;)Z}；语义未实现，调用即抛。 */
    public static boolean onToastAdd(net.minecraft.class_368 p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=onToastAdd(Lnet/minecraft/class_368;)Z capability=stub");
    }

    /** 上游成员 {@code playSound(Lnet/minecraft/class_1140;Lnet/minecraft/class_1113;)Lnet/minecraft/class_1113;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1113 playSound(net.minecraft.class_1140 p0, net.minecraft.class_1113 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=playSound(Lnet/minecraft/class_1140;Lnet/minecraft/class_1113;)Lnet/minecraft/class_1113; capability=stub");
    }

    /** 上游成员 {@code renderBlockOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;Lnet/neoforged/neoforge/client/event/RenderBlockScreenEffectEvent$OverlayType;Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;)Z}；语义未实现，调用即抛。 */
    public static boolean renderBlockOverlay(net.minecraft.class_1657 p0, net.minecraft.class_4587 p1, net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent.OverlayType p2, net.minecraft.class_2680 p3, net.minecraft.class_2338 p4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=renderBlockOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;Lnet/neoforged/neoforge/client/event/RenderBlockScreenEffectEvent$OverlayType;Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;)Z capability=stub");
    }

    /** 上游成员 {@code renderFireOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;)Z}；语义未实现，调用即抛。 */
    public static boolean renderFireOverlay(net.minecraft.class_1657 p0, net.minecraft.class_4587 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=renderFireOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;)Z capability=stub");
    }

    /** 上游成员 {@code renderMainMenu(Lnet/minecraft/class_442;Lnet/minecraft/class_332;Lnet/minecraft/class_327;III)V}；语义未实现，调用即抛。 */
    public static void renderMainMenu(net.minecraft.class_442 p0, net.minecraft.class_332 p1, net.minecraft.class_327 p2, int p3, int p4, int p5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=renderMainMenu(Lnet/minecraft/class_442;Lnet/minecraft/class_332;Lnet/minecraft/class_327;III)V capability=stub");
    }

    /** 上游成员 {@code renderPistonMovedBlocks(Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;Lnet/minecraft/class_1937;ZILnet/minecraft/class_776;)V}；语义未实现，调用即抛。 */
    public static void renderPistonMovedBlocks(net.minecraft.class_2338 p0, net.minecraft.class_2680 p1, net.minecraft.class_4587 p2, net.minecraft.class_4597 p3, net.minecraft.class_1937 p4, boolean p5, int p6, net.minecraft.class_776 p7) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=renderPistonMovedBlocks(Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;Lnet/minecraft/class_1937;ZILnet/minecraft/class_776;)V capability=stub");
    }

    /** 上游成员 {@code renderSpecificFirstPersonArm(Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;ILnet/minecraft/class_742;Lnet/minecraft/class_1306;)Z}；语义未实现，调用即抛。 */
    public static boolean renderSpecificFirstPersonArm(net.minecraft.class_4587 p0, net.minecraft.class_4597 p1, int p2, net.minecraft.class_742 p3, net.minecraft.class_1306 p4) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=renderSpecificFirstPersonArm(Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;ILnet/minecraft/class_742;Lnet/minecraft/class_1306;)Z capability=stub");
    }

    /** 上游成员 {@code renderSpecificFirstPersonHand(Lnet/minecraft/class_1268;Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;IFFFFLnet/minecraft/class_1799;)Z}；语义未实现，调用即抛。 */
    public static boolean renderSpecificFirstPersonHand(net.minecraft.class_1268 p0, net.minecraft.class_4587 p1, net.minecraft.class_4597 p2, int p3, float p4, float p5, float p6, float p7, net.minecraft.class_1799 p8) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=renderSpecificFirstPersonHand(Lnet/minecraft/class_1268;Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;IFFFFLnet/minecraft/class_1799;)Z capability=stub");
    }

    /** 上游成员 {@code renderWaterOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;)Z}；语义未实现，调用即抛。 */
    public static boolean renderWaterOverlay(net.minecraft.class_1657 p0, net.minecraft.class_4587 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=renderWaterOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;)Z capability=stub");
    }

    /** 上游成员 {@code resizeGuiLayers(Lnet/minecraft/class_310;II)V}；语义未实现，调用即抛。 */
    public static void resizeGuiLayers(net.minecraft.class_310 p0, int p1, int p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=resizeGuiLayers(Lnet/minecraft/class_310;II)V capability=stub");
    }

    /** 上游成员 {@code selectMusic(Lnet/minecraft/class_5195;Lnet/minecraft/class_1113;)Lnet/minecraft/class_5195;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_5195 selectMusic(net.minecraft.class_5195 p0, net.minecraft.class_1113 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=selectMusic(Lnet/minecraft/class_5195;Lnet/minecraft/class_1113;)Lnet/minecraft/class_5195; capability=stub");
    }

    /** 上游成员 {@code shouldCauseReequipAnimation(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;I)Z}；语义未实现，调用即抛。 */
    public static boolean shouldCauseReequipAnimation(net.minecraft.class_1799 p0, net.minecraft.class_1799 p1, int p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=shouldCauseReequipAnimation(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;I)Z capability=stub");
    }
}
