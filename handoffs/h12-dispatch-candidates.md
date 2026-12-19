# H12 派发表（重建版）

**为什么重建**：`handoffs/UNIM-228/h12-dispatch-table.md` 只在某个 worktree 里存在过，仓里查不到
（`git log --all -- handoffs/UNIM-228/*` 为空，`git ls-tree -r origin/main` 也没有）——等于**没有交付**。
本文件是 2026-12-19 按字节重新扫出来的候选集，来源与判据都写在下面，后续线程以本文件为准。

## 怎么得到的（可复算）

1. 从 `src/main/java/net/minecraftforge/event/ForgeEventFactory.java` 取所有含
   `MinecraftForge.EVENT_BUS.post(...)` 的 `public static` 方法：**101 条**。
2. 在 `src/main/java` 全树里按 `方法名 + "("` 找调用方（排除 `ForgeEventFactory.java` 自己）：
   **80 条仍零调用方**（已接的 21 条不在此列，见文末）。
3. 打开 `forge-1.20.1-47.4.28-client.jar`（`~/.capy/work/client-libs-flat/`），逐类查字节里是否同时出现
   `ForgeEventFactory` 与该投递方法名，得到「上游补丁把这条事件插在哪些类」：**80 条里 76 条有调用点**。
4. **这一步只给「在哪」，不给「锚哪条指令」**。定锚点必须再用
   `javap -p -c -l <类>` 把调用点前后 20 条指令与 `LocalVariableTable` 贴出来，确认：
   落点指令在原版类里存在（补丁插入的那一行在原版里没有）、该指令在所有路径上都会执行到、需要的实例在形参还是局部变量里。

## 判定口径（接之前先过这道门）

| 判据 | 能接 | 不能单点接（记原因，别硬接） |
| --- | --- | --- |
| 调用点数量 | 1 处 | 多处（如 `firePlayerChangedDimensionEvent` 在 `ServerPlayer` 两处、`onPlayerDestroyItem` 四处） |
| 投递方法返回 | `void` | 有返回值且原版用它做分支（`onItemPickup` 返回 int、`fireSleepingTimeCheck` 返回 Z、`canMountEntity` 等） |
| 实参来源 | 形参 / `this` / 局部变量 | 需要改形参值（`onLivingHeal` 用返回值替换 amount）、需要读私有字段（`Explosion.level`、`ResultSlot.craftSlots`） |
| 落点路径 | 无条件执行到 | 埋在「有没有实体/有没有包」这类条件分支里（`updatePlayerStatus` 的 INVOKE 们） |

## 候选集（80 条零调用方；调用点来自第 3 步扫描）

| 投递方法 | 上游补丁调用点（javap 扫描） |
| --- | --- |
| `alterGround` | `net/minecraft/world/level/levelgen/feature/treedecorators/AlterGroundDecorator` |
| `blockGrowFeature` | `net/minecraft/world/level/block/FungusBlock`, `net/minecraft/world/level/block/MushroomBlock`, `net/minecraft/world/level/block/grower/AbstractMegaTreeGrower`, `net/minecraft/world/level/block/grower/AbstractTreeGrower` |
| `canCreateFluidSource` | `net/minecraft/world/level/material/FlowingFluid` |
| `canEntityDespawn` | `net/minecraft/world/entity/Mob` |
| `canLivingConvert` | `net/minecraft/world/entity/animal/Pig`, `net/minecraft/world/entity/monster/Zombie`, `net/minecraft/world/entity/monster/ZombieVillager`, `net/minecraft/world/entity/monster/hoglin/Hoglin`, `net/minecraft/world/entity/monster/piglin/AbstractPiglin`, `net/minecraft/world/entity/npc/Villager` |
| `canMountEntity` | `net/minecraft/world/entity/Entity` |
| `checkSpawnPlacements` | `net/minecraft/world/entity/SpawnPlacements` |
| `checkSpawnPosition` | `net/minecraft/util/SpawnUtil`, `net/minecraft/world/level/BaseSpawner`, `net/minecraft/world/level/NaturalSpawner` |
| `checkSpawnPositionSpawner` | `net/minecraft/world/level/BaseSpawner` |
| `fireChunkTicketLevelUpdated` | `net/minecraft/server/level/ChunkMap` |
| `fireFluidPlaceBlockEvent` | `net/minecraft/world/level/material/LavaFluid` |
| `firePlayerChangedDimensionEvent` | `net/minecraft/server/level/ServerPlayer` |
| `firePlayerCraftingEvent` | `net/minecraft/world/inventory/ResultSlot` |
| `firePlayerItemPickupEvent` | `net/minecraft/world/entity/item/ItemEntity` |
| `firePlayerLoadingEvent` | `net/minecraft/server/players/PlayerList`, `net/minecraft/world/level/storage/PlayerDataStorage` |
| `firePlayerSavingEvent` | `net/minecraft/world/level/storage/PlayerDataStorage` |
| `firePlayerSmeltedEvent` | `net/minecraft/world/inventory/FurnaceResultSlot` |
| `fireSleepingLocationCheck` | `net/minecraft/world/entity/LivingEntity` |
| `fireSleepingTimeCheck` | `net/minecraft/server/level/ServerPlayer`, `net/minecraft/world/entity/player/Player` |
| `fireZombieSummonAid` | `net/minecraft/world/entity/monster/Zombie` |
| `getBreakSpeed` | `net/minecraft/world/entity/player/Player` |
| `getEntitySizeForge` | `net/minecraft/world/entity/Entity` |
| `getExperienceDrop` | `net/minecraft/world/entity/LivingEntity`, `net/minecraft/world/entity/boss/enderdragon/EnderDragon` |
| `getItemBurnTime` | （补丁里无调用点） |
| `getMaxSpawnPackSize` | `net/minecraft/world/level/NaturalSpawner` |
| `getMobGriefingEvent` | `net/minecraft/world/entity/Entity`, `net/minecraft/world/entity/LivingEntity`, `net/minecraft/world/entity/Mob`, `net/minecraft/world/entity/ai/behavior/HarvestFarmland`, `net/minecraft/world/entity/ai/goal/EatBlockGoal`, `net/minecraft/world/entity/ai/goal/RemoveBlockGoal`, `net/minecraft/world/entity/animal/Fox$FoxEatBerriesGoal`, `net/minecraft/world/entity/animal/Rabbit$RaidGardenGoal`, `net/minecraft/world/entity/animal/SnowGolem`, `net/minecraft/world/entity/animal/allay/Allay`, `net/minecraft/world/entity/boss/wither/WitherBoss`, `net/minecraft/world/entity/monster/EnderMan$EndermanLeaveBlockGoal`, `net/minecraft/world/entity/monster/EnderMan$EndermanTakeBlockGoal`, `net/minecraft/world/entity/monster/Evoker$EvokerWololoSpellGoal`, `net/minecraft/world/entity/monster/Ravager`, `net/minecraft/world/entity/monster/Silverfish$SilverfishMergeWithStoneGoal`, `net/minecraft/world/entity/monster/Silverfish$SilverfishWakeUpFriendsGoal`, `net/minecraft/world/entity/monster/piglin/Piglin`, `net/minecraft/world/entity/projectile/LargeFireball`, `net/minecraft/world/entity/projectile/Projectile`, `net/minecraft/world/entity/projectile/SmallFireball`, `net/minecraft/world/level/Level`, `net/minecraft/world/level/block/CropBlock`, `net/minecraft/world/level/block/TurtleEggBlock` |
| `getPlayerDisplayName` | `net/minecraft/world/entity/player/Player` |
| `getPlayerTabListDisplayName` | `net/minecraft/server/level/ServerPlayer` |
| `getPotentialSpawns` | `net/minecraft/world/level/NaturalSpawner` |
| `loadLootTable` | （补丁里无调用点） |
| `onAdvancementEarnedEvent` | `net/minecraft/server/PlayerAdvancements` |
| `onAdvancementProgressedEvent` | `net/minecraft/server/PlayerAdvancements` |
| `onAnimalTame` | `net/minecraft/world/entity/ai/goal/RunAroundLikeCrazyGoal`, `net/minecraft/world/entity/animal/Cat`, `net/minecraft/world/entity/animal/Ocelot`, `net/minecraft/world/entity/animal/Parrot`, `net/minecraft/world/entity/animal/Wolf` |
| `onApplyBonemeal` | `net/minecraft/world/item/BoneMealItem` |
| `onArrowLoose` | `net/minecraft/world/item/BowItem`, `net/minecraft/world/item/CrossbowItem` |
| `onArrowNock` | `net/minecraft/world/item/BowItem` |
| `onBlockPlace` | `net/minecraft/world/entity/monster/EnderMan$EndermanLeaveBlockGoal`, `net/minecraft/world/item/enchantment/FrostWalkerEnchantment` |
| `onBucketUse` | `net/minecraft/world/item/BucketItem` |
| `onChorusFruitTeleport` | `net/minecraft/world/item/ChorusFruitItem` |
| `onCreateWorldSpawn` | `net/minecraft/server/MinecraftServer` |
| `onEnchantmentLevelSet` | `net/minecraft/world/inventory/EnchantmentMenu` |
| `onEnderPearlLand` | `net/minecraft/world/entity/projectile/ThrownEnderpearl` |
| `onEnderTeleport` | `net/minecraft/world/entity/monster/EnderMan`, `net/minecraft/world/entity/monster/Shulker` |
| `onEntityDestroyBlock` | `net/minecraft/world/entity/boss/wither/WitherBoss` |
| `onEntityStruckByLightning` | `net/minecraft/world/entity/LightningBolt` |
| `onEntityTeleportCommand` | `net/minecraft/server/commands/TeleportCommand` |
| `onEntityTeleportSpreadPlayersCommand` | `net/minecraft/server/commands/SpreadPlayersCommand` |
| `onExplosionDetonate` | `net/minecraft/world/level/Explosion` |
| `onFinalizeSpawn` | `net/minecraft/world/level/BaseSpawner` |
| `onFinalizeSpawnSpawner` | `net/minecraft/world/level/BaseSpawner` |
| `onItemExpire` | `net/minecraft/world/entity/item/ItemEntity` |
| `onItemPickup` | `net/minecraft/world/entity/item/ItemEntity` |
| `onItemTooltip` | `net/minecraft/world/item/ItemStack` |
| `onItemUseFinish` | `net/minecraft/world/entity/LivingEntity` |
| `onItemUseStart` | `net/minecraft/world/entity/LivingEntity` |
| `onItemUseTick` | `net/minecraft/world/entity/LivingEntity` |
| `onLivingConvert` | `net/minecraft/world/entity/animal/Pig`, `net/minecraft/world/entity/monster/Zombie`, `net/minecraft/world/entity/monster/ZombieVillager`, `net/minecraft/world/entity/monster/hoglin/Hoglin`, `net/minecraft/world/entity/monster/piglin/AbstractPiglin`, `net/minecraft/world/entity/npc/Villager` |
| `onLivingHeal` | `net/minecraft/world/entity/LivingEntity` |
| `onMultiBlockPlace` | （补丁里无调用点） |
| `onNeighborNotify` | `net/minecraft/server/level/ServerLevel`, `net/minecraft/world/level/Level`, `net/minecraft/world/level/block/DiodeBlock` |
| `onPermissionChanged` | `net/minecraft/server/players/PlayerList` |
| `onPistonMovePost` | `net/minecraft/world/level/block/piston/PistonBaseBlock` |
| `onPistonMovePre` | `net/minecraft/world/level/block/piston/PistonBaseBlock` |
| `onPlaySoundAtEntity` | `net/minecraft/client/multiplayer/ClientLevel`, `net/minecraft/client/player/LocalPlayer`, `net/minecraft/server/level/ServerLevel` |
| `onPlaySoundAtPosition` | `net/minecraft/client/multiplayer/ClientLevel`, `net/minecraft/server/level/ServerLevel` |
| `onPlayerBrewedPotion` | `net/minecraft/world/inventory/BrewingStandMenu$PotionSlot` |
| `onPlayerDestroyItem` | `net/minecraft/client/multiplayer/MultiPlayerGameMode`, `net/minecraft/server/level/ServerPlayerGameMode`, `net/minecraft/world/entity/LivingEntity`, `net/minecraft/world/entity/player/Player` |
| `onPlayerFall` | `net/minecraft/world/entity/player/Player` |
| `onPlayerSleepInBed` | `net/minecraft/server/level/ServerPlayer` |
| `onPlayerSpawnSet` | `net/minecraft/server/level/ServerPlayer` |
| `onPlayerWakeup` | `net/minecraft/world/entity/player/Player` |
| `onPotionAttemptBrew` | `net/minecraft/world/level/block/entity/BrewingStandBlockEntity` |
| `onPotionBrewed` | `net/minecraft/world/level/block/entity/BrewingStandBlockEntity` |
| `onProjectileImpactResult` | `net/minecraft/world/entity/projectile/AbstractArrow` |
| `onProjectileImpactResultNullable` | `net/minecraft/world/entity/projectile/AbstractArrow` |
| `onResourceReload` | `net/minecraft/server/ReloadableServerResources` |
| `onSleepFinished` | `net/minecraft/server/level/ServerLevel` |
| `onToolUse` | （补丁里无调用点） |
| `onTrySpawnPortal` | `net/minecraft/world/level/block/BaseFireBlock` |
| `onUseItemStop` | `net/minecraft/world/entity/LivingEntity` |
## 已接（21 条，不在上表）

`#1114` PlayerRespawnEvent · `#1117` ExplosionEvent$Start · `#1118` ChunkWatchEvent.Watch ·
`#1119` ChunkWatchEvent.UnWatch · `hooks/player-wakeup` PlayerWakeUpEvent ·
`#1085` PlayerTick/LevelTick×2/ServerTick/RenderTick/PlayerLoggedIn · `#1100` LivingTick ·
`#1105` PlayerClone/StartTracking · `#1107` StopTracking · `#1109` PlayerLoggedOut ·
`#1108` 前的作物七条（Crop/Stem/NetherWart/SugarCane/SweetBerry/ChorusFlower）等。

## 下一步建议（按「能接」排序，均已人工看过调用点形态）

1. `firePlayerSavingEvent` / `firePlayerLoadingEvent`：`PlayerDataStorage`，单点、`void`，但要确认
   `PlayerList#load` 的单人分支与 `PlayerDataStorage` 的常规分支**都要接**，否则只覆盖一种加载路径。
2. `firePlayerCraftingEvent`（`ResultSlot#checkTake`）：单点、`void`；难点是 `craftSlots` 是私有字段，
   要么 AT 加宽、要么从事件订阅者不需要该字段的替代形态论证——**不解决就记「不能接」**。
3. `fireChunkTicketLevelUpdated`（`ChunkMap`）：单点、`void`，实参是 ticket 等级与 `ChunkPos` 级别的值，
   先贴 `javap` 再定。
4. `onAdvancementEarnedEvent`（`PlayerAdvancements#award`）：单点、`void`，但落点紧跟在一个**条件块**之后、
   附近没有 INVOKE——要么找到无条件执行的原版指令，要么记「待探针」。

## 纪律（沿用本轮教训）

- 锚点写「原版指令 + ordinal (+ shift)」，偏移只作佐证；
- 补丁 jar 里读到的槽号**必须回原版视图重查**（`Level#explode`：补丁 16 / 原版 15）；
- 需要局部变量就 `CAPTURE_FAILHARD`，捕获不到必须是带码拒绝；
- 每条一个正例 + 一个反例 + 一次证伪（改坏锚点后用例要红）。
