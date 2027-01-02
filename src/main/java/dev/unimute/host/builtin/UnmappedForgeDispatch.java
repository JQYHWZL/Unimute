package dev.unimute.host.builtin;

import dev.unimute.host.EventDispatch;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.living.EnderManAngerEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerFlyableFallEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.AnvilRepairEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.RenderGuiEvent;

public final class UnmappedForgeDispatch {

    private UnmappedForgeDispatch() {}

    /** net/minecraftforge/client/event/ClientChatEvent */
    public static void fireClientChat(Object a0) {
        ClientChatEvent event = new ClientChatEvent((String) a0);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ContainerScreenEvent$Render$Background */
    public static void fireContainerBg(Object a0, Object a1, int a2, int a3) {
        if (!(a0 instanceof net.minecraft.class_465)) return;
        ContainerScreenEvent.Render.Background event = new ContainerScreenEvent.Render.Background((net.minecraft.class_465) a0, (net.minecraft.class_332) a1, a2, a3);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ContainerScreenEvent$Render$Foreground */
    public static void fireContainerFg(Object a0, Object a1, int a2, int a3) {
        if (!(a0 instanceof net.minecraft.class_465)) return;
        ContainerScreenEvent.Render.Foreground event = new ContainerScreenEvent.Render.Foreground((net.minecraft.class_465) a0, (net.minecraft.class_332) a1, a2, a3);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/InputEvent$MouseButton$Pre */
    public static void fireInputMouseButtonPre(Object a0, int a1, int a2, int a3) {
        InputEvent.MouseButton.Pre event = new InputEvent.MouseButton.Pre(a1, a2, a3);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/InputEvent$MouseButton$Post */
    public static void fireInputMouseButtonPost(Object a0, int a1, int a2, int a3) {
        InputEvent.MouseButton.Post event = new InputEvent.MouseButton.Post(a1, a2, a3);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ModelEvent$ModifyBakingResult */
    public static void fireModifyBakingResult(Object a0, Object a1, Object a2) {
        ModelEvent.ModifyBakingResult event = new ModelEvent.ModifyBakingResult((java.util.Map) a1, (net.minecraft.class_1088) a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/RegisterColorHandlersEvent$Block */
    public static void fireColorBlock(Object a0) {
        RegisterColorHandlersEvent.Block event = new RegisterColorHandlersEvent.Block((net.minecraft.class_324) a0);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/RegisterColorHandlersEvent$Item */
    public static void fireColorItem(Object a0, Object a1) {
        RegisterColorHandlersEvent.Item event = new RegisterColorHandlersEvent.Item((net.minecraft.class_325) a0, (net.minecraft.class_324) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/RenderLivingEvent$Pre */
    public static void fireRenderLivingPre(Object a0, Object a1, float a2, Object a3, Object a4, int a5) {
        RenderLivingEvent.Pre event = new RenderLivingEvent.Pre((net.minecraft.class_1309) a1, (net.minecraft.class_922) a0, a2, (net.minecraft.class_4587) a3, (net.minecraft.class_4597) a4, a5);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/RenderLivingEvent$Post */
    public static void fireRenderLivingPost(Object a0, Object a1, float a2, Object a3, Object a4, int a5) {
        RenderLivingEvent.Post event = new RenderLivingEvent.Post((net.minecraft.class_1309) a1, (net.minecraft.class_922) a0, a2, (net.minecraft.class_4587) a3, (net.minecraft.class_4597) a4, a5);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Pre */
    public static void fireScreenCharPre(Object a0, char a1, int a2) {
        if (!(a0 instanceof net.minecraft.class_437)) return;
        ScreenEvent.CharacterTyped.Pre event = new ScreenEvent.CharacterTyped.Pre((net.minecraft.class_437) a0, a1, a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Post */
    public static void fireScreenCharPost(Object a0, char a1, int a2) {
        if (!(a0 instanceof net.minecraft.class_437)) return;
        ScreenEvent.CharacterTyped.Post event = new ScreenEvent.CharacterTyped.Post((net.minecraft.class_437) a0, a1, a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$KeyPressed$Pre */
    public static void fireScreenKeyPre(int a0, Object a1, Object a2, int a3, int a4, int a5) {
        if (a0 != 1 && a0 != 2) return;
        ScreenEvent.KeyPressed.Pre event = new ScreenEvent.KeyPressed.Pre((net.minecraft.class_437) a1, a3, a4, a5);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$KeyPressed$Post */
    public static void fireScreenKeyPost(int a0, Object a1, Object a2, int a3, int a4, int a5) {
        if (a0 != 1 && a0 != 2) return;
        ScreenEvent.KeyPressed.Post event = new ScreenEvent.KeyPressed.Post((net.minecraft.class_437) a1, a3, a4, a5);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$KeyReleased$Pre */
    public static void fireScreenKeyRelPre(int a0, Object a1, Object a2, int a3, int a4, int a5) {
        if (a0 != 0) return;
        ScreenEvent.KeyReleased.Pre event = new ScreenEvent.KeyReleased.Pre((net.minecraft.class_437) a1, a3, a4, a5);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$KeyReleased$Post */
    public static void fireScreenKeyRelPost(int a0, Object a1, Object a2, int a3, int a4, int a5) {
        if (a0 != 0) return;
        ScreenEvent.KeyReleased.Post event = new ScreenEvent.KeyReleased.Post((net.minecraft.class_437) a1, a3, a4, a5);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Pre */
    public static void fireScreenMousePressedPre(Object a0, Object a1, double a2, double a3, int a4) {
        if (!(a1 instanceof net.minecraft.class_437)) return;
        ScreenEvent.MouseButtonPressed.Pre event = new ScreenEvent.MouseButtonPressed.Pre((net.minecraft.class_437) a1, a2, a3, a4);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Post */
    public static void fireScreenMousePressedPost(Object a0, Object a1, double a2, double a3, int a4) {
        if (!(a1 instanceof net.minecraft.class_437)) return;
        boolean handled = a0 instanceof boolean[] && ((boolean[]) a0).length > 0 && ((boolean[]) a0)[0];
        ScreenEvent.MouseButtonPressed.Post event = new ScreenEvent.MouseButtonPressed.Post((net.minecraft.class_437) a1, a2, a3, a4, handled);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Pre */
    public static void fireScreenMouseReleasedPre(Object a0, Object a1, double a2, double a3, int a4) {
        if (!(a1 instanceof net.minecraft.class_437)) return;
        ScreenEvent.MouseButtonReleased.Pre event = new ScreenEvent.MouseButtonReleased.Pre((net.minecraft.class_437) a1, a2, a3, a4);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Post */
    public static void fireScreenMouseReleasedPost(Object a0, Object a1, double a2, double a3, int a4) {
        if (!(a1 instanceof net.minecraft.class_437)) return;
        boolean handled = a0 instanceof boolean[] && ((boolean[]) a0).length > 0 && ((boolean[]) a0)[0];
        ScreenEvent.MouseButtonReleased.Post event = new ScreenEvent.MouseButtonReleased.Post((net.minecraft.class_437) a1, a2, a3, a4, handled);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$Render$Pre */
    public static void fireScreenRenderPre(Object a0, Object a1, int a2, int a3, float a4) {
        ScreenEvent.Render.Pre event = new ScreenEvent.Render.Pre((net.minecraft.class_437) a0, (net.minecraft.class_332) a1, a2, a3, a4);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$Render$Post */
    public static void fireScreenRenderPost(Object a0, Object a1, int a2, int a3, float a4) {
        ScreenEvent.Render.Post event = new ScreenEvent.Render.Post((net.minecraft.class_437) a0, (net.minecraft.class_332) a1, a2, a3, a4);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$Init$Pre */
    public static void fireScreenInitPre(Object a0) {
        net.minecraft.class_437 s = (net.minecraft.class_437) a0;
        ScreenEvent.Init.Pre event = new ScreenEvent.Init.Pre(s, new java.util.ArrayList<net.minecraft.class_364>(s.method_25396()), c -> {}, c -> {});
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$Init$Post */
    public static void fireScreenInitPost(Object a0) {
        net.minecraft.class_437 s = (net.minecraft.class_437) a0;
        ScreenEvent.Init.Post event = new ScreenEvent.Init.Post(s, new java.util.ArrayList<net.minecraft.class_364>(s.method_25396()), c -> {}, c -> {});
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ScreenEvent$Opening */
    public static void fireScreenOpening(Object a0, Object a1) {
        ScreenEvent.Opening event = new ScreenEvent.Opening((net.minecraft.class_437) a0, (net.minecraft.class_437) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/TextureStitchEvent$Post */
    public static void fireTextureStitchPost(Object a0) {
        TextureStitchEvent.Post event = new TextureStitchEvent.Post((net.minecraft.class_1059) a0);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/sound/PlaySoundEvent */
    public static void firePlaySound(Object a0, Object a1) {
        net.minecraftforge.client.event.sound.PlaySoundEvent event = new net.minecraftforge.client.event.sound.PlaySoundEvent((net.minecraft.class_1140) a0, (net.minecraft.class_1113) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/CommandEvent */
    public static void fireCommandEvent(Object a0, Object a1) {
        net.minecraftforge.event.CommandEvent event = new net.minecraftforge.event.CommandEvent((com.mojang.brigadier.ParseResults) a0);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/OnDatapackSyncEvent */
    public static void fireDatapackSync(Object a0, Object a1) {
        OnDatapackSyncEvent event = new OnDatapackSyncEvent((net.minecraft.class_3324) a0, (net.minecraft.class_3222) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/living/EnderManAngerEvent */
    public static void fireEnderManAnger(Object a0, Object a1) {
        EnderManAngerEvent event = new EnderManAngerEvent((net.minecraft.class_1560) a0, (net.minecraft.class_1657) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/living/LivingDamageEvent */
    public static void fireLivingDamage(Object a0, Object a1, float a2) {
        LivingDamageEvent event = new LivingDamageEvent((net.minecraft.class_1309) a0, (net.minecraft.class_1282) a1, a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/living/LivingHurtEvent */
    public static void fireLivingHurt(Object a0, Object a1, float a2) {
        LivingHurtEvent event = new LivingHurtEvent((net.minecraft.class_1309) a0, (net.minecraft.class_1282) a1, a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/living/LivingEvent$LivingJumpEvent */
    public static void fireLivingJump(Object a0) {
        LivingEvent.LivingJumpEvent event = new LivingEvent.LivingJumpEvent((net.minecraft.class_1309) a0);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/living/LivingFallEvent */
    public static void fireLivingFall(Object a0, float a1, float a2) {
        LivingFallEvent event = new LivingFallEvent((net.minecraft.class_1309) a0, a1, a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/AttackEntityEvent */
    public static void fireAttackEntity(Object a0, Object a1) {
        AttackEntityEvent event = new AttackEntityEvent((net.minecraft.class_1657) a0, (net.minecraft.class_1297) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/EntityItemPickupEvent */
    public static void fireEntityItemPickup(Object a0, Object a1) {
        EntityItemPickupEvent event = new EntityItemPickupEvent((net.minecraft.class_1657) a0, (net.minecraft.class_1542) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerEvent$PlayerRespawnEvent */
    public static void firePlayerRespawn(Object a0, boolean a1) {
        PlayerEvent.PlayerRespawnEvent event = new PlayerEvent.PlayerRespawnEvent((net.minecraft.class_1657) a0, a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerFlyableFallEvent */
    public static void firePlayerFlyableFall(Object a0, float a1, float a2) {
        PlayerFlyableFallEvent event = new PlayerFlyableFallEvent((net.minecraft.class_1657) a0, a1, a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerInteractEvent$EntityInteract */
    public static void fireEntityInteract(Object a0, Object a1, Object a2) {
        PlayerInteractEvent.EntityInteract event = new PlayerInteractEvent.EntityInteract((net.minecraft.class_1657) a0, (net.minecraft.class_1268) a2, (net.minecraft.class_1297) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickItem */
    public static void fireRightClickItem(Object a0, Object a1, Object a2, int a3) {
        PlayerInteractEvent.RightClickItem event = new PlayerInteractEvent.RightClickItem((net.minecraft.class_1657) a1, (net.minecraft.class_1268) a0);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerXpEvent$PickupXp */
    public static void firePickupXp(Object a0, Object a1) {
        PlayerXpEvent.PickupXp event = new PlayerXpEvent.PickupXp((net.minecraft.class_1657) a0, (net.minecraft.class_1303) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/level/BlockEvent$FarmlandTrampleEvent */
    public static void fireFarmlandTrample(Object a0, Object a1, Object a2, Object a3, float a4) {
        BlockEvent.FarmlandTrampleEvent event = new BlockEvent.FarmlandTrampleEvent((net.minecraft.class_1937) a0, (net.minecraft.class_2338) a2, (net.minecraft.class_2680) a1, a4, (net.minecraft.class_1297) a3);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/level/LevelEvent$Save */
    public static void fireLevelSave(Object a0) {
        LevelEvent.Save event = new LevelEvent.Save((net.minecraft.class_1936) a0);
        dev.unimute.host.EventDispatch.post(event);
    }


    /** net/minecraftforge/event/entity/living/LivingKnockBackEvent */
    public static void fireLivingKnockBack(Object a0, double a1, double a2, double a3) {
        LivingKnockBackEvent event = new LivingKnockBackEvent((net.minecraft.class_1309) a0, (float) a1, a2, a3);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/AdvancementEvent$AdvancementEarnEvent */
    public static void fireAdvancementEarn(Object a0, Object a1, Object a2) {
        AdvancementEvent.AdvancementEarnEvent event = new AdvancementEvent.AdvancementEarnEvent((net.minecraft.class_1657) a0, (net.minecraft.class_161) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/AnvilRepairEvent */
    public static void fireAnvilRepair(Object a0, Object a1) {
        AnvilRepairEvent event = new AnvilRepairEvent((net.minecraft.class_1657) a0, net.minecraft.class_1799.field_8037, net.minecraft.class_1799.field_8037, (net.minecraft.class_1799) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerContainerEvent$Open */
    public static void fireContainerOpen(Object a0) {
        PlayerContainerEvent.Open event = new PlayerContainerEvent.Open((net.minecraft.class_1657) a0, ((net.minecraft.class_3222) a0).field_7512);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerContainerEvent$Close */
    public static void fireContainerClose(Object a0) {
        PlayerContainerEvent.Close event = new PlayerContainerEvent.Close((net.minecraft.class_1657) a0, ((net.minecraft.class_3222) a0).field_7512);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerEvent$ItemPickupEvent */
    public static void fireItemPickupEvent(Object a0, Object a1, Object a2) {
        PlayerEvent.ItemPickupEvent event = new PlayerEvent.ItemPickupEvent((net.minecraft.class_1657) a1, (net.minecraft.class_1542) a0, (net.minecraft.class_1799) a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/server/ServerAboutToStartEvent */
    public static void fireServerAboutToStart(Object a0) {
        ServerAboutToStartEvent event = new ServerAboutToStartEvent((net.minecraft.server.MinecraftServer) a0);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/living/LivingDropsEvent */
    public static void fireLivingDrops(Object a0, Object a1) {
        LivingDropsEvent event = new LivingDropsEvent((net.minecraft.class_1309) a0, (net.minecraft.class_1282) a1, new java.util.ArrayList<net.minecraft.class_1542>(), 0, false);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/EntityMountEvent */
    public static void fireEntityMount(Object a0, Object a1, Object a2, boolean a3) {
        EntityMountEvent event = new EntityMountEvent((net.minecraft.class_1297) a0, (net.minecraft.class_1297) a1, (net.minecraft.class_1937) a2, a3);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/MovementInputUpdateEvent */
    public static void fireMovementInputUpdate(Object a0, Object a1) {
        MovementInputUpdateEvent event = new MovementInputUpdateEvent((net.minecraft.class_1657) a0, (net.minecraft.class_744) a1);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/RenderPlayerEvent$Pre */
    public static void fireRenderPlayerPre(Object a0, Object a1, float a2, Object a3, Object a4, int a5) {
        RenderPlayerEvent.Pre event = new RenderPlayerEvent.Pre((net.minecraft.class_1657) a0, (net.minecraft.class_1007) a1, a2, (net.minecraft.class_4587) a3, (net.minecraft.class_4597) a4, a5);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/RenderGuiEvent$Pre */
    public static void fireRenderGuiPre(Object a0, Object a1, float a2) {
        RenderGuiEvent.Pre event = new RenderGuiEvent.Pre(net.minecraft.class_310.method_1551().method_22683(), (net.minecraft.class_332) a1, a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/RenderGuiEvent$Post */
    public static void fireRenderGuiPost(Object a0, Object a1, float a2) {
        RenderGuiEvent.Post event = new RenderGuiEvent.Post(net.minecraft.class_310.method_1551().method_22683(), (net.minecraft.class_332) a1, a2);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickEmpty */
    public static void fireRightClickEmpty(Object a0) {
        PlayerInteractEvent.RightClickEmpty event = new PlayerInteractEvent.RightClickEmpty((net.minecraft.class_1657) ((net.minecraft.class_310) a0).field_1724, net.minecraft.class_1268.field_5808);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickEmpty */
    public static void fireLeftClickEmpty(Object a0) {
        PlayerInteractEvent.LeftClickEmpty event = new PlayerInteractEvent.LeftClickEmpty((net.minecraft.class_1657) ((net.minecraft.class_310) a0).field_1724);
        dev.unimute.host.EventDispatch.post(event);
    }

    /** net/minecraftforge/client/event/ComputeFovModifierEvent */
    public static float fireComputeFov(Object a0, float a1) {
        ComputeFovModifierEvent event = new ComputeFovModifierEvent((net.minecraft.class_1657) a0, a1);
        dev.unimute.host.EventDispatch.post(event);
        return event.getNewFovModifier();
    }
}
