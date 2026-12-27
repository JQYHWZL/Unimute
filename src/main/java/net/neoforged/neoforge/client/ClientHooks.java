package net.neoforged.neoforge.client;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.client.ClientHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/client/ClientHooks.java}。
 * <p>本类承载注入点面引用的 78 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class ClientHooks {

    private static boolean initializedClientHooks = false;
    private static final java.util.Map<Object, java.util.function.Supplier<?>> layerDefinitions = new java.util.HashMap<>();
    private static final java.util.List<net.minecraft.class_437> guiLayers = new java.util.ArrayList<>();
    public static String forgeStatusLine;

    private ClientHooks() {
    }

    /** 上游成员 {@code addAdditionalGeometry(Ljava/util/List;Ljava/util/function/Function;Lnet/minecraft/class_853;Lnet/minecraft/class_4587;)V}；按上游语义实现。 */
    public static void addAdditionalGeometry(java.util.List p0, java.util.function.Function p1, net.minecraft.class_853 p2, net.minecraft.class_4587 p3) {
        if (p0.isEmpty()) {
            return;
        }
        net.neoforged.neoforge.client.event.AddSectionGeometryEvent.SectionRenderingContext context =
                new net.neoforged.neoforge.client.event.AddSectionGeometryEvent.SectionRenderingContext(p1, p2, p3);
        for (Object renderer : p0) {
            ((net.neoforged.neoforge.client.event.AddSectionGeometryEvent.AdditionalSectionRenderer) renderer).render(context);
        }
    }

    /** 上游成员 {@code calculateFaceWithoutAO(Lnet/minecraft/class_1920;Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;Lnet/minecraft/class_777;Z[F[I)Z}；语义未实现，调用即抛。 */
    public static boolean calculateFaceWithoutAO(net.minecraft.class_1920 p0, net.minecraft.class_2680 p1, net.minecraft.class_2338 p2, net.minecraft.class_777 p3, boolean p4, float[] p5, int[] p6) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks member=calculateFaceWithoutAO(Lnet/minecraft/class_1920;Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;Lnet/minecraft/class_777;Z[F[I)Z capability=stub");
    }

    /** 上游成员 {@code clearGuiLayers(Lnet/minecraft/class_310;)V}；语义未实现，调用即抛。 */
    public static void clearGuiLayers(net.minecraft.class_310 p0) {
        guiLayers.clear();
    }

    /** 上游成员 {@code drawScreen(Lnet/minecraft/class_437;Lnet/minecraft/class_332;IIF)V}；语义未实现，调用即抛。 */
    public static void drawScreen(net.minecraft.class_437 p0, net.minecraft.class_332 p1, int p2, int p3, float p4) {
        p1.method_51448().method_22903();
        guiLayers.forEach(layer -> {
            layer.method_25394(p1, Integer.MAX_VALUE, Integer.MAX_VALUE, p4);
            p1.method_51448().method_22904(0, 0, 10000);
        });
        p0.method_25394(p1, p2, p3, p4);
        p1.method_51448().method_22909();
    }

    /** 上游成员 {@code fillNormal([ILnet/minecraft/class_2350;)V}；语义未实现，调用即抛。 */
    public static void fillNormal(int[] p0, net.minecraft.class_2350 p1) {
        org.joml.Vector3f v1 = getVertexPos(p0, 3);
        org.joml.Vector3f t1 = getVertexPos(p0, 1);
        org.joml.Vector3f v2 = getVertexPos(p0, 2);
        org.joml.Vector3f t2 = getVertexPos(p0, 0);
        v1.sub(t1);
        v2.sub(t2);
        v2.cross(v1);
        v2.normalize();
        int x = ((byte) Math.round(v2.x() * 127)) & 0xFF;
        int y = ((byte) Math.round(v2.y() * 127)) & 0xFF;
        int z = ((byte) Math.round(v2.z() * 127)) & 0xFF;
        int normal = x | (y << 0x08) | (z << 0x10);
        for (int i = 0; i < 4; i++) {
            p0[i * 8 + 7] = normal;
        }
    }

    private static org.joml.Vector3f getVertexPos(int[] faceData, int vertex) {
        int offset = vertex * 8;
        return new org.joml.Vector3f(Float.intBitsToFloat(faceData[offset]),
                Float.intBitsToFloat(faceData[offset + 1]), Float.intBitsToFloat(faceData[offset + 2]));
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
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn(p0, p1, p2));
    }

    /** 上游成员 {@code firePlayerLogout(Lnet/minecraft/class_636;Lnet/minecraft/class_746;)V}；语义未实现，调用即抛。 */
    public static void firePlayerLogout(net.minecraft.class_636 p0, net.minecraft.class_746 p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut(p0, p1, p1 != null ? p1.field_3944 != null ? p1.field_3944.method_48296() : null : null));
    }

    /** 上游成员 {@code firePlayerRespawn(Lnet/minecraft/class_636;Lnet/minecraft/class_746;Lnet/minecraft/class_746;Lnet/minecraft/class_2535;)V}；语义未实现，调用即抛。 */
    public static void firePlayerRespawn(net.minecraft.class_636 p0, net.minecraft.class_746 p1, net.minecraft.class_746 p2, net.minecraft.class_2535 p3) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.Clone(p0, p1, p2, p3));
    }

    /** 上游成员 {@code fixItemModelSeams(Ljava/util/List;Lnet/minecraft/class_1058;)Ljava/util/List;}；按上游语义实现。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.List fixItemModelSeams(java.util.List p0, net.minecraft.class_1058 p1) {
        float expand = -p1.method_23842();
        for (Object obj : p0) {
            net.minecraft.class_785 element = (net.minecraft.class_785) obj;
            if (element.field_4230.size() != 1) {
                continue;
            }
            java.util.Map.Entry faceEntry = (java.util.Map.Entry) element.field_4230.entrySet().iterator().next();
            net.minecraft.class_2350 face = (net.minecraft.class_2350) faceEntry.getKey();
            if (face.method_10166() == net.minecraft.class_2350.class_2351.field_11051) {
                continue;
            }
            element.field_4228.x = net.minecraft.class_3532.method_15363(
                    net.minecraft.class_3532.method_16439(expand, element.field_4228.x, 8.0F), 0.0F, 16.0F);
            element.field_4228.y = net.minecraft.class_3532.method_15363(
                    net.minecraft.class_3532.method_16439(expand, element.field_4228.y, 8.0F), 0.0F, 16.0F);
            element.field_4231.x = net.minecraft.class_3532.method_15363(
                    net.minecraft.class_3532.method_16439(expand, element.field_4231.x, 8.0F), 0.0F, 16.0F);
            element.field_4231.y = net.minecraft.class_3532.method_15363(
                    net.minecraft.class_3532.method_16439(expand, element.field_4231.y, 8.0F), 0.0F, 16.0F);
            float[] uv = ((net.minecraft.class_787) ((net.minecraft.class_783) faceEntry.getValue()).comp_2870()).field_4235;
            if (face.method_10166() == net.minecraft.class_2350.class_2351.field_11052) {
                float centerU = (uv[0] + uv[0] + uv[2] + uv[2]) / 4.0F;
                uv[0] = net.minecraft.class_3532.method_15363(
                        net.minecraft.class_3532.method_16439(expand, uv[0], centerU), 0.0F, 16.0F);
                uv[2] = net.minecraft.class_3532.method_15363(
                        net.minecraft.class_3532.method_16439(expand, uv[2], centerU), 0.0F, 16.0F);
            } else {
                float centerV = (uv[1] + uv[1] + uv[3] + uv[3]) / 4.0F;
                uv[1] = net.minecraft.class_3532.method_15363(
                        net.minecraft.class_3532.method_16439(expand, uv[1], centerV), 0.0F, 16.0F);
                uv[3] = net.minecraft.class_3532.method_15363(
                        net.minecraft.class_3532.method_16439(expand, uv[3], centerV), 0.0F, 16.0F);
            }
        }
        return p0;
    }

    /** 上游成员 {@code gatherAdditionalRenderers(Lnet/minecraft/class_2338;Lnet/minecraft/class_1937;)Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List gatherAdditionalRenderers(net.minecraft.class_2338 p0, net.minecraft.class_1937 p1) {
        net.neoforged.neoforge.client.event.AddSectionGeometryEvent event = new net.neoforged.neoforge.client.event.AddSectionGeometryEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getAdditionalRenderers();
    }

    /** 上游成员 {@code getDetachedCameraDistance(Lnet/minecraft/class_4184;ZFF)F}；语义未实现，调用即抛。 */
    public static float getDetachedCameraDistance(net.minecraft.class_4184 p0, boolean p1, float p2, float p3) {
        net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent event = new net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getDistance();
    }

    /** 上游成员 {@code getEffectTooltip(Lnet/minecraft/class_485;Lnet/minecraft/class_1293;Ljava/util/List;)Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List getEffectTooltip(net.minecraft.class_485 p0, net.minecraft.class_1293 p1, java.util.List p2) {
        net.neoforged.neoforge.client.event.GatherEffectScreenTooltipsEvent event = new net.neoforged.neoforge.client.event.GatherEffectScreenTooltipsEvent(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getTooltip();
    }

    /** 上游成员 {@code getFieldOfView(Lnet/minecraft/class_757;Lnet/minecraft/class_4184;DDZ)D}；语义未实现，调用即抛。 */
    public static double getFieldOfView(net.minecraft.class_757 p0, net.minecraft.class_4184 p1, double p2, double p3, boolean p4) {
        net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event = new net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov(p0, p1, p2, p3, p4);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getFOV();
    }

    /** 上游成员 {@code getFieldOfViewModifier(Lnet/minecraft/class_1657;F)F}；语义未实现，调用即抛。 */
    public static float getFieldOfViewModifier(net.minecraft.class_1657 p0, float p1) {
        net.neoforged.neoforge.client.event.ComputeFovModifierEvent event = new net.neoforged.neoforge.client.event.ComputeFovModifierEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getNewFovModifier();
    }

    /** 上游成员 {@code getFogColor(Lnet/minecraft/class_4184;FLnet/minecraft/class_638;IFFFF)Lorg/joml/Vector3f;}；语义未实现，调用即抛。 */
    public static org.joml.Vector3f getFogColor(net.minecraft.class_4184 p0, float p1, net.minecraft.class_638 p2, int p3, float p4, float p5, float p6, float p7) {
        net.minecraft.class_3610 state = p2.method_8316(p0.method_19328());
        org.joml.Vector3f fluidFogColor = new org.joml.Vector3f(p5, p6, p7);
        net.minecraft.class_2338 blockPos = p0.method_19328();
        if (p0.method_19326().field_1351 < (double) ((float) blockPos.method_10264() + state.method_15763(p2, blockPos))) {
            fluidFogColor = net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(state)
                    .modifyFogColor(p0, p1, p2, p3, p4, fluidFogColor);
        }
        net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor event =
                new net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor(p0, p1, fluidFogColor.x, fluidFogColor.y, fluidFogColor.z);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        fluidFogColor.set(event.getRed(), event.getGreen(), event.getBlue());
        return fluidFogColor;
    }

    /** 上游成员 {@code getGuiFarPlane()F}；语义未实现，调用即抛。 */
    public static float getGuiFarPlane() {
        float depth = 10_000F * (1 + guiLayers.size());
        return 11_000F + depth;
    }

    /** 上游成员 {@code getMaxMipmapLevel(II)I}；语义未实现，调用即抛。 */
    public static int getMaxMipmapLevel(int p0, int p1) {
        return Math.min(net.minecraft.class_3532.method_15351(Math.max(1, p0)), net.minecraft.class_3532.method_15351(Math.max(1, p1)));
    }

    /** 上游成员 {@code getTurnPlayerValues(DZ)Lnet/neoforged/neoforge/client/event/CalculatePlayerTurnEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent getTurnPlayerValues(double p0, boolean p1) {
        net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent event = new net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code handleCameraTransforms(Lnet/minecraft/class_4587;Lnet/minecraft/class_1087;Lnet/minecraft/class_811;Z)Lnet/minecraft/class_1087;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1087 handleCameraTransforms(net.minecraft.class_4587 p0, net.minecraft.class_1087 p1, net.minecraft.class_811 p2, boolean p3) {
        return ((net.minecraftforge.client.extensions.IForgeBakedModel) p1).applyTransform(p2, p0, p3);
    }

    /** 上游成员 {@code initClientHooks(Lnet/minecraft/class_310;Lnet/minecraft/class_3304;)V}；语义未实现，调用即抛。 */
    public static void initClientHooks(net.minecraft.class_310 p0, net.minecraft.class_3304 p1) {
        if (initializedClientHooks) {
            throw new IllegalStateException("Client hooks initialized more than once");
        }
        initializedClientHooks = true;
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent(p1));
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions());
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers());
    }

    /**
     * 上游 {@code isBlockEntityRendererVisible}：有渲染器且其渲染包围盒在视锥内时为 true。
     * 渲染包围盒来自 NeoForge 扩展接口 {@code IBlockEntityRendererExtension#getRenderBoundingBox}
     * （1.21.1 编译视图是纯净的 vanilla，所以按扩展接口判）。
     */
    public static boolean isBlockEntityRendererVisible(net.minecraft.class_824 p0, net.minecraft.class_2586 p1, net.minecraft.class_4604 p2) {
        net.minecraft.class_827 renderer = p0.method_3550(p1);
        return renderer instanceof net.neoforged.neoforge.client.extensions.IBlockEntityRendererExtension ext
                && p2.method_23093(ext.getRenderBoundingBox(p1));
    }

    /** 上游 {@code resolveLookup}：读取客户端当前关卡（{@code Minecraft.level}）的注册表；没有关卡时返回 {@code null}。 */
    public static net.minecraft.class_7225.class_7226 resolveLookup(net.minecraft.class_5321 p0) {
        net.minecraft.class_310 minecraft = net.minecraft.class_310.method_1551();
        if (minecraft != null) {
            net.minecraft.class_638 level = minecraft.field_1687;
            if (level != null) {
                return (net.minecraft.class_7225.class_7226) level.method_30349().method_46759(p0).orElse(null);
            }
        }
        return null;
    }

    /** 上游成员 {@code isNameplateInRenderDistance(Lnet/minecraft/class_1297;D)Z}；语义未实现，调用即抛。 */
    public static boolean isNameplateInRenderDistance(net.minecraft.class_1297 p0, double p1) {
        return !(p1 > 4096.0f);
    }

    /** 上游成员 {@code loadEntityShader(Lnet/minecraft/class_1297;Lnet/minecraft/class_757;)V}；语义未实现，调用即抛。 */
    public static void loadEntityShader(net.minecraft.class_1297 p0, net.minecraft.class_757 p1) {
        if (p0 != null) {
            net.minecraft.class_2960 shader = net.minecraftforge.client.EntitySpectatorShaderManager.get(p0.method_5864());
            if (shader != null) {
                loadShaderEffect(p1, shader);
            }
        }
    }

    private static void loadShaderEffect(net.minecraft.class_757 renderer, net.minecraft.class_2960 shader) {
        try {
            java.lang.reflect.Method method = net.minecraft.class_757.class.getDeclaredMethod("method_3168", net.minecraft.class_2960.class);
            method.setAccessible(true);
            method.invoke(renderer, shader);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("调用 GameRenderer#loadEffect 失败：" + shader, failure);
        }
    }

    /** 上游成员 {@code loadLayerDefinitions(Lcom/google/common/collect/ImmutableMap$Builder;)V}；语义未实现，调用即抛。 */
    public static void loadLayerDefinitions(com.google.common.collect.ImmutableMap.Builder p0) {
        layerDefinitions.forEach((k, v) -> p0.put(k, v.get()));
    }

    /** 上游成员 {@code onBlockColorsInit(Lnet/minecraft/class_324;)V}；语义未实现，调用即抛。 */
    public static void onBlockColorsInit(net.minecraft.class_324 p0) {
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block(p0));
    }

    /** 上游成员 {@code onClickInput(ILnet/minecraft/class_304;Lnet/minecraft/class_1268;)Lnet/neoforged/neoforge/client/event/InputEvent$InteractionKeyMappingTriggered;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered onClickInput(int p0, net.minecraft.class_304 p1, net.minecraft.class_1268 p2) {
        net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event = new net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onClientChangeGameType(Lnet/minecraft/class_640;Lnet/minecraft/class_1934;Lnet/minecraft/class_1934;)V}；语义未实现，调用即抛。 */
    public static void onClientChangeGameType(net.minecraft.class_640 p0, net.minecraft.class_1934 p1, net.minecraft.class_1934 p2) {
        if (p1 != p2) {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPlayerChangeGameTypeEvent(p0, p1, p2));
        }
    }

    /** 上游成员 {@code onClientChat(Lnet/minecraft/class_2556.class_7602;Lnet/minecraft/class_2561;Ljava/util/UUID;)Lnet/minecraft/class_2561;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientChat(net.minecraft.class_2556.class_7602 p0, net.minecraft.class_2561 p1, java.util.UUID p2) {
        net.neoforged.neoforge.client.event.ClientChatReceivedEvent event = new net.neoforged.neoforge.client.event.ClientChatReceivedEvent(p0, p1, p2);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() ? null : event.getMessage();
    }

    /** 上游成员 {@code onClientPauseChangePost(Z)V}；语义未实现，调用即抛。 */
    public static void onClientPauseChangePost(boolean p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPauseChangeEvent.Post(p0));
    }

    /** 上游成员 {@code onClientPauseChangePre(Z)Z}；语义未实现，调用即抛。 */
    public static boolean onClientPauseChangePre(boolean p0) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPauseChangeEvent.Pre(p0)).isCanceled();
    }

    /** 上游成员 {@code onClientPlayerChat(Lnet/minecraft/class_2556.class_7602;Lnet/minecraft/class_2561;Lnet/minecraft/class_7471;Ljava/util/UUID;)Lnet/minecraft/class_2561;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientPlayerChat(net.minecraft.class_2556.class_7602 p0, net.minecraft.class_2561 p1, net.minecraft.class_7471 p2, java.util.UUID p3) {
        net.neoforged.neoforge.client.event.ClientChatReceivedEvent.Player event = new net.neoforged.neoforge.client.event.ClientChatReceivedEvent.Player(p0, p1, p2, p3);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() ? null : event.getMessage();
    }

    /** 上游成员 {@code onClientSystemChat(Lnet/minecraft/class_2561;Z)Lnet/minecraft/class_2561;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2561 onClientSystemChat(net.minecraft.class_2561 p0, boolean p1) {
        net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System event = new net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System(p0, p1);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() ? null : event.getMessage();
    }

    /** 上游成员 {@code onCustomizeBossEventProgress(Lnet/minecraft/class_332;Lnet/minecraft/class_1041;Lnet/minecraft/class_345;III)Lnet/neoforged/neoforge/client/event/CustomizeGuiOverlayEvent$BossEventProgress;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress onCustomizeBossEventProgress(net.minecraft.class_332 p0, net.minecraft.class_1041 p1, net.minecraft.class_345 p2, int p3, int p4, int p5) {
        net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress evt =
                new net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress(p1, p0,
                        0.0F, p2, p3, p4, p5);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(evt);
        return evt;
    }

    /** 上游成员 {@code onFogRender(Lnet/minecraft/class_758.class_4596;Lnet/minecraft/class_5636;Lnet/minecraft/class_4184;FFFFLnet/minecraft/class_6854;)V}；语义未实现，调用即抛。 */
    public static void onFogRender(net.minecraft.class_758.class_4596 p0, net.minecraft.class_5636 p1, net.minecraft.class_4184 p2, float p3, float p4, float p5, float p6, net.minecraft.class_6854 p7) {
        net.minecraft.class_1937 cameraLevel = p2.method_19331().method_37908();
        net.minecraft.class_3610 state = cameraLevel.method_8316(p2.method_19328());
        if (p2.method_19326().field_1351 < (double) ((float) p2.method_19328().method_10264() + state.method_15763(cameraLevel, p2.method_19328()))) {
            net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(state)
                    .modifyFogRender(p2, p0, p4, p3, p5, p6, p7);
        }
        net.neoforged.neoforge.client.event.ViewportEvent.RenderFog event =
                new net.neoforged.neoforge.client.event.ViewportEvent.RenderFog(p0, p1, p2, p3, p5, p6, p7);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(event.getNearPlaneDistance());
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(event.getFarPlaneDistance());
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogShape(event.getFogShape());
        }
    }

    /** 上游成员 {@code onItemColorsInit(Lnet/minecraft/class_325;Lnet/minecraft/class_324;)V}；语义未实现，调用即抛。 */
    public static void onItemColorsInit(net.minecraft.class_325 p0, net.minecraft.class_324 p1) {
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item(p0, p1));
    }

    /** 上游成员 {@code onKeyInput(IIII)V}；语义未实现，调用即抛。 */
    public static void onKeyInput(int p0, int p1, int p2, int p3) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.InputEvent.Key(p0, p1, p2, p3));
    }

    /** 上游成员 {@code onModelBake(Lnet/minecraft/class_1092;Ljava/util/Map;Lnet/minecraft/class_1088;)V}；语义未实现，调用即抛。 */
    public static void onModelBake(net.minecraft.class_1092 p0, java.util.Map p1, net.minecraft.class_1088 p2) {
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted(p0, java.util.Collections.unmodifiableMap(p1), p2));
    }

    /** 上游成员 {@code onModifyBakingResult(Ljava/util/Map;Ljava/util/Map;Lnet/minecraft/class_1088;)V}；按上游语义实现。 */
    public static void onModifyBakingResult(java.util.Map p0, java.util.Map p1, net.minecraft.class_1088 p2) {
        java.util.function.Function<net.minecraft.class_4730, net.minecraft.class_1058> textureGetter = material -> {
            net.minecraft.class_4724.class_7774 stitchResult =
                    (net.minecraft.class_4724.class_7774) p1.get(material.method_24144());
            net.minecraft.class_1058 sprite = stitchResult.method_45869(material.method_24147());
            if (sprite != null) {
                return sprite;
            }
            return stitchResult.method_45868();
        };
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult(p0, textureGetter, p2));
    }

    /** 上游成员 {@code onMouseButtonPost(III)V}；语义未实现，调用即抛。 */
    public static void onMouseButtonPost(int p0, int p1, int p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.InputEvent.MouseButton.Post(p0, p1, p2));
    }

    /** 上游成员 {@code onMouseButtonPre(III)Z}；语义未实现，调用即抛。 */
    public static boolean onMouseButtonPre(int p0, int p1, int p2) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre(p0, p1, p2)).isCanceled();
    }

    /** 上游成员 {@code onMouseScroll(Lnet/minecraft/class_312;DD)Z}；语义未实现，调用即抛。 */
    public static boolean onMouseScroll(net.minecraft.class_312 p0, double p1, double p2) {
        net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event = new net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent(p1, p2, p0.method_1608(), p0.method_35707(), p0.method_1609(), p0.method_1603(), p0.method_1604());
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled();
    }

    /** 上游成员 {@code onMovementInputUpdate(Lnet/minecraft/class_1657;Lnet/minecraft/class_744;)V}；语义未实现，调用即抛。 */
    public static void onMovementInputUpdate(net.minecraft.class_1657 p0, net.minecraft.class_744 p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.MovementInputUpdateEvent(p0, p1));
    }

    /** 上游成员 {@code onRecipesUpdated(Lnet/minecraft/class_1863;)V}；语义未实现，调用即抛。 */
    public static void onRecipesUpdated(net.minecraft.class_1863 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.RecipesUpdatedEvent(p0));
    }

    /** 上游成员 {@code onRegisterAdditionalModels(Ljava/util/Set;)V}；语义未实现，调用即抛。 */
    public static void onRegisterAdditionalModels(java.util.Set p0) {
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional(p0));
    }

    /** 上游成员 {@code onRegisterParticleProviders(Lnet/minecraft/class_702;)V}；语义未实现，调用即抛。 */
    public static void onRegisterParticleProviders(net.minecraft.class_702 p0) {
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent(p0));
    }

    /** 上游成员 {@code onRenderTooltipColor(Lnet/minecraft/class_1799;Lnet/minecraft/class_332;IILnet/minecraft/class_327;Ljava/util/List;)Lnet/neoforged/neoforge/client/event/RenderTooltipEvent$Color;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.RenderTooltipEvent.Color onRenderTooltipColor(net.minecraft.class_1799 p0, net.minecraft.class_332 p1, int p2, int p3, net.minecraft.class_327 p4, java.util.List p5) {
        net.neoforged.neoforge.client.event.RenderTooltipEvent.Color event = new net.neoforged.neoforge.client.event.RenderTooltipEvent.Color(p0, p1, p2, p3, p4, 0xf0100010, 0x505000FF, 0x5028007f, p5);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onRenderTooltipPre(Lnet/minecraft/class_1799;Lnet/minecraft/class_332;IIIILjava/util/List;Lnet/minecraft/class_327;Lnet/minecraft/class_8000;)Lnet/neoforged/neoforge/client/event/RenderTooltipEvent$Pre;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.RenderTooltipEvent.Pre onRenderTooltipPre(net.minecraft.class_1799 p0, net.minecraft.class_332 p1, int p2, int p3, int p4, int p5, java.util.List p6, net.minecraft.class_327 p7, net.minecraft.class_8000 p8) {
        net.neoforged.neoforge.client.event.RenderTooltipEvent.Pre preEvent =
                new net.neoforged.neoforge.client.event.RenderTooltipEvent.Pre(p0, p1, p2, p3, p4, p5, p7, p6, p8);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(preEvent);
        return preEvent;
    }

    /** 上游成员 {@code onScreenCharTypedPost(Lnet/minecraft/class_437;CI)V}；语义未实现，调用即抛。 */
    public static void onScreenCharTypedPost(net.minecraft.class_437 p0, char p1, int p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.CharacterTyped.Post(p0, p1, p2));
    }

    /** 上游成员 {@code onScreenCharTypedPre(Lnet/minecraft/class_437;CI)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenCharTypedPre(net.minecraft.class_437 p0, char p1, int p2) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.CharacterTyped.Pre(p0, p1, p2)).isCanceled();
    }

    /** 上游成员 {@code onScreenKeyPressedPost(Lnet/minecraft/class_437;III)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenKeyPressedPost(net.minecraft.class_437 p0, int p1, int p2, int p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Post(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onScreenKeyPressedPre(Lnet/minecraft/class_437;III)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenKeyPressedPre(net.minecraft.class_437 p0, int p1, int p2, int p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onScreenKeyReleasedPost(Lnet/minecraft/class_437;III)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenKeyReleasedPost(net.minecraft.class_437 p0, int p1, int p2, int p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.KeyReleased.Post(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onScreenKeyReleasedPre(Lnet/minecraft/class_437;III)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenKeyReleasedPre(net.minecraft.class_437 p0, int p1, int p2, int p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.KeyReleased.Pre(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onScreenMouseClickedPost(Lnet/minecraft/class_437;DDIZ)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseClickedPost(net.minecraft.class_437 p0, double p1, double p2, int p3, boolean p4) {
        net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Post event = new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Post(p0, p1, p2, p3, p4);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getClickResult();
    }

    /** 上游成员 {@code onScreenMouseClickedPre(Lnet/minecraft/class_437;DDI)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseClickedPre(net.minecraft.class_437 p0, double p1, double p2, int p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onScreenMouseDragPost(Lnet/minecraft/class_437;DDIDD)V}；语义未实现，调用即抛。 */
    public static void onScreenMouseDragPost(net.minecraft.class_437 p0, double p1, double p2, int p3, double p4, double p5) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.MouseDragged.Post(p0, p1, p2, p3, p4, p5));
    }

    /** 上游成员 {@code onScreenMouseDragPre(Lnet/minecraft/class_437;DDIDD)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseDragPre(net.minecraft.class_437 p0, double p1, double p2, int p3, double p4, double p5) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.MouseDragged.Pre(p0, p1, p2, p3, p4, p5)).isCanceled();
    }

    /** 上游成员 {@code onScreenMouseReleasedPost(Lnet/minecraft/class_437;DDIZ)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseReleasedPost(net.minecraft.class_437 p0, double p1, double p2, int p3, boolean p4) {
        net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonReleased.Post event = new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonReleased.Post(p0, p1, p2, p3, p4);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getReleaseResult();
    }

    /** 上游成员 {@code onScreenMouseReleasedPre(Lnet/minecraft/class_437;DDI)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseReleasedPre(net.minecraft.class_437 p0, double p1, double p2, int p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonReleased.Pre(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onScreenMouseScrollPost(Lnet/minecraft/class_312;Lnet/minecraft/class_437;DD)V}；语义未实现，调用即抛。 */
    public static void onScreenMouseScrollPost(net.minecraft.class_312 p0, net.minecraft.class_437 p1, double p2, double p3) {
        net.minecraft.class_1041 mainWindow = net.minecraft.class_310.method_1551().method_22683();
        double mouseX = p0.method_1603() * (double) mainWindow.method_4486() / (double) mainWindow.method_4480();
        double mouseY = p0.method_1604() * (double) mainWindow.method_4502() / (double) mainWindow.method_4507();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.MouseScrolled.Post(p1, mouseX, mouseY, p2, p3));
    }

    /** 上游成员 {@code onScreenMouseScrollPre(Lnet/minecraft/class_312;Lnet/minecraft/class_437;DD)Z}；语义未实现，调用即抛。 */
    public static boolean onScreenMouseScrollPre(net.minecraft.class_312 p0, net.minecraft.class_437 p1, double p2, double p3) {
        net.minecraft.class_1041 mainWindow = net.minecraft.class_310.method_1551().method_22683();
        double mouseX = p0.method_1603() * (double) mainWindow.method_4486() / (double) mainWindow.method_4480();
        double mouseY = p0.method_1604() * (double) mainWindow.method_4502() / (double) mainWindow.method_4507();
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ScreenEvent.MouseScrolled.Pre(p1, mouseX, mouseY, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onScreenPotionSize(Lnet/minecraft/class_437;IZI)Lnet/neoforged/neoforge/client/event/ScreenEvent$RenderInventoryMobEffects;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.ScreenEvent.RenderInventoryMobEffects onScreenPotionSize(net.minecraft.class_437 p0, int p1, boolean p2, int p3) {
        net.neoforged.neoforge.client.event.ScreenEvent.RenderInventoryMobEffects event = new net.neoforged.neoforge.client.event.ScreenEvent.RenderInventoryMobEffects(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onScreenshot(Lnet/minecraft/class_1011;Ljava/io/File;)Lnet/neoforged/neoforge/client/event/ScreenshotEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.client.event.ScreenshotEvent onScreenshot(net.minecraft.class_1011 p0, java.io.File p1) {
        net.neoforged.neoforge.client.event.ScreenshotEvent event = new net.neoforged.neoforge.client.event.ScreenshotEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onTextureAtlasStitched(Lnet/minecraft/class_1059;)V}；语义未实现，调用即抛。 */
    public static void onTextureAtlasStitched(net.minecraft.class_1059 p0) {
        net.neoforged.fml.ModLoader.postEvent(new net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent(p0));
    }

    /** 上游成员 {@code onToastAdd(Lnet/minecraft/class_368;)Z}；语义未实现，调用即抛。 */
    public static boolean onToastAdd(net.minecraft.class_368 p0) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ToastAddEvent(p0)).isCanceled();
    }

    /** 上游成员 {@code playSound(Lnet/minecraft/class_1140;Lnet/minecraft/class_1113;)Lnet/minecraft/class_1113;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1113 playSound(net.minecraft.class_1140 p0, net.minecraft.class_1113 p1) {
        net.neoforged.neoforge.client.event.sound.PlaySoundEvent event = new net.neoforged.neoforge.client.event.sound.PlaySoundEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getSound();
    }

    /** 上游成员 {@code renderBlockOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;Lnet/neoforged/neoforge/client/event/RenderBlockScreenEffectEvent$OverlayType;Lnet/minecraft/class_2680;Lnet/minecraft/class_2338;)Z}；语义未实现，调用即抛。 */
    public static boolean renderBlockOverlay(net.minecraft.class_1657 p0, net.minecraft.class_4587 p1, net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent.OverlayType p2, net.minecraft.class_2680 p3, net.minecraft.class_2338 p4) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent(p0, p1, p2, p3, p4)).isCanceled();
    }

    /** 上游成员 {@code renderFireOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;)Z}；按上游语义派发 FIRE 覆盖层事件。 */
    public static boolean renderFireOverlay(net.minecraft.class_1657 p0, net.minecraft.class_4587 p1) {
        return renderBlockOverlay(p0, p1,
                net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent.OverlayType.FIRE,
                net.minecraft.class_2246.field_10036.method_9564(), p0.method_24515());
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
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.RenderArmEvent(p0, p1, p2, p3, p4)).isCanceled();
    }

    /** 上游成员 {@code renderSpecificFirstPersonHand(Lnet/minecraft/class_1268;Lnet/minecraft/class_4587;Lnet/minecraft/class_4597;IFFFFLnet/minecraft/class_1799;)Z}；语义未实现，调用即抛。 */
    public static boolean renderSpecificFirstPersonHand(net.minecraft.class_1268 p0, net.minecraft.class_4587 p1, net.minecraft.class_4597 p2, int p3, float p4, float p5, float p6, float p7, net.minecraft.class_1799 p8) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.RenderHandEvent(p0, p1, p2, p3, p4, p5, p6, p7, p8)).isCanceled();
    }

    /** 上游成员 {@code renderWaterOverlay(Lnet/minecraft/class_1657;Lnet/minecraft/class_4587;)Z}；按上游语义派发 WATER 覆盖层事件。 */
    public static boolean renderWaterOverlay(net.minecraft.class_1657 p0, net.minecraft.class_4587 p1) {
        return renderBlockOverlay(p0, p1,
                net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent.OverlayType.WATER,
                net.minecraft.class_2246.field_10382.method_9564(), p0.method_24515());
    }

    /** 上游成员 {@code resizeGuiLayers(Lnet/minecraft/class_310;II)V}；语义未实现，调用即抛。 */
    public static void resizeGuiLayers(net.minecraft.class_310 p0, int p1, int p2) {
        guiLayers.forEach(screen -> screen.method_25410(p0, p1, p2));
    }

    /** 上游成员 {@code selectMusic(Lnet/minecraft/class_5195;Lnet/minecraft/class_1113;)Lnet/minecraft/class_5195;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_5195 selectMusic(net.minecraft.class_5195 p0, net.minecraft.class_1113 p1) {
        net.neoforged.neoforge.client.event.SelectMusicEvent event = new net.neoforged.neoforge.client.event.SelectMusicEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getMusic();
    }

    /** 上游成员 {@code shouldCauseReequipAnimation(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;I)Z}；语义未实现，调用即抛。 */
    private static int slotMainHand = -1;

    public static boolean shouldCauseReequipAnimation(net.minecraft.class_1799 p0, net.minecraft.class_1799 p1, int p2) {
        boolean fromInvalid = p0.method_7960();
        boolean toInvalid = p1.method_7960();
        if (fromInvalid && toInvalid) return false;
        if (fromInvalid || toInvalid) return true;
        boolean changed = false;
        if (p2 != -1) {
            changed = p2 != slotMainHand;
            slotMainHand = p2;
        }
        return p0.method_7909() != p1.method_7909();
    }

    public static void registerLayerDefinition(net.minecraft.class_5601 location, java.util.function.Supplier<net.minecraft.class_5607> supplier) {
        throw new UnsupportedOperationException(
                "SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.ClientHooks"
                        + " member=registerLayerDefinition(Lnet/minecraft/class_5601;Ljava/util/function/Supplier;)V capability=stub");
    }
}
