# H12 投递点锚点表（Forge 47.4.28 客户端 jar 实测）

> 用途：`ForgeEventFactory` 里那些**投递方法零调用方**的事件，接它们之前先在这里查锚点。
> 判法（可复制复核）：在 `forge-1.20.1-47.4.28-client.jar` 里搜 `invokestatic ForgeEventFactory.<投递方法>` 的调用点，
> 取**包住它的那个原版方法**（`javap -p -c` 的方法头逐条核），再把 srg 方法名经 `libs/maps/srg-intermediary`、
> 类名经 `libs/maps/mojmap-intermediary` 翻成 intermediary。**描述符从方法头原文转，不手算、不凭印象。**
>
> 与 `handoffs/UNIM-228/h12-dispatch-table.md`（派发表，按「能接 / 待探针」分类）配套：那张表回答「值不值得接」，
> 这张表回答「接在哪一行、叫什么、描述符是什么」。

判法：在 `forge-1.20.1-47.4.28-client.jar` 里搜 `invokestatic ForgeEventFactory.<投递方法>` 的调用点，
取**包住它的那个原版方法**（`javap -p -c` 的方法头逐条核），再把 srg 方法名经 `libs/maps/srg-intermediary`、
类名经 `libs/maps/mojmap-intermediary` 翻成 intermediary。**描述符是从方法头原文转的，不是手算**。

> 用的时候注意两件事：① 同一个投递方法在原版里常有**多个**调用点（例如 `onAnimalTame` 在猫/豹猫/鹦鹉/狼各自的
> `mobInteract` 里），接哪一条要按语义挑；② 注入位置（HEAD / RETURN / 段中 INVOKE）本表没给——
> 中段的那些必须用 `@At("INVOKE", target=…)`，别按 HEAD/RETURN 抄。

| 投递方法 | 原版类（intermediary） | 方法 + 描述符 | 证据（srg 类#方法） |
| --- | --- | --- | --- |
| `canLivingConvert` | `net.minecraft.class_1452` | `method_5800(Lnet/minecraft/class_3218;Lnet/minecraft/class_1538;)` | `net.minecraft.world.entity.animal.Pig#m_8038_` |
| `canLivingConvert` | `net.minecraft.class_1641` | `method_5773()` | `net.minecraft.world.entity.monster.ZombieVillager#m_8119_` |
| `canLivingConvert` | `net.minecraft.class_1642` | `method_5773()` | `net.minecraft.world.entity.monster.Zombie#m_8119_` |
| `canLivingConvert` | `net.minecraft.class_1642` | `method_5874(Lnet/minecraft/class_3218;Lnet/minecraft/class_1309;)` | `net.minecraft.world.entity.monster.Zombie#m_214076_` |
| `canLivingConvert` | `net.minecraft.class_1646` | `method_5800(Lnet/minecraft/class_3218;Lnet/minecraft/class_1538;)` | `net.minecraft.world.entity.npc.Villager#m_8038_` |
| `canLivingConvert` | `net.minecraft.class_4760` | `method_5958()` | `net.minecraft.world.entity.monster.hoglin.Hoglin#m_8024_` |
| `canLivingConvert` | `net.minecraft.class_5418` | `method_5958()` | `net.minecraft.world.entity.monster.piglin.AbstractPiglin#m_8024_` |
| `onLivingConvert` | `net.minecraft.class_1452` | `method_5800(Lnet/minecraft/class_3218;Lnet/minecraft/class_1538;)` | `net.minecraft.world.entity.animal.Pig#m_8038_` |
| `onLivingConvert` | `net.minecraft.class_1641` | `method_7197(Lnet/minecraft/class_3218;)` | `net.minecraft.world.entity.monster.ZombieVillager#m_34398_` |
| `onLivingConvert` | `net.minecraft.class_1642` | `method_5874(Lnet/minecraft/class_3218;Lnet/minecraft/class_1309;)` | `net.minecraft.world.entity.monster.Zombie#m_214076_` |
| `onLivingConvert` | `net.minecraft.class_1642` | `method_7200(Lnet/minecraft/class_1299;)`（泛型擦除后） | `net.minecraft.world.entity.monster.Zombie#m_34310_` |
| `onLivingConvert` | `net.minecraft.class_1646` | `method_5800(Lnet/minecraft/class_3218;Lnet/minecraft/class_1538;)` | `net.minecraft.world.entity.npc.Villager#m_8038_` |
| `onLivingConvert` | `net.minecraft.class_4760` | `method_26942(Lnet/minecraft/class_3218;)` | `net.minecraft.world.entity.monster.hoglin.Hoglin#m_34531_` |
| `onLivingConvert` | `net.minecraft.class_5418` | `method_24694(Lnet/minecraft/class_3218;)` | `net.minecraft.world.entity.monster.piglin.AbstractPiglin#m_8063_` |
| `fireChunkTicketLevelUpdated` | `net.minecraft.class_3898` | `method_40067(Ljava/lang/IllegalStateException;Ljava/lang/String;)` | `net.minecraft.server.level.ChunkMap#m_203751_` |
| `firePlayerChangedDimensionEvent` | `net.minecraft.class_3222` | `changeDimension(Lnet/minecraft/class_3218;Lnet/minecraftforge/common/util/ITeleporter;)` ⚠ 这是 **Forge 加的**方法，原版没有 | `net.minecraft.server.level.ServerPlayer#changeDimension` |
| `firePlayerChangedDimensionEvent` | `net.minecraft.class_3222` | `method_14251(Lnet/minecraft/class_3218;DDDFF)` | `net.minecraft.server.level.ServerPlayer#m_8999_` |
| `firePlayerCraftingEvent` | `net.minecraft.class_1734` | `method_7669(Lnet/minecraft/class_1799;)` | `net.minecraft.world.inventory.ResultSlot#m_5845_` |
| `firePlayerItemPickupEvent` | `net.minecraft.class_1542` | `method_5694(Lnet/minecraft/class_1657;)` | `net.minecraft.world.entity.item.ItemEntity#m_6123_` |
| `firePlayerSavingEvent` | `net.minecraft.class_29` | `method_262(Lnet/minecraft/class_1657;)` | `net.minecraft.world.level.storage.PlayerDataStorage#m_78433_` |
| `firePlayerSmeltedEvent` | `net.minecraft.class_1719` | `method_7669(Lnet/minecraft/class_1799;)` | `net.minecraft.world.inventory.FurnaceResultSlot#m_5845_` |
| `onAnimalTame` | `net.minecraft.class_1387` | `method_6268()` | `net.minecraft.world.entity.ai.goal.RunAroundLikeCrazyGoal#m_8037_` |
| `onAnimalTame` | `net.minecraft.class_1451` | `method_5992(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)` | `net.minecraft.world.entity.animal.Cat#m_6071_` |
| `onAnimalTame` | `net.minecraft.class_1453` | `method_5992(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)` | `net.minecraft.world.entity.animal.Parrot#m_6071_` |
| `onAnimalTame` | `net.minecraft.class_1493` | `method_5992(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)` | `net.minecraft.world.entity.animal.Wolf#m_6071_` |
| `onAnimalTame` | `net.minecraft.class_3701` | `method_5992(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)` | `net.minecraft.world.entity.animal.Ocelot#m_6071_` |
| `onCreateWorldSpawn` | `net.minecraft.server.MinecraftServer` | `method_27901(Lnet/minecraft/class_3218;Lnet/minecraft/class_5268;ZZ)` | `net.minecraft.server.MinecraftServer#m_177896_` |
| `onEntityDestroyBlock` | `net.minecraft.class_1528` | `method_5958()` | `net.minecraft.world.entity.boss.wither.WitherBoss#m_8024_` |
| `onEntityStruckByLightning` | `net.minecraft.class_1538` | `method_5773()` | `net.minecraft.world.entity.LightningBolt#m_8119_` |
| `onPermissionChanged` | `net.minecraft.class_3324` | `method_14582(Lcom/mojang/authlib/GameProfile;)` | `net.minecraft.server.players.PlayerList#m_5749_` |
| `onPermissionChanged` | `net.minecraft.class_3324` | `method_14604(Lcom/mojang/authlib/GameProfile;)` | `net.minecraft.server.players.PlayerList#m_5750_` |
| `onPistonMovePost` | `net.minecraft.class_2665` | `method_9592(Lnet/minecraft/class_2680;Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;II)` | `net.minecraft.world.level.block.piston.PistonBaseBlock#m_8133_` |
| `onPistonMovePre` | `net.minecraft.class_2665` | `method_9592(Lnet/minecraft/class_2680;Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;II)` | `net.minecraft.world.level.block.piston.PistonBaseBlock#m_8133_` |
| `onPlayerDestroyItem` | `net.minecraft.class_1309` | `method_6075()` | `net.minecraft.world.entity.LivingEntity#m_21253_` |
| `onPlayerDestroyItem` | `net.minecraft.class_1657` | `method_17853(Lnet/minecraft/class_1297;)` | `net.minecraft.world.entity.player.Player#m_289165_` |
| `onPlayerDestroyItem` | `net.minecraft.class_1657` | `method_7287(Lnet/minecraft/class_1297;Lnet/minecraft/class_1268;)` | `net.minecraft.world.entity.player.Player#m_36157_` |
| `onPlayerDestroyItem` | `net.minecraft.class_1657` | `method_7324(Lnet/minecraft/class_1297;)` | `net.minecraft.world.entity.player.Player#m_5706_` |
| `onPlayerDestroyItem` | `net.minecraft.class_3225` | `method_14266(Lnet/minecraft/class_2338;)` | `net.minecraft.server.level.ServerPlayerGameMode#m_9280_` |
| `onPlayerDestroyItem` | `net.minecraft.class_636` | `method_41929(Lnet/minecraft/class_1268;Lnet/minecraft/class_1657;Lorg/apache/commons/lang3/mutable/MutableObject;I)` | `net.minecraft.client.multiplayer.MultiPlayerGameMode#m_233716_` |
| `onPlayerSpawnSet` | `net.minecraft.class_3222` | `method_26284(Lnet/minecraft/resources/ResourceKey<net/minecraft/world/level/Level>;Lnet/minecraft/class_2338;FZZ)` | `net.minecraft.server.level.ServerPlayer#m_9158_` |
| `onPlayerWakeup` | `net.minecraft.class_1657` | `method_7358(ZZ)` | `net.minecraft.world.entity.player.Player#m_6145_` |
| `onStartEntityTracking` | `net.minecraft.class_3231` | `method_18760(Lnet/minecraft/class_3222;)` | `net.minecraft.server.level.ServerEntity#m_8541_` |
| `onStopEntityTracking` | `net.minecraft.class_3231` | `method_14302(Lnet/minecraft/class_3222;)` | `net.minecraft.server.level.ServerEntity#m_8534_` |
| `onUseItemStop` | `net.minecraft.class_1309` | `method_6075()` | `net.minecraft.world.entity.LivingEntity#m_21253_` |

## 需要复核的 4 行（其余 40 行可直接用）

1. **`fireChunkTicketLevelUpdated` → `class_3898#method_40067(IllegalStateException,String)`**：这个签名与投递方法的实参
   `(ServerLevel, long, int, int, ChunkHolder)` 对不上，调用点很可能在 **lambda 体**里（`javap` 把它算进了外面那个方法）。
   接之前先按 `javap -c` 找出真正的宿主方法。
2. **`firePlayerChangedDimensionEvent` → `changeDimension(…ITeleporter)`**：那是 **Forge 加的方法**，原版字节里没有；
   真正的原版锚点是同一行的 `class_3222#method_14251(class_3218,DDDFF)V`（`ServerPlayer#m_8999_`）。
3. **`onAnimalTame` 五行**：同一个投递方法在猫/豹猫/鹦鹉/狼各自的 `mobInteract` 里都有调用点，接哪一条要按「哪种动物被驯服」
   定；五行都在表里，挑的时候写清只接了哪种。
4. **`onPlayerDestroyItem` / `onLivingConvert` / `canLivingConvert` 的多行**：同理，一处投递方法在原版里有多处调用点
   （玩家破坏物品、僵尸村民治愈、猪变僵尸猪灵…），接一条就是「只在这一条路径上派发」，报告里必须写明是哪条。
