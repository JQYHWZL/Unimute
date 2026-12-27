# NeoForge 1.21.1 垫片现状（2026-12-26）

## 已接线：`net/neoforged/**` 按目标版本线开

- `HostClassLoader.shimPrefixesFor(targetMcVersion)`：1.20.1 目标只用基准 `SHIM_PREFIXES`（不含 `net/neoforged/`）；
  1.21.1 目标（`NEOFORGED_SHIM_LINES`）在基准表后追加 `net/neoforged/`。
- 三类 `open*` 工厂默认取 `Versions.minecraft()`（1.20.1）；`openWithParent(..., targetMcVersion)` 是夹具入口。
- `HostClassLoader` 里 `builtinBytes` / `shim.bytes=` 诊断行走实例的 `shimPrefixes`，不再读静态表。
- 用例：`src/test/java/dev/unimute/host/NeoForgedShimLineTest.java`
  （1.20.1 目标解析 `net.neoforged.neoforge.common.IOUtilities` 得 `ClassNotFoundException`；1.21.1 目标解析成功且由宿主加载器定义）。

## 事件总线中枢（2026-12-26 落地）

- `net.neoforged.bus.api`：`Event`（取消状态 / 派发阶段，不可取消时 `setCanceled` 抛、`MONITOR` 后改取消状态抛）、
  `ICancellableEvent`、`EventPriority`、`SubscribeEvent`、`IEventBus`。
- `net.neoforged.neoforge.common.NeoForge.EVENT_BUS` 与 `net.neoforged.fml.ModLoader.postEvent` /
  `postEventWrapContainerInModOrder`：落到宿主 `EventDispatch`，总线名 `NEOFORGE`（与 Forge 线按事件族互不投递）。
- `EventDispatch` 新增：识别 `net.neoforged.bus.api.SubscribeEvent`、`registerTypedConsumer`（带显式事件类型的
  `addListener`）、`registerConsumer` 的 `receiveCancelled` 变体。

## 已换成真实现的事件族

事件类按上游 1.21.1 源码移植（类型名翻到 1.20.1 intermediary；方法体与字段语义照抄，不是空壳）。
当前 `event/**` + `client/event/**` 共 170 个 `.java`：绝大多数为上游移植的真实现。

| 族 | 事件类（`net/neoforged/neoforge/**`） | 已换真的钩子 |
| --- | --- | --- |
| tick | `event/tick/{Entity,Level,Player,Server}TickEvent`、`client/event/ClientTickEvent` | `EventHooks` 10 条（entity/player/level/server 的 Pre+Post）、`ClientHooks` 2 条 |
| 玩家生命周期 | `event/entity/player/PlayerEvent`（上游全类移植）、`event/entity/EntityEvent`、`event/entity/living/LivingEvent` | `EventHooks.firePlayerLoggedIn/LoggedOut/RespawnEvent` 3 条 |
| 服务端生命周期 | `event/server/*`（ServerLifecycleEvent 及 5 个子类） | `ServerLifecycleHooks` 5 条（AboutToStart/Starting/Started/Stopping/Stopped）+ `getCurrentServer`（`currentServer` 字段真写） |
| 生物/实体（living） | `event/entity/living/*`（32 类：LivingChangeTargetEvent / LivingHurt 系列 / LivingDeathEvent / LivingDropsEvent / LivingFallEvent / LivingKnockBackEvent / LivingShieldBlockEvent / LivingSwapItemsEvent / LivingUseTotemEvent / LivingBreatheEvent / LivingHealEvent / LivingConversionEvent / LivingDestroyBlockEvent / LivingDropsEvent / MobSpawnEvent / MobDespawnEvent / MobSplitEvent / MobEffectEvent / SpawnClusterSizeEvent / FinalizeSpawnEvent / AnimalTameEvent / EnderManAngerEvent / GetEquipmentDropChanceEvent / ArmorHurtEvent / LivingExperienceDropEvent 等）、`common/damagesource/DamageContainer` + `IReductionFunction` | `EventHooks` 10 条（canLivingConvert / onLivingConvert / onLivingHeal / onEntityDestroyBlock / onMobSplit / getMaxSpawnClusterSize / onEquipmentDropChance / onAnimalTame / getExperienceDrop / finalizeMobSpawnSpawner） |
| 根/酿造/附魔/村庄/level.block | `event/*` 根（DifficultyChangeEvent / GrindstoneEvent / ItemStackedOnOtherEvent / VanillaGameEvent / AddReloadListenerEvent / RegisterCommandsEvent / StatAwardEvent 等）、`event/brewing/*`、`event/enchanting/*`、`event/furnace/*`、`event/village/*`、`event/level/block/CropGrowEvent` | `CommonHooks` 36 条（canCropGrow / fireCriticalHit / fireCropGrowPost / fireSweepAttack / getEntityVisibilityMultiplier / getProjectile / isEntityInvulnerableTo / onAnvilRepair / onChangeGameType / onClientMineHold / onDamageBlock / onDifficultyChange / onEmptyClick / onEmptyLeftClick / onEntityEnterSection / onEntityIncomingDamage / onGrindstoneChange / onInteractEntity / onItemRightClick / onItemStackedOn / onLeftClickBlock / onLivingChangeTarget / onLivingDamagePre|Post / onLivingDeath / onLivingDrops / onLivingFall / onLivingJump / onLivingKnockBack / onLivingSwapHandItems / onLivingUseTotem / onNoteChange / onPlayerEnchantItem / onRightClickBlock / onTravelToDimension / onVanillaGameEvent） |
| 客户端 | `client/event/*` + `client/event/sound/*`（64 类：ScreenEvent / InputEvent / ClientChatReceivedEvent / ClientPlayerNetworkEvent / ViewportEvent / ComputeFovModifierEvent / RenderTooltipEvent / RenderHandEvent / RenderArmEvent / ModelEvent / RegisterColorHandlersEvent / RegisterParticleProvidersEvent / SelectMusicEvent / PlaySoundEvent / ScreenshotEvent / ToastAddEvent 等），配套 `api/distmarker/{Dist,OnlyIn}`、`fml/event/IModBusEvent`、`client/model/geometry/IGeometryLoader` | `ClientHooks` 51 条（登录/重生、输入、屏幕、聊天、提示、模型、注册回调、渲染手/臂、声音、截图等），`ClientHooks.fireClientTickPre/Post` 前一批已换 |
| 实体/玩家 | `event/entity/*`（EntityEvent / EntityTeleportEvent / EntityStruckByLightningEvent / EntityMountEvent / EntityJoinLevelEvent / ProjectileImpactEvent 等 12 类）、`event/entity/player/*`（PlayerEvent 全类 + PlayerInteractEvent / PlayerDestroyItemEvent / PlayerWakeUpEvent / PlayerSetSpawnEvent / ArrowLooseEvent / ArrowNockEvent / CanContinueSleepingEvent / CanPlayerSleepEvent / ItemEntityPickupEvent 等 28 类）、`event/entity/item/*`、`common/util/TriState` | `EventHooks` 27 条（fireItemPickupPre/Post、firePlayerChangedDimensionEvent、getBreakSpeed、doPlayerHarvestCheck、getPlayerDisplayName、getPlayerTabListDisplayName、onPlayerClone、onStart/StopEntityTracking、onPlayerDestroyItem、onEntityStruckByLightning、onProjectileImpact、onEntityTeleportCommand、onEntityTeleportSpreadPlayersCommand、onEnderTeleport、onPlayerFall、onPlayerWakeup、onPlayerSpawnSet、onItemExpire、onItemUseFinish/Tick/Stop、onArrowLoose/Nock、canEntityContinueSleeping、canPlayerStartSleeping） |
| 关卡/方块/区块/爆炸/活塞 | `event/level/{BlockEvent,BlockGrowFeatureEvent,AlterGroundEvent,ChunkEvent,ChunkDataEvent,ChunkTicketLevelUpdatedEvent,ChunkWatchEvent,ExplosionEvent,ExplosionKnockbackEvent,LevelEvent,ModifyCustomSpawnersEvent,NoteBlockEvent,PistonEvent,SleepFinishedTimeEvent,BlockDropsEvent}` | `EventHooks` 17 条（alterGround / fireBlockGrowFeature / fireFluidPlaceBlockEvent / fireChunkWatch|UnWatch|Sent|TicketLevelUpdated / getCustomSpawners / getExplosionKnockback / onBlockPlace / onExplosionStart|Detonate / onNeighborNotify / onPistonMovePre|Post / onSleepFinished / onTrySpawnPortal） |

**阻塞条目（主导者 2026-12-26 裁定留 backlog 不划掉）**：`NetworkRegistry.checkCommonVersion` / `onCommonRegister` / `onConfigurationFinished` / `NetworkFilters.injectIfNecessary` —— 阻塞在 1.20.2+ 的 MC 协议模型（Configuration 阶段 / `CustomPacketPayload` / `StreamCodec` / `ConnectionProtocol`），1.20.1 jar 里不存在这些类型。

已知语义缺口：`BlockDropsEvent` 的默认经验掉落按 0 起算（1.20.1 的编译视图里没有 `BlockState#getExpDrop`）；`itemTooltipEvent`/`PlayerRespawnPositionEvent`/`DeltaTracker` 等 1.21.1 独有类型按 1.20.1 形态保留。

配套移植的辅助类型：`common/ItemAbility`、`common/ItemAbilities`、`common/util/BlockSnapshot`（还原/保存路径按 1.20.1 API 改写）、
`fml/LogicalSide`。

## 仍是空壳的成员（54 条 / 48 个类）

`libs/neoforge-1211-hook-backlog.tsv` 逐条列出（owner / method / upstream 行号 / 阻塞类型）。

| 阻塞类型 | 条数 | 说明 |
| --- | ---: | --- |
| `event-dispatch` | 9 | 方法体是 `NeoForge.EVENT_BUS.post(new XxxEvent(...))` 或 `ModLoader.postEvent(...)`：总线已就位，事件类仍缺（197 → 19） |
| `event-types` | 2 | 方法体引用事件类型（不经 EVENT_BUS）（批 56 清掉 3 条：`addAdditionalGeometry`、`renderFireOverlay`、`renderWaterOverlay`） |
| `subsystem-state` | 53 | 需要上游的子系统状态（注册表 / 附件 / 网络载荷 / 渲染类型缓存等），目前只有类型壳（113 → 106；已清 `Lazy.of`、`ClientTooltipFlag.of`、`KeyModifier` 2 条、`DualStackUtils` 2 条） |

口径：这些成员**仍是债**（`SHIM_MEMBER_UNIMPLEMENTED` 的空壳不算交付）。真实现按事件族推进：
先补 `net/neoforged/neoforge/event/**` 事件类（上游 221 个），再逐族改钩子。
