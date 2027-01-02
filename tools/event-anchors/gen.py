#!/usr/bin/env python3
"""事件锚点表：**每一行都要能指回上游制品里的那一行**。

产出 `src/main/resources/event-anchors/event-anchors.tsv` 与 `provenance.json`。

表的身份是「事件」：同一个事件在每一版上挂在哪一个原版方法上，由本表逐版给出；
`owner/name/desc` 是**该版本自己的**写法（mojmap），`target` 是宿主要注入的中转名。
证据列写 `前身表@L<行号> sha256=<前 12 位>`：行号是那张表解压后的行号，sha 是那份文件的内容 sha256——
两者一起才钉得住「这一行出自这一份字节」。

用法：

    python tools/event-anchors/gen.py            # 写表
    python tools/event-anchors/gen.py --check    # 只比对，不写（CI/自检用）

本脚本**不做名字猜测**：每一条 `(owner, name, desc)` 都是显式写下来的；
脚本只负责去表里核它存在、取它的行号与中转名。
"""

import gzip
import hashlib
import json
import os
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
OUT_DIR = os.path.join(ROOT, 'src', 'main', 'resources', 'event-anchors')
OUT_TSV = os.path.join(OUT_DIR, 'event-anchors.tsv')
OUT_PROV = os.path.join(OUT_DIR, 'provenance.json')

HEADER = ['mc_version', 'loader', 'event', 'owner', 'name', 'desc', 'target', 'evidence', 'note']


# 每个版本：这一版上「这个事件」挂在哪个原版方法上（mojmap 写法，显式写下来，不猜）。
# None = 这一版找不到等价落点；表里照实写 `-`，由产品带码拒绝，不拿别的版本的签名顶上。
VERSIONS = {
    '1.20.1': {
        'mojmap_table': 'libs/version-tables/1.20.1-mojmap-fc1c18e0.tsv.gz',
        'mapping': 'libs/maps/mojmap-intermediary-a577a487.tiny',
        'symtab': 'src/main/resources/symtab/1.20.1--31a1386b84da.symtab.gz',
        'rows': {
            'net/minecraftforge/client/event/InputEvent$Key':
                ('net/minecraft/client/KeyboardHandler', 'keyPress', '(JIIII)V'),
            'net/minecraftforge/event/entity/EntityJoinLevelEvent':
                ('net/minecraft/world/level/entity/PersistentEntitySectionManager', 'addEntity',
                 '(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z'),
            'net/minecraftforge/event/entity/player/ItemTooltipEvent':
                ('net/minecraft/world/item/ItemStack', 'getTooltipLines',
                 '(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/TooltipFlag;)'
                 'Ljava/util/List;'),
            'net/minecraftforge/event/entity/living/LivingAttackEvent':
                ('net/minecraft/world/entity/LivingEntity', 'hurt',
                 '(Lnet/minecraft/world/damagesource/DamageSource;F)Z'),
            'net/minecraftforge/event/level/LevelEvent$Unload':
                ('net/minecraft/client/Minecraft', 'setLevel',
                 '(Lnet/minecraft/client/multiplayer/ClientLevel;)V'),
            'net/minecraftforge/event/level/LevelEvent$Unload#clear':
                ('net/minecraft/client/Minecraft', 'clearLevel',
                 '(Lnet/minecraft/client/gui/screens/Screen;)V'),
            'net/minecraftforge/event/world/ExplosionEvent$Start':
                ('net/minecraft/world/level/Level', 'explode',
                 '(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;'
                 'Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZ'
                 'Lnet/minecraft/world/level/Level$ExplosionInteraction;Z)'
                 'Lnet/minecraft/world/level/Explosion;'),
            'net/minecraftforge/event/entity/player/PlayerEvent$Clone':
                ('net/minecraft/server/players/PlayerList', 'respawn',
                 '(Lnet/minecraft/server/level/ServerPlayer;Z)Lnet/minecraft/server/level/ServerPlayer;'),
            'net/minecraftforge/event/entity/player/PlayerEvent$PlayerLoggedInEvent':
                ('net/minecraft/server/players/PlayerList', 'placeNewPlayer',
                 '(Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;)V'),
            'net/minecraftforge/client/event/RenderGuiOverlayEvent':
                ('net/minecraft/client/gui/Gui', 'render', '(Lnet/minecraft/client/gui/GuiGraphics;F)V'),
            'net/minecraftforge/event/entity/player/PlayerEvent$StartTracking':
                ('net/minecraft/server/level/ChunkMap', 'playerLoadedChunk',
                 '(Lnet/minecraft/server/level/ServerPlayer;Lorg/apache/commons/lang3/mutable/MutableObject;'
                 'Lnet/minecraft/world/level/chunk/LevelChunk;)V'),
            'net/minecraftforge/event/entity/player/PlayerEvent$StopTracking':
                ('net/minecraft/server/level/ChunkMap', 'updateChunkTracking',
                 '(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/ChunkPos;'
                 'Lorg/apache/commons/lang3/mutable/MutableObject;ZZ)V'),
            'net/minecraftforge/client/event/ClientChatEvent':
                ('net/minecraft/client/multiplayer/ClientPacketListener', 'sendChat',
                 '(Ljava/lang/String;)V'),
            'net/minecraftforge/client/event/InputEvent$MouseButton$Pre':
                ('net/minecraft/client/MouseHandler', 'onPress',
                 '(JIII)V'),
            'net/minecraftforge/client/event/InputEvent$MouseButton$Post':
                ('net/minecraft/client/MouseHandler', 'onPress',
                 '(JIII)V'),
            'net/minecraftforge/client/event/ModelEvent$ModifyBakingResult':
                ('net/minecraft/client/resources/model/ModelManager', 'loadModels',
                 '(Lnet/minecraft/util/profiling/ProfilerFiller;Ljava/util/Map;Lnet/minecraft/client/resources/model/ModelBakery;)Lnet/minecraft/client/resources/model/ModelManager$ReloadState;'),
            'net/minecraftforge/client/event/RegisterColorHandlersEvent$Block':
                ('net/minecraft/client/color/block/BlockColors', 'createDefault',
                 '()Lnet/minecraft/client/color/block/BlockColors;'),
            'net/minecraftforge/client/event/RegisterColorHandlersEvent$Item':
                ('net/minecraft/client/color/item/ItemColors', 'createDefault',
                 '(Lnet/minecraft/client/color/block/BlockColors;)Lnet/minecraft/client/color/item/ItemColors;'),
            'net/minecraftforge/client/event/RenderLivingEvent$Pre':
                ('net/minecraft/client/renderer/entity/LivingEntityRenderer', 'render',
                 '(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V'),
            'net/minecraftforge/client/event/RenderLivingEvent$Post':
                ('net/minecraft/client/renderer/entity/LivingEntityRenderer', 'render',
                 '(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V'),
            'net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Pre':
                ('net/minecraft/client/KeyboardHandler', 'lambda$charTyped$7',
                 '(Lnet/minecraft/client/gui/components/events/GuiEventListener;CI)V'),
            'net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Post':
                ('net/minecraft/client/KeyboardHandler', 'lambda$charTyped$7',
                 '(Lnet/minecraft/client/gui/components/events/GuiEventListener;CI)V'),
            'net/minecraftforge/client/event/ScreenEvent$KeyPressed$Pre':
                ('net/minecraft/client/KeyboardHandler', 'lambda$keyPress$5',
                 '(ILnet/minecraft/client/gui/screens/Screen;[ZIII)V'),
            'net/minecraftforge/client/event/ScreenEvent$KeyPressed$Post':
                ('net/minecraft/client/KeyboardHandler', 'lambda$keyPress$5',
                 '(ILnet/minecraft/client/gui/screens/Screen;[ZIII)V'),
            'net/minecraftforge/client/event/ScreenEvent$KeyReleased$Pre':
                ('net/minecraft/client/KeyboardHandler', 'lambda$keyPress$5',
                 '(ILnet/minecraft/client/gui/screens/Screen;[ZIII)V'),
            'net/minecraftforge/client/event/ScreenEvent$KeyReleased$Post':
                ('net/minecraft/client/KeyboardHandler', 'lambda$keyPress$5',
                 '(ILnet/minecraft/client/gui/screens/Screen;[ZIII)V'),
            'net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Pre':
                ('net/minecraft/client/MouseHandler', 'lambda$onPress$0',
                 '([ZLnet/minecraft/client/gui/screens/Screen;DDI)V'),
            'net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Post':
                ('net/minecraft/client/MouseHandler', 'lambda$onPress$0',
                 '([ZLnet/minecraft/client/gui/screens/Screen;DDI)V'),
            'net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Pre':
                ('net/minecraft/client/MouseHandler', 'lambda$onPress$1',
                 '([ZLnet/minecraft/client/gui/screens/Screen;DDI)V'),
            'net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Post':
                ('net/minecraft/client/MouseHandler', 'lambda$onPress$1',
                 '([ZLnet/minecraft/client/gui/screens/Screen;DDI)V'),
            'net/minecraftforge/client/event/ScreenEvent$Init$Pre':
                ('net/minecraft/client/gui/screens/Screen', 'init',
                 '(Lnet/minecraft/client/Minecraft;II)V'),
            'net/minecraftforge/client/event/ScreenEvent$Init$Post':
                ('net/minecraft/client/gui/screens/Screen', 'init',
                 '(Lnet/minecraft/client/Minecraft;II)V'),
            'net/minecraftforge/client/event/ScreenEvent$Opening':
                ('net/minecraft/client/Minecraft', 'setScreen',
                 '(Lnet/minecraft/client/gui/screens/Screen;)V'),
            'net/minecraftforge/client/event/TextureStitchEvent$Post':
                ('net/minecraft/client/renderer/texture/TextureAtlas', 'upload',
                 '(Lnet/minecraft/client/renderer/texture/SpriteLoader$Preparations;)V'),
            'net/minecraftforge/client/event/sound/PlaySoundEvent':
                ('net/minecraft/client/sounds/SoundEngine', 'play',
                 '(Lnet/minecraft/client/resources/sounds/SoundInstance;)V'),
            'net/minecraftforge/event/CommandEvent':
                ('net/minecraft/commands/Commands', 'performCommand',
                 '(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)I'),
            'net/minecraftforge/event/OnDatapackSyncEvent':
                ('net/minecraft/server/players/PlayerList', 'placeNewPlayer',
                 '(Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;)V'),
            'net/minecraftforge/event/entity/living/EnderManAngerEvent':
                ('net/minecraft/world/entity/monster/EnderMan', 'isLookingAtMe',
                 '(Lnet/minecraft/world/entity/player/Player;)Z'),
            'net/minecraftforge/event/entity/living/LivingDamageEvent':
                ('net/minecraft/world/entity/LivingEntity', 'actuallyHurt',
                 '(Lnet/minecraft/world/damagesource/DamageSource;F)V'),
            'net/minecraftforge/event/entity/living/LivingHurtEvent':
                ('net/minecraft/world/entity/LivingEntity', 'actuallyHurt',
                 '(Lnet/minecraft/world/damagesource/DamageSource;F)V'),
            'net/minecraftforge/event/entity/living/LivingEvent$LivingJumpEvent':
                ('net/minecraft/world/entity/LivingEntity', 'jumpFromGround',
                 '()V'),
            'net/minecraftforge/event/entity/player/AttackEntityEvent':
                ('net/minecraft/world/entity/player/Player', 'attack',
                 '(Lnet/minecraft/world/entity/Entity;)V'),
            'net/minecraftforge/event/entity/player/PlayerEvent$PlayerRespawnEvent':
                ('net/minecraft/server/players/PlayerList', 'respawn',
                 '(Lnet/minecraft/server/level/ServerPlayer;Z)Lnet/minecraft/server/level/ServerPlayer;'),
            'net/minecraftforge/event/entity/player/PlayerInteractEvent$EntityInteract':
                ('net/minecraft/world/entity/player/Player', 'interactOn',
                 '(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;'),
            'net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickItem':
                ('net/minecraft/client/multiplayer/MultiPlayerGameMode', 'lambda$useItem$5',
                 '(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/entity/player/Player;Lorg/apache/commons/lang3/mutable/MutableObject;I)Lnet/minecraft/network/protocol/Packet;'),
            'net/minecraftforge/event/level/LevelEvent$Save':
                ('net/minecraft/server/level/ServerLevel', 'save',
                 '(Lnet/minecraft/util/ProgressListener;ZZ)V'),
            'net/minecraftforge/client/event/ContainerScreenEvent$Render$Background':
                ('net/minecraft/client/gui/components/Renderable', 'render',
                 '(Lnet/minecraft/client/gui/GuiGraphics;IIF)V'),
            'net/minecraftforge/client/event/ContainerScreenEvent$Render$Foreground':
                ('net/minecraft/client/gui/components/Renderable', 'render',
                 '(Lnet/minecraft/client/gui/GuiGraphics;IIF)V'),
            'net/minecraftforge/client/event/ScreenEvent$Render$Pre':
                ('net/minecraft/client/gui/components/Renderable', 'render',
                 '(Lnet/minecraft/client/gui/GuiGraphics;IIF)V'),
            'net/minecraftforge/client/event/ScreenEvent$Render$Post':
                ('net/minecraft/client/gui/components/Renderable', 'render',
                 '(Lnet/minecraft/client/gui/GuiGraphics;IIF)V'),
            'net/minecraftforge/event/entity/living/LivingFallEvent':
                ('net/minecraft/world/entity/Entity', 'causeFallDamage',
                 '(FFLnet/minecraft/world/damagesource/DamageSource;)Z'),
            'net/minecraftforge/event/entity/player/EntityItemPickupEvent':
                ('net/minecraft/world/entity/Entity', 'playerTouch',
                 '(Lnet/minecraft/world/entity/player/Player;)V'),
            'net/minecraftforge/event/entity/player/PlayerFlyableFallEvent':
                ('net/minecraft/world/entity/Entity', 'causeFallDamage',
                 '(FFLnet/minecraft/world/damagesource/DamageSource;)Z'),
            'net/minecraftforge/event/entity/player/PlayerXpEvent$PickupXp':
                ('net/minecraft/world/entity/Entity', 'playerTouch',
                 '(Lnet/minecraft/world/entity/player/Player;)V'),
            'net/minecraftforge/event/level/BlockEvent$FarmlandTrampleEvent':
                ('net/minecraft/world/level/block/Block', 'fallOn',
                 '(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;F)V'),
            'net/minecraftforge/event/entity/living/LivingKnockBackEvent':
                ('net/minecraft/world/entity/LivingEntity', 'knockback',
                 '(DDD)V'),
            'net/minecraftforge/event/entity/player/AdvancementEvent$AdvancementEarnEvent':
                ('net/minecraft/server/PlayerAdvancements', 'award',
                 '(Lnet/minecraft/advancements/Advancement;Ljava/lang/String;)Z'),
            'net/minecraftforge/event/entity/player/PlayerEvent$ItemPickupEvent':
                ('net/minecraft/world/entity/Entity', 'playerTouch',
                 '(Lnet/minecraft/world/entity/player/Player;)V'),
            'net/minecraftforge/event/entity/living/LivingDropsEvent':
                ('net/minecraft/world/entity/LivingEntity', 'dropAllDeathLoot',
                 '(Lnet/minecraft/world/damagesource/DamageSource;)V'),
            'net/minecraftforge/event/entity/EntityMountEvent':
                ('net/minecraft/world/entity/Entity', 'startRiding',
                 '(Lnet/minecraft/world/entity/Entity;Z)Z'),
            'net/minecraftforge/client/event/MovementInputUpdateEvent':
                ('net/minecraft/world/entity/LivingEntity', 'aiStep',
                 '()V'),
            'net/minecraftforge/client/event/RenderPlayerEvent$Pre':
                ('net/minecraft/client/renderer/entity/LivingEntityRenderer', 'render',
                 '(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V'),
            'net/minecraftforge/event/entity/player/AnvilRepairEvent':
                ('net/minecraft/world/inventory/ItemCombinerMenu', 'onTake',
                 '(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)V'),
            'net/minecraftforge/event/entity/player/PlayerContainerEvent$Open':
                ('net/minecraft/world/entity/player/Player', 'openMenu',
                 '(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;'),
            'net/minecraftforge/event/entity/player/PlayerContainerEvent$Close':
                ('net/minecraft/world/entity/player/Player', 'doCloseContainer',
                 '()V'),
            'net/minecraftforge/event/server/ServerAboutToStartEvent':
                ('net/minecraft/server/MinecraftServer', 'initServer',
                 '()Z'),
            'net/minecraftforge/client/event/RenderGuiEvent$Pre':
                ('net/minecraft/client/gui/Gui', 'render',
                 '(Lnet/minecraft/client/gui/GuiGraphics;F)V'),
            'net/minecraftforge/client/event/RenderGuiEvent$Post':
                ('net/minecraft/client/gui/Gui', 'render',
                 '(Lnet/minecraft/client/gui/GuiGraphics;F)V'),
            'net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickEmpty':
                ('net/minecraft/client/Minecraft', 'startUseItem',
                 '()V'),
            'net/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickEmpty':
                ('net/minecraft/client/Minecraft', 'startAttack',
                 '()Z'),
            'net/minecraftforge/client/event/ComputeFovModifierEvent':
                ('net/minecraft/client/player/AbstractClientPlayer', 'getFieldOfViewModifier',
                 '()F'),
            '-api:server-minecraft': ('net/minecraft/server/MinecraftServer', '', ''),
            '-api:ui-minecraft': ('net/minecraft/client/Minecraft', '', ''),
            '-api:ui-screen': ('net/minecraft/client/gui/screens/Screen', '', ''),
            '-api:ui-text': ('net/minecraft/network/chat/Component', '', ''),
            '-api:ui-graphics': ('net/minecraft/client/gui/GuiGraphics', '', ''),
            '-api:ui-font': ('net/minecraft/client/gui/Font', '', ''),
            '-api:ui-button': ('net/minecraft/client/gui/components/Button', '', ''),
            '-api:ui-press-action': ('net/minecraft/client/gui/components/Button$OnPress', '', ''),
            '-api:ui-element': ('net/minecraft/client/gui/components/events/GuiEventListener', '', ''),
            '-api:ui-title-screen': ('net/minecraft/client/gui/screens/TitleScreen', '', ''),
            '-api:ui-loading-overlay': ('net/minecraft/client/gui/screens/LoadingOverlay', '', ''),
            '-api:ui-window': ('com/mojang/blaze3d/platform/Window', '', ''),
            '-api:entity': ('net/minecraft/world/entity/Entity', '', ''),
            '-api:pose': ('net/minecraft/world/entity/Pose', '', ''),
            '-api:dimensions': ('net/minecraft/world/entity/EntityDimensions', '', ''),
            '-api:eye-height':
                ('net/minecraft/world/entity/Entity', 'getEyeHeight',
                 '(Lnet/minecraft/world/entity/Pose;Lnet/minecraft/world/entity/EntityDimensions;)F'),
        },
    },
    '1.21.1': {
        'mojmap_table': 'libs/version-tables/1.21.1-mojmap-058c9c6a.tsv.gz',
        'mapping': 'libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny',
        'symtab': 'src/main/resources/symtab/1.21.1--f6b6e5bb0de8.symtab.gz',
        'rows': {
            'net/minecraftforge/client/event/InputEvent$Key':
                ('net/minecraft/client/KeyboardHandler', 'keyPress', '(JIIII)V'),
            'net/minecraftforge/event/entity/EntityJoinLevelEvent':
                ('net/minecraft/world/level/entity/PersistentEntitySectionManager', 'addEntity',
                 '(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z'),
            'net/minecraftforge/event/entity/player/ItemTooltipEvent':
                ('net/minecraft/world/item/ItemStack', 'getTooltipLines',
                 '(Lnet/minecraft/world/item/Item$TooltipContext;Lnet/minecraft/world/entity/player/Player;'
                 'Lnet/minecraft/world/item/TooltipFlag;)Ljava/util/List;'),
            'net/minecraftforge/event/entity/living/LivingAttackEvent':
                ('net/minecraft/world/entity/LivingEntity', 'hurt',
                 '(Lnet/minecraft/world/damagesource/DamageSource;F)Z'),
            'net/minecraftforge/event/level/LevelEvent$Unload':
                ('net/minecraft/client/Minecraft', 'setLevel',
                 '(Lnet/minecraft/client/multiplayer/ClientLevel;'
                 'Lnet/minecraft/client/gui/screens/ReceivingLevelScreen$Reason;)V'),
            'net/minecraftforge/event/level/LevelEvent$Unload#clear':
                ('net/minecraft/client/Minecraft', 'clearClientLevel',
                 '(Lnet/minecraft/client/gui/screens/Screen;)V'),
            'net/minecraftforge/event/world/ExplosionEvent$Start':
                ('net/minecraft/world/level/Level', 'explode',
                 '(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;'
                 'Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZ'
                 'Lnet/minecraft/world/level/Level$ExplosionInteraction;Z'
                 'Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;'
                 'Lnet/minecraft/core/Holder;)Lnet/minecraft/world/level/Explosion;'),
            'net/minecraftforge/event/entity/player/PlayerEvent$Clone':
                ('net/minecraft/server/players/PlayerList', 'respawn',
                 '(Lnet/minecraft/server/level/ServerPlayer;ZLnet/minecraft/world/entity/Entity$RemovalReason;)'
                 'Lnet/minecraft/server/level/ServerPlayer;'),
            'net/minecraftforge/event/entity/player/PlayerEvent$PlayerLoggedInEvent':
                ('net/minecraft/server/players/PlayerList', 'placeNewPlayer',
                 '(Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;'
                 'Lnet/minecraft/server/network/CommonListenerCookie;)V'),
            'net/minecraftforge/client/event/RenderGuiOverlayEvent':
                ('net/minecraft/client/gui/Gui', 'render',
                 '(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V'),
            'net/minecraftforge/event/entity/player/PlayerEvent$StartTracking': None,
            'net/minecraftforge/event/entity/player/PlayerEvent$StopTracking': None,
            '-api:ui-minecraft': ('net/minecraft/client/Minecraft', '', ''),
            '-api:ui-screen': ('net/minecraft/client/gui/screens/Screen', '', ''),
            '-api:ui-text': ('net/minecraft/network/chat/Component', '', ''),
            '-api:ui-graphics': ('net/minecraft/client/gui/GuiGraphics', '', ''),
            '-api:ui-font': ('net/minecraft/client/gui/Font', '', ''),
            '-api:ui-button': ('net/minecraft/client/gui/components/Button', '', ''),
            '-api:ui-press-action': ('net/minecraft/client/gui/components/Button$OnPress', '', ''),
            '-api:ui-element': ('net/minecraft/client/gui/components/events/GuiEventListener', '', ''),
            '-api:ui-title-screen': ('net/minecraft/client/gui/screens/TitleScreen', '', ''),
            '-api:ui-loading-overlay': ('net/minecraft/client/gui/screens/LoadingOverlay', '', ''),
            '-api:ui-window': ('com/mojang/blaze3d/platform/Window', '', ''),
            '-api:entity': ('net/minecraft/world/entity/Entity', '', ''),
            '-api:pose': ('net/minecraft/world/entity/Pose', '', ''),
            '-api:dimensions': ('net/minecraft/world/entity/EntityDimensions', '', ''),
            '-api:eye-height': None,
        },
    },
}

# 证据行与产品键可以不是同一行：这条锚点声明在父类、Mixin 打在子类时，证据指向**声明的那一行**。
# 只影响 evidence 列，不影响 owner/name/desc（那是产品要注入的目标类）。
EVIDENCE_ANCHOR = {
    # 1.20.1 的映射表只登记了 Entity#hurt（LivingEntity 继承同签名）；1.21.1 的映射表同样只在 Entity 下有一行。
    # 两版都指向声明行，产品键仍是 LivingEntity（Mixin 打它），于是 target 的类名仍是 class_1309。
    ('1.20.1', 'net/minecraftforge/event/entity/living/LivingAttackEvent'):
        ('net/minecraft/world/entity/Entity', 'hurt', '(Lnet/minecraft/world/damagesource/DamageSource;F)Z'),
    ('1.21.1', 'net/minecraftforge/event/entity/living/LivingAttackEvent'):
        ('net/minecraft/world/entity/Entity', 'hurt', '(Lnet/minecraft/world/damagesource/DamageSource;F)Z'),
}

# 1.21.1 上换了落点的那几条：为什么换、凭什么换，写进 note（判断与证据分开写）。
NOTES = {
    ('1.21.1', 'net/minecraftforge/event/entity/player/ItemTooltipEvent'):
        '1.21.1 的 getTooltipLines 前置了 Item$TooltipContext（同名方法、签名变）',
    ('1.21.1', 'net/minecraftforge/event/level/LevelEvent$Unload'):
        'setLevel 多一个形参 ReceivingLevelScreen$Reason；同事件在这一版还挂 clearClientLevel',
    ('1.21.1', 'net/minecraftforge/event/level/LevelEvent$Unload#clear'):
        '1.21.1 把 clearLevel 改名为 clearClientLevel，描述符不变',
    ('1.21.1', 'net/minecraftforge/event/world/ExplosionEvent$Start'):
        '同名方法 method_46668 多三个形参（boolean + 两个 ParticleOptions + 一个 Holder）',
    ('1.21.1', 'net/minecraftforge/event/entity/player/PlayerEvent$Clone'):
        'respawn 多一个形参 Entity$RemovalReason',
    ('1.21.1', 'net/minecraftforge/event/entity/player/PlayerEvent$PlayerLoggedInEvent'):
        'placeNewPlayer 多一个形参 CommonListenerCookie',
    ('1.21.1', 'net/minecraftforge/client/event/RenderGuiOverlayEvent'):
        'Gui#render 第二个形参从 float 变成 DeltaTracker',
    ('1.21.1', 'net/minecraftforge/event/entity/player/PlayerEvent$StartTracking'):
        '无等价落点：1.21.1 没有同时收 ServerPlayer 与 LevelChunk 的成员',
    ('1.21.1', 'net/minecraftforge/event/entity/player/PlayerEvent$StopTracking'):
        '无等价落点：按 ChunkPos 的单块 method 已不存在，改由 ChunkTrackingView 差集驱动',
    ('1.21.1', '-api:eye-height'):
        '无等价落点：三参 getEyeHeight 在 1.21.1 已不存在',
}



def read_properties(path):
    values = {}
    if not os.path.isfile(path):
        return values
    with open(path, encoding='utf-8') as handle:
        for line in handle:
            line = line.strip()
            if not line or line.startswith('#') or '=' not in line:
                continue
            key, _, value = line.partition('=')
            values[key.strip()] = value.strip()
    return values

def sha256(path):
    digest = hashlib.sha256()
    with open(path, 'rb') as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b''):
            digest.update(chunk)
    return digest.hexdigest()


def read_lines(path):
    if path.endswith('.gz'):
        with gzip.open(path, 'rt', encoding='utf-8') as handle:
            return handle.read().split('\n')
    with open(path, encoding='utf-8') as handle:
        return handle.read().split('\n')


def load_mojmap_table(path):
    """mojmap 版本表：CLASS/METHOD 行 → (owner, name, desc) → 行号（1 起）。"""
    index = {}
    for number, line in enumerate(read_lines(path), start=1):
        if not line or line.startswith('#'):
            continue
        parts = line.split('\t')
        if parts[0] == 'CLASS':
            index[(parts[1], '', '')] = number
        elif parts[0] in ('METHOD', 'FIELD'):
            index[(parts[1], parts[2], parts[3])] = number
    return index


def load_tiny(path):
    """tiny v2 的读法：给 (mojmap owner, mojmap name, mojmap desc) → (中转名, 中转描述符, 行号)，并给出类级对照。

    两种表都要吃得下：三列（official→mojmap→intermediary）与两列（mojmap→intermediary）。
    区别只在**描述符的写法**：三列表的成员描述符是 obf 名，要先按类行投成 mojmap；
    两列表的描述符本来就是 mojmap 名。判据是表头有没有 `official` 这一列，不靠猜。
    """
    lines = read_lines(path)
    namespaces = lines[0].split('	')[3:]
    has_official = 'official' in namespaces
    class_mojmap = 1 + namespaces.index('mojmap')
    class_inter = 1 + namespaces.index('intermediary')
    class_official = 1 + namespaces.index('official') if has_official else None
    member_mojmap = 3 + namespaces.index('mojmap')
    member_inter = 3 + namespaces.index('intermediary')
    descriptor_map = {}
    moj2inter = {}
    current = None
    raw = []
    for number, line in enumerate(lines, start=1):
        if not line or line.startswith('tiny') or line.startswith('#'):
            continue
        parts = line.split('	')
        if parts[0] == 'c':
            moj = parts[class_mojmap]
            inter = parts[class_inter]
            moj2inter[moj] = inter
            current = (moj, inter)
            descriptor_map[parts[class_official] if has_official else moj] = moj if has_official else inter
        elif parts[0] == '' and parts[1] in ('m', 'f'):
            raw.append((number, current, parts[2], parts[member_mojmap], parts[member_inter]))

    def project(desc, table):
        out = []
        i = 0
        while i < len(desc):
            c = desc[i]
            if c == 'L':
                j = desc.index(';', i)
                out.append('L' + table.get(desc[i + 1:j], desc[i + 1:j]) + ';')
                i = j + 1
            else:
                out.append(c)
                i += 1
        return ''.join(out)

    index = {}
    for number, cur, desc, moj_name, inter_name in raw:
        if cur is None:
            continue
        mojmap_desc = project(desc, descriptor_map) if has_official else desc
        index[(cur[0], moj_name, mojmap_desc)] = (inter_name, project(mojmap_desc, moj2inter), number)
    return index, moj2inter


def load_symtab(path):
    classes = set()
    members = set()
    with gzip.open(path, 'rt', encoding='utf-8') as handle:
        for line in handle:
            parts = line.rstrip('\n').split('\t')
            if parts[0] == 'C':
                classes.add(parts[1])
            elif parts[0] in ('M', 'F') and len(parts) == 4:
                members.add((parts[1], parts[2], parts[3]))
    return classes, members


def build():
    rows = []
    provenance = {'format': 'unimute-event-anchors/1', 'note':
                  '每一行的 evidence 列指回上游表里的那一行：前身表@L<行号> sha256=<前 12 位>。'
                  '表由 tools/event-anchors/gen.py 生成，--check 可复算。', 'versions': {}}
    for version, spec in VERSIONS.items():
        mojmap_path = os.path.join(ROOT, spec['mojmap_table'])
        mapping_path = os.path.join(ROOT, spec['mapping'])
        symtab_path = os.path.join(ROOT, spec['symtab'])
        mojmap_index = load_mojmap_table(mojmap_path)
        tiny_index, moj2inter = load_tiny(mapping_path)
        classes, members = load_symtab(symtab_path)
        mojmap_sha = sha256(mojmap_path)[:12]
        mapping_sha = sha256(mapping_path)[:12]
        table_props = read_properties(mojmap_path[:-len('.tsv.gz')] + '.properties')
        client_jar = table_props.get('source.client.jar', '')
        client_jar_sha = table_props.get('source.client.jar.sha256', '')
        provenance['versions'][version] = {
            'mojmap_table': spec['mojmap_table'], 'mojmap_sha256': sha256(mojmap_path),
            'client_jar': client_jar, 'client_jar_sha256': client_jar_sha,
            'mapping': spec['mapping'], 'mapping_sha256': sha256(mapping_path),
            'symtab': spec['symtab'], 'symtab_sha256': sha256(symtab_path),
        }
        jar_prefix = ('jar=' + client_jar_sha[:12] + ' ') if client_jar_sha else ''
        for event, anchor in spec['rows'].items():
            note = NOTES.get((version, event), '')
            if anchor is None:
                rows.append([version, 'forge' if event.startswith('net/minecraftforge') else 'vanilla',
                             event, '-', '-', '-', '-', '-', note])
                continue
            owner, name, desc = anchor
            loader = 'forge' if event.startswith('net/minecraftforge') else 'vanilla'
            evidence_owner, evidence_name, evidence_desc = EVIDENCE_ANCHOR.get(
                (version, event), (owner, name, desc))
            line = mojmap_index.get((evidence_owner, evidence_name, evidence_desc))
            if line is None:
                raise SystemExit(f'{version} {event}: mojmap 表里没有 '
                                 f'{evidence_owner}#{evidence_name}{evidence_desc}')
            evidence = jar_prefix + f'{os.path.basename(spec["mojmap_table"])}@L{line} sha256={mojmap_sha}'
            if name == '':
                inter_class = moj2inter.get(owner)
                target = inter_class if inter_class in classes else '-'
                if target != '-':
                    evidence += f' ; {os.path.basename(spec["symtab"])} symtab-class=ok'
                else:
                    evidence += ' ; symtab 里没有这个类'
            else:
                hit = tiny_index.get((owner, name, desc))
                if hit is None:
                    # 声明在父类的锚点：名字与描述符取自父类那一行，但**注入目标仍是我们要的那个类**。
                    hit = tiny_index.get((evidence_owner, evidence_name, evidence_desc))
                inter_owner = moj2inter.get(owner)
                if hit is None or inter_owner is None:
                    target = '-'
                    evidence += ' ; 映射表里没有这条成员'
                else:
                    inter_name, inter_desc, tiny_line = hit
                    target = f'{inter_owner}#{inter_name}{inter_desc}'
                    evidence += f' ; {os.path.basename(spec["mapping"])}@L{tiny_line} sha256={mapping_sha}'
                    if (inter_owner, inter_name, inter_desc) in members:
                        evidence += f' ; {os.path.basename(spec["symtab"])} symtab=ok'
                    else:
                        target = '-'
                        evidence += ' ; symtab 里没有这条成员（两表不一致）'
            rows.append([version, loader, event, owner, name, desc, target, evidence, note])
    return rows, provenance


def main():
    NL = chr(10)
    TAB = chr(9)
    rows, provenance = build()
    body = TAB.join(HEADER) + NL + NL.join(TAB.join(row) for row in rows) + NL
    if '--check' in sys.argv:
        current = open(OUT_TSV, encoding='utf-8').read() if os.path.isfile(OUT_TSV) else ''
        if current != body:
            raise SystemExit('event-anchors.tsv 与生成结果不一致：跑 python tools/event-anchors/gen.py 重写')
        print('OK rows=%d' % len(rows))
        return
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(OUT_TSV, 'w', encoding='utf-8', newline=NL) as handle:
        handle.write(body)
    with open(OUT_PROV, 'w', encoding='utf-8', newline=NL) as handle:
        json.dump(provenance, handle, ensure_ascii=False, indent=2, sort_keys=True)
        handle.write(NL)
    print('wrote %s rows=%d' % (OUT_TSV, len(rows)))


if __name__ == '__main__':
    main()

