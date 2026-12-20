# 上游补丁目录（Forge 1.20.x @ `732411cb9953`）

这份表回答一个问题：**上游对原版类改了哪一项**。每一条一个身份（`id`），因为按需应用要先能点名一条补丁，才谈得上「应用它」或「拒绝它」。

| 项 | 数 |
| --- | --- |
| 补丁文件 | 623 |
| 条目 | 3531 |
| `access`（改访问位 / 类声明） | 393 |
| `member`（新增成员） | 1219 |
| `behavior`（改既有成员行为） | 1919 |
| 语料里观测到引用的条目 | 2 |

机器可读的那一份是 `rules/upstream-patches.tsv`（同一次生成、同一份 id）。`demanded_by` 一栏只写**本次语料**的观测，`-` 的含义是「没观测到引用」，不是「没有模组需要」——两者混成一个数会让缺口凭空消失。

## 怎么复核某一条

`evidence` 是 `.patch` 文件里的行号，直接取那一行：

```bash
sed -n '<行号>p' <上游仓库>/patches/<路径>
```

## 生成

```bash
python tools/upstream-patches/extract_upstream_patches.py \
    --patches <上游仓库>/patches --rev 732411cb9953 \
    --tsv rules/upstream-patches.tsv --doc docs/upstream-patches.md
```

`--check` 只比对不写：产物与仓库里那份不一致时退出码 1。

## 改访问位的条目（`access`）

这一栏最贵：它改的是原版语义，所以逐条列全，不做折叠。

| id | 目标类 | 成员 | 依据 |
| --- | --- | --- | --- |
| `UPA-646fd791` | `net.minecraft.advancements.CriteriaTriggers` | `m_10595_(Ljava/lang/String;Lnet/minecraft/advancements/CriterionTrigger;)Lnet/minecraft/advancements/CriterionTrigger;` | `META-INF/accesstransformer.cfg:1` |
| `UPA-8657bf1b` | `net.minecraft.client.gui.components.AbstractSliderButton` | `m_293389_()Lnet/minecraft/resources/ResourceLocation;` | `META-INF/accesstransformer.cfg:10` |
| `UPA-e6f7cdb5` | `net.minecraft.core.MappedRegistry` | `f_244282_` | `META-INF/accesstransformer.cfg:100` |
| `UPA-35e127ba` | `net.minecraft.core.MappedRegistry` | `m_245420_(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/core/Holder$Reference;` | `META-INF/accesstransformer.cfg:101` |
| `UPA-63d19445` | `net.minecraft.core.RegistrySetBuilder$LazyHolder` | `m_247654_(Ljava/lang/Object;)V` | `META-INF/accesstransformer.cfg:102` |
| `UPA-e7e95403` | `net.minecraft.core.particles.SimpleParticleType` | `<init>(Z)V` | `META-INF/accesstransformer.cfg:103` |
| `UPA-4e010635` | `net.minecraft.data.loot.BlockLootSubProvider` | `m_245335_(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;` | `META-INF/accesstransformer.cfg:104` |
| `UPA-351c6f0c` | `net.minecraft.data.loot.BlockLootSubProvider` | `m_245602_(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;` | `META-INF/accesstransformer.cfg:105` |
| `UPA-c23b7035` | `net.minecraft.data.loot.BlockLootSubProvider` | `m_246900_(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition$Builder;Lnet/minecraft/world/level/storage/loot/entries/LootPoolEntryContainer$Builder;)Lnet/minecraft/world/level/storage/loot/LootTable$Builder;` | `META-INF/accesstransformer.cfg:106` |
| `UPA-7ede48cc` | `net.minecraft.data.loot.EntityLootSubProvider` | `m_245552_(Lnet/minecraft/world/entity/EntityType;)Z` | `META-INF/accesstransformer.cfg:107` |
| `UPA-198e6534` | `net.minecraft.data.recipes.RecipeProvider` | `f_236355_` | `META-INF/accesstransformer.cfg:108` |
| `UPA-9140533d` | `net.minecraft.data.recipes.RecipeProvider` | `f_236356_` | `META-INF/accesstransformer.cfg:109` |
| `UPA-c8cbe7de` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `f_94032_` | `META-INF/accesstransformer.cfg:11` |
| `UPA-c020396d` | `net.minecraft.data.recipes.RecipeProvider` | `m_176523_(Lnet/minecraft/data/BlockFamily;Lnet/minecraft/data/BlockFamily$Variant;)Lnet/minecraft/world/level/block/Block;` | `META-INF/accesstransformer.cfg:110` |
| `UPA-41c576df` | `net.minecraft.data.recipes.RecipeProvider` | `m_176658_(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/RecipeBuilder;` | `META-INF/accesstransformer.cfg:111` |
| `UPA-99e398f4` | `net.minecraft.data.recipes.RecipeProvider` | `m_176678_(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/RecipeBuilder;` | `META-INF/accesstransformer.cfg:112` |
| `UPA-4f63ecb5` | `net.minecraft.data.recipes.RecipeProvider` | `m_176684_(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/RecipeBuilder;` | `META-INF/accesstransformer.cfg:113` |
| `UPA-3e6fb7af` | `net.minecraft.data.recipes.RecipeProvider` | `m_176720_(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/RecipeBuilder;` | `META-INF/accesstransformer.cfg:114` |
| `UPA-cd588161` | `net.minecraft.data.recipes.RecipeProvider` | `m_176726_(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/RecipeBuilder;` | `META-INF/accesstransformer.cfg:115` |
| `UPA-b797775d` | `net.minecraft.data.recipes.RecipeProvider` | `m_245792_(Lnet/minecraft/data/recipes/RecipeCategory;Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/ShapedRecipeBuilder;` | `META-INF/accesstransformer.cfg:116` |
| `UPA-18f6352f` | `net.minecraft.data.recipes.RecipeProvider` | `m_245864_(Lnet/minecraft/data/recipes/RecipeCategory;Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/RecipeBuilder;` | `META-INF/accesstransformer.cfg:117` |
| `UPA-38d07d6c` | `net.minecraft.data.recipes.RecipeProvider` | `m_247174_(Lnet/minecraft/data/recipes/RecipeCategory;Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/RecipeBuilder;` | `META-INF/accesstransformer.cfg:118` |
| `UPA-065e3823` | `net.minecraft.data.recipes.RecipeProvider` | `m_247347_(Lnet/minecraft/data/recipes/RecipeCategory;Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/world/item/crafting/Ingredient;)Lnet/minecraft/data/recipes/RecipeBuilder;` | `META-INF/accesstransformer.cfg:119` |
| `UPA-8d1670a8` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `f_94033_` | `META-INF/accesstransformer.cfg:12` |
| `UPA-7683f598` | `net.minecraft.data.recipes.packs.VanillaRecipeProvider` | `f_243671_` | `META-INF/accesstransformer.cfg:120` |
| `UPA-d5f79aa3` | `net.minecraft.data.recipes.packs.VanillaRecipeProvider` | `f_243779_` | `META-INF/accesstransformer.cfg:121` |
| `UPA-1ac7ba04` | `net.minecraft.data.recipes.packs.VanillaRecipeProvider` | `f_243908_` | `META-INF/accesstransformer.cfg:122` |
| `UPA-a451699b` | `net.minecraft.data.recipes.packs.VanillaRecipeProvider` | `f_243974_` | `META-INF/accesstransformer.cfg:123` |
| `UPA-f092f041` | `net.minecraft.data.recipes.packs.VanillaRecipeProvider` | `f_244369_` | `META-INF/accesstransformer.cfg:124` |
| `UPA-d246d1dd` | `net.minecraft.data.recipes.packs.VanillaRecipeProvider` | `f_244430_` | `META-INF/accesstransformer.cfg:125` |
| `UPA-971e1dcc` | `net.minecraft.data.recipes.packs.VanillaRecipeProvider` | `f_244565_` | `META-INF/accesstransformer.cfg:126` |
| `UPA-f1be08ec` | `net.minecraft.data.recipes.packs.VanillaRecipeProvider` | `f_244628_` | `META-INF/accesstransformer.cfg:127` |
| `UPA-a155e1f7` | `net.minecraft.data.registries.RegistriesDatapackGenerator` | `m_6055_()Ljava/lang/String;` | `META-INF/accesstransformer.cfg:128` |
| `UPA-8196f7ec` | `net.minecraft.data.tags.IntrinsicHolderTagsProvider$IntrinsicTagAppender` | `-` | `META-INF/accesstransformer.cfg:129` |
| `UPA-095dfa76` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `m_286013_(Lnet/minecraft/client/gui/GuiGraphics;Ljava/util/List;Z)V` | `META-INF/accesstransformer.cfg:13` |
| `UPA-bd5c9d93` | `net.minecraft.data.tags.TagsProvider` | `f_126543_` | `META-INF/accesstransformer.cfg:130` |
| `UPA-2ebb0d28` | `net.minecraft.data.tags.TagsProvider` | `m_6055_()Ljava/lang/String;` | `META-INF/accesstransformer.cfg:131` |
| `UPA-1fb3ac1e` | `net.minecraft.data.tags.TagsProvider$TagAppender` | `-` | `META-INF/accesstransformer.cfg:132` |
| `UPA-34ca5bcd` | `net.minecraft.gametest.framework.GameTestServer` | `<init>(Ljava/lang/Thread;Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;Lnet/minecraft/server/packs/repository/PackRepository;Lnet/minecraft/server/WorldStem;Ljava/util/Collection;Lnet/minecraft/core/BlockPos;)V` | `META-INF/accesstransformer.cfg:133` |
| `UPA-eeb656a2` | `net.minecraft.resources.ResourceLocation` | `m_135835_(C)Z` | `META-INF/accesstransformer.cfg:134` |
| `UPA-1979391b` | `net.minecraft.resources.ResourceLocation` | `m_135841_(Ljava/lang/String;)Z` | `META-INF/accesstransformer.cfg:135` |
| `UPA-1d7a1527` | `net.minecraft.resources.ResourceLocation` | `m_135843_(Ljava/lang/String;)Z` | `META-INF/accesstransformer.cfg:136` |
| `UPA-fd9d114e` | `net.minecraft.server.MinecraftServer` | `f_302313_` | `META-INF/accesstransformer.cfg:137` |
| `UPA-548b1564` | `net.minecraft.server.MinecraftServer` | `f_303727_` | `META-INF/accesstransformer.cfg:138` |
| `UPA-4215f9c8` | `net.minecraft.server.MinecraftServer$ReloadableResources` | `-` | `META-INF/accesstransformer.cfg:139` |
| `UPA-d2aebcc9` | `net.minecraft.client.gui.screens.MenuScreens` | `m_96206_(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/client/gui/screens/MenuScreens$ScreenConstructor;)V` | `META-INF/accesstransformer.cfg:14` |
| `UPA-f6af8367` | `net.minecraft.server.dedicated.DedicatedServer` | `f_139600_` | `META-INF/accesstransformer.cfg:140` |
| `UPA-e7e2fed0` | `net.minecraft.server.level.ServerChunkCache` | `f_8329_` | `META-INF/accesstransformer.cfg:141` |
| `UPA-5ad85dce` | `net.minecraft.server.level.ServerLevel` | `m_142646_()Lnet/minecraft/world/level/entity/LevelEntityGetter;` | `META-INF/accesstransformer.cfg:142` |
| `UPA-ab931232` | `net.minecraft.server.level.ServerPlayer` | `f_8940_` | `META-INF/accesstransformer.cfg:143` |
| `UPA-0085cfac` | `net.minecraft.server.level.ServerPlayer` | `m_143399_(Lnet/minecraft/world/inventory/AbstractContainerMenu;)V` | `META-INF/accesstransformer.cfg:144` |
| `UPA-ac98833e` | `net.minecraft.server.level.ServerPlayer` | `m_9217_()V` | `META-INF/accesstransformer.cfg:145` |
| `UPA-5167c45c` | `net.minecraft.server.network.ServerConfigurationPacketListenerImpl` | `m_293514_(Lnet/minecraft/server/network/ConfigurationTask$Type;)V` | `META-INF/accesstransformer.cfg:146` |
| `UPA-e448bdfe` | `net.minecraft.server.packs.repository.FolderRepositorySource$FolderPackDetector` | `-` | `META-INF/accesstransformer.cfg:147` |
| `UPA-2200f296` | `net.minecraft.server.packs.repository.FolderRepositorySource$FolderPackDetector` | `<init>(Lnet/minecraft/world/level/validation/DirectoryValidator;)V` | `META-INF/accesstransformer.cfg:148` |
| `UPA-de4b9612` | `net.minecraft.server.packs.repository.ServerPacksSource` | `m_246173_()Lnet/minecraft/server/packs/VanillaPackResources;` | `META-INF/accesstransformer.cfg:149` |
| `UPA-7a5b1c48` | `net.minecraft.client.gui.screens.MenuScreens$ScreenConstructor` | `-` | `META-INF/accesstransformer.cfg:15` |
| `UPA-ff44bb88` | `net.minecraft.server.packs.resources.FallbackResourceManager` | `f_10599_` | `META-INF/accesstransformer.cfg:150` |
| `UPA-6b878ae7` | `net.minecraft.util.datafix.fixes.StructuresBecomeConfiguredFix$Conversion` | `-` | `META-INF/accesstransformer.cfg:151` |
| `UPA-8d06a8d9` | `net.minecraft.util.thread.BlockableEventLoop` | `m_18689_(Ljava/lang/Runnable;)Ljava/util/concurrent/CompletableFuture;` | `META-INF/accesstransformer.cfg:152` |
| `UPA-02862d65` | `net.minecraft.world.damagesource.DamageSource` | `<init>(Lnet/minecraft/core/Holder;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)V` | `META-INF/accesstransformer.cfg:154` |
| `UPA-90b4004e` | `net.minecraft.world.entity.Entity` | `f_19843_` | `META-INF/accesstransformer.cfg:156` |
| `UPA-31ccee31` | `net.minecraft.world.entity.Entity` | `m_20078_()Ljava/lang/String;` | `META-INF/accesstransformer.cfg:157` |
| `UPA-4ec25816` | `net.minecraft.world.entity.ExperienceOrb` | `f_20770_` | `META-INF/accesstransformer.cfg:158` |
| `UPA-83fd34e1` | `net.minecraft.world.entity.Mob` | `f_21345_` | `META-INF/accesstransformer.cfg:159` |
| `UPA-a3a19502` | `net.minecraft.client.gui.screens.Screen` | `f_169369_` | `META-INF/accesstransformer.cfg:16` |
| `UPA-2f9d6c1d` | `net.minecraft.world.entity.Mob` | `f_21346_` | `META-INF/accesstransformer.cfg:160` |
| `UPA-2c9af595` | `net.minecraft.world.entity.ai.memory.MemoryModuleType` | `<init>(Ljava/util/Optional;)V` | `META-INF/accesstransformer.cfg:161` |
| `UPA-64fb8acc` | `net.minecraft.world.entity.ai.sensing.SensorType` | `<init>(Ljava/util/function/Supplier;)V` | `META-INF/accesstransformer.cfg:162` |
| `UPA-0dc1e975` | `net.minecraft.world.entity.item.PrimedTnt` | `m_32103_()V` | `META-INF/accesstransformer.cfg:163` |
| `UPA-ae4ae809` | `net.minecraft.world.entity.monster.AbstractSkeleton` | `m_7878_()Lnet/minecraft/sounds/SoundEvent;` | `META-INF/accesstransformer.cfg:164` |
| `UPA-91840903` | `net.minecraft.world.entity.monster.Skeleton` | `m_7878_()Lnet/minecraft/sounds/SoundEvent;` | `META-INF/accesstransformer.cfg:165` |
| `UPA-7f1f56cb` | `net.minecraft.world.entity.monster.Stray` | `m_7878_()Lnet/minecraft/sounds/SoundEvent;` | `META-INF/accesstransformer.cfg:166` |
| `UPA-4b02cc44` | `net.minecraft.world.entity.monster.WitherSkeleton` | `m_7878_()Lnet/minecraft/sounds/SoundEvent;` | `META-INF/accesstransformer.cfg:167` |
| `UPA-162d2104` | `net.minecraft.world.entity.monster.Zombie` | `f_34266_` | `META-INF/accesstransformer.cfg:168` |
| `UPA-44fc7c07` | `net.minecraft.world.entity.npc.VillagerTrades$DyedArmorForEmeralds` | `-` | `META-INF/accesstransformer.cfg:169` |
| `UPA-91a1b1cd` | `net.minecraft.client.model.geom.LayerDefinitions` | `f_171106_` | `META-INF/accesstransformer.cfg:17` |
| `UPA-88c8f4ba` | `net.minecraft.world.entity.npc.VillagerTrades$EmeraldForItems` | `-` | `META-INF/accesstransformer.cfg:170` |
| `UPA-ec882fe0` | `net.minecraft.world.entity.npc.VillagerTrades$EmeraldsForVillagerTypeItem` | `-` | `META-INF/accesstransformer.cfg:171` |
| `UPA-17755031` | `net.minecraft.world.entity.npc.VillagerTrades$EnchantBookForEmeralds` | `-` | `META-INF/accesstransformer.cfg:172` |
| `UPA-798282a4` | `net.minecraft.world.entity.npc.VillagerTrades$EnchantedItemForEmeralds` | `-` | `META-INF/accesstransformer.cfg:173` |
| `UPA-dda0e75e` | `net.minecraft.world.entity.npc.VillagerTrades$FailureItemListing` | `-` | `META-INF/accesstransformer.cfg:174` |
| `UPA-319c405c` | `net.minecraft.world.entity.npc.VillagerTrades$ItemsAndEmeraldsToItems` | `-` | `META-INF/accesstransformer.cfg:175` |
| `UPA-54fd4846` | `net.minecraft.world.entity.npc.VillagerTrades$ItemsForEmeralds` | `-` | `META-INF/accesstransformer.cfg:176` |
| `UPA-fcafe323` | `net.minecraft.world.entity.npc.VillagerTrades$SuspiciousStewForEmerald` | `-` | `META-INF/accesstransformer.cfg:177` |
| `UPA-66f6045d` | `net.minecraft.world.entity.npc.VillagerTrades$TippedArrowForItemsAndEmeralds` | `-` | `META-INF/accesstransformer.cfg:178` |
| `UPA-f2505ebd` | `net.minecraft.world.entity.npc.VillagerTrades$TreasureMapForEmeralds` | `-` | `META-INF/accesstransformer.cfg:179` |
| `UPA-95c56fbf` | `net.minecraft.client.model.geom.LayerDefinitions` | `f_171107_` | `META-INF/accesstransformer.cfg:18` |
| `UPA-cb6cdd58` | `net.minecraft.world.entity.npc.VillagerTrades$TypeSpecificTrade` | `-` | `META-INF/accesstransformer.cfg:180` |
| `UPA-24eff7a4` | `net.minecraft.world.entity.npc.VillagerType` | `<init>(Ljava/lang/String;)V` | `META-INF/accesstransformer.cfg:181` |
| `UPA-b6d4df02` | `net.minecraft.world.entity.player.Player` | `m_6915_()V` | `META-INF/accesstransformer.cfg:182` |
| `UPA-8157d91d` | `net.minecraft.world.entity.projectile.Projectile` | `<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;)V` | `META-INF/accesstransformer.cfg:183` |
| `UPA-d5cbda90` | `net.minecraft.world.entity.raid.Raid$RaiderType` | `f_37813_` | `META-INF/accesstransformer.cfg:184` |
| `UPA-6978ce17` | `net.minecraft.world.entity.schedule.Activity` | `<init>(Ljava/lang/String;)V` | `META-INF/accesstransformer.cfg:185` |
| `UPA-887eddd8` | `net.minecraft.world.inventory.AnvilMenu` | `f_39000_` | `META-INF/accesstransformer.cfg:186` |
| `UPA-f94f86d1` | `net.minecraft.world.inventory.BrewingStandMenu$PotionSlot` | `-` | `META-INF/accesstransformer.cfg:187` |
| `UPA-20dca6e6` | `net.minecraft.world.inventory.MenuType` | `<init>(Lnet/minecraft/world/inventory/MenuType$MenuSupplier;Lnet/minecraft/world/flag/FeatureFlagSet;)V` | `META-INF/accesstransformer.cfg:188` |
| `UPA-ccca242f` | `net.minecraft.world.inventory.MenuType$MenuSupplier` | `-` | `META-INF/accesstransformer.cfg:189` |
| `UPA-9c0df68c` | `net.minecraft.client.multiplayer.ClientPacketListener` | `f_104899_` | `META-INF/accesstransformer.cfg:19` |
| `UPA-056f4437` | `net.minecraft.world.item.CreativeModeTab$Output` | `-` | `META-INF/accesstransformer.cfg:190` |
| `UPA-8482e2a8` | `net.minecraft.world.item.CreativeModeTab$TabVisibility` | `-` | `META-INF/accesstransformer.cfg:191` |
| `UPA-6c7286ef` | `net.minecraft.world.item.CreativeModeTabs` | `f_256725_` | `META-INF/accesstransformer.cfg:192` |
| `UPA-1b1ef04e` | `net.minecraft.world.item.CreativeModeTabs` | `f_256731_` | `META-INF/accesstransformer.cfg:193` |
| `UPA-99adaf9c` | `net.minecraft.world.item.CreativeModeTabs` | `f_256750_` | `META-INF/accesstransformer.cfg:194` |
| `UPA-72ee3932` | `net.minecraft.world.item.CreativeModeTabs` | `f_256776_` | `META-INF/accesstransformer.cfg:195` |
| `UPA-8d9981a6` | `net.minecraft.world.item.CreativeModeTabs` | `f_256788_` | `META-INF/accesstransformer.cfg:196` |
| `UPA-28a36f07` | `net.minecraft.world.item.CreativeModeTabs` | `f_256791_` | `META-INF/accesstransformer.cfg:197` |
| `UPA-922594d0` | `net.minecraft.world.item.CreativeModeTabs` | `f_256797_` | `META-INF/accesstransformer.cfg:198` |
| `UPA-f9b4fcef` | `net.minecraft.world.item.CreativeModeTabs` | `f_256837_` | `META-INF/accesstransformer.cfg:199` |
| `UPA-7d9b81cb` | `net.minecraft.client.KeyMapping` | `f_90817_` | `META-INF/accesstransformer.cfg:2` |
| `UPA-75b72c7d` | `net.minecraft.client.particle.ParticleEngine` | `m_107378_(Lnet/minecraft/core/particles/ParticleType;Lnet/minecraft/client/particle/ParticleEngine$SpriteParticleRegistration;)V` | `META-INF/accesstransformer.cfg:20` |
| `UPA-b838eb82` | `net.minecraft.world.item.CreativeModeTabs` | `f_256839_` | `META-INF/accesstransformer.cfg:200` |
| `UPA-b64e17ac` | `net.minecraft.world.item.CreativeModeTabs` | `f_256869_` | `META-INF/accesstransformer.cfg:201` |
| `UPA-796cfa9d` | `net.minecraft.world.item.CreativeModeTabs` | `f_256917_` | `META-INF/accesstransformer.cfg:202` |
| `UPA-87013075` | `net.minecraft.world.item.CreativeModeTabs` | `f_256968_` | `META-INF/accesstransformer.cfg:203` |
| `UPA-ce24d959` | `net.minecraft.world.item.CreativeModeTabs` | `f_257028_` | `META-INF/accesstransformer.cfg:204` |
| `UPA-b3f162cd` | `net.minecraft.world.item.CreativeModeTabs` | `f_257039_` | `META-INF/accesstransformer.cfg:205` |
| `UPA-398e4f95` | `net.minecraft.world.item.DiggerItem` | `<init>(Lnet/minecraft/world/item/Tier;Lnet/minecraft/tags/TagKey;Lnet/minecraft/world/item/Item$Properties;)V` | `META-INF/accesstransformer.cfg:207` |
| `UPA-a9c312ab` | `net.minecraft.world.item.RecordItem` | `<init>(ILnet/minecraft/sounds/SoundEvent;Lnet/minecraft/world/item/Item$Properties;I)V` | `META-INF/accesstransformer.cfg:208` |
| `UPA-eb12f50b` | `net.minecraft.client.particle.ParticleEngine` | `m_107381_(Lnet/minecraft/core/particles/ParticleType;Lnet/minecraft/client/particle/ParticleProvider;)V` | `META-INF/accesstransformer.cfg:21` |
| `UPA-76df79c1` | `net.minecraft.world.item.ItemDisplayContext` | `f_268735_` | `META-INF/accesstransformer.cfg:210` |
| `UPA-b8af7896` | `net.minecraft.world.item.ItemStackLinkedSet` | `f_260558_` | `META-INF/accesstransformer.cfg:211` |
| `UPA-0c4950c6` | `net.minecraft.world.item.alchemy.PotionBrewing$Mix` | `-` | `META-INF/accesstransformer.cfg:212` |
| `UPA-02208d3b` | `net.minecraft.world.item.alchemy.PotionBrewing$Mix` | `f_43533_` | `META-INF/accesstransformer.cfg:213` |
| `UPA-4dad1239` | `net.minecraft.world.item.context.BlockPlaceContext` | `<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/BlockHitResult;)V` | `META-INF/accesstransformer.cfg:214` |
| `UPA-658dd3f4` | `net.minecraft.world.item.context.UseOnContext` | `<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/BlockHitResult;)V` | `META-INF/accesstransformer.cfg:215` |
| `UPA-1af479b9` | `net.minecraft.world.item.crafting.Ingredient` | `-` | `META-INF/accesstransformer.cfg:216` |
| `UPA-b49c62b8` | `net.minecraft.world.item.crafting.Ingredient` | `<init>(Ljava/util/stream/Stream;)V` | `META-INF/accesstransformer.cfg:217` |
| `UPA-e80c25c9` | `net.minecraft.world.item.crafting.Ingredient` | `m_43938_(Ljava/util/stream/Stream;)Lnet/minecraft/world/item/crafting/Ingredient;` | `META-INF/accesstransformer.cfg:218` |
| `UPA-a5493192` | `net.minecraft.world.item.crafting.Ingredient$ItemValue` | `-` | `META-INF/accesstransformer.cfg:219` |
| `UPA-f88c9d56` | `net.minecraft.client.particle.ParticleEngine` | `m_272137_(Lnet/minecraft/core/particles/ParticleType;Lnet/minecraft/client/particle/ParticleProvider$Sprite;)V` | `META-INF/accesstransformer.cfg:22` |
| `UPA-2bf26337` | `net.minecraft.world.item.crafting.Ingredient$ItemValue` | `<init>(Lnet/minecraft/world/item/ItemStack;)V` | `META-INF/accesstransformer.cfg:220` |
| `UPA-76e9ce69` | `net.minecraft.world.item.crafting.Ingredient$TagValue` | `-` | `META-INF/accesstransformer.cfg:221` |
| `UPA-d127f337` | `net.minecraft.world.item.crafting.Ingredient$TagValue` | `<init>(Lnet/minecraft/tags/TagKey;)V` | `META-INF/accesstransformer.cfg:222` |
| `UPA-e433b423` | `net.minecraft.world.item.crafting.Ingredient$Value` | `-` | `META-INF/accesstransformer.cfg:223` |
| `UPA-4bbb574f` | `net.minecraft.world.level.GameRules` | `m_46189_(Ljava/lang/String;Lnet/minecraft/world/level/GameRules$Category;Lnet/minecraft/world/level/GameRules$Type;)Lnet/minecraft/world/level/GameRules$Key;` | `META-INF/accesstransformer.cfg:224` |
| `UPA-3fee43df` | `net.minecraft.world.level.GameRules$BooleanValue` | `m_46250_(Z)Lnet/minecraft/world/level/GameRules$Type;` | `META-INF/accesstransformer.cfg:225` |
| `UPA-739b76b6` | `net.minecraft.world.level.GameRules$BooleanValue` | `m_46252_(ZLjava/util/function/BiConsumer;)Lnet/minecraft/world/level/GameRules$Type;` | `META-INF/accesstransformer.cfg:226` |
| `UPA-dc964c80` | `net.minecraft.world.level.GameRules$IntegerValue` | `m_46294_(ILjava/util/function/BiConsumer;)Lnet/minecraft/world/level/GameRules$Type;` | `META-INF/accesstransformer.cfg:227` |
| `UPA-521187f8` | `net.minecraft.world.level.GameRules$IntegerValue` | `m_46312_(I)Lnet/minecraft/world/level/GameRules$Type;` | `META-INF/accesstransformer.cfg:228` |
| `UPA-0d46f65a` | `net.minecraft.world.level.Level` | `f_46437_` | `META-INF/accesstransformer.cfg:229` |
| `UPA-6e9af9db` | `net.minecraft.client.particle.ParticleEngine$SpriteParticleRegistration` | `-` | `META-INF/accesstransformer.cfg:23` |
| `UPA-8c87f465` | `net.minecraft.world.level.Level` | `f_46438_` | `META-INF/accesstransformer.cfg:230` |
| `UPA-ec30f423` | `net.minecraft.world.level.Level` | `f_46439_` | `META-INF/accesstransformer.cfg:231` |
| `UPA-945543c3` | `net.minecraft.world.level.Level` | `f_46440_` | `META-INF/accesstransformer.cfg:232` |
| `UPA-82116488` | `net.minecraft.world.level.biome.Biome$ClimateSettings` | `-` | `META-INF/accesstransformer.cfg:233` |
| `UPA-141578c2` | `net.minecraft.world.level.biome.BiomeGenerationSettings$PlainBuilder` | `f_254648_` | `META-INF/accesstransformer.cfg:234` |
| `UPA-523223fa` | `net.minecraft.world.level.biome.BiomeGenerationSettings$PlainBuilder` | `f_254678_` | `META-INF/accesstransformer.cfg:235` |
| `UPA-66d8c87d` | `net.minecraft.world.level.biome.BiomeGenerationSettings$PlainBuilder` | `m_255276_(I)V` | `META-INF/accesstransformer.cfg:236` |
| `UPA-394731d3` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48005_` | `META-INF/accesstransformer.cfg:238` |
| `UPA-9526919f` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48006_` | `META-INF/accesstransformer.cfg:239` |
| `UPA-7188b7b1` | `net.minecraft.client.player.LocalPlayer` | `m_8088_()I` | `META-INF/accesstransformer.cfg:24` |
| `UPA-709ee22b` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48007_` | `META-INF/accesstransformer.cfg:240` |
| `UPA-74a1b480` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48008_` | `META-INF/accesstransformer.cfg:241` |
| `UPA-7840943b` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48009_` | `META-INF/accesstransformer.cfg:242` |
| `UPA-34ca1747` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48010_` | `META-INF/accesstransformer.cfg:243` |
| `UPA-af6ed4df` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48011_` | `META-INF/accesstransformer.cfg:244` |
| `UPA-a74ceb1b` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48012_` | `META-INF/accesstransformer.cfg:245` |
| `UPA-9cec2427` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48013_` | `META-INF/accesstransformer.cfg:246` |
| `UPA-935475a9` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48014_` | `META-INF/accesstransformer.cfg:247` |
| `UPA-b3da17f9` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48015_` | `META-INF/accesstransformer.cfg:248` |
| `UPA-1b823d0a` | `net.minecraft.world.level.biome.BiomeSpecialEffects$Builder` | `f_48016_` | `META-INF/accesstransformer.cfg:249` |
| `UPA-4e40f067` | `net.minecraft.client.renderer.GameRenderer` | `m_109128_(Lnet/minecraft/resources/ResourceLocation;)V` | `META-INF/accesstransformer.cfg:25` |
| `UPA-f47cf840` | `net.minecraft.world.level.biome.MobSpawnSettings$Builder` | `f_48362_` | `META-INF/accesstransformer.cfg:251` |
| `UPA-777cf23a` | `net.minecraft.world.level.biome.MobSpawnSettings$Builder` | `f_48363_` | `META-INF/accesstransformer.cfg:252` |
| `UPA-eabef218` | `net.minecraft.world.level.biome.MobSpawnSettings$Builder` | `f_48364_` | `META-INF/accesstransformer.cfg:253` |
| `UPA-e1de5251` | `net.minecraft.world.level.block.AttachedStemBlock` | `<init>(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:255` |
| `UPA-c3808144` | `net.minecraft.world.level.block.AzaleaBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:256` |
| `UPA-8f41c125` | `net.minecraft.world.level.block.BarrierBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:257` |
| `UPA-8a68872d` | `net.minecraft.world.level.block.BaseCoralFanBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:258` |
| `UPA-f82fd6a1` | `net.minecraft.world.level.block.BaseCoralPlantBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:259` |
| `UPA-e00d84d4` | `net.minecraft.client.renderer.LevelRenderer` | `m_109817_()Z` | `META-INF/accesstransformer.cfg:26` |
| `UPA-7708b6bb` | `net.minecraft.world.level.block.BaseCoralWallFanBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:260` |
| `UPA-3b3210de` | `net.minecraft.world.level.block.BigDripleafBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:261` |
| `UPA-4c041911` | `net.minecraft.world.level.block.BigDripleafStemBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:262` |
| `UPA-d72a1b2d` | `net.minecraft.world.level.block.BlastFurnaceBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:263` |
| `UPA-a4d50b17` | `net.minecraft.world.level.block.ButtonBlock` | `<init>(Lnet/minecraft/world/level/block/state/properties/BlockSetType;ILnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:264` |
| `UPA-a7f561f3` | `net.minecraft.world.level.block.CactusBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:265` |
| `UPA-03eb352b` | `net.minecraft.world.level.block.CakeBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:266` |
| `UPA-31b25f30` | `net.minecraft.world.level.block.CandleCakeBlock` | `<init>(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:267` |
| `UPA-9d7161bb` | `net.minecraft.world.level.block.CartographyTableBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:268` |
| `UPA-e6f5d856` | `net.minecraft.world.level.block.CarvedPumpkinBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:269` |
| `UPA-183e21d3` | `net.minecraft.client.renderer.RenderStateShard` | `f_110131_` | `META-INF/accesstransformer.cfg:27` |
| `UPA-12aa068a` | `net.minecraft.world.level.block.ChestBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;Ljava/util/function/Supplier;)V` | `META-INF/accesstransformer.cfg:270` |
| `UPA-c197309a` | `net.minecraft.world.level.block.ChorusFlowerBlock` | `<init>(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:271` |
| `UPA-4ee2c592` | `net.minecraft.world.level.block.ChorusPlantBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:272` |
| `UPA-18f9ee0c` | `net.minecraft.world.level.block.CoralFanBlock` | `<init>(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:273` |
| `UPA-721a3807` | `net.minecraft.world.level.block.CoralPlantBlock` | `<init>(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:274` |
| `UPA-53d549ae` | `net.minecraft.world.level.block.CoralWallFanBlock` | `<init>(Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:275` |
| `UPA-f131a933` | `net.minecraft.world.level.block.CraftingTableBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:276` |
| `UPA-dcb4bb10` | `net.minecraft.world.level.block.CropBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:277` |
| `UPA-ffaaafa8` | `net.minecraft.world.level.block.DeadBushBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:278` |
| `UPA-06d3fce1` | `net.minecraft.world.level.block.DecoratedPotBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:279` |
| `UPA-6c19778b` | `net.minecraft.client.renderer.RenderStateShard$BooleanStateShard` | `-` | `META-INF/accesstransformer.cfg:28` |
| `UPA-1f35c6d2` | `net.minecraft.world.level.block.DirtPathBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:280` |
| `UPA-6c034017` | `net.minecraft.world.level.block.DispenserBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:281` |
| `UPA-cf98cfc4` | `net.minecraft.world.level.block.DoorBlock` | `<init>(Lnet/minecraft/world/level/block/state/properties/BlockSetType;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:282` |
| `UPA-574112cc` | `net.minecraft.world.level.block.EnchantingTableBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:283` |
| `UPA-65679064` | `net.minecraft.world.level.block.EndGatewayBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:284` |
| `UPA-f81c7c17` | `net.minecraft.world.level.block.EndPortalBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:285` |
| `UPA-3b238d45` | `net.minecraft.world.level.block.EndRodBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:286` |
| `UPA-cfc69ed9` | `net.minecraft.world.level.block.EnderChestBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:287` |
| `UPA-f2ea3104` | `net.minecraft.world.level.block.EquipableCarvedPumpkinBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:288` |
| `UPA-fcb9cbe3` | `net.minecraft.world.level.block.FarmBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:289` |
| `UPA-78ecbfed` | `net.minecraft.client.renderer.RenderStateShard$CullStateShard` | `-` | `META-INF/accesstransformer.cfg:29` |
| `UPA-f2e2909e` | `net.minecraft.world.level.block.FletchingTableBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:290` |
| `UPA-385d6763` | `net.minecraft.world.level.block.FungusBlock` | `<init>(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:291` |
| `UPA-ab5783e2` | `net.minecraft.world.level.block.FurnaceBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:292` |
| `UPA-fd41f0d0` | `net.minecraft.world.level.block.GrindstoneBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:293` |
| `UPA-0aac1de8` | `net.minecraft.world.level.block.HalfTransparentBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:294` |
| `UPA-00176b77` | `net.minecraft.world.level.block.HangingRootsBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:295` |
| `UPA-4e1c05d2` | `net.minecraft.world.level.block.IronBarsBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:296` |
| `UPA-7825adaa` | `net.minecraft.world.level.block.JigsawBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:297` |
| `UPA-3944c8d6` | `net.minecraft.world.level.block.JukeboxBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:298` |
| `UPA-559da178` | `net.minecraft.world.level.block.KelpBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:299` |
| `UPA-5f3dbd21` | `net.minecraft.client.Minecraft` | `f_90987_` | `META-INF/accesstransformer.cfg:3` |
| `UPA-470f15de` | `net.minecraft.client.renderer.RenderStateShard$DepthTestStateShard` | `-` | `META-INF/accesstransformer.cfg:30` |
| `UPA-9f9fa093` | `net.minecraft.world.level.block.KelpPlantBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:300` |
| `UPA-126a3889` | `net.minecraft.world.level.block.LadderBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:301` |
| `UPA-935341bd` | `net.minecraft.world.level.block.LecternBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:302` |
| `UPA-a34cd52f` | `net.minecraft.world.level.block.LeverBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:303` |
| `UPA-0cb715dc` | `net.minecraft.world.level.block.LiquidBlock` | `<init>(Lnet/minecraft/world/level/material/FlowingFluid;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:304` |
| `UPA-d1737fbc` | `net.minecraft.world.level.block.LoomBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:305` |
| `UPA-84c07827` | `net.minecraft.world.level.block.MangroveRootsBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:306` |
| `UPA-1b812a56` | `net.minecraft.world.level.block.NetherWartBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:307` |
| `UPA-862d2718` | `net.minecraft.world.level.block.NyliumBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:308` |
| `UPA-d4dba02d` | `net.minecraft.world.level.block.PinkPetalsBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:309` |
| `UPA-30ff87cf` | `net.minecraft.client.renderer.RenderStateShard$EmptyTextureStateShard` | `-` | `META-INF/accesstransformer.cfg:31` |
| `UPA-7f898ebf` | `net.minecraft.world.level.block.PlayerHeadBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:310` |
| `UPA-1ce6d0a0` | `net.minecraft.world.level.block.PlayerWallHeadBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:311` |
| `UPA-3a47a01e` | `net.minecraft.world.level.block.PoweredRailBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:312` |
| `UPA-bd6c64f7` | `net.minecraft.world.level.block.PressurePlateBlock` | `<init>(Lnet/minecraft/world/level/block/state/properties/BlockSetType;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:313` |
| `UPA-deda1096` | `net.minecraft.world.level.block.PumpkinBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:314` |
| `UPA-8dce374d` | `net.minecraft.world.level.block.RailBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:315` |
| `UPA-f29248ce` | `net.minecraft.world.level.block.RedstoneTorchBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:316` |
| `UPA-fdd863d1` | `net.minecraft.world.level.block.RedstoneWallTorchBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:317` |
| `UPA-781c7423` | `net.minecraft.world.level.block.RepeaterBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:318` |
| `UPA-f17161b0` | `net.minecraft.world.level.block.RootsBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:319` |
| `UPA-c680f658` | `net.minecraft.client.renderer.RenderStateShard$LayeringStateShard` | `-` | `META-INF/accesstransformer.cfg:32` |
| `UPA-391cb66d` | `net.minecraft.world.level.block.SaplingBlock` | `<init>(Lnet/minecraft/world/level/block/grower/TreeGrower;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:320` |
| `UPA-e88283ff` | `net.minecraft.world.level.block.ScaffoldingBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:321` |
| `UPA-8bb2f7c0` | `net.minecraft.world.level.block.SeaPickleBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:322` |
| `UPA-02399f92` | `net.minecraft.world.level.block.SeagrassBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:323` |
| `UPA-5dc26dbb` | `net.minecraft.world.level.block.SkullBlock` | `<init>(Lnet/minecraft/world/level/block/SkullBlock$Type;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:324` |
| `UPA-fab0897f` | `net.minecraft.world.level.block.SmithingTableBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:325` |
| `UPA-295b8ff1` | `net.minecraft.world.level.block.SmokerBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:326` |
| `UPA-9be877ec` | `net.minecraft.world.level.block.SnowLayerBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:327` |
| `UPA-396fdf4d` | `net.minecraft.world.level.block.SnowyDirtBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:328` |
| `UPA-972fe87d` | `net.minecraft.world.level.block.SpawnerBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:329` |
| `UPA-344ea5c8` | `net.minecraft.client.renderer.RenderStateShard$LightmapStateShard` | `-` | `META-INF/accesstransformer.cfg:33` |
| `UPA-96fedcac` | `net.minecraft.world.level.block.SpongeBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:330` |
| `UPA-8232a64e` | `net.minecraft.world.level.block.StairBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:331` |
| `UPA-3a7902d4` | `net.minecraft.world.level.block.StemBlock` | `<init>(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:332` |
| `UPA-cc5ce8c0` | `net.minecraft.world.level.block.StructureBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:333` |
| `UPA-58bcf530` | `net.minecraft.world.level.block.StructureVoidBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:334` |
| `UPA-da14a1e5` | `net.minecraft.world.level.block.SugarCaneBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:335` |
| `UPA-ed75f27e` | `net.minecraft.world.level.block.TallGrassBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:336` |
| `UPA-ca466c06` | `net.minecraft.world.level.block.TorchBlock` | `<init>(Lnet/minecraft/core/particles/SimpleParticleType;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:337` |
| `UPA-32cfa83c` | `net.minecraft.world.level.block.TransparentBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:338` |
| `UPA-ce1a9a66` | `net.minecraft.world.level.block.TrapDoorBlock` | `<init>(Lnet/minecraft/world/level/block/state/properties/BlockSetType;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:339` |
| `UPA-f2a64e4b` | `net.minecraft.client.renderer.RenderStateShard$MultiTextureStateShard` | `-` | `META-INF/accesstransformer.cfg:34` |
| `UPA-654a4820` | `net.minecraft.world.level.block.WallSkullBlock` | `<init>(Lnet/minecraft/world/level/block/SkullBlock$Type;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:340` |
| `UPA-ff0ba7a3` | `net.minecraft.world.level.block.WallTorchBlock` | `<init>(Lnet/minecraft/core/particles/SimpleParticleType;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:341` |
| `UPA-59346f76` | `net.minecraft.world.level.block.WaterlilyBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:342` |
| `UPA-8254f4c9` | `net.minecraft.world.level.block.WaterloggedTransparentBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:343` |
| `UPA-0038fe6b` | `net.minecraft.world.level.block.WeatheringCopperDoorBlock` | `<init>(Lnet/minecraft/world/level/block/state/properties/BlockSetType;Lnet/minecraft/world/level/block/WeatheringCopper$WeatherState;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:344` |
| `UPA-727e317c` | `net.minecraft.world.level.block.WeatheringCopperGrateBlock` | `<init>(Lnet/minecraft/world/level/block/WeatheringCopper$WeatherState;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:345` |
| `UPA-870d6842` | `net.minecraft.world.level.block.WeatheringCopperTrapDoorBlock` | `<init>(Lnet/minecraft/world/level/block/state/properties/BlockSetType;Lnet/minecraft/world/level/block/WeatheringCopper$WeatherState;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:346` |
| `UPA-99628f53` | `net.minecraft.world.level.block.WeightedPressurePlateBlock` | `<init>(ILnet/minecraft/world/level/block/state/properties/BlockSetType;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:347` |
| `UPA-d6a69f80` | `net.minecraft.world.level.block.WetSpongeBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:348` |
| `UPA-a99a2f5b` | `net.minecraft.world.level.block.WitherSkullBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:349` |
| `UPA-90fce4d3` | `net.minecraft.client.renderer.RenderStateShard$OffsetTexturingStateShard` | `-` | `META-INF/accesstransformer.cfg:35` |
| `UPA-7901f456` | `net.minecraft.world.level.block.WitherWallSkullBlock` | `<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:350` |
| `UPA-0dc512b2` | `net.minecraft.world.level.block.WoolCarpetBlock` | `<init>(Lnet/minecraft/world/item/DyeColor;Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V` | `META-INF/accesstransformer.cfg:351` |
| `UPA-33e9dbfb` | `net.minecraft.world.level.block.Block` | `m_49805_(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;I)V` | `META-INF/accesstransformer.cfg:353` |
| `UPA-f1dce82c` | `net.minecraft.world.level.block.FireBlock` | `m_221164_(Lnet/minecraft/world/level/block/state/BlockState;)I` | `META-INF/accesstransformer.cfg:354` |
| `UPA-714b7b07` | `net.minecraft.world.level.block.FireBlock` | `m_221166_(Lnet/minecraft/world/level/block/state/BlockState;)I` | `META-INF/accesstransformer.cfg:355` |
| `UPA-876f96f8` | `net.minecraft.world.level.block.entity.BlockEntityType$BlockEntitySupplier` | `-` | `META-INF/accesstransformer.cfg:356` |
| `UPA-57889a00` | `net.minecraft.world.level.block.entity.HopperBlockEntity` | `m_59395_(I)V` | `META-INF/accesstransformer.cfg:357` |
| `UPA-486978ea` | `net.minecraft.world.level.block.entity.HopperBlockEntity` | `m_59409_()Z` | `META-INF/accesstransformer.cfg:358` |
| `UPA-35c56a40` | `net.minecraft.world.level.block.state.properties.BlockSetType` | `m_272115_(Lnet/minecraft/world/level/block/state/properties/BlockSetType;)Lnet/minecraft/world/level/block/state/properties/BlockSetType;` | `META-INF/accesstransformer.cfg:359` |
| `UPA-db22f7b1` | `net.minecraft.client.renderer.RenderStateShard$OutputStateShard` | `-` | `META-INF/accesstransformer.cfg:36` |
| `UPA-7d70d37f` | `net.minecraft.world.level.block.state.properties.WoodType` | `m_61844_(Lnet/minecraft/world/level/block/state/properties/WoodType;)Lnet/minecraft/world/level/block/state/properties/WoodType;` | `META-INF/accesstransformer.cfg:360` |
| `UPA-fdaf357a` | `net.minecraft.world.level.chunk.status.ChunkStatus` | `<init>(Lnet/minecraft/world/level/chunk/status/ChunkStatus;IZLjava/util/EnumSet;Lnet/minecraft/world/level/chunk/status/ChunkType;Lnet/minecraft/world/level/chunk/status/ChunkStatus$GenerationTask;Lnet/minecraft/world/level/chunk/status/ChunkStatus$LoadingTask;)V` | `META-INF/accesstransformer.cfg:361` |
| `UPA-1bcaa3c3` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_157994_` | `META-INF/accesstransformer.cfg:362` |
| `UPA-b2a88d3a` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_157996_` | `META-INF/accesstransformer.cfg:363` |
| `UPA-2a91a38f` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_157998_` | `META-INF/accesstransformer.cfg:364` |
| `UPA-73e499f7` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_157999_` | `META-INF/accesstransformer.cfg:365` |
| `UPA-12f95782` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_158000_` | `META-INF/accesstransformer.cfg:366` |
| `UPA-eb7bcb49` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_158002_` | `META-INF/accesstransformer.cfg:367` |
| `UPA-d15e9021` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_158003_` | `META-INF/accesstransformer.cfg:368` |
| `UPA-3d40b097` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_158004_` | `META-INF/accesstransformer.cfg:369` |
| `UPA-ad4e615b` | `net.minecraft.client.renderer.RenderStateShard$OverlayStateShard` | `-` | `META-INF/accesstransformer.cfg:37` |
| `UPA-8f7794be` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_158005_` | `META-INF/accesstransformer.cfg:370` |
| `UPA-840a1ff8` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `f_158006_` | `META-INF/accesstransformer.cfg:371` |
| `UPA-370d5c45` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `m_158024_(II)D` | `META-INF/accesstransformer.cfg:372` |
| `UPA-dbe4071c` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `m_158027_(III)I` | `META-INF/accesstransformer.cfg:373` |
| `UPA-e6ab3a10` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `m_158039_(I)I` | `META-INF/accesstransformer.cfg:374` |
| `UPA-dd96b2d4` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `m_158045_(I)I` | `META-INF/accesstransformer.cfg:375` |
| `UPA-471c2e49` | `net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer` | `m_158047_(I)I` | `META-INF/accesstransformer.cfg:376` |
| `UPA-5f270980` | `net.minecraft.world.level.levelgen.Beardifier` | `f_158065_` | `META-INF/accesstransformer.cfg:377` |
| `UPA-87dcd2e8` | `net.minecraft.world.level.levelgen.Beardifier` | `f_158066_` | `META-INF/accesstransformer.cfg:378` |
| `UPA-be7fc538` | `net.minecraft.world.level.levelgen.Beardifier` | `m_223925_(IIII)D` | `META-INF/accesstransformer.cfg:379` |
| `UPA-7102f386` | `net.minecraft.client.renderer.RenderStateShard$ShaderStateShard` | `-` | `META-INF/accesstransformer.cfg:38` |
| `UPA-e7f6871c` | `net.minecraft.world.level.levelgen.DebugLevelSource` | `f_64114_` | `META-INF/accesstransformer.cfg:380` |
| `UPA-0ef6ab5c` | `net.minecraft.world.level.levelgen.DebugLevelSource` | `f_64115_` | `META-INF/accesstransformer.cfg:381` |
| `UPA-229ec76e` | `net.minecraft.world.level.levelgen.DebugLevelSource` | `f_64116_` | `META-INF/accesstransformer.cfg:382` |
| `UPA-546ad0f6` | `net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator` | `-` | `META-INF/accesstransformer.cfg:383` |
| `UPA-48c8c49e` | `net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator` | `m_224239_(Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/world/level/levelgen/RandomState;IILorg/apache/commons/lang3/mutable/MutableObject;Ljava/util/function/Predicate;)Ljava/util/OptionalInt;` | `META-INF/accesstransformer.cfg:384` |
| `UPA-c71ce828` | `net.minecraft.world.level.levelgen.NoiseGeneratorSettings` | `m_255038_(Lnet/minecraft/data/worldgen/BootstrapContext;)Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;` | `META-INF/accesstransformer.cfg:386` |
| `UPA-d83f5986` | `net.minecraft.world.level.levelgen.NoiseGeneratorSettings` | `m_255186_(Lnet/minecraft/data/worldgen/BootstrapContext;)Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;` | `META-INF/accesstransformer.cfg:387` |
| `UPA-ad15aa5b` | `net.minecraft.world.level.levelgen.NoiseGeneratorSettings` | `m_255226_(Lnet/minecraft/data/worldgen/BootstrapContext;ZZ)Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;` | `META-INF/accesstransformer.cfg:388` |
| `UPA-34fccbd0` | `net.minecraft.world.level.levelgen.NoiseGeneratorSettings` | `m_255230_(Lnet/minecraft/data/worldgen/BootstrapContext;)Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;` | `META-INF/accesstransformer.cfg:389` |
| `UPA-2cdd9991` | `net.minecraft.client.renderer.RenderStateShard$TextureStateShard` | `-` | `META-INF/accesstransformer.cfg:39` |
| `UPA-4b286b8a` | `net.minecraft.world.level.levelgen.NoiseGeneratorSettings` | `m_255410_(Lnet/minecraft/data/worldgen/BootstrapContext;)Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;` | `META-INF/accesstransformer.cfg:390` |
| `UPA-c9bf26fd` | `net.minecraft.world.level.levelgen.NoiseGeneratorSettings` | `m_64474_(Lcom/mojang/serialization/codecs/RecordCodecBuilder$Instance;)Lcom/mojang/datafixers/kinds/App;` | `META-INF/accesstransformer.cfg:391` |
| `UPA-ff27cb46` | `net.minecraft.world.level.levelgen.feature.featuresize.FeatureSizeType` | `<init>(Lcom/mojang/serialization/MapCodec;)V` | `META-INF/accesstransformer.cfg:393` |
| `UPA-e04a519e` | `net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType` | `<init>(Lcom/mojang/serialization/MapCodec;)V` | `META-INF/accesstransformer.cfg:394` |
| `UPA-7754fd09` | `net.minecraft.world.level.levelgen.feature.rootplacers.RootPlacerType` | `<init>(Lcom/mojang/serialization/MapCodec;)V` | `META-INF/accesstransformer.cfg:395` |
| `UPA-21d38903` | `net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProviderType` | `<init>(Lcom/mojang/serialization/MapCodec;)V` | `META-INF/accesstransformer.cfg:396` |
| `UPA-59a00bc8` | `net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType` | `<init>(Lcom/mojang/serialization/MapCodec;)V` | `META-INF/accesstransformer.cfg:397` |
| `UPA-00904f15` | `net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType` | `<init>(Lcom/mojang/serialization/MapCodec;)V` | `META-INF/accesstransformer.cfg:398` |
| `UPA-977ea4b3` | `net.minecraft.world.level.portal.PortalForcer` | `f_77648_` | `META-INF/accesstransformer.cfg:399` |
| `UPA-063a2242` | `net.minecraft.client.Minecraft` | `m_91271_()V` | `META-INF/accesstransformer.cfg:4` |
| `UPA-2cae4af7` | `net.minecraft.client.renderer.RenderStateShard$TextureStateShard` | `f_110329_` | `META-INF/accesstransformer.cfg:40` |
| `UPA-40f2a215` | `net.minecraft.world.level.storage.LevelResource` | `<init>(Ljava/lang/String;)V` | `META-INF/accesstransformer.cfg:400` |
| `UPA-a4475aa4` | `net.minecraft.world.level.storage.loot.LootPool` | `f_79028_` | `META-INF/accesstransformer.cfg:401` |
| `UPA-64a8cd52` | `net.minecraft.world.level.storage.loot.LootPool` | `f_79029_` | `META-INF/accesstransformer.cfg:402` |
| `UPA-4f0ca32b` | `net.minecraft.client.renderer.entity.layers.ElytraLayer` | `f_116934_` | `META-INF/accesstransformer.cfg:403` |
| `UPA-27ccd86b` | `net.minecraft.client.renderer.RenderStateShard$TextureStateShard` | `f_110330_` | `META-INF/accesstransformer.cfg:41` |
| `UPA-34ba8f63` | `net.minecraft.client.renderer.RenderStateShard$TexturingStateShard` | `-` | `META-INF/accesstransformer.cfg:42` |
| `UPA-5d17504d` | `net.minecraft.client.renderer.RenderStateShard$TransparencyStateShard` | `-` | `META-INF/accesstransformer.cfg:43` |
| `UPA-a5a003ff` | `net.minecraft.client.renderer.RenderStateShard$WriteMaskStateShard` | `-` | `META-INF/accesstransformer.cfg:44` |
| `UPA-3ae4a379` | `net.minecraft.client.renderer.RenderType` | `m_173215_(Ljava/lang/String;Lcom/mojang/blaze3d/vertex/VertexFormat;Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;IZZLnet/minecraft/client/renderer/RenderType$CompositeState;)Lnet/minecraft/client/renderer/RenderType$CompositeRenderType;` | `META-INF/accesstransformer.cfg:45` |
| `UPA-fbe9d6a8` | `net.minecraft.client.renderer.RenderType$CompositeState` | `-` | `META-INF/accesstransformer.cfg:46` |
| `UPA-f49a3ef6` | `net.minecraft.client.renderer.block.model.BlockElement` | `m_111320_(Lnet/minecraft/core/Direction;)[F` | `META-INF/accesstransformer.cfg:47` |
| `UPA-f1709f98` | `net.minecraft.client.renderer.block.model.BlockElement$Deserializer` | `-` | `META-INF/accesstransformer.cfg:48` |
| `UPA-13c9acb0` | `net.minecraft.client.renderer.block.model.BlockElement$Deserializer` | `<init>()V` | `META-INF/accesstransformer.cfg:49` |
| `UPA-28be2da9` | `net.minecraft.client.Options` | `f_92059_` | `META-INF/accesstransformer.cfg:5` |
| `UPA-5cd5a7ca` | `net.minecraft.client.renderer.block.model.BlockElementFace$Deserializer` | `-` | `META-INF/accesstransformer.cfg:50` |
| `UPA-1212a7ed` | `net.minecraft.client.renderer.block.model.BlockElementFace$Deserializer` | `<init>()V` | `META-INF/accesstransformer.cfg:51` |
| `UPA-81ea551b` | `net.minecraft.client.renderer.block.model.BlockFaceUV$Deserializer` | `-` | `META-INF/accesstransformer.cfg:52` |
| `UPA-94774398` | `net.minecraft.client.renderer.block.model.BlockFaceUV$Deserializer` | `<init>()V` | `META-INF/accesstransformer.cfg:53` |
| `UPA-75afa4b1` | `net.minecraft.client.renderer.block.model.BlockModel` | `f_111417_` | `META-INF/accesstransformer.cfg:54` |
| `UPA-58fe3c84` | `net.minecraft.client.renderer.block.model.BlockModel` | `f_111418_` | `META-INF/accesstransformer.cfg:55` |
| `UPA-15827937` | `net.minecraft.client.renderer.block.model.BlockModel` | `f_111424_` | `META-INF/accesstransformer.cfg:56` |
| `UPA-0b7dd485` | `net.minecraft.client.renderer.block.model.BlockModel` | `m_111437_(Lnet/minecraft/client/renderer/block/model/BlockElement;Lnet/minecraft/client/renderer/block/model/BlockElementFace;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;Lnet/minecraft/core/Direction;Lnet/minecraft/client/resources/model/ModelState;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/block/model/BakedQuad;` | `META-INF/accesstransformer.cfg:57` |
| `UPA-134c6072` | `net.minecraft.client.renderer.block.model.ItemModelGenerator` | `m_111638_(ILjava/lang/String;Lnet/minecraft/client/renderer/texture/SpriteContents;)Ljava/util/List;` | `META-INF/accesstransformer.cfg:58` |
| `UPA-a1caca11` | `net.minecraft.client.renderer.block.model.ItemOverride$Deserializer` | `-` | `META-INF/accesstransformer.cfg:59` |
| `UPA-b1a7db7f` | `net.minecraft.client.Options$FieldAccess` | `-` | `META-INF/accesstransformer.cfg:6` |
| `UPA-f7130ba7` | `net.minecraft.client.renderer.block.model.ItemOverride$Deserializer` | `<init>()V` | `META-INF/accesstransformer.cfg:60` |
| `UPA-2b3a5b86` | `net.minecraft.client.renderer.block.model.ItemOverrides` | `<init>()V` | `META-INF/accesstransformer.cfg:61` |
| `UPA-d351d0e9` | `net.minecraft.client.renderer.block.model.ItemOverrides$BakedOverride` | `-` | `META-INF/accesstransformer.cfg:62` |
| `UPA-30cd2648` | `net.minecraft.client.renderer.block.model.ItemTransform$Deserializer` | `-` | `META-INF/accesstransformer.cfg:63` |
| `UPA-48b7bdd2` | `net.minecraft.client.renderer.block.model.ItemTransform$Deserializer` | `<init>()V` | `META-INF/accesstransformer.cfg:64` |
| `UPA-3b5b6e77` | `net.minecraft.client.renderer.block.model.ItemTransform$Deserializer` | `f_111769_` | `META-INF/accesstransformer.cfg:65` |
| `UPA-38a700c5` | `net.minecraft.client.renderer.block.model.ItemTransform$Deserializer` | `f_111770_` | `META-INF/accesstransformer.cfg:66` |
| `UPA-90b252c9` | `net.minecraft.client.renderer.block.model.ItemTransform$Deserializer` | `f_111771_` | `META-INF/accesstransformer.cfg:67` |
| `UPA-8ac9709e` | `net.minecraft.client.renderer.block.model.ItemTransforms$Deserializer` | `-` | `META-INF/accesstransformer.cfg:68` |
| `UPA-6bea3d07` | `net.minecraft.client.renderer.block.model.ItemTransforms$Deserializer` | `<init>()V` | `META-INF/accesstransformer.cfg:69` |
| `UPA-abeab6af` | `net.minecraft.client.gui.components.AbstractButton` | `f_290895_` | `META-INF/accesstransformer.cfg:7` |
| `UPA-89e0830b` | `net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher` | `f_112253_` | `META-INF/accesstransformer.cfg:70` |
| `UPA-3d7dc517` | `net.minecraft.client.renderer.blockentity.BlockEntityRenderers` | `m_173590_(Lnet/minecraft/world/level/block/entity/BlockEntityType;Lnet/minecraft/client/renderer/blockentity/BlockEntityRendererProvider;)V` | `META-INF/accesstransformer.cfg:71` |
| `UPA-ad4d1586` | `net.minecraft.client.renderer.blockentity.PistonHeadRenderer` | `f_112441_` | `META-INF/accesstransformer.cfg:72` |
| `UPA-249a7ab7` | `net.minecraft.client.renderer.blockentity.SkullBlockRenderer` | `f_112519_` | `META-INF/accesstransformer.cfg:73` |
| `UPA-3dd22f2a` | `net.minecraft.client.renderer.entity.EntityRenderDispatcher` | `f_114362_` | `META-INF/accesstransformer.cfg:74` |
| `UPA-41bed921` | `net.minecraft.client.renderer.entity.EntityRenderers` | `m_174036_(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/client/renderer/entity/EntityRendererProvider;)V` | `META-INF/accesstransformer.cfg:75` |
| `UPA-46f4bec1` | `net.minecraft.client.renderer.entity.ItemRenderer` | `m_115162_(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Ljava/util/List;Lnet/minecraft/world/item/ItemStack;II)V` | `META-INF/accesstransformer.cfg:76` |
| `UPA-8fa9ae81` | `net.minecraft.client.renderer.entity.ItemRenderer` | `m_115189_(Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/item/ItemStack;IILcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V` | `META-INF/accesstransformer.cfg:77` |
| `UPA-76a2e0ed` | `net.minecraft.client.renderer.entity.LivingEntityRenderer` | `m_115326_(Lnet/minecraft/client/renderer/entity/layers/RenderLayer;)Z` | `META-INF/accesstransformer.cfg:78` |
| `UPA-893db9f7` | `net.minecraft.client.renderer.texture.SpriteContents` | `f_243731_` | `META-INF/accesstransformer.cfg:79` |
| `UPA-38b75626` | `net.minecraft.client.gui.components.AbstractSelectionList$Entry` | `f_93521_` | `META-INF/accesstransformer.cfg:8` |
| `UPA-e4b52d1e` | `net.minecraft.client.renderer.texture.SpriteContents` | `f_244575_` | `META-INF/accesstransformer.cfg:80` |
| `UPA-93734c2b` | `net.minecraft.client.renderer.texture.SpriteContents` | `m_245088_()I` | `META-INF/accesstransformer.cfg:81` |
| `UPA-a7f1e219` | `net.minecraft.client.resources.ClientPackSource` | `m_246691_(Ljava/nio/file/Path;)Lnet/minecraft/server/packs/VanillaPackResources;` | `META-INF/accesstransformer.cfg:82` |
| `UPA-9a1cbe5c` | `net.minecraft.client.resources.TextureAtlasHolder` | `f_118884_` | `META-INF/accesstransformer.cfg:83` |
| `UPA-9fc2d046` | `net.minecraft.client.resources.model.ModelBakery` | `m_119364_(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/block/model/BlockModel;` | `META-INF/accesstransformer.cfg:84` |
| `UPA-f2da10be` | `net.minecraft.client.resources.model.SimpleBakedModel$Builder` | `<init>(ZZZLnet/minecraft/client/renderer/block/model/ItemTransforms;Lnet/minecraft/client/renderer/block/model/ItemOverrides;)V` | `META-INF/accesstransformer.cfg:85` |
| `UPA-c251f226` | `net.minecraft.client.sounds.SoundEngine` | `f_120217_` | `META-INF/accesstransformer.cfg:86` |
| `UPA-038781a8` | `net.minecraft.commands.CommandSourceStack` | `f_81288_` | `META-INF/accesstransformer.cfg:87` |
| `UPA-aa0a2b64` | `net.minecraft.commands.arguments.selector.EntitySelectorParser` | `m_121229_()V` | `META-INF/accesstransformer.cfg:88` |
| `UPA-f613c4ad` | `net.minecraft.commands.arguments.selector.EntitySelectorParser` | `m_121317_()V` | `META-INF/accesstransformer.cfg:89` |
| `UPA-17c67b23` | `net.minecraft.client.gui.components.AbstractSliderButton` | `m_293290_()Lnet/minecraft/resources/ResourceLocation;` | `META-INF/accesstransformer.cfg:9` |
| `UPA-17665616` | `net.minecraft.commands.arguments.selector.options.EntitySelectorOptions` | `m_121453_(Ljava/lang/String;Lnet/minecraft/commands/arguments/selector/options/EntitySelectorOptions$Modifier;Ljava/util/function/Predicate;Lnet/minecraft/network/chat/Component;)V` | `META-INF/accesstransformer.cfg:90` |
| `UPA-a527aab0` | `net.minecraft.core.Holder$Reference` | `m_205769_(Ljava/util/Collection;)V` | `META-INF/accesstransformer.cfg:91` |
| `UPA-35df49e5` | `net.minecraft.core.Holder$Reference` | `m_246870_(Lnet/minecraft/resources/ResourceKey;)V` | `META-INF/accesstransformer.cfg:92` |
| `UPA-f223ec5b` | `net.minecraft.core.Holder$Reference` | `m_247654_(Ljava/lang/Object;)V` | `META-INF/accesstransformer.cfg:93` |
| `UPA-0faa0b28` | `net.minecraft.core.Holder$Reference$Type` | `-` | `META-INF/accesstransformer.cfg:94` |
| `UPA-ac1a8211` | `net.minecraft.core.HolderSet$Named` | `<init>(Lnet/minecraft/core/HolderOwner;Lnet/minecraft/tags/TagKey;)V` | `META-INF/accesstransformer.cfg:95` |
| `UPA-91d04d5a` | `net.minecraft.core.HolderSet$Named` | `m_205835_(Ljava/util/List;)V` | `META-INF/accesstransformer.cfg:96` |
| `UPA-679339de` | `net.minecraft.core.IdMapper` | `f_122653_` | `META-INF/accesstransformer.cfg:97` |
| `UPA-d701725f` | `net.minecraft.core.IdMapper` | `f_122654_` | `META-INF/accesstransformer.cfg:98` |
| `UPA-c9d38cc9` | `net.minecraft.core.IdMapper` | `f_122655_` | `META-INF/accesstransformer.cfg:99` |

## 新增成员的条目（`member`）

按目标类分组。语料里观测到引用的，`被谁需要` 一栏写清引用件数。

| id | 目标类 | 成员 | 类型 | 被谁需要 | 依据 |
| --- | --- | --- | --- | --- | --- |
| `UP-78f6d0ac` | `com.mojang.blaze3d.pipeline.RenderTarget` | `stencilEnabled` | member | - | `com/mojang/blaze3d/pipeline/RenderTarget.java:35` |
| `UP-71c43ff5` | `com.mojang.blaze3d.pipeline.RenderTarget` | `enableStencil()` | member | - | `com/mojang/blaze3d/pipeline/RenderTarget.java:42` |
| `UP-8877084c` | `com.mojang.blaze3d.pipeline.RenderTarget` | `isStencilEnabled()` | member | - | `com/mojang/blaze3d/pipeline/RenderTarget.java:52` |
| `UP-5131dd53` | `com.mojang.blaze3d.platform.GlStateManager` | `lastBrightnessX` | member | - | `com/mojang/blaze3d/platform/GlStateManager.java:8` |
| `UP-a3fdcb96` | `com.mojang.blaze3d.platform.GlStateManager` | `lastBrightnessY` | member | - | `com/mojang/blaze3d/platform/GlStateManager.java:9` |
| `UP-6e4f71d4` | `com.mojang.blaze3d.vertex.BufferBuilder` | `putBulkData(ByteBuffer buffer)` | member | - | `com/mojang/blaze3d/vertex/BufferBuilder.java:7` |
| `UP-4a6588b2` | `com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator` | `direction` | member | - | `com/mojang/blaze3d/vertex/SheetedDecalTextureGenerator.java:8` |
| `UP-639a0058` | `com.mojang.blaze3d.vertex.VertexConsumer` | `l` | member | - | `com/mojang/blaze3d/vertex/VertexConsumer.java:17` |
| `UP-6807f5ee` | `com.mojang.math.Transformation` | `normalTransform` | member | - | `com/mojang/math/Transformation.java:18` |
| `UP-486c967c` | `com.mojang.math.Transformation` | `getNormalMatrix()` | member | - | `com/mojang/math/Transformation.java:19` |
| `UP-4c8c995c` | `com.mojang.math.Transformation` | `checkNormalTransform()` | member | - | `com/mojang/math/Transformation.java:24` |
| `UP-b247dc52` | `com.mojang.realmsclient.gui.screens.RealmsGenericErrorScreen` | `keyPressed(int key,int scanCode,int modifiers)` | member | - | `com/mojang/realmsclient/gui/screens/RealmsGenericErrorScreen.java:7` |
| `UP-1778691a` | `net.minecraft.CrashReportCategory` | `applyStackTrace(Throwable t)` | member | - | `net/minecraft/CrashReportCategory.java:33` |
| `UP-c21a4a33` | `net.minecraft.CrashReportCategory` | `len` | member | - | `net/minecraft/CrashReportCategory.java:9` |
| `UP-c989a0d7` | `net.minecraft.advancements.Advancement` | `save(Consumer<AdvancementHolder> p_138390_,ResourceLocation id)` | member | - | `net/minecraft/advancements/Advancement.java:11` |
| `UP-464c0247` | `net.minecraft.advancements.Advancement` | `advancementholder` | member | - | `net/minecraft/advancements/Advancement.java:12` |
| `UP-e803502c` | `net.minecraft.client.Camera` | `getBlockAtCamera()` | member | - | `net/minecraft/client/Camera.java:12` |
| `UP-96ea5e4a` | `net.minecraft.client.Camera` | `setAnglesInternal(float yaw,float pitch)` | member | - | `net/minecraft/client/Camera.java:7` |
| `UP-e81aa1f2` | `net.minecraft.client.KeyMapping` | `keyModifierDefault` | member | - | `net/minecraft/client/KeyMapping.java:101` |
| `UP-af4beebe` | `net.minecraft.client.KeyMapping` | `keyModifier` | member | - | `net/minecraft/client/KeyMapping.java:102` |
| `UP-e3283068` | `net.minecraft.client.KeyMapping` | `keyConflictContext` | member | - | `net/minecraft/client/KeyMapping.java:103` |
| `UP-6493cb33` | `net.minecraft.client.KeyMapping` | `KeyMapping(String description,net.minecraftforge.client.settings.IKeyConflictContext keyConflictContext,final InputConstants.Type inputType,final int keyCode,String category)` | member | - | `net/minecraft/client/KeyMapping.java:108` |
| `UP-2ee2af5b` | `net.minecraft.client.KeyMapping` | `MAP` | member | - | `net/minecraft/client/KeyMapping.java:11` |
| `UP-8515e549` | `net.minecraft.client.KeyMapping` | `KeyMapping(String description,net.minecraftforge.client.settings.IKeyConflictContext keyConflictContext,InputConstants.Key keyCode,String category)` | member | - | `net/minecraft/client/KeyMapping.java:115` |
| `UP-6012df45` | `net.minecraft.client.KeyMapping` | `KeyMapping(String description,net.minecraftforge.client.settings.IKeyConflictContext keyConflictContext,net.minecraftforge.client.settings.KeyModifier keyModifier,final InputConstants.Type inputType,final int keyCode,String category)` | member | - | `net/minecraft/client/KeyMapping.java:122` |
| `UP-de38893b` | `net.minecraft.client.KeyMapping` | `KeyMapping(String description,net.minecraftforge.client.settings.IKeyConflictContext keyConflictContext,net.minecraftforge.client.settings.KeyModifier keyModifier,InputConstants.Key keyCode,String category)` | member | - | `net/minecraft/client/KeyMapping.java:129` |
| `UP-9c026548` | `net.minecraft.client.KeyMapping` | `getKey()` | member | - | `net/minecraft/client/KeyMapping.java:145` |
| `UP-2f21588e` | `net.minecraft.client.KeyMapping` | `setKeyConflictContext(net.minecraftforge.client.settings.IKeyConflictContext keyConflictContext)` | member | - | `net/minecraft/client/KeyMapping.java:150` |
| `UP-809557e3` | `net.minecraft.client.KeyMapping` | `getKeyConflictContext()` | member | - | `net/minecraft/client/KeyMapping.java:155` |
| `UP-2dedae83` | `net.minecraft.client.KeyMapping` | `getDefaultKeyModifier()` | member | - | `net/minecraft/client/KeyMapping.java:160` |
| `UP-45e78ff0` | `net.minecraft.client.KeyMapping` | `getKeyModifier()` | member | - | `net/minecraft/client/KeyMapping.java:165` |
| `UP-0908a3ee` | `net.minecraft.client.KeyMapping` | `setKeyModifierAndCode(@org.jetbrains.annotations.Nullable net.minecraftforge.client.settings.KeyModifier keyModifier,InputConstants.Key keyCode)` | member | - | `net/minecraft/client/KeyMapping.java:170` |
| `UP-b4ac451f` | `net.minecraft.client.KeyMapping` | `compareSort(String c1,String c2)` | member | - | `net/minecraft/client/KeyMapping.java:49` |
| `UP-b84999b2` | `net.minecraft.client.KeyMapping` | `o1` | member | - | `net/minecraft/client/KeyMapping.java:50` |
| `UP-ebb2a4a6` | `net.minecraft.client.KeyMapping` | `o2` | member | - | `net/minecraft/client/KeyMapping.java:51` |
| `UP-be4aab4a` | `net.minecraft.client.KeyboardHandler` | `guieventlistener` | member | - | `net/minecraft/client/KeyboardHandler.java:26` |
| `UP-9e4c2a87` | `net.minecraft.client.Minecraft` | `old` | member | - | `net/minecraft/client/Minecraft.java:180` |
| `UP-4be19c16` | `net.minecraft.client.Minecraft` | `getItemColors()` | member | - | `net/minecraft/client/Minecraft.java:439` |
| `UP-2e4b5195` | `net.minecraft.client.Minecraft` | `getSearchTreeManager()` | member | - | `net/minecraft/client/Minecraft.java:443` |
| `UP-6d5555ab` | `net.minecraft.client.Minecraft` | `realPartialTick` | member | - | `net/minecraft/client/Minecraft.java:447` |
| `UP-c366c7f0` | `net.minecraft.client.Minecraft` | `getPartialTick()` | member | - | `net/minecraft/client/Minecraft.java:448` |
| `UP-65e46bd6` | `net.minecraft.client.MouseHandler` | `getXVelocity()` | member | - | `net/minecraft/client/MouseHandler.java:65` |
| `UP-f7712e5f` | `net.minecraft.client.MouseHandler` | `getYVelocity()` | member | - | `net/minecraft/client/MouseHandler.java:69` |
| `UP-ab78667c` | `net.minecraft.client.Options` | `processOptionsForge(Options.FieldAccess p_168428_)` | member | - | `net/minecraft/client/Options.java:29` |
| `UP-b84f4c1c` | `net.minecraft.client.Options` | `s` | member | - | `net/minecraft/client/Options.java:32` |
| `UP-67191a23` | `net.minecraft.client.Options` | `pts` | member | - | `net/minecraft/client/Options.java:37` |
| `UP-c6eb02b1` | `net.minecraft.client.Options` | `load(boolean limited)` | member | - | `net/minecraft/client/Options.java:52` |
| `UP-a9ab4f18` | `net.minecraft.client.Options` | `processor` | member | - | `net/minecraft/client/Options.java:61` |
| `UP-09a63fe3` | `net.minecraft.client.Options` | `setForgeKeybindProperties()` | member | - | `net/minecraft/client/Options.java:80` |
| `UP-5257da78` | `net.minecraft.client.RecipeBookCategories` | `create(String name,ItemStack... icons)` | member | - | `net/minecraft/client/RecipeBookCategories.java:42` |
| `UP-b43075b9` | `net.minecraft.client.Screenshot` | `target` | member | - | `net/minecraft/client/Screenshot.java:12` |
| `UP-1e4b687e` | `net.minecraft.client.color.block.BlockColors` | `blockcolor` | member | - | `net/minecraft/client/color/block/BlockColors.java:23` |
| `UP-aae5f802` | `net.minecraft.client.color.block.BlockColors` | `blockcolor` | member | - | `net/minecraft/client/color/block/BlockColors.java:32` |
| `UP-4b9b3365` | `net.minecraft.client.color.block.BlockColors` | `blockColors` | member | - | `net/minecraft/client/color/block/BlockColors.java:9` |
| `UP-2d4313ac` | `net.minecraft.client.color.item.ItemColors` | `itemcolor` | member | - | `net/minecraft/client/color/item/ItemColors.java:23` |
| `UP-362f3138` | `net.minecraft.client.color.item.ItemColors` | `itemColors` | member | - | `net/minecraft/client/color/item/ItemColors.java:9` |
| `UP-9a155972` | `net.minecraft.client.gui.Gui` | `i` | member | - | `net/minecraft/client/gui/Gui.java:102` |
| `UP-884cbd36` | `net.minecraft.client.gui.Gui` | `k` | member | - | `net/minecraft/client/gui/Gui.java:105` |
| `UP-6541707a` | `net.minecraft.client.gui.Gui` | `layers` | member | - | `net/minecraft/client/gui/Gui.java:17` |
| `UP-ec9fd102` | `net.minecraft.client.gui.Gui` | `debugOverlay` | member | - | `net/minecraft/client/gui/Gui.java:8` |
| `UP-ba9fb6c7` | `net.minecraft.client.gui.Gui` | `renderSelectedItemName(GuiGraphics p_283501_,int yShift)` | member | - | `net/minecraft/client/gui/Gui.java:89` |
| `UP-c4b2e0d2` | `net.minecraft.client.gui.Gui` | `highlightTip` | member | - | `net/minecraft/client/gui/Gui.java:98` |
| `UP-a7574248` | `net.minecraft.client.gui.Gui` | `font` | member | - | `net/minecraft/client/gui/Gui.java:99` |
| `UP-10ebbdf2` | `net.minecraft.client.gui.GuiGraphics` | `k` | member | - | `net/minecraft/client/gui/GuiGraphics.java:108` |
| `UP-4a91a33a` | `net.minecraft.client.gui.GuiGraphics` | `vector2ic` | member | - | `net/minecraft/client/gui/GuiGraphics.java:117` |
| `UP-9b7050eb` | `net.minecraft.client.gui.GuiGraphics` | `drawString(Font p_283343_,@Nullable String p_281896_,float p_283569_,float p_283418_,int p_281560_,boolean p_282130_)` | member | - | `net/minecraft/client/gui/GuiGraphics.java:20` |
| `UP-7af69251` | `net.minecraft.client.gui.GuiGraphics` | `drawString(Font p_282636_,FormattedCharSequence p_281596_,float p_281586_,float p_282816_,int p_281743_,boolean p_282394_)` | member | - | `net/minecraft/client/gui/GuiGraphics.java:32` |
| `UP-76160cad` | `net.minecraft.client.gui.GuiGraphics` | `tooltipStack` | member | - | `net/minecraft/client/gui/GuiGraphics.java:52` |
| `UP-a063ef13` | `net.minecraft.client.gui.GuiGraphics` | `renderTooltip(Font font,List<Component> textComponents,Optional<TooltipComponent> tooltipComponent,ItemStack stack,int mouseX,int mouseY)` | member | - | `net/minecraft/client/gui/GuiGraphics.java:60` |
| `UP-c08d2b27` | `net.minecraft.client.gui.GuiGraphics` | `list` | member | - | `net/minecraft/client/gui/GuiGraphics.java:69` |
| `UP-95696034` | `net.minecraft.client.gui.GuiGraphics` | `components` | member | - | `net/minecraft/client/gui/GuiGraphics.java:78` |
| `UP-f4cca0f2` | `net.minecraft.client.gui.GuiGraphics` | `renderComponentTooltip(Font font,List<? extends net.minecraft.network.chat.FormattedText> tooltips,int mouseX,int mouseY,ItemStack stack)` | member | - | `net/minecraft/client/gui/GuiGraphics.java:82` |
| `UP-b0da4545` | `net.minecraft.client.gui.GuiGraphics` | `components` | member | - | `net/minecraft/client/gui/GuiGraphics.java:84` |
| `UP-974a95d2` | `net.minecraft.client.gui.GuiGraphics` | `renderComponentTooltipFromElements(Font font,List<com.mojang.datafixers.util.Either<FormattedText, TooltipComponent>> elements,int mouseX,int mouseY,ItemStack stack)` | member | - | `net/minecraft/client/gui/GuiGraphics.java:89` |
| `UP-778dc973` | `net.minecraft.client.gui.GuiGraphics` | `components` | member | - | `net/minecraft/client/gui/GuiGraphics.java:91` |
| `UP-93d98723` | `net.minecraft.client.gui.components.AbstractButton` | `i` | member | - | `net/minecraft/client/gui/components/AbstractButton.java:8` |
| `UP-26539ad5` | `net.minecraft.client.gui.components.AbstractWidget` | `packedFGColor` | member | - | `net/minecraft/client/gui/components/AbstractWidget.java:10` |
| `UP-c5d8499b` | `net.minecraft.client.gui.components.AbstractWidget` | `getFGColor()` | member | - | `net/minecraft/client/gui/components/AbstractWidget.java:12` |
| `UP-d5245f8b` | `net.minecraft.client.gui.components.AbstractWidget` | `setFGColor(int color)` | member | - | `net/minecraft/client/gui/components/AbstractWidget.java:17` |
| `UP-196eca8c` | `net.minecraft.client.gui.components.AbstractWidget` | `clearFGColor()` | member | - | `net/minecraft/client/gui/components/AbstractWidget.java:21` |
| `UP-f5e4c6c4` | `net.minecraft.client.gui.components.AbstractWidget` | `UNSET_FG_COLOR` | member | - | `net/minecraft/client/gui/components/AbstractWidget.java:8` |
| `UP-492e85ee` | `net.minecraft.client.gui.components.Button` | `build(java.util.function.Function<Builder, Button> builder)` | member | - | `net/minecraft/client/gui/components/Button.java:27` |
| `UP-05db12fc` | `net.minecraft.client.gui.components.Button` | `Button(Builder builder)` | member | - | `net/minecraft/client/gui/components/Button.java:8` |
| `UP-d63d2e5d` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `renderProfilerChart` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:10` |
| `UP-51134bb9` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `renderFpsCharts` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:11` |
| `UP-e7ae2310` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `renderNetworkCharts` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:12` |
| `UP-776c110f` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `update()` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:22` |
| `UP-19b353bd` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `drawText(GuiGraphics p_281427_)` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:29` |
| `UP-86134e72` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `drawFPSCharts(GuiGraphics p_281427_)` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:34` |
| `UP-58ecbff0` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `drawNetworkCharts(GuiGraphics p_281427_)` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:44` |
| `UP-09189232` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `render(GuiGraphics p_281427_)` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:54` |
| `UP-f57c9714` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `getOverlayHelp()` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:67` |
| `UP-06a40617` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `list` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:68` |
| `UP-4cba4243` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `drawGameInformation(GuiGraphics p_281525_)` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:79` |
| `UP-b58ae304` | `net.minecraft.client.gui.components.DebugScreenOverlay` | `list` | member | - | `net/minecraft/client/gui/components/DebugScreenOverlay.java:80` |
| `UP-2aa2b791` | `net.minecraft.client.gui.screens.MenuScreens` | `getScreenFactory(@Nullable MenuType<T> p_96202_,Minecraft p_96203_,int p_96204_,Component p_96205_)` | member | - | `net/minecraft/client/gui/screens/MenuScreens.java:10` |
| `UP-8d3c7382` | `net.minecraft.client.gui.screens.Screen` | `getMinecraft()` | member | - | `net/minecraft/client/gui/screens/Screen.java:49` |
| `UP-9e62e9de` | `net.minecraft.client.gui.screens.Screen` | `addEventWidget(GuiEventListener guiEventListener)` | member | - | `net/minecraft/client/gui/screens/Screen.java:53` |
| `UP-7f7d07cb` | `net.minecraft.client.gui.screens.TitleScreen` | `modButton` | member | - | `net/minecraft/client/gui/screens/TitleScreen.java:15` |
| `UP-35f98a58` | `net.minecraft.client.gui.screens.TitleScreen` | `modUpdateNotification` | member | - | `net/minecraft/client/gui/screens/TitleScreen.java:7` |
| `UP-fb4e1b87` | `net.minecraft.client.gui.screens.advancements.AdvancementTab` | `AdvancementTab(Minecraft mc,AdvancementsScreen screen,AdvancementTabType type,int index,int page,AdvancementNode adv,DisplayInfo info)` | member | - | `net/minecraft/client/gui/screens/advancements/AdvancementTab.java:15` |
| `UP-c2f62084` | `net.minecraft.client.gui.screens.advancements.AdvancementTab` | `getPage()` | member | - | `net/minecraft/client/gui/screens/advancements/AdvancementTab.java:20` |
| `UP-76848d81` | `net.minecraft.client.gui.screens.advancements.AdvancementTab` | `page` | member | - | `net/minecraft/client/gui/screens/advancements/AdvancementTab.java:7` |
| `UP-5e415826` | `net.minecraft.client.gui.screens.advancements.AdvancementTabType` | `MAX_TABS` | member | - | `net/minecraft/client/gui/screens/advancements/AdvancementTabType.java:7` |
| `UP-d74a54a1` | `net.minecraft.client.gui.screens.advancements.AdvancementsScreen` | `maxPages` | member | - | `net/minecraft/client/gui/screens/advancements/AdvancementsScreen.java:7` |
| `UP-0ae95abe` | `net.minecraft.client.gui.screens.controls.KeyBindsList` | `getScrollbarPosition()` | member | - | `net/minecraft/client/gui/screens/controls/KeyBindsList.java:8` |
| `UP-8ca730b8` | `net.minecraft.client.gui.screens.controls.KeyBindsScreen` | `keyReleased(int keyCode,int scanCode,int modifiers)` | member | - | `net/minecraft/client/gui/screens/controls/KeyBindsScreen.java:34` |
| `UP-b9033f24` | `net.minecraft.client.gui.screens.inventory.AbstractContainerScreen` | `mouseKey` | member | - | `net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java:102` |
| `UP-590afef4` | `net.minecraft.client.gui.screens.inventory.AbstractContainerScreen` | `mouseKey` | member | - | `net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java:128` |
| `UP-2354e6aa` | `net.minecraft.client.gui.screens.inventory.AbstractContainerScreen` | `slotColor` | member | - | `net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java:149` |
| `UP-b36fd954` | `net.minecraft.client.gui.screens.inventory.AbstractContainerScreen` | `getSlotColor(int index)` | member | - | `net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java:150` |
| `UP-d96af2c6` | `net.minecraft.client.gui.screens.inventory.AbstractContainerScreen` | `renderSlotHighlight(GuiGraphics p_283692_,int p_281453_,int p_281915_,int p_283504_,int color)` | member | - | `net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java:34` |
| `UP-e3bdfc9c` | `net.minecraft.client.gui.screens.inventory.AbstractContainerScreen` | `mouseKey` | member | - | `net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java:61` |
| `UP-ff86704a` | `net.minecraft.client.gui.screens.inventory.AbstractContainerScreen` | `flag` | member | - | `net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java:62` |
| `UP-a3dfa858` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `page` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:155` |
| `UP-2016cec4` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `flag2` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:179` |
| `UP-bc11b914` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `i` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:222` |
| `UP-a2095f8b` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `flag1` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:241` |
| `UP-3f817c5b` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `i` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:242` |
| `UP-fb76fbcd` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `getCurrentPage()` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:258` |
| `UP-01497654` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `tabIndex` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:26` |
| `UP-7ca1fa4a` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `setCurrentPage(net.minecraftforge.client.gui.CreativeTabsScreenPage currentPage)` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:262` |
| `UP-a9d14524` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `currentPage` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:27` |
| `UP-a5c04029` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `getSlotIndex()` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:276` |
| `UP-729ce205` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `isSameInventory(Slot other)` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:281` |
| `UP-35bbeb07` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `setBackground(ResourceLocation atlas,ResourceLocation sprite)` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:286` |
| `UP-24d9ef06` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `pages` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:7` |
| `UP-a11201c4` | `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | `currentPage` | member | - | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java:8` |
| `UP-89a31e59` | `net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen` | `iterable` | member | - | `net/minecraft/client/gui/screens/inventory/EffectRenderingInventoryScreen.java:17` |
| `UP-f04a18b2` | `net.minecraft.client.gui.screens.inventory.MerchantScreen` | `count` | member | - | `net/minecraft/client/gui/screens/inventory/MerchantScreen.java:11` |
| `UP-cf50cc26` | `net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent` | `result` | member | - | `net/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent.java:7` |
| `UP-b97f1a8c` | `net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil` | `renderTooltipBackground(GuiGraphics p_282666_,int p_281901_,int p_281846_,int p_281559_,int p_283336_,int p_283422_,int backgroundTop,int backgroundBottom,int borderTop,int borderBottom)` | member | - | `net/minecraft/client/gui/screens/inventory/tooltip/TooltipRenderUtil.java:11` |
| `UP-50620149` | `net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil` | `renderRectangleGradient(GuiGraphics p_281392_,int p_282294_,int p_283353_,int p_282640_,int p_281964_,int p_283211_,int p_282349_,int colorTo)` | member | - | `net/minecraft/client/gui/screens/inventory/tooltip/TooltipRenderUtil.java:37` |
| `UP-2c1f1683` | `net.minecraft.client.gui.screens.packs.PackSelectionModel` | `notHidden()` | member | - | `net/minecraft/client/gui/screens/packs/PackSelectionModel.java:21` |
| `UP-1c801649` | `net.minecraft.client.gui.screens.worldselection.WorldCreationContext` | `withDataConfiguration(WorldDataConfiguration dataConfiguration)` | member | - | `net/minecraft/client/gui/screens/worldselection/WorldCreationContext.java:7` |
| `UP-8bd29b8a` | `net.minecraft.client.gui.screens.worldselection.WorldSelectionList` | `renderExperimentalWarning(GuiGraphics guiGraphics,int mouseX,int mouseY,int top,int left)` | member | - | `net/minecraft/client/gui/screens/worldselection/WorldSelectionList.java:26` |
| `UP-a8803455` | `net.minecraft.client.gui.screens.worldselection.WorldSelectionList` | `leftStart` | member | - | `net/minecraft/client/gui/screens/worldselection/WorldSelectionList.java:28` |
| `UP-54b46761` | `net.minecraft.client.gui.screens.worldselection.WorldSelectionList` | `tooltip` | member | - | `net/minecraft/client/gui/screens/worldselection/WorldSelectionList.java:32` |
| `UP-8719628f` | `net.minecraft.client.gui.screens.worldselection.WorldSelectionList` | `FORGE_EXPERIMENTAL_WARNING_ICON` | member | - | `net/minecraft/client/gui/screens/worldselection/WorldSelectionList.java:7` |
| `UP-fcc687d7` | `net.minecraft.client.model.HumanoidModel` | `forgeArmPose` | member | - | `net/minecraft/client/model/HumanoidModel.java:42` |
| `UP-83d19e04` | `net.minecraft.client.model.HumanoidModel` | `ArmPose(boolean twoHanded,@javax.annotation.Nonnull net.minecraftforge.client.IArmPoseTransformer forgeArmPose)` | member | - | `net/minecraft/client/model/HumanoidModel.java:44` |
| `UP-59d7ecc2` | `net.minecraft.client.model.HumanoidModel` | `create(String name,boolean twoHanded,@javax.annotation.Nonnull net.minecraftforge.client.IArmPoseTransformer forgeArmPose)` | member | - | `net/minecraft/client/model/HumanoidModel.java:50` |
| `UP-3c56f7c4` | `net.minecraft.client.model.HumanoidModel` | `applyTransform(HumanoidModel<T> model,T entity,net.minecraft.world.entity.HumanoidArm arm)` | member | - | `net/minecraft/client/model/HumanoidModel.java:54` |
| `UP-22091abf` | `net.minecraft.client.model.geom.ModelLayers` | `location` | member | - | `net/minecraft/client/model/geom/ModelLayers.java:14` |
| `UP-2d876d43` | `net.minecraft.client.model.geom.ModelLayers` | `location` | member | - | `net/minecraft/client/model/geom/ModelLayers.java:8` |
| `UP-b4e62054` | `net.minecraft.client.multiplayer.ClientLevel` | `partEntities` | member | - | `net/minecraft/client/multiplayer/ClientLevel.java:14` |
| `UP-74b2bda2` | `net.minecraft.client.multiplayer.ClientLevel` | `modelDataManager` | member | - | `net/minecraft/client/multiplayer/ClientLevel.java:15` |
| `UP-6462473e` | `net.minecraft.client.multiplayer.ClientLevel` | `getPartEntities()` | member | - | `net/minecraft/client/multiplayer/ClientLevel.java:78` |
| `UP-90deeca3` | `net.minecraft.client.multiplayer.ClientLevel` | `getModelDataManager()` | member | - | `net/minecraft/client/multiplayer/ClientLevel.java:83` |
| `UP-42a23bad` | `net.minecraft.client.multiplayer.ClientLevel` | `getShade(float normalX,float normalY,float normalZ,boolean shade)` | member | - | `net/minecraft/client/multiplayer/ClientLevel.java:88` |
| `UP-3f3e0f9c` | `net.minecraft.client.multiplayer.ClientLevel` | `constantAmbientLight` | member | - | `net/minecraft/client/multiplayer/ClientLevel.java:89` |
| `UP-133ff4cb` | `net.minecraft.client.multiplayer.MultiPlayerGameMode` | `useoncontext` | member | - | `net/minecraft/client/multiplayer/MultiPlayerGameMode.java:103` |
| `UP-c1b25368` | `net.minecraft.client.multiplayer.MultiPlayerGameMode` | `result` | member | - | `net/minecraft/client/multiplayer/MultiPlayerGameMode.java:105` |
| `UP-f857cb08` | `net.minecraft.client.multiplayer.MultiPlayerGameMode` | `flag` | member | - | `net/minecraft/client/multiplayer/MultiPlayerGameMode.java:110` |
| `UP-89675636` | `net.minecraft.client.multiplayer.MultiPlayerGameMode` | `flag` | member | - | `net/minecraft/client/multiplayer/MultiPlayerGameMode.java:18` |
| `UP-d37f9f7e` | `net.minecraft.client.multiplayer.MultiPlayerGameMode` | `soundtype` | member | - | `net/minecraft/client/multiplayer/MultiPlayerGameMode.java:70` |
| `UP-ac3f3272` | `net.minecraft.client.multiplayer.ServerData` | `forgeData` | member | - | `net/minecraft/client/multiplayer/ServerData.java:7` |
| `UP-0189a461` | `net.minecraft.client.multiplayer.chat.ChatListener` | `forgeComponent` | member | - | `net/minecraft/client/multiplayer/chat/ChatListener.java:19` |
| `UP-d5bd51ed` | `net.minecraft.client.multiplayer.chat.ChatListener` | `forgeComponent` | member | - | `net/minecraft/client/multiplayer/chat/ChatListener.java:27` |
| `UP-88a27cc1` | `net.minecraft.client.multiplayer.chat.ChatListener` | `forgeComponent` | member | - | `net/minecraft/client/multiplayer/chat/ChatListener.java:8` |
| `UP-c4f33182` | `net.minecraft.client.particle.Particle` | `shouldCull()` | member | - | `net/minecraft/client/particle/Particle.java:11` |
| `UP-b41c3608` | `net.minecraft.client.particle.Particle` | `getPos()` | member | - | `net/minecraft/client/particle/Particle.java:15` |
| `UP-f7e4b373` | `net.minecraft.client.particle.ParticleEngine` | `addBlockHitEffects(BlockPos pos,net.minecraft.world.phys.BlockHitResult target)` | member | - | `net/minecraft/client/particle/ParticleEngine.java:106` |
| `UP-529b05e6` | `net.minecraft.client.particle.ParticleEngine` | `providers` | member | - | `net/minecraft/client/particle/ParticleEngine.java:13` |
| `UP-0b90c244` | `net.minecraft.client.particle.ParticleEngine` | `particleprovider` | member | - | `net/minecraft/client/particle/ParticleEngine.java:52` |
| `UP-93c32a25` | `net.minecraft.client.particle.ParticleEngine` | `render(LightTexture p_107339_,Camera p_107340_,float p_107341_,@Nullable net.minecraft.client.renderer.culling.Frustum frustum)` | member | - | `net/minecraft/client/particle/ParticleEngine.java:67` |
| `UP-15e05b15` | `net.minecraft.client.particle.ParticleEngine` | `particles` | member | - | `net/minecraft/client/particle/ParticleEngine.java:8` |
| `UP-64a119dc` | `net.minecraft.client.player.LocalPlayer` | `updateSyncFields(LocalPlayer old)` | member | - | `net/minecraft/client/player/LocalPlayer.java:101` |
| `UP-1355d469` | `net.minecraft.client.player.LocalPlayer` | `flag8` | member | - | `net/minecraft/client/player/LocalPlayer.java:61` |
| `UP-8730f905` | `net.minecraft.client.renderer.EffectInstance` | `rl` | member | - | `net/minecraft/client/renderer/EffectInstance.java:18` |
| `UP-0e28862e` | `net.minecraft.client.renderer.EffectInstance` | `resourcelocation` | member | - | `net/minecraft/client/renderer/EffectInstance.java:19` |
| `UP-daef9181` | `net.minecraft.client.renderer.EffectInstance` | `rl` | member | - | `net/minecraft/client/renderer/EffectInstance.java:8` |
| `UP-418fece1` | `net.minecraft.client.renderer.EffectInstance` | `resourcelocation` | member | - | `net/minecraft/client/renderer/EffectInstance.java:9` |
| `UP-3fba6c70` | `net.minecraft.client.renderer.FogRenderer` | `fogColor` | member | - | `net/minecraft/client/renderer/FogRenderer.java:7` |
| `UP-dd7c070d` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `setRenderLayer(Block block,RenderType type)` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:101` |
| `UP-891bc70f` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `setRenderLayer(Block block,java.util.function.Predicate<RenderType> predicate)` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:108` |
| `UP-d6d10199` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `setRenderLayer(Block block,net.minecraftforge.client.ChunkRenderTypeSet layers)` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:114` |
| `UP-ed364a84` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `setRenderLayer(Fluid fluid,RenderType type)` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:119` |
| `UP-9a9d9ba7` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `checkClientLoading()` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:125` |
| `UP-2ea8dbc2` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `createSetFromPredicate(java.util.function.Predicate<RenderType> predicate)` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:132` |
| `UP-d474bd13` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `rendertype` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:60` |
| `UP-ec3c64b9` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `isFancy()` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:69` |
| `UP-732cd19d` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `CUTOUT_MIPPED` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:73` |
| `UP-d9527395` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `SOLID` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:74` |
| `UP-f7deec7e` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `BLOCK_RENDER_TYPES` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:75` |
| `UP-b14e8b04` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `FLUID_RENDER_TYPES` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:81` |
| `UP-11d28a7e` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `getRenderLayers(BlockState state)` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:90` |
| `UP-1c381dec` | `net.minecraft.client.renderer.ItemBlockRenderTypes` | `block` | member | - | `net/minecraft/client/renderer/ItemBlockRenderTypes.java:91` |
| `UP-7d0ddb01` | `net.minecraft.client.renderer.ItemInHandRenderer` | `requipM` | member | - | `net/minecraft/client/renderer/ItemInHandRenderer.java:41` |
| `UP-c0bd9679` | `net.minecraft.client.renderer.ItemInHandRenderer` | `requipO` | member | - | `net/minecraft/client/renderer/ItemInHandRenderer.java:42` |
| `UP-1202afad` | `net.minecraft.client.renderer.LevelRenderer` | `getFrustum()` | member | - | `net/minecraft/client/renderer/LevelRenderer.java:213` |
| `UP-0194a443` | `net.minecraft.client.renderer.LevelRenderer` | `getTicks()` | member | - | `net/minecraft/client/renderer/LevelRenderer.java:217` |
| `UP-ea708637` | `net.minecraft.client.renderer.LevelRenderer` | `playStreamingMusic(@Nullable SoundEvent p_109515_,BlockPos p_109516_,@Nullable RecordItem musicDiscItem)` | member | - | `net/minecraft/client/renderer/LevelRenderer.java:229` |
| `UP-ff3de374` | `net.minecraft.client.renderer.LevelRenderer` | `recorditem` | member | - | `net/minecraft/client/renderer/LevelRenderer.java:238` |
| `UP-7c328205` | `net.minecraft.client.renderer.LevelRenderer` | `soundtype` | member | - | `net/minecraft/client/renderer/LevelRenderer.java:256` |
| `UP-b494435a` | `net.minecraft.client.renderer.LevelRenderer` | `k` | member | - | `net/minecraft/client/renderer/LevelRenderer.java:265` |
| `UP-9af8628a` | `net.minecraft.client.renderer.PostChain` | `rl` | member | - | `net/minecraft/client/renderer/PostChain.java:8` |
| `UP-aef29ab3` | `net.minecraft.client.renderer.PostChain` | `resourcelocation` | member | - | `net/minecraft/client/renderer/PostChain.java:9` |
| `UP-32fef7fe` | `net.minecraft.client.renderer.RenderType` | `chunkLayerId` | member | - | `net/minecraft/client/renderer/RenderType.java:49` |
| `UP-959e314f` | `net.minecraft.client.renderer.RenderType` | `getChunkLayerId()` | member | - | `net/minecraft/client/renderer/RenderType.java:51` |
| `UP-e3819875` | `net.minecraft.client.renderer.RenderType` | `i` | member | - | `net/minecraft/client/renderer/RenderType.java:55` |
| `UP-2313afef` | `net.minecraft.client.renderer.ScreenEffectRenderer` | `getOverlayBlock(Player p_110717_)` | member | - | `net/minecraft/client/renderer/ScreenEffectRenderer.java:39` |
| `UP-d8ef1c6c` | `net.minecraft.client.renderer.ScreenEffectRenderer` | `renderFluid(Minecraft p_110726_,PoseStack p_110727_,ResourceLocation texture)` | member | - | `net/minecraft/client/renderer/ScreenEffectRenderer.java:59` |
| `UP-458e44f3` | `net.minecraft.client.renderer.ShaderInstance` | `ShaderInstance(ResourceProvider p_173336_,ResourceLocation shaderLocation,VertexFormat p_173338_)` | member | - | `net/minecraft/client/renderer/ShaderInstance.java:13` |
| `UP-1f2114f5` | `net.minecraft.client.renderer.ShaderInstance` | `resourcelocation` | member | - | `net/minecraft/client/renderer/ShaderInstance.java:17` |
| `UP-899dbca1` | `net.minecraft.client.renderer.ShaderInstance` | `loc` | member | - | `net/minecraft/client/renderer/ShaderInstance.java:27` |
| `UP-9c08fed4` | `net.minecraft.client.renderer.ShaderInstance` | `s` | member | - | `net/minecraft/client/renderer/ShaderInstance.java:28` |
| `UP-b983924e` | `net.minecraft.client.renderer.ShaderInstance` | `resourcelocation` | member | - | `net/minecraft/client/renderer/ShaderInstance.java:29` |
| `UP-2a816515` | `net.minecraft.client.renderer.ShaderInstance` | `resource` | member | - | `net/minecraft/client/renderer/ShaderInstance.java:30` |
| `UP-52422fd5` | `net.minecraft.client.renderer.ShaderInstance` | `resourcelocation` | member | - | `net/minecraft/client/renderer/ShaderInstance.java:41` |
| `UP-309817d9` | `net.minecraft.client.renderer.Sheets` | `location` | member | - | `net/minecraft/client/renderer/Sheets.java:14` |
| `UP-18ed9aa4` | `net.minecraft.client.renderer.Sheets` | `addWoodType(WoodType woodType)` | member | - | `net/minecraft/client/renderer/Sheets.java:29` |
| `UP-a7816c59` | `net.minecraft.client.renderer.Sheets` | `location` | member | - | `net/minecraft/client/renderer/Sheets.java:8` |
| `UP-158956ca` | `net.minecraft.client.renderer.block.BlockModelShaper` | `getTexture(BlockState p_110883_,net.minecraft.world.level.Level level,net.minecraft.core.BlockPos pos)` | member | - | `net/minecraft/client/renderer/block/BlockModelShaper.java:13` |
| `UP-fc771dad` | `net.minecraft.client.renderer.block.BlockModelShaper` | `model` | member | - | `net/minecraft/client/renderer/block/BlockModelShaper.java:15` |
| `UP-a35cb2cc` | `net.minecraft.client.renderer.block.BlockRenderDispatcher` | `renderBreakingTexture(BlockState p_110919_,BlockPos p_110920_,BlockAndTintGetter p_110921_,PoseStack p_110922_,VertexConsumer p_110923_,net.minecraftforge.client.model.data.ModelData modelData)` | member | - | `net/minecraft/client/renderer/block/BlockRenderDispatcher.java:21` |
| `UP-f6c0db85` | `net.minecraft.client.renderer.block.BlockRenderDispatcher` | `renderBatched(BlockState p_234356_,BlockPos p_234357_,BlockAndTintGetter p_234358_,PoseStack p_234359_,VertexConsumer p_234360_,boolean p_234361_,RandomSource p_234362_)` | member | - | `net/minecraft/client/renderer/block/BlockRenderDispatcher.java:31` |
| `UP-503a9f6a` | `net.minecraft.client.renderer.block.BlockRenderDispatcher` | `renderSingleBlock(BlockState p_110913_,PoseStack p_110914_,MultiBufferSource p_110915_,int p_110916_,int p_110917_,net.minecraftforge.client.model.data.ModelData modelData,net.minecraft.client.renderer.RenderType renderType)` | member | - | `net/minecraft/client/renderer/block/BlockRenderDispatcher.java:67` |
| `UP-fa1f424e` | `net.minecraft.client.renderer.block.BlockRenderDispatcher` | `stack` | member | - | `net/minecraft/client/renderer/block/BlockRenderDispatcher.java:95` |
| `UP-e344edab` | `net.minecraft.client.renderer.block.LiquidBlockRenderer` | `i` | member | - | `net/minecraft/client/renderer/block/LiquidBlockRenderer.java:10` |
| `UP-6b3d0917` | `net.minecraft.client.renderer.block.LiquidBlockRenderer` | `alpha` | member | - | `net/minecraft/client/renderer/block/LiquidBlockRenderer.java:11` |
| `UP-dd0c01f9` | `net.minecraft.client.renderer.block.LiquidBlockRenderer` | `atextureatlassprite` | member | - | `net/minecraft/client/renderer/block/LiquidBlockRenderer.java:9` |
| `UP-55c29274` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `list` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:105` |
| `UP-97767428` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `list1` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:114` |
| `UP-e7d7f5e5` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `renderModel(PoseStack.Pose p_111068_,VertexConsumer p_111069_,@Nullable BlockState p_111070_,BakedModel p_111071_,float p_111072_,float p_111073_,float p_111074_,int p_111075_,int p_111076_)` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:131` |
| `UP-f88260ac` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `flag` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:25` |
| `UP-f87fa95e` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `tesselateWithAO(BlockAndTintGetter p_234391_,BakedModel p_234392_,BlockState p_234393_,BlockPos p_234394_,PoseStack p_234395_,VertexConsumer p_234396_,boolean p_234397_,RandomSource p_234398_,long p_234399_,int p_234400_)` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:44` |
| `UP-eaa3371c` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `list` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:67` |
| `UP-b6b3d655` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `list1` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:76` |
| `UP-ed92ba1d` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `tesselateBlock(BlockAndTintGetter p_234380_,BakedModel p_234381_,BlockState p_234382_,BlockPos p_234383_,PoseStack p_234384_,VertexConsumer p_234385_,boolean p_234386_,RandomSource p_234387_,long p_234388_,int p_234389_)` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:8` |
| `UP-14726175` | `net.minecraft.client.renderer.block.ModelBlockRenderer` | `tesselateWithoutAO(BlockAndTintGetter p_234402_,BakedModel p_234403_,BlockState p_234404_,BlockPos p_234405_,PoseStack p_234406_,VertexConsumer p_234407_,boolean p_234408_,RandomSource p_234409_,long p_234410_,int p_234411_)` | member | - | `net/minecraft/client/renderer/block/ModelBlockRenderer.java:83` |
| `UP-8fcb5680` | `net.minecraft.client.renderer.block.model.BakedQuad` | `BakedQuad(int[] p_111298_,int p_111299_,Direction p_111300_,TextureAtlasSprite p_111301_,boolean p_111302_,boolean hasAmbientOcclusion)` | member | - | `net/minecraft/client/renderer/block/model/BakedQuad.java:13` |
| `UP-ca72cd25` | `net.minecraft.client.renderer.block.model.BakedQuad` | `hasAmbientOcclusion()` | member | - | `net/minecraft/client/renderer/block/model/BakedQuad.java:29` |
| `UP-ac128bf5` | `net.minecraft.client.renderer.block.model.BakedQuad` | `hasAmbientOcclusion` | member | - | `net/minecraft/client/renderer/block/model/BakedQuad.java:7` |
| `UP-d364f3ef` | `net.minecraft.client.renderer.block.model.BlockElement` | `BlockElement(Vector3f p_253626_,Vector3f p_254426_,Map<Direction, BlockElementFace> p_254454_,@Nullable BlockElementRotation p_254229_,boolean p_253661_,net.minecraftforge.client.model.ForgeFaceData faceData)` | member | - | `net/minecraft/client/renderer/block/model/BlockElement.java:15` |
| `UP-1f630632` | `net.minecraft.client.renderer.block.model.BlockElement` | `getFaceData()` | member | - | `net/minecraft/client/renderer/block/model/BlockElement.java:31` |
| `UP-2088d9a9` | `net.minecraft.client.renderer.block.model.BlockElement` | `setFaceData(net.minecraftforge.client.model.ForgeFaceData faceData)` | member | - | `net/minecraft/client/renderer/block/model/BlockElement.java:35` |
| `UP-350592f1` | `net.minecraft.client.renderer.block.model.BlockElement` | `faceData` | member | - | `net/minecraft/client/renderer/block/model/BlockElement.java:7` |
| `UP-770dc498` | `net.minecraft.client.renderer.block.model.BlockElementFace` | `BlockElementFace(@Nullable Direction p_111359_,int p_111360_,String p_111361_,BlockFaceUV p_111362_,@Nullable net.minecraftforge.client.model.ForgeFaceData faceData)` | member | - | `net/minecraft/client/renderer/block/model/BlockElementFace.java:16` |
| `UP-23fe4017` | `net.minecraft.client.renderer.block.model.BlockElementFace` | `getFaceData()` | member | - | `net/minecraft/client/renderer/block/model/BlockElementFace.java:24` |
| `UP-d4666e3b` | `net.minecraft.client.renderer.block.model.BlockModel` | `getSerializedName()` | member | - | `net/minecraft/client/renderer/block/model/BlockModel.java:110` |
| `UP-fd36a7a3` | `net.minecraft.client.renderer.block.model.BlockModel` | `getParentLocation()` | member | - | `net/minecraft/client/renderer/block/model/BlockModel.java:26` |
| `UP-cbce285d` | `net.minecraft.client.renderer.block.model.BlockModel` | `getOverrides(ModelBaker p_250138_,BlockModel p_251800_,Function<Material, TextureAtlasSprite> spriteGetter)` | member | - | `net/minecraft/client/renderer/block/model/BlockModel.java:37` |
| `UP-77096290` | `net.minecraft.client.renderer.block.model.BlockModel` | `bake(ModelBaker p_249720_,BlockModel p_111451_,Function<Material, TextureAtlasSprite> p_111452_,ModelState p_111453_,ResourceLocation p_111454_,boolean p_111455_)` | member | - | `net/minecraft/client/renderer/block/model/BlockModel.java:68` |
| `UP-425cb914` | `net.minecraft.client.renderer.block.model.BlockModel` | `customData` | member | - | `net/minecraft/client/renderer/block/model/BlockModel.java:7` |
| `UP-a10259b4` | `net.minecraft.client.renderer.block.model.ItemOverrides` | `ItemOverrides(ModelBaker p_251211_,UnbakedModel p_111741_,List<ItemOverride> p_111743_,java.util.function.Function<net.minecraft.client.resources.model.Material, net.minecraft.client.renderer.texture.TextureAtlasSprite> spriteGetter)` | member | - | `net/minecraft/client/renderer/block/model/ItemOverrides.java:15` |
| `UP-3d66da66` | `net.minecraft.client.renderer.block.model.ItemOverrides` | `bakedmodel` | member | - | `net/minecraft/client/renderer/block/model/ItemOverrides.java:24` |
| `UP-2d0c78dd` | `net.minecraft.client.renderer.block.model.ItemOverrides` | `bakeModel(ModelBaker p_249483_,UnbakedModel p_251965_,ItemOverride p_250816_,java.util.function.Function<net.minecraft.client.resources.model.Material, net.minecraft.client.renderer.texture.TextureAtlasSprite> spriteGetter)` | member | - | `net/minecraft/client/renderer/block/model/ItemOverrides.java:33` |
| `UP-48c12a8b` | `net.minecraft.client.renderer.block.model.ItemOverrides` | `getOverrides()` | member | - | `net/minecraft/client/renderer/block/model/ItemOverrides.java:46` |
| `UP-d5626794` | `net.minecraft.client.renderer.block.model.ItemTransform` | `ItemTransform(Vector3f p_254427_,Vector3f p_254496_,Vector3f p_254022_,Vector3f rightRotation)` | member | - | `net/minecraft/client/renderer/block/model/ItemTransform.java:13` |
| `UP-49b1f767` | `net.minecraft.client.renderer.block.model.ItemTransform` | `rightRotation` | member | - | `net/minecraft/client/renderer/block/model/ItemTransform.java:7` |
| `UP-80eac02c` | `net.minecraft.client.renderer.block.model.ItemTransforms` | `ItemTransforms(ItemTransform p_111798_,ItemTransform p_111799_,ItemTransform p_111800_,ItemTransform p_111801_,ItemTransform p_111802_,ItemTransform p_111803_,ItemTransform p_111804_,ItemTransform p_111805_)` | member | - | `net/minecraft/client/renderer/block/model/ItemTransforms.java:27` |
| `UP-ba07c355` | `net.minecraft.client.renderer.block.model.ItemTransforms` | `moddedTransforms` | member | - | `net/minecraft/client/renderer/block/model/ItemTransforms.java:7` |
| `UP-3f6c1398` | `net.minecraft.client.renderer.block.model.MultiVariant` | `bakedmodel` | member | - | `net/minecraft/client/renderer/block/model/MultiVariant.java:8` |
| `UP-f6ff6e4b` | `net.minecraft.client.renderer.blockentity.BlockEntityRenderers` | `PROVIDERS` | member | - | `net/minecraft/client/renderer/blockentity/BlockEntityRenderers.java:8` |
| `UP-886c0c38` | `net.minecraft.client.renderer.blockentity.ChestRenderer` | `getMaterial(T blockEntity,ChestType chestType)` | member | - | `net/minecraft/client/renderer/blockentity/ChestRenderer.java:18` |
| `UP-4eae07a2` | `net.minecraft.client.renderer.blockentity.ChestRenderer` | `material` | member | - | `net/minecraft/client/renderer/blockentity/ChestRenderer.java:8` |
| `UP-2a07d7d0` | `net.minecraft.client.renderer.blockentity.PistonHeadRenderer` | `vertexconsumer` | member | - | `net/minecraft/client/renderer/blockentity/PistonHeadRenderer.java:12` |
| `UP-991d1188` | `net.minecraft.client.renderer.chunk.RenderChunkRegion` | `getModelDataManager()` | member | - | `net/minecraft/client/renderer/chunk/RenderChunkRegion.java:14` |
| `UP-4ce1df7d` | `net.minecraft.client.renderer.chunk.RenderChunkRegion` | `getShade(float normalX,float normalY,float normalZ,boolean shade)` | member | - | `net/minecraft/client/renderer/chunk/RenderChunkRegion.java:9` |
| `UP-704763a4` | `net.minecraft.client.renderer.chunk.SectionRenderDispatcher` | `ResortTransparencyTask(@Nullable net.minecraft.world.level.ChunkPos pos,double p_300619_,SectionRenderDispatcher.CompiledSection p_297742_)` | member | - | `net/minecraft/client/renderer/chunk/SectionRenderDispatcher.java:114` |
| `UP-90e283dd` | `net.minecraft.client.renderer.chunk.SectionRenderDispatcher` | `modelData` | member | - | `net/minecraft/client/renderer/chunk/SectionRenderDispatcher.java:25` |
| `UP-7d199d85` | `net.minecraft.client.renderer.chunk.SectionRenderDispatcher` | `CompileTask(@Nullable net.minecraft.world.level.ChunkPos pos,double p_300617_,boolean p_299251_)` | member | - | `net/minecraft/client/renderer/chunk/SectionRenderDispatcher.java:32` |
| `UP-d433a5bd` | `net.minecraft.client.renderer.chunk.SectionRenderDispatcher` | `getModelData(net.minecraft.core.BlockPos pos)` | member | - | `net/minecraft/client/renderer/chunk/SectionRenderDispatcher.java:48` |
| `UP-cb26502e` | `net.minecraft.client.renderer.chunk.SectionRenderDispatcher` | `RebuildTask(@Nullable net.minecraft.world.level.ChunkPos pos,double p_301300_,@Nullable RenderChunkRegion p_300496_,boolean p_299891_)` | member | - | `net/minecraft/client/renderer/chunk/SectionRenderDispatcher.java:64` |
| `UP-861c7b2a` | `net.minecraft.client.renderer.entity.BoatRenderer` | `getModelWithLocation(Boat boat)` | member | - | `net/minecraft/client/renderer/entity/BoatRenderer.java:21` |
| `UP-e78aaa24` | `net.minecraft.client.renderer.entity.BoatRenderer` | `pair` | member | - | `net/minecraft/client/renderer/entity/BoatRenderer.java:8` |
| `UP-8f765ff4` | `net.minecraft.client.renderer.entity.EntityRenderDispatcher` | `getSkinMap()` | member | - | `net/minecraft/client/renderer/entity/EntityRenderDispatcher.java:22` |
| `UP-caf80f55` | `net.minecraft.client.renderer.entity.ItemRenderer` | `getBlockEntityRenderer()` | member | - | `net/minecraft/client/renderer/entity/ItemRenderer.java:60` |
| `UP-9226c6d3` | `net.minecraft.client.renderer.entity.LivingEntityRenderer` | `shouldSit` | member | - | `net/minecraft/client/renderer/entity/LivingEntityRenderer.java:11` |
| `UP-f8fa732c` | `net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer` | `renderModel(PoseStack p_289664_,MultiBufferSource p_289689_,int p_289681_,A p_289658_,float p_289678_,float p_289674_,float p_289693_,ResourceLocation p_328978_)` | member | - | `net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer.java:37` |
| `UP-46f59c40` | `net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer` | `renderTrim(Holder<ArmorMaterial> p_331988_,PoseStack p_289687_,MultiBufferSource p_289643_,int p_289683_,ArmorTrim p_289692_,A p_289663_,boolean p_289651_)` | member | - | `net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer.java:54` |
| `UP-13d18a59` | `net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer` | `model` | member | - | `net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer.java:7` |
| `UP-e1bb0cf2` | `net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer` | `renderGlint(PoseStack p_289673_,MultiBufferSource p_289654_,int p_289649_,net.minecraft.client.model.Model p_289659_)` | member | - | `net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer.java:71` |
| `UP-bbb1b338` | `net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer` | `getArmorModelHook(T entity,ItemStack itemStack,EquipmentSlot slot,A model)` | member | - | `net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer.java:84` |
| `UP-03000b33` | `net.minecraft.client.renderer.entity.player.PlayerRenderer` | `f4` | member | - | `net/minecraft/client/renderer/entity/player/PlayerRenderer.java:48` |
| `UP-3d4e7e7a` | `net.minecraft.client.renderer.item.ItemProperties` | `registerGeneric(ResourceLocation p_174582_,ItemPropertyFunction p_174583_)` | member | - | `net/minecraft/client/renderer/item/ItemProperties.java:10` |
| `UP-58277116` | `net.minecraft.client.renderer.item.ItemProperties` | `register(Item p_174571_,ResourceLocation p_174572_,ItemPropertyFunction p_174573_)` | member | - | `net/minecraft/client/renderer/item/ItemProperties.java:21` |
| `UP-b3cb9b07` | `net.minecraft.client.renderer.texture.AbstractTexture` | `lastMipmap` | member | - | `net/minecraft/client/renderer/texture/AbstractTexture.java:10` |
| `UP-c99b1d61` | `net.minecraft.client.renderer.texture.AbstractTexture` | `setBlurMipmap(boolean blur,boolean mipmap)` | member | - | `net/minecraft/client/renderer/texture/AbstractTexture.java:12` |
| `UP-76a4158f` | `net.minecraft.client.renderer.texture.AbstractTexture` | `restoreLastBlurMipmap()` | member | - | `net/minecraft/client/renderer/texture/AbstractTexture.java:18` |
| `UP-361b7896` | `net.minecraft.client.renderer.texture.AbstractTexture` | `lastBlur` | member | - | `net/minecraft/client/renderer/texture/AbstractTexture.java:9` |
| `UP-a7a377a6` | `net.minecraft.client.renderer.texture.MipmapGenerator` | `nativeimage1` | member | - | `net/minecraft/client/renderer/texture/MipmapGenerator.java:15` |
| `UP-a1999a8a` | `net.minecraft.client.renderer.texture.MipmapGenerator` | `maxMipmapLevel` | member | - | `net/minecraft/client/renderer/texture/MipmapGenerator.java:7` |
| `UP-f47b4528` | `net.minecraft.client.renderer.texture.SpriteContents` | `SpriteContents(ResourceLocation p_249787_,FrameSize p_251031_,NativeImage p_252131_,ResourceMetadata p_299427_,@Nullable net.minecraftforge.client.textures.ForgeTextureMetadata forgeMeta)` | member | - | `net/minecraft/client/renderer/texture/SpriteContents.java:18` |
| `UP-de3e617d` | `net.minecraft.client.renderer.texture.SpriteContents` | `getOriginalImage()` | member | - | `net/minecraft/client/renderer/texture/SpriteContents.java:44` |
| `UP-d73cf094` | `net.minecraft.client.renderer.texture.SpriteContents` | `forgeMeta` | member | - | `net/minecraft/client/renderer/texture/SpriteContents.java:8` |
| `UP-4793869b` | `net.minecraft.client.renderer.texture.SpriteLoader` | `sprite` | member | - | `net/minecraft/client/renderer/texture/SpriteLoader.java:20` |
| `UP-a9f9af85` | `net.minecraft.client.renderer.texture.Stitcher` | `sb` | member | - | `net/minecraft/client/renderer/texture/Stitcher.java:16` |
| `UP-1d3f7f3c` | `net.minecraft.client.renderer.texture.Stitcher` | `LOGGER` | member | - | `net/minecraft/client/renderer/texture/Stitcher.java:7` |
| `UP-d12f0dee` | `net.minecraft.client.renderer.texture.TextureAtlas` | `getTextureLocations()` | member | - | `net/minecraft/client/renderer/texture/TextureAtlas.java:18` |
| `UP-12e7ac10` | `net.minecraft.client.renderer.texture.TextureAtlasSprite` | `getPixelRGBA(int frameIndex,int x,int y)` | member | - | `net/minecraft/client/renderer/texture/TextureAtlasSprite.java:8` |
| `UP-93ec01c7` | `net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader` | `contents` | member | - | `net/minecraft/client/renderer/texture/atlas/SpriteResourceLoader.java:7` |
| `UP-d4601f81` | `net.minecraft.client.resources.language.ClientLanguage` | `getLanguageData()` | member | - | `net/minecraft/client/resources/language/ClientLanguage.java:9` |
| `UP-c46615d6` | `net.minecraft.client.resources.language.LanguageManager` | `langSplit` | member | - | `net/minecraft/client/resources/language/LanguageManager.java:20` |
| `UP-010f3862` | `net.minecraft.client.resources.model.ModelBakery` | `getModelTextureGetter()` | member | - | `net/minecraft/client/resources/model/ModelBakery.java:21` |
| `UP-acc162d5` | `net.minecraft.client.resources.model.ModelBakery` | `bake(ResourceLocation p_252176_,ModelState p_249765_,Function<Material, TextureAtlasSprite> sprites)` | member | - | `net/minecraft/client/resources/model/ModelBakery.java:31` |
| `UP-49737b28` | `net.minecraft.client.resources.model.ModelBakery` | `bakedmodel1` | member | - | `net/minecraft/client/resources/model/ModelBakery.java:44` |
| `UP-6121b06f` | `net.minecraft.client.resources.model.ModelBakery` | `additionalModels` | member | - | `net/minecraft/client/resources/model/ModelBakery.java:7` |
| `UP-b2bd70fe` | `net.minecraft.client.resources.model.ModelManager` | `modelBakery` | member | - | `net/minecraft/client/resources/model/ModelManager.java:15` |
| `UP-66b96c98` | `net.minecraft.client.resources.model.ModelManager` | `getModel(ResourceLocation modelLocation)` | member | - | `net/minecraft/client/resources/model/ModelManager.java:23` |
| `UP-a6052492` | `net.minecraft.client.resources.model.ModelManager` | `getModelBakery()` | member | - | `net/minecraft/client/resources/model/ModelManager.java:70` |
| `UP-b8ac48cb` | `net.minecraft.client.resources.model.ModelManager` | `bakedRegistry` | member | - | `net/minecraft/client/resources/model/ModelManager.java:8` |
| `UP-40b1ac91` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `applyTransform(net.minecraft.world.item.ItemDisplayContext transformType,com.mojang.blaze3d.vertex.PoseStack poseStack,boolean applyLeftHandTransform)` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:105` |
| `UP-cacd8f0a` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `getRenderTypes(BlockState state,RandomSource rand,net.minecraftforge.client.model.data.ModelData data)` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:110` |
| `UP-ac34a0ba` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `defaultModel` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:16` |
| `UP-d776185e` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `getSelectors(@Nullable BlockState p_235050_)` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:34` |
| `UP-1b3eea33` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `getQuads(@Nullable BlockState p_235050_,@Nullable Direction p_235051_,RandomSource p_235052_,net.minecraftforge.client.model.data.ModelData modelData,@Nullable net.minecraft.client.renderer.RenderType renderType)` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:47` |
| `UP-cd76b817` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `bitset` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:51` |
| `UP-23c30818` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `list` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:52` |
| `UP-299fc500` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `useAmbientOcclusion(BlockState state)` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:73` |
| `UP-af2c6ab4` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `useAmbientOcclusion(BlockState state,net.minecraft.client.renderer.RenderType renderType)` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:78` |
| `UP-93bf48cf` | `net.minecraft.client.resources.model.MultiPartBakedModel` | `getParticleIcon(net.minecraftforge.client.model.data.ModelData modelData)` | member | - | `net/minecraft/client/resources/model/MultiPartBakedModel.java:95` |
| `UP-a1d8248b` | `net.minecraft.client.resources.model.SimpleBakedModel` | `renderTypes` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:107` |
| `UP-d80d5311` | `net.minecraft.client.resources.model.SimpleBakedModel` | `renderTypesFast` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:108` |
| `UP-d611ca80` | `net.minecraft.client.resources.model.SimpleBakedModel` | `blockRenderTypesFast` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:11` |
| `UP-ac56e0aa` | `net.minecraft.client.resources.model.SimpleBakedModel` | `renderTypes(net.minecraftforge.client.RenderTypeGroup renderTypes)` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:126` |
| `UP-18a6c5b5` | `net.minecraft.client.resources.model.SimpleBakedModel` | `itemRenderTypes` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:13` |
| `UP-1682b633` | `net.minecraft.client.resources.model.SimpleBakedModel` | `renderTypes(net.minecraftforge.client.RenderTypeGroup renderTypes,net.minecraftforge.client.RenderTypeGroup renderTypesFast)` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:137` |
| `UP-1c35373c` | `net.minecraft.client.resources.model.SimpleBakedModel` | `itemRenderTypesFast` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:15` |
| `UP-b159fded` | `net.minecraft.client.resources.model.SimpleBakedModel` | `fabulousItemRenderTypes` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:17` |
| `UP-6a894e12` | `net.minecraft.client.resources.model.SimpleBakedModel` | `isRenderingCutout` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:19` |
| `UP-cadd4a1d` | `net.minecraft.client.resources.model.SimpleBakedModel` | `SimpleBakedModel(List<BakedQuad> p_119489_,Map<Direction, List<BakedQuad>> p_119490_,boolean p_119491_,boolean p_119492_,boolean p_119493_,TextureAtlasSprite p_119494_,ItemTransforms p_119495_,ItemOverrides p_119496_)` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:23` |
| `UP-820bbe6e` | `net.minecraft.client.resources.model.SimpleBakedModel` | `SimpleBakedModel(List<BakedQuad> p_119489_,Map<Direction, List<BakedQuad>> p_119490_,boolean p_119491_,boolean p_119492_,boolean p_119493_,TextureAtlasSprite p_119494_,ItemTransforms p_119495_,ItemOverrides p_119496_,net.minecraftforge.client.RenderTypeGroup renderTypes)` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:29` |
| `UP-a8e98203` | `net.minecraft.client.resources.model.SimpleBakedModel` | `hasRenderTypes` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:53` |
| `UP-990dabc4` | `net.minecraft.client.resources.model.SimpleBakedModel` | `hasRenderTypesFast` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:54` |
| `UP-216b48f7` | `net.minecraft.client.resources.model.SimpleBakedModel` | `SOLID_BLOCK` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:68` |
| `UP-81ca6ea9` | `net.minecraft.client.resources.model.SimpleBakedModel` | `SOLID_BLOCK_ITEM` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:69` |
| `UP-3e4985b7` | `net.minecraft.client.resources.model.SimpleBakedModel` | `getRenderTypes(BlockState state,RandomSource rand,net.minecraftforge.client.model.data.ModelData data)` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:72` |
| `UP-a7756177` | `net.minecraft.client.resources.model.SimpleBakedModel` | `getRenderTypes(net.minecraft.world.item.ItemStack itemStack,boolean fabulous)` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:83` |
| `UP-ab595b86` | `net.minecraft.client.resources.model.SimpleBakedModel` | `blockRenderTypes` | member | - | `net/minecraft/client/resources/model/SimpleBakedModel.java:9` |
| `UP-e336a1aa` | `net.minecraft.client.resources.model.WeightedBakedModel` | `getQuads(@Nullable BlockState p_235058_,@Nullable Direction p_235059_,RandomSource p_235060_,net.minecraftforge.client.model.data.ModelData modelData,@Nullable net.minecraft.client.renderer.RenderType renderType)` | member | - | `net/minecraft/client/resources/model/WeightedBakedModel.java:19` |
| `UP-6712f340` | `net.minecraft.client.resources.model.WeightedBakedModel` | `useAmbientOcclusion(BlockState state)` | member | - | `net/minecraft/client/resources/model/WeightedBakedModel.java:30` |
| `UP-ae9875da` | `net.minecraft.client.resources.model.WeightedBakedModel` | `useAmbientOcclusion(BlockState state,net.minecraft.client.renderer.RenderType renderType)` | member | - | `net/minecraft/client/resources/model/WeightedBakedModel.java:35` |
| `UP-929c1115` | `net.minecraft.client.resources.model.WeightedBakedModel` | `getParticleIcon(net.minecraftforge.client.model.data.ModelData modelData)` | member | - | `net/minecraft/client/resources/model/WeightedBakedModel.java:47` |
| `UP-5d4f2e60` | `net.minecraft.client.resources.model.WeightedBakedModel` | `applyTransform(net.minecraft.world.item.ItemDisplayContext transformType,com.mojang.blaze3d.vertex.PoseStack poseStack,boolean applyLeftHandTransform)` | member | - | `net/minecraft/client/resources/model/WeightedBakedModel.java:56` |
| `UP-f2dbb661` | `net.minecraft.client.resources.model.WeightedBakedModel` | `getRenderTypes(BlockState state,RandomSource rand,net.minecraftforge.client.model.data.ModelData data)` | member | - | `net/minecraft/client/resources/model/WeightedBakedModel.java:61` |
| `UP-fafb5fbb` | `net.minecraft.client.server.LanServerPinger` | `inetaddress` | member | - | `net/minecraft/client/server/LanServerPinger.java:17` |
| `UP-2ce84cbc` | `net.minecraft.client.server.LanServerPinger` | `MULTICAST_GROUP` | member | - | `net/minecraft/client/server/LanServerPinger.java:8` |
| `UP-2f1682c2` | `net.minecraft.client.sounds.SoundEngine` | `soundinstance` | member | - | `net/minecraft/client/sounds/SoundEngine.java:33` |
| `UP-ebbc65c0` | `net.minecraft.commands.Commands` | `contextchain` | member | - | `net/minecraft/commands/Commands.java:36` |
| `UP-611ac641` | `net.minecraft.commands.arguments.EntityArgument` | `entityselectorparser` | member | - | `net/minecraft/commands/arguments/EntityArgument.java:8` |
| `UP-d8d006a7` | `net.minecraft.commands.arguments.ObjectiveArgument` | `scoreboard` | member | - | `net/minecraft/commands/arguments/ObjectiveArgument.java:8` |
| `UP-54ad83cd` | `net.minecraft.commands.arguments.ResourceLocationArgument` | `recipemanager` | member | - | `net/minecraft/commands/arguments/ResourceLocationArgument.java:17` |
| `UP-0326753a` | `net.minecraft.commands.arguments.ResourceLocationArgument` | `advancementholder` | member | - | `net/minecraft/commands/arguments/ResourceLocationArgument.java:8` |
| `UP-e38f97b2` | `net.minecraft.commands.arguments.TeamArgument` | `scoreboard` | member | - | `net/minecraft/commands/arguments/TeamArgument.java:8` |
| `UP-1b51d9a7` | `net.minecraft.commands.synchronization.ArgumentTypeInfos` | `registerByClass(Class<A> infoClass,I argumentTypeInfo)` | member | - | `net/minecraft/commands/synchronization/ArgumentTypeInfos.java:16` |
| `UP-f08ecce3` | `net.minecraft.core.Holder` | `getType()` | member | - | `net/minecraft/core/Holder.java:33` |
| `UP-fc4a4252` | `net.minecraft.core.HolderSet` | `invalidationCallbacks` | member | - | `net/minecraft/core/HolderSet.java:27` |
| `UP-ba7d088e` | `net.minecraft.core.HolderSet` | `addInvalidationListener(Runnable runnable)` | member | - | `net/minecraft/core/HolderSet.java:28` |
| `UP-f5a76c8a` | `net.minecraft.core.MappedRegistry` | `isIntrusive()` | member | - | `net/minecraft/core/MappedRegistry.java:44` |
| `UP-c952280d` | `net.minecraft.core.MappedRegistry` | `KNOWN` | member | - | `net/minecraft/core/MappedRegistry.java:48` |
| `UP-25d24531` | `net.minecraft.core.MappedRegistry` | `getKnownRegistries()` | member | - | `net/minecraft/core/MappedRegistry.java:49` |
| `UP-361fbd4b` | `net.minecraft.core.MappedRegistry` | `markKnown()` | member | - | `net/minecraft/core/MappedRegistry.java:53` |
| `UP-a3b26208` | `net.minecraft.core.MappedRegistry` | `unfreeze()` | member | - | `net/minecraft/core/MappedRegistry.java:59` |
| `UP-ece275b8` | `net.minecraft.core.RegistrySetBuilder` | `registrylookup` | member | - | `net/minecraft/core/RegistrySetBuilder.java:19` |
| `UP-c211dfa5` | `net.minecraft.core.RegistrySetBuilder` | `registrylookup1` | member | - | `net/minecraft/core/RegistrySetBuilder.java:27` |
| `UP-5a267771` | `net.minecraft.core.RegistrySetBuilder` | `lifecycle` | member | - | `net/minecraft/core/RegistrySetBuilder.java:28` |
| `UP-9f1ce56c` | `net.minecraft.core.RegistrySetBuilder` | `registryLookup(ResourceKey<? extends Registry<? extends S>> registry)` | member | - | `net/minecraft/core/RegistrySetBuilder.java:50` |
| `UP-4f9d3f03` | `net.minecraft.core.RegistrySetBuilder` | `getEntryKeys()` | member | - | `net/minecraft/core/RegistrySetBuilder.java:7` |
| `UP-6b0b6335` | `net.minecraft.core.dispenser.BoatDispenseItemBehavior` | `boat` | member | - | `net/minecraft/core/dispenser/BoatDispenseItemBehavior.java:7` |
| `UP-03ea42c4` | `net.minecraft.core.particles.BlockParticleOption` | `setPos(net.minecraft.core.BlockPos pos)` | member | - | `net/minecraft/core/particles/BlockParticleOption.java:10` |
| `UP-0efaf507` | `net.minecraft.core.particles.BlockParticleOption` | `pos` | member | - | `net/minecraft/core/particles/BlockParticleOption.java:9` |
| `UP-66187365` | `net.minecraft.data.DataGenerator` | `getProvidersView()` | member | - | `net/minecraft/data/DataGenerator.java:24` |
| `UP-fb457634` | `net.minecraft.data.DataGenerator` | `getPackOutput()` | member | - | `net/minecraft/data/DataGenerator.java:28` |
| `UP-448674d6` | `net.minecraft.data.DataGenerator` | `getPackOutput(String path)` | member | - | `net/minecraft/data/DataGenerator.java:32` |
| `UP-542147fe` | `net.minecraft.data.DataGenerator` | `addProvider(boolean run,DataProvider.Factory<T> factory)` | member | - | `net/minecraft/data/DataGenerator.java:36` |
| `UP-6d49a1af` | `net.minecraft.data.DataGenerator` | `addProvider(boolean run,T provider)` | member | - | `net/minecraft/data/DataGenerator.java:40` |
| `UP-dcaa9c4b` | `net.minecraft.data.DataGenerator` | `id` | member | - | `net/minecraft/data/DataGenerator.java:41` |
| `UP-91ce2cff` | `net.minecraft.data.DataGenerator` | `providersView` | member | - | `net/minecraft/data/DataGenerator.java:7` |
| `UP-09360b28` | `net.minecraft.data.HashCache` | `originalCaches` | member | - | `net/minecraft/data/HashCache.java:7` |
| `UP-4c98f10b` | `net.minecraft.data.Main` | `mod` | member | - | `net/minecraft/data/Main.java:10` |
| `UP-c0868345` | `net.minecraft.data.Main` | `flat` | member | - | `net/minecraft/data/Main.java:11` |
| `UP-fe08272d` | `net.minecraft.data.Main` | `assetIndex` | member | - | `net/minecraft/data/Main.java:12` |
| `UP-858bfeab` | `net.minecraft.data.Main` | `assetsDir` | member | - | `net/minecraft/data/Main.java:13` |
| `UP-c86e07c4` | `net.minecraft.data.Main` | `inputs` | member | - | `net/minecraft/data/Main.java:24` |
| `UP-bb12926a` | `net.minecraft.data.Main` | `existingPacks` | member | - | `net/minecraft/data/Main.java:25` |
| `UP-08779530` | `net.minecraft.data.Main` | `existingMods` | member | - | `net/minecraft/data/Main.java:26` |
| `UP-ab8746d4` | `net.minecraft.data.Main` | `mods` | member | - | `net/minecraft/data/Main.java:27` |
| `UP-15a00476` | `net.minecraft.data.Main` | `isFlat` | member | - | `net/minecraft/data/Main.java:28` |
| `UP-c784352d` | `net.minecraft.data.Main` | `existing` | member | - | `net/minecraft/data/Main.java:7` |
| `UP-1d7de4f6` | `net.minecraft.data.Main` | `existingMod` | member | - | `net/minecraft/data/Main.java:8` |
| `UP-aed63251` | `net.minecraft.data.loot.BlockLootSubProvider` | `getKnownBlocks()` | member | - | `net/minecraft/data/loot/BlockLootSubProvider.java:7` |
| `UP-ccecba30` | `net.minecraft.data.loot.EntityLootSubProvider` | `canHaveLootTable(EntityType<?> p_249029_)` | member | - | `net/minecraft/data/loot/EntityLootSubProvider.java:27` |
| `UP-2dfc91aa` | `net.minecraft.data.loot.EntityLootSubProvider` | `getKnownEntityTypes()` | member | - | `net/minecraft/data/loot/EntityLootSubProvider.java:7` |
| `UP-b6e812e4` | `net.minecraft.data.loot.LootTableProvider` | `getTables()` | member | - | `net/minecraft/data/loot/LootTableProvider.java:38` |
| `UP-d9bb972a` | `net.minecraft.data.loot.LootTableProvider` | `validate(net.minecraft.core.Registry<LootTable> map,ValidationContext validationcontext,ProblemReporter report)` | member | - | `net/minecraft/data/loot/LootTableProvider.java:42` |
| `UP-678916af` | `net.minecraft.data.recipes.RecipeProvider` | `registry()` | member | - | `net/minecraft/data/recipes/RecipeProvider.java:37` |
| `UP-8ead082e` | `net.minecraft.data.recipes.RecipeProvider` | `saveAdvancement(CachedOutput output,ResourceLocation advancementId,com.google.gson.JsonElement advancement)` | member | - | `net/minecraft/data/recipes/RecipeProvider.java:51` |
| `UP-cdf74212` | `net.minecraft.data.recipes.RecipeProvider` | `accept(ResourceLocation p_312383_,Recipe<?> p_312007_,@Nullable ResourceLocation advancementId,@Nullable com.google.gson.JsonElement advancement)` | member | - | `net/minecraft/data/recipes/RecipeProvider.java:8` |
| `UP-c62c9022` | `net.minecraft.data.registries.RegistriesDatapackGenerator` | `RegistriesDatapackGenerator(PackOutput p_256643_,CompletableFuture<HolderLookup.Provider> p_255780_,@org.jetbrains.annotations.Nullable java.util.Set<String> modIds)` | member | - | `net/minecraft/data/registries/RegistriesDatapackGenerator.java:13` |
| `UP-6b449258` | `net.minecraft.data.registries.RegistriesDatapackGenerator` | `getRegistryProvider()` | member | - | `net/minecraft/data/registries/RegistriesDatapackGenerator.java:20` |
| `UP-a1353308` | `net.minecraft.data.registries.RegistriesDatapackGenerator` | `namespacePredicate` | member | - | `net/minecraft/data/registries/RegistriesDatapackGenerator.java:7` |
| `UP-c53ccce3` | `net.minecraft.data.registries.VanillaRegistries` | `DATAPACK_REGISTRY_KEYS` | member | - | `net/minecraft/data/registries/VanillaRegistries.java:7` |
| `UP-f83cabc9` | `net.minecraft.data.tags.BannerPatternTagsProvider` | `BannerPatternTagsProvider(PackOutput p_256451_,CompletableFuture<HolderLookup.Provider> p_256420_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/BannerPatternTagsProvider.java:13` |
| `UP-e30984ae` | `net.minecraft.data.tags.BiomeTagsProvider` | `BiomeTagsProvider(PackOutput p_255800_,CompletableFuture<HolderLookup.Provider> p_256205_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/BiomeTagsProvider.java:7` |
| `UP-7b4b0581` | `net.minecraft.data.tags.CatVariantTagsProvider` | `CatVariantTagsProvider(PackOutput p_256547_,CompletableFuture<HolderLookup.Provider> p_256090_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/CatVariantTagsProvider.java:7` |
| `UP-bcd9c216` | `net.minecraft.data.tags.DamageTypeTagsProvider` | `DamageTypeTagsProvider(PackOutput p_270719_,CompletableFuture<HolderLookup.Provider> p_270256_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/DamageTypeTagsProvider.java:7` |
| `UP-7d46c2b4` | `net.minecraft.data.tags.EnchantmentTagsProvider` | `EnchantmentTagsProvider(PackOutput p_332794_,CompletableFuture<HolderLookup.Provider> p_331070_,FeatureFlagSet p_328046_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/EnchantmentTagsProvider.java:11` |
| `UP-38e4b1f8` | `net.minecraft.data.tags.EntityTypeTagsProvider` | `EntityTypeTagsProvider(PackOutput p_256095_,CompletableFuture<HolderLookup.Provider> p_256572_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/EntityTypeTagsProvider.java:7` |
| `UP-f33778d3` | `net.minecraft.data.tags.FlatLevelGeneratorPresetTagsProvider` | `FlatLevelGeneratorPresetTagsProvider(PackOutput p_256604_,CompletableFuture<HolderLookup.Provider> p_255962_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/FlatLevelGeneratorPresetTagsProvider.java:7` |
| `UP-5cdf6c93` | `net.minecraft.data.tags.FluidTagsProvider` | `FluidTagsProvider(PackOutput p_255941_,CompletableFuture<HolderLookup.Provider> p_256600_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/FluidTagsProvider.java:7` |
| `UP-f1bf7ed6` | `net.minecraft.data.tags.GameEventTagsProvider` | `GameEventTagsProvider(PackOutput p_256060_,CompletableFuture<HolderLookup.Provider> p_255621_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/GameEventTagsProvider.java:7` |
| `UP-92462c94` | `net.minecraft.data.tags.InstrumentTagsProvider` | `InstrumentTagsProvider(PackOutput p_256418_,CompletableFuture<HolderLookup.Provider> p_256038_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/InstrumentTagsProvider.java:7` |
| `UP-8b2031ec` | `net.minecraft.data.tags.IntrinsicHolderTagsProvider` | `IntrinsicHolderTagsProvider(PackOutput p_275304_,ResourceKey<? extends Registry<T>> p_275709_,CompletableFuture<HolderLookup.Provider> p_275227_,CompletableFuture<TagsProvider.TagLookup<T>> p_275311_,Function<T, ResourceKey<T>> p_275566_)` | member | - | `net/minecraft/data/tags/IntrinsicHolderTagsProvider.java:26` |
| `UP-caa42a32` | `net.minecraft.data.tags.IntrinsicHolderTagsProvider` | `getKey(T value)` | member | - | `net/minecraft/data/tags/IntrinsicHolderTagsProvider.java:69` |
| `UP-ee461029` | `net.minecraft.data.tags.IntrinsicHolderTagsProvider` | `IntrinsicHolderTagsProvider(PackOutput p_256164_,ResourceKey<? extends Registry<T>> p_256155_,CompletableFuture<HolderLookup.Provider> p_256488_,Function<T, ResourceKey<T>> p_256168_)` | member | - | `net/minecraft/data/tags/IntrinsicHolderTagsProvider.java:7` |
| `UP-fae1967f` | `net.minecraft.data.tags.ItemTagsProvider` | `ItemTagsProvider(PackOutput p_275204_,CompletableFuture<HolderLookup.Provider> p_275194_,CompletableFuture<TagsProvider.TagLookup<Item>> p_275207_,CompletableFuture<TagsProvider.TagLookup<Block>> p_275634_)` | member | - | `net/minecraft/data/tags/ItemTagsProvider.java:19` |
| `UP-ab015d28` | `net.minecraft.data.tags.PaintingVariantTagsProvider` | `PaintingVariantTagsProvider(PackOutput p_255750_,CompletableFuture<HolderLookup.Provider> p_256184_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/PaintingVariantTagsProvider.java:12` |
| `UP-72e144da` | `net.minecraft.data.tags.PoiTypeTagsProvider` | `PoiTypeTagsProvider(PackOutput p_256012_,CompletableFuture<HolderLookup.Provider> p_256617_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/PoiTypeTagsProvider.java:12` |
| `UP-05642422` | `net.minecraft.data.tags.StructureTagsProvider` | `StructureTagsProvider(PackOutput p_256522_,CompletableFuture<HolderLookup.Provider> p_256661_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/StructureTagsProvider.java:12` |
| `UP-085f2af9` | `net.minecraft.data.tags.TagsProvider` | `resourceType` | member | - | `net/minecraft/data/tags/TagsProvider.java:10` |
| `UP-8ce4feb4` | `net.minecraft.data.tags.TagsProvider` | `missing(TagEntry reference)` | member | - | `net/minecraft/data/tags/TagsProvider.java:126` |
| `UP-ba1c1fbb` | `net.minecraft.data.tags.TagsProvider` | `modid` | member | - | `net/minecraft/data/tags/TagsProvider.java:137` |
| `UP-72a01bc9` | `net.minecraft.data.tags.TagsProvider` | `TagAppender(TagBuilder p_256426_,String modid)` | member | - | `net/minecraft/data/tags/TagsProvider.java:143` |
| `UP-2048a8a7` | `net.minecraft.data.tags.TagsProvider` | `add(TagEntry tag)` | member | - | `net/minecraft/data/tags/TagsProvider.java:155` |
| `UP-d79c5280` | `net.minecraft.data.tags.TagsProvider` | `getInternalBuilder()` | member | - | `net/minecraft/data/tags/TagsProvider.java:160` |
| `UP-832cd968` | `net.minecraft.data.tags.TagsProvider` | `getModID()` | member | - | `net/minecraft/data/tags/TagsProvider.java:164` |
| `UP-2bf7c373` | `net.minecraft.data.tags.TagsProvider` | `TagsProvider(PackOutput p_256596_,ResourceKey<? extends Registry<T>> p_255886_,CompletableFuture<HolderLookup.Provider> p_256513_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/TagsProvider.java:21` |
| `UP-c5fc1fba` | `net.minecraft.data.tags.TagsProvider` | `TagsProvider(PackOutput p_275432_,ResourceKey<? extends Registry<T>> p_275476_,CompletableFuture<HolderLookup.Provider> p_275222_,CompletableFuture<TagsProvider.TagLookup<T>> p_275565_)` | member | - | `net/minecraft/data/tags/TagsProvider.java:28` |
| `UP-ba7edc9c` | `net.minecraft.data.tags.TagsProvider` | `getPath(ResourceLocation id)` | member | - | `net/minecraft/data/tags/TagsProvider.java:53` |
| `UP-c644c476` | `net.minecraft.data.tags.TagsProvider` | `registrylookup` | member | - | `net/minecraft/data/tags/TagsProvider.java:69` |
| `UP-1c2334f6` | `net.minecraft.data.tags.TagsProvider` | `modId` | member | - | `net/minecraft/data/tags/TagsProvider.java:7` |
| `UP-f51f0157` | `net.minecraft.data.tags.TagsProvider` | `list1` | member | - | `net/minecraft/data/tags/TagsProvider.java:84` |
| `UP-79b1a982` | `net.minecraft.data.tags.TagsProvider` | `existingFileHelper` | member | - | `net/minecraft/data/tags/TagsProvider.java:9` |
| `UP-ee1d73ee` | `net.minecraft.data.tags.TagsProvider` | `path` | member | - | `net/minecraft/data/tags/TagsProvider.java:94` |
| `UP-3691f7c5` | `net.minecraft.data.tags.WorldPresetTagsProvider` | `WorldPresetTagsProvider(PackOutput p_255701_,CompletableFuture<HolderLookup.Provider> p_255974_,String modId,@org.jetbrains.annotations.Nullable net.minecraftforge.common.data.ExistingFileHelper existingFileHelper)` | member | - | `net/minecraft/data/tags/WorldPresetTagsProvider.java:13` |
| `UP-e2303607` | `net.minecraft.gametest.framework.GameTestHelper` | `addCleanup(Consumer<Boolean> handler)` | member | - | `net/minecraft/gametest/framework/GameTestHelper.java:21` |
| `UP-ab4d24e3` | `net.minecraft.gametest.framework.GameTestHelper` | `testPassed(GameTestInfo info,GameTestRunner runner)` | member | - | `net/minecraft/gametest/framework/GameTestHelper.java:24` |
| `UP-ddb46e38` | `net.minecraft.gametest.framework.GameTestHelper` | `testFailed(GameTestInfo info,GameTestRunner runner)` | member | - | `net/minecraft/gametest/framework/GameTestHelper.java:29` |
| `UP-8e2d382d` | `net.minecraft.gametest.framework.GameTestRegistry` | `register(Method p_177504_,java.util.Set<String> allowed)` | member | - | `net/minecraft/gametest/framework/GameTestRegistry.java:22` |
| `UP-8163500b` | `net.minecraft.gametest.framework.GameTestRegistry` | `object` | member | - | `net/minecraft/gametest/framework/GameTestRegistry.java:46` |
| `UP-ee6efb7e` | `net.minecraft.gametest.framework.GameTestRegistry` | `s2` | member | - | `net/minecraft/gametest/framework/GameTestRegistry.java:60` |
| `UP-bdac9fb8` | `net.minecraft.gametest.framework.GameTestRegistry` | `s3` | member | - | `net/minecraft/gametest/framework/GameTestRegistry.java:61` |
| `UP-c3cea756` | `net.minecraft.gametest.framework.GameTestRegistry` | `s4` | member | - | `net/minecraft/gametest/framework/GameTestRegistry.java:62` |
| `UP-f09680ac` | `net.minecraft.gametest.framework.GameTestRegistry` | `object` | member | - | `net/minecraft/gametest/framework/GameTestRegistry.java:71` |
| `UP-f01996d5` | `net.minecraft.locale.Language` | `getLanguageData()` | member | - | `net/minecraft/locale/Language.java:19` |
| `UP-8e031d4f` | `net.minecraft.locale.Language` | `map` | member | - | `net/minecraft/locale/Language.java:8` |
| `UP-e708390f` | `net.minecraft.nbt.CompoundTag` | `builder()` | member | - | `net/minecraft/nbt/CompoundTag.java:7` |
| `UP-544c95b8` | `net.minecraft.network.CompressionEncoder` | `DISABLE_PACKET_DEBUG` | member | - | `net/minecraft/network/CompressionEncoder.java:7` |
| `UP-4e73889d` | `net.minecraft.network.CompressionEncoder` | `LOGGER` | member | - | `net/minecraft/network/CompressionEncoder.java:8` |
| `UP-51068ea6` | `net.minecraft.network.Connection` | `inboundProtocol` | member | - | `net/minecraft/network/Connection.java:10` |
| `UP-5e350889` | `net.minecraft.network.Connection` | `channel()` | member | - | `net/minecraft/network/Connection.java:104` |
| `UP-3da23835` | `net.minecraft.network.Connection` | `getProtocol()` | member | - | `net/minecraft/network/Connection.java:108` |
| `UP-af61573d` | `net.minecraft.network.Connection` | `getInboundProtocolInfo()` | member | - | `net/minecraft/network/Connection.java:112` |
| `UP-f1398544` | `net.minecraft.network.Connection` | `getOutputboundProtocolInfo()` | member | - | `net/minecraft/network/Connection.java:116` |
| `UP-523ea714` | `net.minecraft.network.Connection` | `activationHandler` | member | - | `net/minecraft/network/Connection.java:7` |
| `UP-2bfe8652` | `net.minecraft.network.Connection` | `packetLogger` | member | - | `net/minecraft/network/Connection.java:8` |
| `UP-9ffb3485` | `net.minecraft.network.Connection` | `outboundProtocol` | member | - | `net/minecraft/network/Connection.java:9` |
| `UP-61d43591` | `net.minecraft.network.FriendlyByteBuf` | `wrap(ByteBuf data)` | member | - | `net/minecraft/network/FriendlyByteBuf.java:8` |
| `UP-8f05503e` | `net.minecraft.network.RegistryFriendlyByteBuf` | `wrap(ByteBuf data)` | member | - | `net/minecraft/network/RegistryFriendlyByteBuf.java:8` |
| `UP-dbb525c6` | `net.minecraft.network.protocol.login.custom.DiscardedQueryAnswerPayload` | `DiscardedQueryAnswerPayload()` | member | - | `net/minecraft/network/protocol/login/custom/DiscardedQueryAnswerPayload.java:14` |
| `UP-969cd248` | `net.minecraft.network.protocol.login.custom.DiscardedQueryPayload` | `DiscardedQueryPayload(ResourceLocation id)` | member | - | `net/minecraft/network/protocol/login/custom/DiscardedQueryPayload.java:12` |
| `UP-8a75dae5` | `net.minecraft.network.protocol.status.ClientboundStatusResponsePacket` | `ClientboundStatusResponsePacket(ServerStatus status)` | member | - | `net/minecraft/network/protocol/status/ClientboundStatusResponsePacket.java:13` |
| `UP-da3937ec` | `net.minecraft.resources.DelegatingOps` | `ctx` | member | - | `net/minecraft/resources/DelegatingOps.java:17` |
| `UP-b3b0ea25` | `net.minecraft.resources.DelegatingOps` | `getContext(ResourceLocation rl)` | member | - | `net/minecraft/resources/DelegatingOps.java:20` |
| `UP-a2e0dded` | `net.minecraft.resources.DelegatingOps` | `withContext(ResourceLocation key,Object ctx)` | member | - | `net/minecraft/resources/DelegatingOps.java:29` |
| `UP-d6d5d053` | `net.minecraft.resources.HolderSetCodec` | `forgeDispatchCodec` | member | - | `net/minecraft/resources/HolderSetCodec.java:7` |
| `UP-611252d9` | `net.minecraft.resources.HolderSetCodec` | `combinedCodec` | member | - | `net/minecraft/resources/HolderSetCodec.java:8` |
| `UP-4328fbd5` | `net.minecraft.resources.RegistryDataLoader` | `getWorldGenAndDimensionStream()` | member | - | `net/minecraft/resources/RegistryDataLoader.java:16` |
| `UP-d7795cde` | `net.minecraft.resources.RegistryDataLoader` | `dataresult` | member | - | `net/minecraft/resources/RegistryDataLoader.java:69` |
| `UP-f57349f3` | `net.minecraft.resources.RegistryDataLoader` | `conditional` | member | - | `net/minecraft/resources/RegistryDataLoader.java:78` |
| `UP-fcf447e1` | `net.minecraft.resources.RegistryDataLoader` | `conditional` | member | - | `net/minecraft/resources/RegistryDataLoader.java:98` |
| `UP-4e15a895` | `net.minecraft.resources.RegistryOps` | `retrieveRegistryLookup(ResourceKey<? extends Registry<? extends E>> resourceKey)` | member | - | `net/minecraft/resources/RegistryOps.java:7` |
| `UP-8434e416` | `net.minecraft.resources.ResourceKey` | `equals(Object obj)` | member | - | `net/minecraft/resources/ResourceKey.java:20` |
| `UP-e8785051` | `net.minecraft.resources.ResourceKey` | `compareTo(ResourceKey<?> resourceKey)` | member | - | `net/minecraft/resources/ResourceKey.java:27` |
| `UP-bc0f98b6` | `net.minecraft.resources.ResourceKey` | `ret` | member | - | `net/minecraft/resources/ResourceKey.java:28` |
| `UP-f5e1290d` | `net.minecraft.resources.ResourceLocation` | `compareNamespaced(ResourceLocation o)` | member | - | `net/minecraft/resources/ResourceLocation.java:32` |
| `UP-d4ddc581` | `net.minecraft.resources.ResourceLocation` | `ret` | member | - | `net/minecraft/resources/ResourceLocation.java:33` |
| `UP-ee58d84e` | `net.minecraft.resources.ResourceLocation` | `fromNamespaceAndPath(String namespace,String path)` | member | - | `net/minecraft/resources/ResourceLocation.java:48` |
| `UP-c444aa2d` | `net.minecraft.resources.ResourceLocation` | `parse(String location)` | member | - | `net/minecraft/resources/ResourceLocation.java:53` |
| `UP-55f753b8` | `net.minecraft.resources.ResourceLocation` | `withDefaultNamespace(String path)` | member | - | `net/minecraft/resources/ResourceLocation.java:62` |
| `UP-8a662c92` | `net.minecraft.resources.ResourceLocation` | `bySeparator(String location,char separator)` | member | - | `net/minecraft/resources/ResourceLocation.java:67` |
| `UP-cbb24239` | `net.minecraft.resources.ResourceLocation` | `i` | member | - | `net/minecraft/resources/ResourceLocation.java:76` |
| `UP-3dd85e05` | `net.minecraft.resources.ResourceLocation` | `s` | member | - | `net/minecraft/resources/ResourceLocation.java:78` |
| `UP-1d4e37e7` | `net.minecraft.resources.ResourceLocation` | `s1` | member | - | `net/minecraft/resources/ResourceLocation.java:82` |
| `UP-4a2c9271` | `net.minecraft.server.Main` | `gametestEnabled` | member | - | `net/minecraft/server/Main.java:10` |
| `UP-b096597b` | `net.minecraft.server.Main` | `dedicatedserver1` | member | - | `net/minecraft/server/Main.java:104` |
| `UP-607926ba` | `net.minecraft.server.Main` | `path2` | member | - | `net/minecraft/server/Main.java:23` |
| `UP-4067e659` | `net.minecraft.server.Main` | `eula` | member | - | `net/minecraft/server/Main.java:24` |
| `UP-b760e6a2` | `net.minecraft.server.Main` | `spawnPosOpt` | member | - | `net/minecraft/server/Main.java:9` |
| `UP-64733aac` | `net.minecraft.server.MinecraftServer` | `tickStart` | member | - | `net/minecraft/server/MinecraftServer.java:128` |
| `UP-6837e32c` | `net.minecraft.server.MinecraftServer` | `GSON` | member | - | `net/minecraft/server/MinecraftServer.java:200` |
| `UP-8a5e6b0e` | `net.minecraft.server.MinecraftServer` | `resetStatusCache(ServerStatus status)` | member | - | `net/minecraft/server/MinecraftServer.java:202` |
| `UP-08563cd0` | `net.minecraft.server.MinecraftServer` | `getStatusJson()` | member | - | `net/minecraft/server/MinecraftServer.java:206` |
| `UP-193325ef` | `net.minecraft.server.MinecraftServer` | `perWorldTickTimes` | member | - | `net/minecraft/server/MinecraftServer.java:210` |
| `UP-41e17eee` | `net.minecraft.server.MinecraftServer` | `getTickTime(ResourceKey<Level> dim)` | member | - | `net/minecraft/server/MinecraftServer.java:212` |
| `UP-4eeb3019` | `net.minecraft.server.MinecraftServer` | `forgeGetWorldMap()` | member | - | `net/minecraft/server/MinecraftServer.java:217` |
| `UP-b10cbab8` | `net.minecraft.server.MinecraftServer` | `worldArrayMarker` | member | - | `net/minecraft/server/MinecraftServer.java:221` |
| `UP-fcd17bb9` | `net.minecraft.server.MinecraftServer` | `worldArrayLast` | member | - | `net/minecraft/server/MinecraftServer.java:222` |
| `UP-d15172c2` | `net.minecraft.server.MinecraftServer` | `worldArray` | member | - | `net/minecraft/server/MinecraftServer.java:223` |
| `UP-c267c556` | `net.minecraft.server.MinecraftServer` | `markWorldsDirty()` | member | - | `net/minecraft/server/MinecraftServer.java:226` |
| `UP-f277d905` | `net.minecraft.server.MinecraftServer` | `getWorldArray()` | member | - | `net/minecraft/server/MinecraftServer.java:230` |
| `UP-67fd9cdb` | `net.minecraft.server.MinecraftServer` | `getServerResources()` | member | - | `net/minecraft/server/MinecraftServer.java:238` |
| `UP-c3d24f0b` | `net.minecraft.server.MinecraftServer` | `thread` | member | - | `net/minecraft/server/MinecraftServer.java:8` |
| `UP-7d67cd97` | `net.minecraft.server.ReloadableServerResources` | `getConditionContext()` | member | - | `net/minecraft/server/ReloadableServerResources.java:55` |
| `UP-047fc53d` | `net.minecraft.server.ReloadableServerResources` | `context` | member | - | `net/minecraft/server/ReloadableServerResources.java:7` |
| `UP-d1537f9c` | `net.minecraft.server.ServerAdvancementManager` | `ServerAdvancementManager(HolderLookup.Provider p_336198_,net.minecraftforge.common.crafting.conditions.ICondition.IContext context)` | member | - | `net/minecraft/server/ServerAdvancementManager.java:15` |
| `UP-faaa6e75` | `net.minecraft.server.ServerAdvancementManager` | `advancement` | member | - | `net/minecraft/server/ServerAdvancementManager.java:32` |
| `UP-283019d8` | `net.minecraft.server.advancements.AdvancementVisibilityEvaluator` | `isVisible(AdvancementNode advancement,Predicate<AdvancementNode> test)` | member | - | `net/minecraft/server/advancements/AdvancementVisibilityEvaluator.java:7` |
| `UP-6436b7a2` | `net.minecraft.server.advancements.AdvancementVisibilityEvaluator` | `stack` | member | - | `net/minecraft/server/advancements/AdvancementVisibilityEvaluator.java:8` |
| `UP-5dbc9baf` | `net.minecraft.server.commands.TeleportCommand` | `event` | member | - | `net/minecraft/server/commands/TeleportCommand.java:7` |
| `UP-ad7f2d60` | `net.minecraft.server.dedicated.DedicatedServer` | `dediLanPinger` | member | - | `net/minecraft/server/dedicated/DedicatedServer.java:8` |
| `UP-0828d83c` | `net.minecraft.server.gui.MinecraftServerGui` | `latch` | member | - | `net/minecraft/server/gui/MinecraftServerGui.java:7` |
| `UP-949ad840` | `net.minecraft.server.level.DistanceManager` | `addRegionTicket(TicketType<T> p_140841_,ChunkPos p_140842_,int p_140843_,T p_140844_,boolean forceTicks)` | member | - | `net/minecraft/server/level/DistanceManager.java:46` |
| `UP-a83e8a73` | `net.minecraft.server.level.DistanceManager` | `ticket` | member | - | `net/minecraft/server/level/DistanceManager.java:47` |
| `UP-6b643e13` | `net.minecraft.server.level.DistanceManager` | `removeRegionTicket(TicketType<T> p_140850_,ChunkPos p_140851_,int p_140852_,T p_140853_,boolean forceTicks)` | member | - | `net/minecraft/server/level/DistanceManager.java:58` |
| `UP-05a57ca4` | `net.minecraft.server.level.DistanceManager` | `ticket` | member | - | `net/minecraft/server/level/DistanceManager.java:59` |
| `UP-f4f3c51c` | `net.minecraft.server.level.DistanceManager` | `shouldForceTicks(long chunkPos)` | member | - | `net/minecraft/server/level/DistanceManager.java:69` |
| `UP-099bf97b` | `net.minecraft.server.level.DistanceManager` | `forcedTickets` | member | - | `net/minecraft/server/level/DistanceManager.java:7` |
| `UP-bb165a77` | `net.minecraft.server.level.DistanceManager` | `tickets` | member | - | `net/minecraft/server/level/DistanceManager.java:70` |
| `UP-36bf7e1e` | `net.minecraft.server.level.ServerChunkCache` | `addRegionTicket(TicketType<T> p_8388_,ChunkPos p_8389_,int p_8390_,T p_8391_,boolean forceTicks)` | member | - | `net/minecraft/server/level/ServerChunkCache.java:31` |
| `UP-72afd999` | `net.minecraft.server.level.ServerChunkCache` | `removeRegionTicket(TicketType<T> p_8439_,ChunkPos p_8440_,int p_8441_,T p_8442_,boolean forceTicks)` | member | - | `net/minecraft/server/level/ServerChunkCache.java:40` |
| `UP-225604b4` | `net.minecraft.server.level.ServerLevel` | `capabilityData` | member | - | `net/minecraft/server/level/ServerLevel.java:13` |
| `UP-88c9b01c` | `net.minecraft.server.level.ServerLevel` | `directions` | member | - | `net/minecraft/server/level/ServerLevel.java:178` |
| `UP-b06e373f` | `net.minecraft.server.level.ServerLevel` | `getPartEntities()` | member | - | `net/minecraft/server/level/ServerLevel.java:191` |
| `UP-b470857e` | `net.minecraft.server.level.ServerLevel` | `initCapabilities()` | member | - | `net/minecraft/server/level/ServerLevel.java:24` |
| `UP-f92416f6` | `net.minecraft.server.level.ServerLevel` | `j` | member | - | `net/minecraft/server/level/ServerLevel.java:36` |
| `UP-24b47d48` | `net.minecraft.server.level.ServerLevel` | `flag1` | member | - | `net/minecraft/server/level/ServerLevel.java:47` |
| `UP-3daa6888` | `net.minecraft.server.level.ServerLevel` | `dragonParts` | member | - | `net/minecraft/server/level/ServerLevel.java:8` |
| `UP-0b0432d2` | `net.minecraft.server.level.ServerPlayer` | `old` | member | - | `net/minecraft/server/level/ServerPlayer.java:127` |
| `UP-a33a80f9` | `net.minecraft.server.level.ServerPlayer` | `selected` | member | - | `net/minecraft/server/level/ServerPlayer.java:216` |
| `UP-9549c8be` | `net.minecraft.server.level.ServerPlayer` | `getLanguage()` | member | - | `net/minecraft/server/level/ServerPlayer.java:236` |
| `UP-e7e0dc28` | `net.minecraft.server.level.ServerPlayer` | `tabListHeader` | member | - | `net/minecraft/server/level/ServerPlayer.java:240` |
| `UP-23c4a648` | `net.minecraft.server.level.ServerPlayer` | `tabListFooter` | member | - | `net/minecraft/server/level/ServerPlayer.java:241` |
| `UP-915512f9` | `net.minecraft.server.level.ServerPlayer` | `getTabListHeader()` | member | - | `net/minecraft/server/level/ServerPlayer.java:243` |
| `UP-916cc572` | `net.minecraft.server.level.ServerPlayer` | `setTabListHeader(final Component header)` | member | - | `net/minecraft/server/level/ServerPlayer.java:252` |
| `UP-03f785c3` | `net.minecraft.server.level.ServerPlayer` | `getTabListFooter()` | member | - | `net/minecraft/server/level/ServerPlayer.java:256` |
| `UP-6227df4b` | `net.minecraft.server.level.ServerPlayer` | `changeDimension(ServerLevel p_9180_,net.minecraftforge.common.util.ITeleporter teleporter)` | member | - | `net/minecraft/server/level/ServerPlayer.java:26` |
| `UP-dec0b578` | `net.minecraft.server.level.ServerPlayer` | `setTabListFooter(final Component footer)` | member | - | `net/minecraft/server/level/ServerPlayer.java:265` |
| `UP-5eebcf39` | `net.minecraft.server.level.ServerPlayer` | `setTabListHeaderFooter(final Component header,final Component footer)` | member | - | `net/minecraft/server/level/ServerPlayer.java:275` |
| `UP-9fa56de8` | `net.minecraft.server.level.ServerPlayer` | `hasTabListName` | member | - | `net/minecraft/server/level/ServerPlayer.java:288` |
| `UP-884080a2` | `net.minecraft.server.level.ServerPlayer` | `tabListDisplayName` | member | - | `net/minecraft/server/level/ServerPlayer.java:289` |
| `UP-195087df` | `net.minecraft.server.level.ServerPlayer` | `refreshTabListName()` | member | - | `net/minecraft/server/level/ServerPlayer.java:293` |
| `UP-31d795af` | `net.minecraft.server.level.ServerPlayer` | `oldName` | member | - | `net/minecraft/server/level/ServerPlayer.java:294` |
| `UP-6a878b91` | `net.minecraft.server.level.ServerPlayer` | `portalinfo` | member | - | `net/minecraft/server/level/ServerPlayer.java:43` |
| `UP-9154e6da` | `net.minecraft.server.level.ServerPlayer` | `PERSISTED_NBT_TAG` | member | - | `net/minecraft/server/level/ServerPlayer.java:9` |
| `UP-8d1f9a18` | `net.minecraft.server.level.ServerPlayerGameMode` | `useoncontext` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:112` |
| `UP-ddd3969b` | `net.minecraft.server.level.ServerPlayerGameMode` | `result` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:114` |
| `UP-6358043a` | `net.minecraft.server.level.ServerPlayerGameMode` | `exp` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:27` |
| `UP-2f1a1227` | `net.minecraft.server.level.ServerPlayerGameMode` | `blockstate` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:47` |
| `UP-a58eab00` | `net.minecraft.server.level.ServerPlayerGameMode` | `flag1` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:61` |
| `UP-603ba4fe` | `net.minecraft.server.level.ServerPlayerGameMode` | `removeBlock(BlockPos p_180235_1_,boolean canHarvest)` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:77` |
| `UP-af6141a0` | `net.minecraft.server.level.ServerPlayerGameMode` | `state` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:78` |
| `UP-1d603263` | `net.minecraft.server.level.ServerPlayerGameMode` | `removed` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:79` |
| `UP-dbbb5b37` | `net.minecraft.server.level.ServerPlayerGameMode` | `cancelResult` | member | - | `net/minecraft/server/level/ServerPlayerGameMode.java:91` |
| `UP-575a1d8a` | `net.minecraft.server.level.Ticket` | `Ticket(TicketType<T> p_9425_,int p_9426_,T p_9427_,boolean forceTicks)` | member | - | `net/minecraft/server/level/Ticket.java:14` |
| `UP-5e896452` | `net.minecraft.server.level.Ticket` | `isForceTicks()` | member | - | `net/minecraft/server/level/Ticket.java:50` |
| `UP-b3402fa1` | `net.minecraft.server.level.Ticket` | `forceTicks` | member | - | `net/minecraft/server/level/Ticket.java:7` |
| `UP-803b4029` | `net.minecraft.server.network.ServerCommonPacketListenerImpl` | `getConnection()` | member | - | `net/minecraft/server/network/ServerCommonPacketListenerImpl.java:17` |
| `UP-695fbec9` | `net.minecraft.server.network.ServerConfigurationPacketListenerImpl` | `taskContext` | member | - | `net/minecraft/server/network/ServerConfigurationPacketListenerImpl.java:15` |
| `UP-8f4ec2aa` | `net.minecraft.server.network.ServerConfigurationPacketListenerImpl` | `vanillaStart()` | member | - | `net/minecraft/server/network/ServerConfigurationPacketListenerImpl.java:30` |
| `UP-bb239d6f` | `net.minecraft.server.network.ServerConfigurationPacketListenerImpl` | `startConfiguration()` | member | - | `net/minecraft/server/network/ServerConfigurationPacketListenerImpl.java:35` |
| `UP-db5a4f4b` | `net.minecraft.server.network.ServerConfigurationPacketListenerImpl` | `VANILLA_START` | member | - | `net/minecraft/server/network/ServerConfigurationPacketListenerImpl.java:7` |
| `UP-980a6ba3` | `net.minecraft.server.network.ServerConnectionListener` | `channelpipeline` | member | - | `net/minecraft/server/network/ServerConnectionListener.java:32` |
| `UP-9225c968` | `net.minecraft.server.network.ServerConnectionListener` | `READ_TIMEOUT` | member | - | `net/minecraft/server/network/ServerConnectionListener.java:7` |
| `UP-b021c8f3` | `net.minecraft.server.network.ServerGamePacketListenerImpl` | `component` | member | - | `net/minecraft/server/network/ServerGamePacketListenerImpl.java:22` |
| `UP-2549a4e2` | `net.minecraft.server.network.ServerLoginPacketListenerImpl` | `getAuthenticatedProfile()` | member | - | `net/minecraft/server/network/ServerLoginPacketListenerImpl.java:27` |
| `UP-428ce7e4` | `net.minecraft.server.network.ServerLoginPacketListenerImpl` | `thread` | member | - | `net/minecraft/server/network/ServerLoginPacketListenerImpl.java:8` |
| `UP-92f62711` | `net.minecraft.server.network.ServerStatusPacketListenerImpl` | `ServerStatusPacketListenerImpl(ServerStatus p_272864_,Connection p_273586_,@org.jetbrains.annotations.Nullable String statusCache)` | member | - | `net/minecraft/server/network/ServerStatusPacketListenerImpl.java:15` |
| `UP-bc03114a` | `net.minecraft.server.packs.AbstractPackResources` | `toString()` | member | - | `net/minecraft/server/packs/AbstractPackResources.java:9` |
| `UP-352c3bf2` | `net.minecraft.server.packs.repository.Pack` | `isHidden()` | member | - | `net/minecraft/server/packs/repository/Pack.java:32` |
| `UP-71843938` | `net.minecraft.server.packs.repository.Pack` | `Metadata(Component description,PackCompatibility compatibility,FeatureFlagSet requestedFeatures,List<String> overlays,boolean isHidden)` | member | - | `net/minecraft/server/packs/repository/Pack.java:44` |
| `UP-1362473a` | `net.minecraft.server.packs.repository.Pack` | `Metadata(Component description,PackCompatibility compatibility,FeatureFlagSet requestedFeatures,List<String> overlays)` | member | - | `net/minecraft/server/packs/repository/Pack.java:45` |
| `UP-8be1907a` | `net.minecraft.server.packs.repository.PackDetector` | `detectPackResources(Path p_298083_,List<ForbiddenSymlinkInfo> p_297322_,boolean requireMeta)` | member | - | `net/minecraft/server/packs/repository/PackDetector.java:10` |
| `UP-f2cb5686` | `net.minecraft.server.packs.repository.PackRepository` | `addPackFinder(RepositorySource packFinder)` | member | - | `net/minecraft/server/packs/repository/PackRepository.java:18` |
| `UP-23640c53` | `net.minecraft.server.packs.resources.FallbackResourceManager` | `pack` | member | - | `net/minecraft/server/packs/resources/FallbackResourceManager.java:9` |
| `UP-90e9c926` | `net.minecraft.server.packs.resources.ReloadableResourceManager` | `registerReloadListenerIfNotPresent(PreparableReloadListener listener)` | member | - | `net/minecraft/server/packs/resources/ReloadableResourceManager.java:8` |
| `UP-98adf2df` | `net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener` | `getPreparedPath(ResourceLocation rl)` | member | - | `net/minecraft/server/packs/resources/SimpleJsonResourceReloadListener.java:8` |
| `UP-24b713f0` | `net.minecraft.server.players.PlayerList` | `playersView` | member | - | `net/minecraft/server/players/PlayerList.java:7` |
| `UP-3dce51d8` | `net.minecraft.server.rcon.thread.RconClient` | `data` | member | - | `net/minecraft/server/rcon/thread/RconClient.java:16` |
| `UP-3f7e7945` | `net.minecraft.stats.RecipeBookSettings` | `addTagsForType(RecipeBookType type,String openTag,String filteringTag)` | member | - | `net/minecraft/stats/RecipeBookSettings.java:28` |
| `UP-b597b0ce` | `net.minecraft.tags.BlockTags` | `create(ResourceLocation name)` | member | - | `net/minecraft/tags/BlockTags.java:8` |
| `UP-844f076c` | `net.minecraft.tags.FluidTags` | `create(ResourceLocation name)` | member | - | `net/minecraft/tags/FluidTags.java:8` |
| `UP-52c9d7d2` | `net.minecraft.tags.ItemTags` | `create(final ResourceLocation name)` | member | - | `net/minecraft/tags/ItemTags.java:8` |
| `UP-c01972cc` | `net.minecraft.tags.TagBuilder` | `removeEntries` | member | - | `net/minecraft/tags/TagBuilder.java:20` |
| `UP-0a19a56a` | `net.minecraft.tags.TagBuilder` | `replace` | member | - | `net/minecraft/tags/TagBuilder.java:21` |
| `UP-3000f078` | `net.minecraft.tags.TagBuilder` | `remove(TagEntry entry)` | member | - | `net/minecraft/tags/TagBuilder.java:28` |
| `UP-df93e446` | `net.minecraft.tags.TagBuilder` | `replace(boolean value)` | member | - | `net/minecraft/tags/TagBuilder.java:34` |
| `UP-8ed67ca5` | `net.minecraft.tags.TagBuilder` | `isReplace()` | member | - | `net/minecraft/tags/TagBuilder.java:40` |
| `UP-a44cd64f` | `net.minecraft.tags.TagEntry` | `isRequired()` | member | - | `net/minecraft/tags/TagEntry.java:11` |
| `UP-bc4f2dc6` | `net.minecraft.tags.TagEntry` | `isTag()` | member | - | `net/minecraft/tags/TagEntry.java:15` |
| `UP-e7b49cab` | `net.minecraft.tags.TagEntry` | `getId()` | member | - | `net/minecraft/tags/TagEntry.java:7` |
| `UP-634d3d55` | `net.minecraft.tags.TagFile` | `TagFile(List<TagEntry> entries,boolean replace)` | member | - | `net/minecraft/tags/TagFile.java:19` |
| `UP-1fe8f550` | `net.minecraft.tags.TagFile` | `TagFile(List<TagEntry> entries,boolean replace,List<TagEntry> remove)` | member | - | `net/minecraft/tags/TagFile.java:8` |
| `UP-0402b35a` | `net.minecraft.tags.TagLoader` | `EntryWithSource(TagEntry entry,String source,boolean remove)` | member | - | `net/minecraft/tags/TagLoader.java:47` |
| `UP-e4f740b6` | `net.minecraft.tags.TagLoader` | `EntryWithSource(TagEntry entry,String source)` | member | - | `net/minecraft/tags/TagLoader.java:48` |
| `UP-100b26de` | `net.minecraft.world.effect.MobEffect` | `effectRenderer` | member | - | `net/minecraft/world/effect/MobEffect.java:33` |
| `UP-8e47082a` | `net.minecraft.world.effect.MobEffect` | `getEffectRendererInternal()` | member | - | `net/minecraft/world/effect/MobEffect.java:39` |
| `UP-563bd0ae` | `net.minecraft.world.effect.MobEffect` | `initClient()` | member | - | `net/minecraft/world/effect/MobEffect.java:43` |
| `UP-c94d0e5c` | `net.minecraft.world.effect.MobEffect` | `initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientMobEffectExtensions> consumer)` | member | - | `net/minecraft/world/effect/MobEffect.java:52` |
| `UP-8f938783` | `net.minecraft.world.entity.Entity` | `playCombinationStepSounds(BlockState p_277472_,BlockState p_277630_,BlockPos primaryPos,BlockPos secondaryPos)` | member | - | `net/minecraft/world/entity/Entity.java:106` |
| `UP-3c559039` | `net.minecraft.world.entity.Entity` | `soundtype` | member | - | `net/minecraft/world/entity/Entity.java:107` |
| `UP-53209df3` | `net.minecraft.world.entity.Entity` | `playMuffledStepSound(BlockState p_283110_,BlockPos pos)` | member | - | `net/minecraft/world/entity/Entity.java:115` |
| `UP-d52105e3` | `net.minecraft.world.entity.Entity` | `soundtype` | member | - | `net/minecraft/world/entity/Entity.java:116` |
| `UP-23b26d69` | `net.minecraft.world.entity.Entity` | `soundtype` | member | - | `net/minecraft/world/entity/Entity.java:122` |
| `UP-d5357e00` | `net.minecraft.world.entity.Entity` | `updateFluidHeight` | member | - | `net/minecraft/world/entity/Entity.java:153` |
| `UP-61ed5cea` | `net.minecraft.world.entity.Entity` | `caps` | member | - | `net/minecraft/world/entity/Entity.java:231` |
| `UP-9cbea1c8` | `net.minecraft.world.entity.Entity` | `changeDimension(ServerLevel p_20118_,net.minecraftforge.common.util.ITeleporter teleporter)` | member | - | `net/minecraft/world/entity/Entity.java:326` |
| `UP-77639352` | `net.minecraft.world.entity.Entity` | `portalinfo` | member | - | `net/minecraft/world/entity/Entity.java:333` |
| `UP-15988121` | `net.minecraft.world.entity.Entity` | `updateFluidHeightAndDoFluidPushing(Predicate<FluidState> shouldUpdate)` | member | - | `net/minecraft/world/entity/Entity.java:383` |
| `UP-07a131cd` | `net.minecraft.world.entity.Entity` | `fluidType` | member | - | `net/minecraft/world/entity/Entity.java:402` |
| `UP-caf1bc42` | `net.minecraft.world.entity.Entity` | `hasExtraSpawnData` | member | - | `net/minecraft/world/entity/Entity.java:480` |
| `UP-d91ecb5b` | `net.minecraft.world.entity.Entity` | `canUpdate` | member | - | `net/minecraft/world/entity/Entity.java:504` |
| `UP-c24fcb4c` | `net.minecraft.world.entity.Entity` | `canUpdate(boolean value)` | member | - | `net/minecraft/world/entity/Entity.java:506` |
| `UP-ef412fe1` | `net.minecraft.world.entity.Entity` | `canUpdate()` | member | - | `net/minecraft/world/entity/Entity.java:511` |
| `UP-fdfa8300` | `net.minecraft.world.entity.Entity` | `captureDrops` | member | - | `net/minecraft/world/entity/Entity.java:515` |
| `UP-031c0883` | `net.minecraft.world.entity.Entity` | `captureDrops()` | member | - | `net/minecraft/world/entity/Entity.java:517` |
| `UP-92f89938` | `net.minecraft.world.entity.Entity` | `captureDrops(java.util.Collection<ItemEntity> value)` | member | - | `net/minecraft/world/entity/Entity.java:522` |
| `UP-b1ff0848` | `net.minecraft.world.entity.Entity` | `ret` | member | - | `net/minecraft/world/entity/Entity.java:523` |
| `UP-59afa63c` | `net.minecraft.world.entity.Entity` | `persistentData` | member | - | `net/minecraft/world/entity/Entity.java:528` |
| `UP-adec464f` | `net.minecraft.world.entity.Entity` | `getPersistentData()` | member | - | `net/minecraft/world/entity/Entity.java:530` |
| `UP-cec2b493` | `net.minecraft.world.entity.Entity` | `canTrample(BlockState state,BlockPos pos,float fallDistance)` | member | - | `net/minecraft/world/entity/Entity.java:537` |
| `UP-cef7ff62` | `net.minecraft.world.entity.Entity` | `isAddedToWorld` | member | - | `net/minecraft/world/entity/Entity.java:549` |
| `UP-f07caf8b` | `net.minecraft.world.entity.Entity` | `revive()` | member | - | `net/minecraft/world/entity/Entity.java:561` |
| `UP-a29acfbb` | `net.minecraft.world.entity.Entity` | `forgeFluidTypeHeight` | member | - | `net/minecraft/world/entity/Entity.java:566` |
| `UP-31f74691` | `net.minecraft.world.entity.Entity` | `forgeFluidTypeOnEyes` | member | - | `net/minecraft/world/entity/Entity.java:567` |
| `UP-838ae34e` | `net.minecraft.world.entity.Entity` | `setFluidTypeHeight(net.minecraftforge.fluids.FluidType type,double height)` | member | - | `net/minecraft/world/entity/Entity.java:568` |
| `UP-d400101b` | `net.minecraft.world.entity.Entity` | `getFluidTypeHeight(net.minecraftforge.fluids.FluidType type)` | member | - | `net/minecraft/world/entity/Entity.java:573` |
| `UP-82e2482a` | `net.minecraft.world.entity.Entity` | `isInFluidType(java.util.function.BiPredicate<net.minecraftforge.fluids.FluidType, Double> predicate,boolean forAllTypes)` | member | - | `net/minecraft/world/entity/Entity.java:578` |
| `UP-22487925` | `net.minecraft.world.entity.Entity` | `isInFluidType()` | member | - | `net/minecraft/world/entity/Entity.java:584` |
| `UP-f87e57bb` | `net.minecraft.world.entity.Entity` | `getEyeInFluidType()` | member | - | `net/minecraft/world/entity/Entity.java:589` |
| `UP-74078e06` | `net.minecraft.world.entity.Entity` | `getMaxHeightFluidType()` | member | - | `net/minecraft/world/entity/Entity.java:594` |
| `UP-54ca3604` | `net.minecraft.world.entity.EntityType` | `customClientFactory` | member | - | `net/minecraft/world/entity/EntityType.java:10` |
| `UP-e0ccfc1a` | `net.minecraft.world.entity.EntityType` | `setUpdateInterval(int interval)` | member | - | `net/minecraft/world/entity/EntityType.java:102` |
| `UP-977ba5cd` | `net.minecraft.world.entity.EntityType` | `setTrackingRange(int range)` | member | - | `net/minecraft/world/entity/EntityType.java:107` |
| `UP-466bee46` | `net.minecraft.world.entity.EntityType` | `setShouldReceiveVelocityUpdates(boolean value)` | member | - | `net/minecraft/world/entity/EntityType.java:112` |
| `UP-fe4d00ac` | `net.minecraft.world.entity.EntityType` | `setCustomClientFactory(java.util.function.BiFunction<net.minecraftforge.network.packets.SpawnEntity, Level, T> customClientFactory)` | member | - | `net/minecraft/world/entity/EntityType.java:121` |
| `UP-e10da7d3` | `net.minecraft.world.entity.EntityType` | `EntityType(EntityType.EntityFactory<T> p_273268_,MobCategory p_272918_,boolean p_273417_,boolean p_273389_,boolean p_273556_,boolean p_272654_,ImmutableSet<Block> p_273631_,EntityDimensions p_272946_,float p_332711_,int p_272895_,int p_273451_,FeatureFlagSet p_273518_)` | member | - | `net/minecraft/world/entity/EntityType.java:19` |
| `UP-0fdb7bd6` | `net.minecraft.world.entity.EntityType` | `defaultTrackingRangeSupplier()` | member | - | `net/minecraft/world/entity/EntityType.java:54` |
| `UP-45f3aa78` | `net.minecraft.world.entity.EntityType` | `defaultUpdateIntervalSupplier()` | member | - | `net/minecraft/world/entity/EntityType.java:62` |
| `UP-5c560f9a` | `net.minecraft.world.entity.EntityType` | `velocityUpdateSupplier` | member | - | `net/minecraft/world/entity/EntityType.java:7` |
| `UP-e34bc7c5` | `net.minecraft.world.entity.EntityType` | `defaultVelocitySupplier()` | member | - | `net/minecraft/world/entity/EntityType.java:70` |
| `UP-12fa54eb` | `net.minecraft.world.entity.EntityType` | `customClientSpawn(net.minecraftforge.network.packets.SpawnEntity packet,Level world)` | member | - | `net/minecraft/world/entity/EntityType.java:78` |
| `UP-8503582d` | `net.minecraft.world.entity.EntityType` | `trackingRangeSupplier` | member | - | `net/minecraft/world/entity/EntityType.java:8` |
| `UP-cff2686f` | `net.minecraft.world.entity.EntityType` | `updateIntervalSupplier` | member | - | `net/minecraft/world/entity/EntityType.java:9` |
| `UP-1a727930` | `net.minecraft.world.entity.EntityType` | `velocityUpdateSupplier` | member | - | `net/minecraft/world/entity/EntityType.java:91` |
| `UP-bfbe50a9` | `net.minecraft.world.entity.EntityType` | `trackingRangeSupplier` | member | - | `net/minecraft/world/entity/EntityType.java:92` |
| `UP-30780d17` | `net.minecraft.world.entity.EntityType` | `updateIntervalSupplier` | member | - | `net/minecraft/world/entity/EntityType.java:93` |
| `UP-029a7170` | `net.minecraft.world.entity.EntityType` | `customClientFactory` | member | - | `net/minecraft/world/entity/EntityType.java:94` |
| `UP-3bcd4f8d` | `net.minecraft.world.entity.ExperienceOrb` | `i` | member | - | `net/minecraft/world/entity/ExperienceOrb.java:34` |
| `UP-3553f547` | `net.minecraft.world.entity.ExperienceOrb` | `pos` | member | - | `net/minecraft/world/entity/ExperienceOrb.java:8` |
| `UP-f3df0277` | `net.minecraft.world.entity.FlyingMob` | `ground` | member | - | `net/minecraft/world/entity/FlyingMob.java:7` |
| `UP-dbe27230` | `net.minecraft.world.entity.LightningBolt` | `setDamage(float damage)` | member | - | `net/minecraft/world/entity/LightningBolt.java:15` |
| `UP-2c67c88d` | `net.minecraft.world.entity.LightningBolt` | `getDamage()` | member | - | `net/minecraft/world/entity/LightningBolt.java:19` |
| `UP-e7a9710b` | `net.minecraft.world.entity.LightningBolt` | `damage` | member | - | `net/minecraft/world/entity/LightningBolt.java:7` |
| `UP-2343c9e2` | `net.minecraft.world.entity.LivingEntity` | `SLOW_FALLING_ID` | member | - | `net/minecraft/world/entity/LivingEntity.java:13` |
| `UP-54c36fb1` | `net.minecraft.world.entity.LivingEntity` | `reward` | member | - | `net/minecraft/world/entity/LivingEntity.java:266` |
| `UP-78de8a95` | `net.minecraft.world.entity.LivingEntity` | `pos` | member | - | `net/minecraft/world/entity/LivingEntity.java:313` |
| `UP-6c117a6a` | `net.minecraft.world.entity.LivingEntity` | `blockstate` | member | - | `net/minecraft/world/entity/LivingEntity.java:314` |
| `UP-4f2409dc` | `net.minecraft.world.entity.LivingEntity` | `soundtype` | member | - | `net/minecraft/world/entity/LivingEntity.java:317` |
| `UP-fd570c37` | `net.minecraft.world.entity.LivingEntity` | `stack` | member | - | `net/minecraft/world/entity/LivingEntity.java:354` |
| `UP-1d6d1a9d` | `net.minecraft.world.entity.LivingEntity` | `f2` | member | - | `net/minecraft/world/entity/LivingEntity.java:425` |
| `UP-c47ba31a` | `net.minecraft.world.entity.LivingEntity` | `duration` | member | - | `net/minecraft/world/entity/LivingEntity.java:531` |
| `UP-0fe2b45d` | `net.minecraft.world.entity.LivingEntity` | `copy` | member | - | `net/minecraft/world/entity/LivingEntity.java:553` |
| `UP-05eb8bed` | `net.minecraft.world.entity.LivingEntity` | `copy` | member | - | `net/minecraft/world/entity/LivingEntity.java:564` |
| `UP-4859004c` | `net.minecraft.world.entity.LivingEntity` | `canBlock` | member | - | `net/minecraft/world/entity/LivingEntity.java:586` |
| `UP-1c32f40a` | `net.minecraft.world.entity.LivingEntity` | `state` | member | - | `net/minecraft/world/entity/LivingEntity.java:627` |
| `UP-b82ea026` | `net.minecraft.world.entity.LivingEntity` | `slot` | member | - | `net/minecraft/world/entity/LivingEntity.java:645` |
| `UP-d7b6e826` | `net.minecraft.world.entity.LivingEntity` | `airSupply` | member | - | `net/minecraft/world/entity/LivingEntity.java:65` |
| `UP-fb4aba2a` | `net.minecraft.world.entity.LivingEntity` | `shouldRiderFaceForward(Player player)` | member | - | `net/minecraft/world/entity/LivingEntity.java:663` |
| `UP-048b4e9c` | `net.minecraft.world.entity.LivingEntity` | `handlers` | member | - | `net/minecraft/world/entity/LivingEntity.java:667` |
| `UP-58c7d969` | `net.minecraft.world.entity.LivingEntity` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> capability,@Nullable Direction facing)` | member | corpus:2-artifacts | `net/minecraft/world/entity/LivingEntity.java:670` |
| `UP-ac322f63` | `net.minecraft.world.entity.LivingEntity` | `invalidateCaps()` | member | - | `net/minecraft/world/entity/LivingEntity.java:680` |
| `UP-9302168b` | `net.minecraft.world.entity.LivingEntity` | `reviveCaps()` | member | - | `net/minecraft/world/entity/LivingEntity.java:688` |
| `UP-4bfd8484` | `net.minecraft.world.entity.Mob` | `jumpInLiquidInternal(Runnable onSuper)` | member | - | `net/minecraft/world/entity/Mob.java:110` |
| `UP-8cd44c3f` | `net.minecraft.world.entity.Mob` | `jumpInFluid(net.minecraftforge.fluids.FluidType type)` | member | - | `net/minecraft/world/entity/Mob.java:120` |
| `UP-d154cdb6` | `net.minecraft.world.entity.Mob` | `getSpawnType()` | member | - | `net/minecraft/world/entity/Mob.java:140` |
| `UP-b54076b3` | `net.minecraft.world.entity.Mob` | `isSpawnCancelled()` | member | - | `net/minecraft/world/entity/Mob.java:151` |
| `UP-6e16c359` | `net.minecraft.world.entity.Mob` | `setSpawnCancelled(boolean cancel)` | member | - | `net/minecraft/world/entity/Mob.java:161` |
| `UP-6e8fe234` | `net.minecraft.world.entity.Mob` | `spawnType` | member | - | `net/minecraft/world/entity/Mob.java:8` |
| `UP-84dbf62f` | `net.minecraft.world.entity.Mob` | `spawnCancelled` | member | - | `net/minecraft/world/entity/Mob.java:9` |
| `UP-b54a91c9` | `net.minecraft.world.entity.MobCategory` | `CODEC` | member | - | `net/minecraft/world/entity/MobCategory.java:17` |
| `UP-da673611` | `net.minecraft.world.entity.MobCategory` | `BY_NAME` | member | - | `net/minecraft/world/entity/MobCategory.java:18` |
| `UP-052dfc90` | `net.minecraft.world.entity.MobCategory` | `create(String name,String id,int maxNumberOfCreatureIn,boolean isPeacefulCreatureIn,boolean isAnimalIn,int despawnDistance)` | member | - | `net/minecraft/world/entity/MobCategory.java:28` |
| `UP-5e3568e1` | `net.minecraft.world.entity.MobCategory` | `init()` | member | - | `net/minecraft/world/entity/MobCategory.java:34` |
| `UP-ffc3704a` | `net.minecraft.world.entity.MobCategory` | `byName(String name)` | member | - | `net/minecraft/world/entity/MobCategory.java:39` |
| `UP-352a1aeb` | `net.minecraft.world.entity.SpawnPlacements` | `vanillaResult` | member | - | `net/minecraft/world/entity/SpawnPlacements.java:16` |
| `UP-04a025c2` | `net.minecraft.world.entity.SpawnPlacements` | `fireSpawnPlacementEvent()` | member | - | `net/minecraft/world/entity/SpawnPlacements.java:28` |
| `UP-9b1041b8` | `net.minecraft.world.entity.SpawnPlacements` | `map` | member | - | `net/minecraft/world/entity/SpawnPlacements.java:29` |
| `UP-2bbc98c5` | `net.minecraft.world.entity.TamableAnimal` | `deathMessage` | member | - | `net/minecraft/world/entity/TamableAnimal.java:8` |
| `UP-2ca1992a` | `net.minecraft.world.entity.ai.Brain` | `copyFromBuilder(net.minecraftforge.common.util.BrainBuilder<E> builder)` | member | - | `net/minecraft/world/entity/ai/Brain.java:21` |
| `UP-882cccfd` | `net.minecraft.world.entity.ai.Brain` | `createBuilder()` | member | - | `net/minecraft/world/entity/ai/Brain.java:7` |
| `UP-544837ed` | `net.minecraft.world.entity.ai.attributes.AttributeSupplier` | `others` | member | - | `net/minecraft/world/entity/ai/attributes/AttributeSupplier.java:10` |
| `UP-cfff112c` | `net.minecraft.world.entity.ai.attributes.AttributeSupplier` | `Builder(AttributeSupplier attributeMap)` | member | - | `net/minecraft/world/entity/ai/attributes/AttributeSupplier.java:14` |
| `UP-ebca63a4` | `net.minecraft.world.entity.ai.attributes.AttributeSupplier` | `combine(Builder other)` | member | - | `net/minecraft/world/entity/ai/attributes/AttributeSupplier.java:18` |
| `UP-248680bd` | `net.minecraft.world.entity.ai.attributes.AttributeSupplier` | `hasAttribute(Holder<Attribute> attribute)` | member | - | `net/minecraft/world/entity/ai/attributes/AttributeSupplier.java:23` |
| `UP-df1c91cf` | `net.minecraft.world.entity.ai.attributes.AttributeSupplier` | `builder` | member | - | `net/minecraft/world/entity/ai/attributes/AttributeSupplier.java:8` |
| `UP-290b2481` | `net.minecraft.world.entity.ai.attributes.DefaultAttributes` | `supplier` | member | - | `net/minecraft/world/entity/ai/attributes/DefaultAttributes.java:8` |
| `UP-5625ab76` | `net.minecraft.world.entity.ai.goal.MeleeAttackGoal` | `finalPathPoint` | member | - | `net/minecraft/world/entity/ai/goal/MeleeAttackGoal.java:35` |
| `UP-486974d9` | `net.minecraft.world.entity.ai.goal.MeleeAttackGoal` | `failedPathFindingPenalty` | member | - | `net/minecraft/world/entity/ai/goal/MeleeAttackGoal.java:7` |
| `UP-c7fdfbd0` | `net.minecraft.world.entity.ai.goal.MeleeAttackGoal` | `canPenalize` | member | - | `net/minecraft/world/entity/ai/goal/MeleeAttackGoal.java:8` |
| `UP-2b06c841` | `net.minecraft.world.entity.ai.village.VillageSiege` | `siegeLocation` | member | - | `net/minecraft/world/entity/ai/village/VillageSiege.java:8` |
| `UP-3a49481d` | `net.minecraft.world.entity.ai.village.poi.PoiTypes` | `TYPE_BY_STATE` | member | - | `net/minecraft/world/entity/ai/village/poi/PoiTypes.java:8` |
| `UP-d5eea8b5` | `net.minecraft.world.entity.animal.Animal` | `event` | member | - | `net/minecraft/world/entity/animal/Animal.java:7` |
| `UP-405408e1` | `net.minecraft.world.entity.animal.Animal` | `cancelled` | member | - | `net/minecraft/world/entity/animal/Animal.java:8` |
| `UP-1543d9ea` | `net.minecraft.world.entity.animal.Bee` | `jumpInLiquid(TagKey<Fluid> p_204061_)` | member | - | `net/minecraft/world/entity/animal/Bee.java:26` |
| `UP-6a7754ab` | `net.minecraft.world.entity.animal.Bee` | `jumpInLiquidInternal()` | member | - | `net/minecraft/world/entity/animal/Bee.java:30` |
| `UP-eef325d8` | `net.minecraft.world.entity.animal.Bee` | `jumpInFluid(net.minecraftforge.fluids.FluidType type)` | member | - | `net/minecraft/world/entity/animal/Bee.java:35` |
| `UP-2a564d0e` | `net.minecraft.world.entity.animal.MushroomCow` | `shearInternal(SoundSource p_28924_)` | member | - | `net/minecraft/world/entity/animal/MushroomCow.java:19` |
| `UP-5e51e7a7` | `net.minecraft.world.entity.animal.MushroomCow` | `onSheared(@org.jetbrains.annotations.Nullable Player player,@org.jetbrains.annotations.NotNull ItemStack item,Level world,BlockPos pos,int fortune)` | member | - | `net/minecraft/world/entity/animal/MushroomCow.java:56` |
| `UP-2c0b1734` | `net.minecraft.world.entity.animal.Sheep` | `shearInternal(SoundSource p_29819_)` | member | - | `net/minecraft/world/entity/animal/Sheep.java:19` |
| `UP-78e64869` | `net.minecraft.world.entity.animal.Sheep` | `dropShearedItems(java.util.List<ItemStack> items)` | member | - | `net/minecraft/world/entity/animal/Sheep.java:32` |
| `UP-657d4afd` | `net.minecraft.world.entity.animal.Sheep` | `itementity` | member | - | `net/minecraft/world/entity/animal/Sheep.java:34` |
| `UP-55cee736` | `net.minecraft.world.entity.animal.Sheep` | `onSheared(@Nullable Player player,ItemStack item,Level world,BlockPos pos,int fortune)` | member | - | `net/minecraft/world/entity/animal/Sheep.java:45` |
| `UP-babaa5d2` | `net.minecraft.world.entity.animal.SnowGolem` | `onSheared(@Nullable Player player,@org.jetbrains.annotations.NotNull ItemStack item,Level world,BlockPos pos,int fortune)` | member | - | `net/minecraft/world/entity/animal/SnowGolem.java:46` |
| `UP-79bf9262` | `net.minecraft.world.entity.animal.Wolf` | `isShearable(ItemStack item,Level world,BlockPos pos)` | member | - | `net/minecraft/world/entity/animal/Wolf.java:47` |
| `UP-49334275` | `net.minecraft.world.entity.animal.Wolf` | `onSheared(@org.jetbrains.annotations.Nullable Player player,@org.jetbrains.annotations.NotNull ItemStack item,Level world,BlockPos pos,int fortune)` | member | - | `net/minecraft/world/entity/animal/Wolf.java:52` |
| `UP-5c78b32b` | `net.minecraft.world.entity.animal.horse.AbstractHorse` | `soundtype` | member | - | `net/minecraft/world/entity/animal/horse/AbstractHorse.java:28` |
| `UP-81d985fb` | `net.minecraft.world.entity.animal.horse.AbstractHorse` | `itemHandler` | member | - | `net/minecraft/world/entity/animal/horse/AbstractHorse.java:49` |
| `UP-c92c00b5` | `net.minecraft.world.entity.animal.horse.AbstractHorse` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> capability,@Nullable net.minecraft.core.Direction facing)` | member | - | `net/minecraft/world/entity/animal/horse/AbstractHorse.java:52` |
| `UP-c90d2a98` | `net.minecraft.world.entity.animal.horse.AbstractHorse` | `invalidateCaps()` | member | - | `net/minecraft/world/entity/animal/horse/AbstractHorse.java:60` |
| `UP-4ab21e8c` | `net.minecraft.world.entity.animal.horse.SkeletonTrapGoal` | `difficultyinstance` | member | - | `net/minecraft/world/entity/animal/horse/SkeletonTrapGoal.java:24` |
| `UP-f6270c9d` | `net.minecraft.world.entity.animal.horse.SkeletonTrapGoal` | `lightningbolt` | member | - | `net/minecraft/world/entity/animal/horse/SkeletonTrapGoal.java:28` |
| `UP-2f7d9b82` | `net.minecraft.world.entity.animal.horse.SkeletonTrapGoal` | `skeleton` | member | - | `net/minecraft/world/entity/animal/horse/SkeletonTrapGoal.java:33` |
| `UP-caa8bfe8` | `net.minecraft.world.entity.animal.horse.SkeletonTrapGoal` | `abstracthorse` | member | - | `net/minecraft/world/entity/animal/horse/SkeletonTrapGoal.java:47` |
| `UP-a6f22aba` | `net.minecraft.world.entity.animal.horse.SkeletonTrapGoal` | `skeleton1` | member | - | `net/minecraft/world/entity/animal/horse/SkeletonTrapGoal.java:49` |
| `UP-25396a1b` | `net.minecraft.world.entity.boss.enderdragon.EnderDragon` | `setId(int p_20235_)` | member | - | `net/minecraft/world/entity/boss/enderdragon/EnderDragon.java:11` |
| `UP-192f7570` | `net.minecraft.world.entity.boss.enderdragon.EnderDragon` | `award` | member | - | `net/minecraft/world/entity/boss/enderdragon/EnderDragon.java:53` |
| `UP-8e03786f` | `net.minecraft.world.entity.boss.enderdragon.EnderDragon` | `award` | member | - | `net/minecraft/world/entity/boss/enderdragon/EnderDragon.java:63` |
| `UP-07c59fb4` | `net.minecraft.world.entity.boss.enderdragon.EnderDragon` | `isMultipartEntity()` | member | - | `net/minecraft/world/entity/boss/enderdragon/EnderDragon.java:83` |
| `UP-5667a428` | `net.minecraft.world.entity.boss.enderdragon.EnderDragon` | `getParts()` | member | - | `net/minecraft/world/entity/boss/enderdragon/EnderDragon.java:88` |
| `UP-c58e3143` | `net.minecraft.world.entity.decoration.ArmorStand` | `RIDABLE_MINECARTS` | member | - | `net/minecraft/world/entity/decoration/ArmorStand.java:9` |
| `UP-488f4a48` | `net.minecraft.world.entity.item.FallingBlockEntity` | `flag1` | member | - | `net/minecraft/world/entity/item/FallingBlockEntity.java:8` |
| `UP-b421aba5` | `net.minecraft.world.entity.item.ItemEntity` | `lifespan` | member | - | `net/minecraft/world/entity/item/ItemEntity.java:10` |
| `UP-83bd120f` | `net.minecraft.world.entity.item.ItemEntity` | `hook` | member | - | `net/minecraft/world/entity/item/ItemEntity.java:114` |
| `UP-90e54a4f` | `net.minecraft.world.entity.item.ItemEntity` | `copy` | member | - | `net/minecraft/world/entity/item/ItemEntity.java:116` |
| `UP-5129c608` | `net.minecraft.world.entity.item.ItemEntity` | `changeDimension(ServerLevel p_32042_,net.minecraftforge.common.util.ITeleporter teleporter)` | member | - | `net/minecraft/world/entity/item/ItemEntity.java:130` |
| `UP-a83cd902` | `net.minecraft.world.entity.item.ItemEntity` | `entity` | member | - | `net/minecraft/world/entity/item/ItemEntity.java:131` |
| `UP-0b4fb3c6` | `net.minecraft.world.entity.item.ItemEntity` | `groundPos` | member | - | `net/minecraft/world/entity/item/ItemEntity.java:54` |
| `UP-1335d0ac` | `net.minecraft.world.entity.item.ItemEntity` | `item` | member | - | `net/minecraft/world/entity/item/ItemEntity.java:64` |
| `UP-a14a9858` | `net.minecraft.world.entity.item.ItemEntity` | `hook` | member | - | `net/minecraft/world/entity/item/ItemEntity.java:66` |
| `UP-355c34a1` | `net.minecraft.world.entity.monster.AbstractSkeleton` | `itemstack` | member | - | `net/minecraft/world/entity/monster/AbstractSkeleton.java:17` |
| `UP-3995334d` | `net.minecraft.world.entity.monster.AbstractSkeleton` | `itemstack` | member | - | `net/minecraft/world/entity/monster/AbstractSkeleton.java:8` |
| `UP-564f2e24` | `net.minecraft.world.entity.monster.Bogged` | `onSheared(@org.jetbrains.annotations.Nullable Player player,@org.jetbrains.annotations.NotNull ItemStack item,Level world,net.minecraft.core.BlockPos pos,int fortune)` | member | - | `net/minecraft/world/entity/monster/Bogged.java:22` |
| `UP-200efd42` | `net.minecraft.world.entity.monster.Bogged` | `shearInternal(SoundSource sound)` | member | - | `net/minecraft/world/entity/monster/Bogged.java:27` |
| `UP-25e31b5a` | `net.minecraft.world.entity.monster.CrossbowAttackMob` | `interactionhand` | member | - | `net/minecraft/world/entity/monster/CrossbowAttackMob.java:8` |
| `UP-b5bd1f11` | `net.minecraft.world.entity.monster.EnderMan` | `event` | member | - | `net/minecraft/world/entity/monster/EnderMan.java:32` |
| `UP-8e541933` | `net.minecraft.world.entity.monster.EnderMan` | `flag2` | member | - | `net/minecraft/world/entity/monster/EnderMan.java:36` |
| `UP-d3cbfc33` | `net.minecraft.world.entity.monster.Illusioner` | `itemstack` | member | - | `net/minecraft/world/entity/monster/Illusioner.java:8` |
| `UP-7a6cbea0` | `net.minecraft.world.entity.monster.MagmaCube` | `jumpInLiquidInternal(java.util.function.BooleanSupplier isLava,Runnable onSuper)` | member | - | `net/minecraft/world/entity/monster/MagmaCube.java:17` |
| `UP-78b865b7` | `net.minecraft.world.entity.monster.MagmaCube` | `jumpInFluid(net.minecraftforge.fluids.FluidType type)` | member | - | `net/minecraft/world/entity/monster/MagmaCube.java:29` |
| `UP-b4c115e5` | `net.minecraft.world.entity.monster.Shulker` | `event` | member | - | `net/minecraft/world/entity/monster/Shulker.java:7` |
| `UP-6987f26d` | `net.minecraft.world.entity.monster.Slime` | `f2` | member | - | `net/minecraft/world/entity/monster/Slime.java:17` |
| `UP-0b743fee` | `net.minecraft.world.entity.monster.Slime` | `f3` | member | - | `net/minecraft/world/entity/monster/Slime.java:18` |
| `UP-3f21f20d` | `net.minecraft.world.entity.monster.Slime` | `f4` | member | - | `net/minecraft/world/entity/monster/Slime.java:19` |
| `UP-99025dbc` | `net.minecraft.world.entity.monster.Slime` | `f5` | member | - | `net/minecraft/world/entity/monster/Slime.java:20` |
| `UP-9f932453` | `net.minecraft.world.entity.monster.Zombie` | `zombie` | member | - | `net/minecraft/world/entity/monster/Zombie.java:38` |
| `UP-6bb46229` | `net.minecraft.world.entity.npc.AbstractVillager` | `changeDimension(ServerLevel p_35295_,net.minecraftforge.common.util.ITeleporter teleporter)` | member | - | `net/minecraft/world/entity/npc/AbstractVillager.java:17` |
| `UP-f4ea93c1` | `net.minecraft.world.entity.npc.VillagerTrades` | `item` | member | - | `net/minecraft/world/entity/npc/VillagerTrades.java:16` |
| `UP-ebec2557` | `net.minecraft.world.entity.npc.VillagerType` | `registerBiomeType(ResourceKey<Biome> biomeKey,VillagerType villagerType)` | member | - | `net/minecraft/world/entity/npc/VillagerType.java:9` |
| `UP-7ef2c0d2` | `net.minecraft.world.entity.player.Inventory` | `idx` | member | - | `net/minecraft/world/entity/player/Inventory.java:16` |
| `UP-eea1c04e` | `net.minecraft.world.entity.player.Player` | `currentItem` | member | - | `net/minecraft/world/entity/player/Player.java:145` |
| `UP-c5c5e392` | `net.minecraft.world.entity.player.Player` | `prefixes` | member | - | `net/minecraft/world/entity/player/Player.java:16` |
| `UP-638c7c96` | `net.minecraft.world.entity.player.Player` | `suffixes` | member | - | `net/minecraft/world/entity/player/Player.java:17` |
| `UP-cbde2b39` | `net.minecraft.world.entity.player.Player` | `copy` | member | - | `net/minecraft/world/entity/player/Player.java:262` |
| `UP-5a6ec895` | `net.minecraft.world.entity.player.Player` | `mutablecomponent` | member | - | `net/minecraft/world/entity/player/Player.java:379` |
| `UP-4f96e73c` | `net.minecraft.world.entity.player.Player` | `getPrefixes()` | member | - | `net/minecraft/world/entity/player/Player.java:414` |
| `UP-d8f3a8ab` | `net.minecraft.world.entity.player.Player` | `getSuffixes()` | member | - | `net/minecraft/world/entity/player/Player.java:418` |
| `UP-6359ff47` | `net.minecraft.world.entity.player.Player` | `displayname` | member | - | `net/minecraft/world/entity/player/Player.java:422` |
| `UP-6b2e7e02` | `net.minecraft.world.entity.player.Player` | `refreshDisplayName()` | member | - | `net/minecraft/world/entity/player/Player.java:427` |
| `UP-fb247ac4` | `net.minecraft.world.entity.player.Player` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> capability,@Nullable Direction facing)` | member | corpus:1-artifacts | `net/minecraft/world/entity/player/Player.java:446` |
| `UP-84ecac05` | `net.minecraft.world.entity.player.Player` | `setForcedPose(@Nullable Pose pose)` | member | - | `net/minecraft/world/entity/player/Player.java:460` |
| `UP-b61ad4d4` | `net.minecraft.world.entity.player.Player` | `getForcedPose()` | member | - | `net/minecraft/world/entity/player/Player.java:468` |
| `UP-7b38a15b` | `net.minecraft.world.entity.player.Player` | `getDestroySpeed(BlockState p_36282_,@Nullable BlockPos pos)` | member | - | `net/minecraft/world/entity/player/Player.java:94` |
| `UP-85c3fdbd` | `net.minecraft.world.entity.projectile.AbstractArrow` | `ignoredEntities` | member | - | `net/minecraft/world/entity/projectile/AbstractArrow.java:7` |
| `UP-cb8b34ee` | `net.minecraft.world.entity.projectile.FireworkRocketEntity` | `onHit(HitResult result)` | member | - | `net/minecraft/world/entity/projectile/FireworkRocketEntity.java:9` |
| `UP-2e8ccd7f` | `net.minecraft.world.entity.projectile.FishingHook` | `flag1` | member | - | `net/minecraft/world/entity/projectile/FishingHook.java:10` |
| `UP-bedb4d9a` | `net.minecraft.world.entity.projectile.FishingHook` | `event` | member | - | `net/minecraft/world/entity/projectile/FishingHook.java:26` |
| `UP-386f413e` | `net.minecraft.world.entity.projectile.FishingHook` | `flag` | member | - | `net/minecraft/world/entity/projectile/FishingHook.java:9` |
| `UP-4fdb7518` | `net.minecraft.world.entity.projectile.LargeFireball` | `flag` | member | - | `net/minecraft/world/entity/projectile/LargeFireball.java:9` |
| `UP-2b42b6d5` | `net.minecraft.world.entity.projectile.ProjectileUtil` | `getWeaponHoldingHand(LivingEntity livingEntity,Predicate<Item> itemPredicate)` | member | - | `net/minecraft/world/entity/projectile/ProjectileUtil.java:21` |
| `UP-d2107990` | `net.minecraft.world.entity.projectile.ThrownEnderpearl` | `changeDimension(ServerLevel p_37506_,net.minecraftforge.common.util.ITeleporter teleporter)` | member | - | `net/minecraft/world/entity/projectile/ThrownEnderpearl.java:30` |
| `UP-a0aeb843` | `net.minecraft.world.entity.raid.Raid` | `create(String name,EntityType<? extends Raider> typeIn,int[] waveCountsIn)` | member | - | `net/minecraft/world/entity/raid/Raid.java:22` |
| `UP-6325555b` | `net.minecraft.world.entity.raid.Raid` | `init()` | member | - | `net/minecraft/world/entity/raid/Raid.java:28` |
| `UP-3b3f0ef6` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `d3` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:103` |
| `UP-5023f30b` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `railshape` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:110` |
| `UP-db2d855c` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `railshape` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:153` |
| `UP-7be16c5e` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `canBePushed` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:16` |
| `UP-f53789bc` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `railshape` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:162` |
| `UP-e9c12d55` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `COLLISIONS` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:208` |
| `UP-608669e2` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `canUseRail` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:211` |
| `UP-1b135dc1` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `currentSpeedCapOnRail` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:214` |
| `UP-6233ca84` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `maxSpeedAirLateral` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:217` |
| `UP-1562fe70` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `maxSpeedAirVertical` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:220` |
| `UP-9878709f` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `dragAir` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:223` |
| `UP-c5e4edd4` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `pos` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:231` |
| `UP-7a45c6f6` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `state` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:232` |
| `UP-3f8fd157` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `railMaxSpeed` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:238` |
| `UP-b4f47d11` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `mc` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:244` |
| `UP-42623f00` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `d24` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:245` |
| `UP-d3dcb302` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `d25` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:246` |
| `UP-53cd14ff` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `vec3d1` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:247` |
| `UP-08e640a8` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `box` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:47` |
| `UP-d23525b9` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `list` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:51` |
| `UP-ae70bdf8` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `d0` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:69` |
| `UP-f619130e` | `net.minecraft.world.entity.vehicle.AbstractMinecart` | `baserailblock` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecart.java:96` |
| `UP-2406f385` | `net.minecraft.world.entity.vehicle.AbstractMinecartContainer` | `itemHandler` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecartContainer.java:18` |
| `UP-bf8942f3` | `net.minecraft.world.entity.vehicle.AbstractMinecartContainer` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> capability,@Nullable net.minecraft.core.Direction facing)` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecartContainer.java:21` |
| `UP-f9a569f4` | `net.minecraft.world.entity.vehicle.AbstractMinecartContainer` | `invalidateCaps()` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecartContainer.java:29` |
| `UP-8d9515ec` | `net.minecraft.world.entity.vehicle.AbstractMinecartContainer` | `reviveCaps()` | member | - | `net/minecraft/world/entity/vehicle/AbstractMinecartContainer.java:35` |
| `UP-63ddefe1` | `net.minecraft.world.entity.vehicle.ChestBoat` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> capability,@Nullable net.minecraft.core.Direction facing)` | member | - | `net/minecraft/world/entity/vehicle/ChestBoat.java:11` |
| `UP-f87b33f8` | `net.minecraft.world.entity.vehicle.ChestBoat` | `invalidateCaps()` | member | - | `net/minecraft/world/entity/vehicle/ChestBoat.java:19` |
| `UP-ee4b730a` | `net.minecraft.world.entity.vehicle.ChestBoat` | `reviveCaps()` | member | - | `net/minecraft/world/entity/vehicle/ChestBoat.java:25` |
| `UP-e2f91a17` | `net.minecraft.world.entity.vehicle.ChestBoat` | `itemHandler` | member | - | `net/minecraft/world/entity/vehicle/ChestBoat.java:8` |
| `UP-341105ce` | `net.minecraft.world.entity.vehicle.Minecart` | `ret` | member | - | `net/minecraft/world/entity/vehicle/Minecart.java:7` |
| `UP-e72a3036` | `net.minecraft.world.entity.vehicle.MinecartCommandBlock` | `ret` | member | - | `net/minecraft/world/entity/vehicle/MinecartCommandBlock.java:7` |
| `UP-ea086c01` | `net.minecraft.world.entity.vehicle.MinecartFurnace` | `getMaxCartSpeedOnRail()` | member | - | `net/minecraft/world/entity/vehicle/MinecartFurnace.java:19` |
| `UP-1475b516` | `net.minecraft.world.entity.vehicle.MinecartSpawner` | `getSpawnerEntity()` | member | - | `net/minecraft/world/entity/vehicle/MinecartSpawner.java:10` |
| `UP-dacaed97` | `net.minecraft.world.inventory.AbstractContainerMenu` | `k` | member | - | `net/minecraft/world/inventory/AbstractContainerMenu.java:16` |
| `UP-28345d06` | `net.minecraft.world.inventory.AnvilMenu` | `flag` | member | - | `net/minecraft/world/inventory/AnvilMenu.java:25` |
| `UP-c34ff2cc` | `net.minecraft.world.inventory.AnvilMenu` | `setMaximumCost(int value)` | member | - | `net/minecraft/world/inventory/AnvilMenu.java:51` |
| `UP-d29fe40b` | `net.minecraft.world.inventory.AnvilMenu` | `breakChance` | member | - | `net/minecraft/world/inventory/AnvilMenu.java:7` |
| `UP-79e43296` | `net.minecraft.world.inventory.BrewingStandMenu` | `potionBrewing` | member | - | `net/minecraft/world/inventory/BrewingStandMenu.java:29` |
| `UP-d1aa3bae` | `net.minecraft.world.inventory.BrewingStandMenu` | `PotionSlot(Container p_39123_,int p_39124_,int p_39125_,int p_39126_,PotionBrewing potionBrewing)` | member | - | `net/minecraft/world/inventory/BrewingStandMenu.java:36` |
| `UP-54354c11` | `net.minecraft.world.inventory.EnchantmentMenu` | `j` | member | - | `net/minecraft/world/inventory/EnchantmentMenu.java:17` |
| `UP-86085dc9` | `net.minecraft.world.inventory.GrindstoneMenu` | `xp` | member | - | `net/minecraft/world/inventory/GrindstoneMenu.java:7` |
| `UP-0bae9f3d` | `net.minecraft.world.inventory.MenuType` | `create(int windowId,Inventory playerInv,net.minecraft.network.FriendlyByteBuf extraData)` | member | - | `net/minecraft/world/inventory/MenuType.java:19` |
| `UP-87eb0d84` | `net.minecraft.world.inventory.RecipeBookMenu` | `getRecipeBookCategories()` | member | - | `net/minecraft/world/inventory/RecipeBookMenu.java:8` |
| `UP-229021e7` | `net.minecraft.world.inventory.RecipeBookType` | `create(String name)` | member | - | `net/minecraft/world/inventory/RecipeBookType.java:13` |
| `UP-8b297c6f` | `net.minecraft.world.inventory.RecipeBookType` | `init()` | member | - | `net/minecraft/world/inventory/RecipeBookType.java:18` |
| `UP-9c08219e` | `net.minecraft.world.inventory.RecipeBookType` | `name` | member | - | `net/minecraft/world/inventory/RecipeBookType.java:19` |
| `UP-a03a0287` | `net.minecraft.world.inventory.Slot` | `getSlotIndex()` | member | - | `net/minecraft/world/inventory/Slot.java:24` |
| `UP-95317fe7` | `net.minecraft.world.inventory.Slot` | `isSameInventory(Slot other)` | member | - | `net/minecraft/world/inventory/Slot.java:33` |
| `UP-701b4659` | `net.minecraft.world.inventory.Slot` | `backgroundPair` | member | - | `net/minecraft/world/inventory/Slot.java:37` |
| `UP-5efe9a6f` | `net.minecraft.world.inventory.Slot` | `setBackground(ResourceLocation atlas,ResourceLocation sprite)` | member | - | `net/minecraft/world/inventory/Slot.java:45` |
| `UP-498a1192` | `net.minecraft.world.item.AnimalArmorItem` | `create(String name,final Function<ResourceLocation, ResourceLocation> path,SoundEvent sound)` | member | - | `net/minecraft/world/item/AnimalArmorItem.java:18` |
| `UP-6fbf642d` | `net.minecraft.world.item.ArmorMaterial` | `getSuffix()` | member | - | `net/minecraft/world/item/ArmorMaterial.java:8` |
| `UP-206bf175` | `net.minecraft.world.item.ArrowItem` | `isInfinite(ItemStack stack,ItemStack bow,net.minecraft.world.entity.LivingEntity owner)` | member | - | `net/minecraft/world/item/ArrowItem.java:8` |
| `UP-1f656a5b` | `net.minecraft.world.item.AxeItem` | `canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction toolAction)` | member | - | `net/minecraft/world/item/AxeItem.java:20` |
| `UP-7eb99a60` | `net.minecraft.world.item.AxeItem` | `getAxeStrippingState(BlockState originalState)` | member | - | `net/minecraft/world/item/AxeItem.java:25` |
| `UP-b5c19c33` | `net.minecraft.world.item.AxeItem` | `block` | member | - | `net/minecraft/world/item/AxeItem.java:26` |
| `UP-090c9ede` | `net.minecraft.world.item.AxeItem` | `canDisableShield(ItemStack stack,ItemStack shield,LivingEntity entity,LivingEntity attacker)` | member | - | `net/minecraft/world/item/AxeItem.java:31` |
| `UP-de43e685` | `net.minecraft.world.item.AxeItem` | `optional` | member | - | `net/minecraft/world/item/AxeItem.java:9` |
| `UP-80ddaad7` | `net.minecraft.world.item.BlockItem` | `getPlaceSound(BlockState state,Level world,BlockPos pos,Player entity)` | member | - | `net/minecraft/world/item/BlockItem.java:25` |
| `UP-1c6e44c3` | `net.minecraft.world.item.BlockItem` | `removeFromBlockToItemMap(Map<Block, Item> blockToItemMap,Item itemIn)` | member | - | `net/minecraft/world/item/BlockItem.java:38` |
| `UP-efc12373` | `net.minecraft.world.item.BlockItem` | `soundtype` | member | - | `net/minecraft/world/item/BlockItem.java:8` |
| `UP-3846541f` | `net.minecraft.world.item.BoneMealItem` | `applyBonemeal(ItemStack p_40628_,Level p_40629_,BlockPos p_40630_,net.minecraft.world.entity.player.Player player)` | member | - | `net/minecraft/world/item/BoneMealItem.java:24` |
| `UP-b689781e` | `net.minecraft.world.item.BoneMealItem` | `hook` | member | - | `net/minecraft/world/item/BoneMealItem.java:26` |
| `UP-bb695a80` | `net.minecraft.world.item.BucketItem` | `initCapabilities(ItemStack stack,@Nullable net.minecraft.nbt.CompoundTag nbt)` | member | - | `net/minecraft/world/item/BucketItem.java:104` |
| `UP-ce91e0bd` | `net.minecraft.world.item.BucketItem` | `fluidSupplier` | member | - | `net/minecraft/world/item/BucketItem.java:113` |
| `UP-e43ffbb9` | `net.minecraft.world.item.BucketItem` | `getFluid()` | member | - | `net/minecraft/world/item/BucketItem.java:115` |
| `UP-64737d60` | `net.minecraft.world.item.BucketItem` | `canBlockContainFluid(Level worldIn,BlockPos posIn,BlockState blockstate)` | member | - | `net/minecraft/world/item/BucketItem.java:119` |
| `UP-f1185d94` | `net.minecraft.world.item.BucketItem` | `BucketItem(java.util.function.Supplier<? extends Fluid> supplier,Item.Properties builder)` | member | - | `net/minecraft/world/item/BucketItem.java:18` |
| `UP-24583fb8` | `net.minecraft.world.item.BucketItem` | `ret` | member | - | `net/minecraft/world/item/BucketItem.java:28` |
| `UP-40492e6b` | `net.minecraft.world.item.BucketItem` | `blockpos2` | member | - | `net/minecraft/world/item/BucketItem.java:48` |
| `UP-891923f4` | `net.minecraft.world.item.BucketItem` | `emptyContents(@Nullable Player p_150716_,Level p_150717_,BlockPos p_150718_,@Nullable BlockHitResult p_150719_,@Nullable ItemStack container)` | member | - | `net/minecraft/world/item/BucketItem.java:63` |
| `UP-cecab701` | `net.minecraft.world.item.BucketItem` | `containedFluidStack` | member | - | `net/minecraft/world/item/BucketItem.java:71` |
| `UP-857b1997` | `net.minecraft.world.item.CreativeModeTab` | `labelColor` | member | - | `net/minecraft/world/item/CreativeModeTab.java:10` |
| `UP-3d0cbdc4` | `net.minecraft.world.item.CreativeModeTab` | `backgroundLocation` | member | - | `net/minecraft/world/item/CreativeModeTab.java:103` |
| `UP-334e288f` | `net.minecraft.world.item.CreativeModeTab` | `hasSearchBar` | member | - | `net/minecraft/world/item/CreativeModeTab.java:104` |
| `UP-d7392531` | `net.minecraft.world.item.CreativeModeTab` | `searchBarWidth` | member | - | `net/minecraft/world/item/CreativeModeTab.java:105` |
| `UP-7da9f0b9` | `net.minecraft.world.item.CreativeModeTab` | `labelColor` | member | - | `net/minecraft/world/item/CreativeModeTab.java:106` |
| `UP-ee213e62` | `net.minecraft.world.item.CreativeModeTab` | `slotColor` | member | - | `net/minecraft/world/item/CreativeModeTab.java:107` |
| `UP-d5c892e9` | `net.minecraft.world.item.CreativeModeTab` | `slotColor` | member | - | `net/minecraft/world/item/CreativeModeTab.java:11` |
| `UP-b20065f4` | `net.minecraft.world.item.CreativeModeTab` | `tabsBefore` | member | - | `net/minecraft/world/item/CreativeModeTab.java:110` |
| `UP-be4ad919` | `net.minecraft.world.item.CreativeModeTab` | `tabsAfter` | member | - | `net/minecraft/world/item/CreativeModeTab.java:111` |
| `UP-02796d31` | `net.minecraft.world.item.CreativeModeTab` | `tabsBefore` | member | - | `net/minecraft/world/item/CreativeModeTab.java:12` |
| `UP-fe0e8e50` | `net.minecraft.world.item.CreativeModeTab` | `tabsAfter` | member | - | `net/minecraft/world/item/CreativeModeTab.java:13` |
| `UP-93cf6257` | `net.minecraft.world.item.CreativeModeTab` | `withBackgroundLocation(net.minecraft.resources.ResourceLocation background)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:133` |
| `UP-62eb260a` | `net.minecraft.world.item.CreativeModeTab` | `withSearchBar()` | member | - | `net/minecraft/world/item/CreativeModeTab.java:142` |
| `UP-c294d4af` | `net.minecraft.world.item.CreativeModeTab` | `withSearchBar(int searchBarWidth)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:154` |
| `UP-2ad9f9b0` | `net.minecraft.world.item.CreativeModeTab` | `withLabelColor(int labelColor)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:162` |
| `UP-6c02a898` | `net.minecraft.world.item.CreativeModeTab` | `withSlotColor(int slotColor)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:170` |
| `UP-6a7857e2` | `net.minecraft.world.item.CreativeModeTab` | `withTabFactory(java.util.function.Function<CreativeModeTab.Builder, CreativeModeTab> tabFactory)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:175` |
| `UP-ac5cdba1` | `net.minecraft.world.item.CreativeModeTab` | `withTabsBefore(net.minecraft.resources.ResourceLocation... tabs)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:181` |
| `UP-21ce95b7` | `net.minecraft.world.item.CreativeModeTab` | `withTabsAfter(net.minecraft.resources.ResourceLocation... tabs)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:187` |
| `UP-e40e13b2` | `net.minecraft.world.item.CreativeModeTab` | `withTabsBefore(net.minecraft.resources.ResourceKey<CreativeModeTab>... tabs)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:194` |
| `UP-563ebbb8` | `net.minecraft.world.item.CreativeModeTab` | `withTabsAfter(net.minecraft.resources.ResourceKey<CreativeModeTab>... tabs)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:201` |
| `UP-2042f5d7` | `net.minecraft.world.item.CreativeModeTab` | `creativemodetab` | member | - | `net/minecraft/world/item/CreativeModeTab.java:213` |
| `UP-eef0125d` | `net.minecraft.world.item.CreativeModeTab` | `CreativeModeTab(CreativeModeTab.Builder builder)` | member | - | `net/minecraft/world/item/CreativeModeTab.java:42` |
| `UP-e17c88cc` | `net.minecraft.world.item.CreativeModeTab` | `builder()` | member | - | `net/minecraft/world/item/CreativeModeTab.java:46` |
| `UP-9bbe16c0` | `net.minecraft.world.item.CreativeModeTab` | `backgroundLocation` | member | - | `net/minecraft/world/item/CreativeModeTab.java:7` |
| `UP-dc32ec5c` | `net.minecraft.world.item.CreativeModeTab` | `getBackgroundLocation()` | member | - | `net/minecraft/world/item/CreativeModeTab.java:75` |
| `UP-3374a670` | `net.minecraft.world.item.CreativeModeTab` | `hasSearchBar()` | member | - | `net/minecraft/world/item/CreativeModeTab.java:79` |
| `UP-4f1abe1f` | `net.minecraft.world.item.CreativeModeTab` | `hasSearchBar` | member | - | `net/minecraft/world/item/CreativeModeTab.java:8` |
| `UP-8a6a00f7` | `net.minecraft.world.item.CreativeModeTab` | `getSearchBarWidth()` | member | - | `net/minecraft/world/item/CreativeModeTab.java:83` |
| `UP-419454e6` | `net.minecraft.world.item.CreativeModeTab` | `getLabelColor()` | member | - | `net/minecraft/world/item/CreativeModeTab.java:87` |
| `UP-7c850482` | `net.minecraft.world.item.CreativeModeTab` | `searchBarWidth` | member | - | `net/minecraft/world/item/CreativeModeTab.java:9` |
| `UP-9932aa8a` | `net.minecraft.world.item.CreativeModeTab` | `getSlotColor()` | member | - | `net/minecraft/world/item/CreativeModeTab.java:91` |
| `UP-820f5f77` | `net.minecraft.world.item.DyeColor` | `getTag()` | member | - | `net/minecraft/world/item/DyeColor.java:25` |
| `UP-277f1957` | `net.minecraft.world.item.DyeColor` | `getColor(ItemStack stack)` | member | - | `net/minecraft/world/item/DyeColor.java:30` |
| `UP-432b035d` | `net.minecraft.world.item.DyeColor` | `tag` | member | - | `net/minecraft/world/item/DyeColor.java:7` |
| `UP-85032c66` | `net.minecraft.world.item.ElytraItem` | `elytraFlightTick(ItemStack stack,net.minecraft.world.entity.LivingEntity entity,int flightTicks)` | member | - | `net/minecraft/world/item/ElytraItem.java:14` |
| `UP-e06f91f1` | `net.minecraft.world.item.ElytraItem` | `nextFlightTick` | member | - | `net/minecraft/world/item/ElytraItem.java:16` |
| `UP-3fc7e277` | `net.minecraft.world.item.ElytraItem` | `canElytraFly(ItemStack stack,net.minecraft.world.entity.LivingEntity entity)` | member | - | `net/minecraft/world/item/ElytraItem.java:9` |
| `UP-99babf82` | `net.minecraft.world.item.FishingRodItem` | `canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction toolAction)` | member | - | `net/minecraft/world/item/FishingRodItem.java:22` |
| `UP-2a1c8206` | `net.minecraft.world.item.FishingRodItem` | `original` | member | - | `net/minecraft/world/item/FishingRodItem.java:7` |
| `UP-a66ed215` | `net.minecraft.world.item.HoeItem` | `toolModifiedState` | member | - | `net/minecraft/world/item/HoeItem.java:21` |
| `UP-c2236be6` | `net.minecraft.world.item.HoeItem` | `pair` | member | - | `net/minecraft/world/item/HoeItem.java:22` |
| `UP-403551dc` | `net.minecraft.world.item.HoeItem` | `canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction toolAction)` | member | - | `net/minecraft/world/item/HoeItem.java:33` |
| `UP-c1785240` | `net.minecraft.world.item.Item` | `BY_BLOCK` | member | - | `net/minecraft/world/item/Item.java:14` |
| `UP-391dc2a2` | `net.minecraft.world.item.Item` | `builtComponents` | member | - | `net/minecraft/world/item/Item.java:31` |
| `UP-f10d0aa5` | `net.minecraft.world.item.Item` | `renderProperties` | member | - | `net/minecraft/world/item/Item.java:80` |
| `UP-992f7eba` | `net.minecraft.world.item.Item` | `getRenderPropertiesInternal()` | member | - | `net/minecraft/world/item/Item.java:86` |
| `UP-c71e3436` | `net.minecraft.world.item.Item` | `initClient()` | member | - | `net/minecraft/world/item/Item.java:90` |
| `UP-1c9a4058` | `net.minecraft.world.item.ItemDisplayContext` | `CODEC` | member | - | `net/minecraft/world/item/ItemDisplayContext.java:18` |
| `UP-62b15548` | `net.minecraft.world.item.ItemDisplayContext` | `BY_ID` | member | - | `net/minecraft/world/item/ItemDisplayContext.java:19` |
| `UP-846843be` | `net.minecraft.world.item.ItemDisplayContext` | `isModded` | member | - | `net/minecraft/world/item/ItemDisplayContext.java:36` |
| `UP-62b829d2` | `net.minecraft.world.item.ItemDisplayContext` | `fallback` | member | - | `net/minecraft/world/item/ItemDisplayContext.java:38` |
| `UP-3cf9a27b` | `net.minecraft.world.item.ItemDisplayContext` | `ItemDisplayContext(net.minecraft.resources.ResourceLocation serializeName,ItemDisplayContext fallback)` | member | - | `net/minecraft/world/item/ItemDisplayContext.java:40` |
| `UP-f7cd0eea` | `net.minecraft.world.item.ItemDisplayContext` | `isModded()` | member | - | `net/minecraft/world/item/ItemDisplayContext.java:47` |
| `UP-7c21c66b` | `net.minecraft.world.item.ItemDisplayContext` | `create(String keyName,net.minecraft.resources.ResourceLocation serializedName,@javax.annotation.Nullable ItemDisplayContext fallback)` | member | - | `net/minecraft/world/item/ItemDisplayContext.java:55` |
| `UP-613897bc` | `net.minecraft.world.item.ItemStack` | `onItemUseFirst(UseOnContext p_41662_)` | member | - | `net/minecraft/world/item/ItemStack.java:37` |
| `UP-8c48551c` | `net.minecraft.world.item.ItemStack` | `onItemUse(UseOnContext p_41662_,java.util.function.Function<UseOnContext, InteractionResult> callback)` | member | - | `net/minecraft/world/item/ItemStack.java:41` |
| `UP-f18f45f1` | `net.minecraft.world.item.ItemStack` | `interactionresult` | member | - | `net/minecraft/world/item/ItemStack.java:49` |
| `UP-2dcc9853` | `net.minecraft.world.item.Items` | `registerBlocks(java.util.Map<Block, Item> map,Item self)` | member | - | `net/minecraft/world/item/Items.java:10` |
| `UP-305d92e7` | `net.minecraft.world.item.Items` | `removeFromBlockToItemMap(java.util.Map<Block, Item> map,Item self)` | member | - | `net/minecraft/world/item/Items.java:18` |
| `UP-06235c3f` | `net.minecraft.world.item.Items` | `blockitem` | member | - | `net/minecraft/world/item/Items.java:8` |
| `UP-eadb77bb` | `net.minecraft.world.item.MobBucketItem` | `emptySoundSupplier` | member | - | `net/minecraft/world/item/MobBucketItem.java:10` |
| `UP-9bd5ed24` | `net.minecraft.world.item.MobBucketItem` | `MobBucketItem(java.util.function.Supplier<? extends EntityType<?>> entitySupplier,java.util.function.Supplier<? extends Fluid> fluidSupplier,java.util.function.Supplier<? extends SoundEvent> soundSupplier,Item.Properties properties)` | member | - | `net/minecraft/world/item/MobBucketItem.java:20` |
| `UP-d87fab7d` | `net.minecraft.world.item.MobBucketItem` | `getFishType()` | member | - | `net/minecraft/world/item/MobBucketItem.java:56` |
| `UP-55e097c2` | `net.minecraft.world.item.MobBucketItem` | `getEmptySound()` | member | - | `net/minecraft/world/item/MobBucketItem.java:60` |
| `UP-a7f6e49d` | `net.minecraft.world.item.MobBucketItem` | `entityTypeSupplier` | member | - | `net/minecraft/world/item/MobBucketItem.java:9` |
| `UP-fa63a60c` | `net.minecraft.world.item.PickaxeItem` | `canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction toolAction)` | member | - | `net/minecraft/world/item/PickaxeItem.java:9` |
| `UP-fa0cf035` | `net.minecraft.world.item.ProjectileWeaponItem` | `infinite` | member | - | `net/minecraft/world/item/ProjectileWeaponItem.java:15` |
| `UP-ce4f8582` | `net.minecraft.world.item.ProjectileWeaponItem` | `customArrow(AbstractArrow arrow)` | member | - | `net/minecraft/world/item/ProjectileWeaponItem.java:29` |
| `UP-c01064f3` | `net.minecraft.world.item.RecordItem` | `soundSupplier` | member | - | `net/minecraft/world/item/RecordItem.java:13` |
| `UP-8b9bbf7e` | `net.minecraft.world.item.RecordItem` | `RecordItem(int comparatorValue,java.util.function.Supplier<SoundEvent> soundSupplier,Item.Properties builder,int lengthInTicks)` | member | - | `net/minecraft/world/item/RecordItem.java:36` |
| `UP-c534c683` | `net.minecraft.world.item.ShearsItem` | `pos` | member | - | `net/minecraft/world/item/ShearsItem.java:15` |
| `UP-c21fafe4` | `net.minecraft.world.item.ShearsItem` | `canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction toolAction)` | member | - | `net/minecraft/world/item/ShearsItem.java:32` |
| `UP-1ddfcde5` | `net.minecraft.world.item.ShearsItem` | `interactLivingEntity(ItemStack stack,Player playerIn,LivingEntity entity,net.minecraft.world.InteractionHand hand)` | member | - | `net/minecraft/world/item/ShearsItem.java:9` |
| `UP-daaef58a` | `net.minecraft.world.item.ShieldItem` | `canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction toolAction)` | member | - | `net/minecraft/world/item/ShieldItem.java:9` |
| `UP-916573b6` | `net.minecraft.world.item.ShovelItem` | `getShovelPathingState(BlockState originalState)` | member | - | `net/minecraft/world/item/ShovelItem.java:22` |
| `UP-652430d0` | `net.minecraft.world.item.ShovelItem` | `canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction toolAction)` | member | - | `net/minecraft/world/item/ShovelItem.java:27` |
| `UP-4c4ce46d` | `net.minecraft.world.item.ShovelItem` | `blockstate1` | member | - | `net/minecraft/world/item/ShovelItem.java:8` |
| `UP-1649a783` | `net.minecraft.world.item.SpawnEggItem` | `getDefaultType()` | member | - | `net/minecraft/world/item/SpawnEggItem.java:46` |
| `UP-b8ea3e6f` | `net.minecraft.world.item.StandingAndWallBlockItem` | `removeFromBlockToItemMap(Map<Block, Item> blockToItemMap,Item itemIn)` | member | - | `net/minecraft/world/item/StandingAndWallBlockItem.java:8` |
| `UP-04e9d8b9` | `net.minecraft.world.item.SwordItem` | `canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction toolAction)` | member | - | `net/minecraft/world/item/SwordItem.java:9` |
| `UP-8d49fabe` | `net.minecraft.world.item.alchemy.PotionBrewing` | `recipes` | member | - | `net/minecraft/world/item/alchemy/PotionBrewing.java:114` |
| `UP-266ac239` | `net.minecraft.world.item.alchemy.PotionBrewing` | `add(net.minecraftforge.common.brewing.IBrewingRecipe recipe)` | member | - | `net/minecraft/world/item/alchemy/PotionBrewing.java:122` |
| `UP-4686b409` | `net.minecraft.world.item.alchemy.PotionBrewing` | `PotionBrewing(List<Ingredient> p_331253_,List<PotionBrewing.Mix<Potion>> p_333814_,List<PotionBrewing.Mix<Item>> p_332419_,Builder builder)` | member | - | `net/minecraft/world/item/alchemy/PotionBrewing.java:13` |
| `UP-d7ef06b1` | `net.minecraft.world.item.alchemy.PotionBrewing` | `output` | member | - | `net/minecraft/world/item/alchemy/PotionBrewing.java:68` |
| `UP-91c34917` | `net.minecraft.world.item.alchemy.PotionBrewing` | `recipes` | member | - | `net/minecraft/world/item/alchemy/PotionBrewing.java:7` |
| `UP-453078ae` | `net.minecraft.world.item.alchemy.PotionBrewing` | `mixVanilla(ItemStack p_43530_,ItemStack p_43531_)` | member | - | `net/minecraft/world/item/alchemy/PotionBrewing.java:76` |
| `UP-e4e3b278` | `net.minecraft.world.item.alchemy.PotionBrewing` | `isValidInput(ItemStack stack)` | member | - | `net/minecraft/world/item/alchemy/PotionBrewing.java:87` |
| `UP-b7b1440c` | `net.minecraft.world.item.alchemy.PotionBrewing` | `getRecipes()` | member | - | `net/minecraft/world/item/alchemy/PotionBrewing.java:99` |
| `UP-e970cd66` | `net.minecraft.world.item.crafting.Ingredient` | `CONTENTS_STREAM_CODEC` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:15` |
| `UP-7cd48a13` | `net.minecraft.world.item.crafting.Ingredient` | `VANILLA_CODEC` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:24` |
| `UP-a0da15a7` | `net.minecraft.world.item.crafting.Ingredient` | `VANILLA_MAP_CODEC` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:25` |
| `UP-5c0ce125` | `net.minecraft.world.item.crafting.Ingredient` | `CODEC` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:26` |
| `UP-49271a23` | `net.minecraft.world.item.crafting.Ingredient` | `VANILLA_CODEC_NONEMPTY` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:27` |
| `UP-3da82a50` | `net.minecraft.world.item.crafting.Ingredient` | `CODEC_NONEMPTY` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:28` |
| `UP-0f4db59c` | `net.minecraft.world.item.crafting.Ingredient` | `invalidationCounter` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:29` |
| `UP-e9b92659` | `net.minecraft.world.item.crafting.Ingredient` | `checkInvalidation()` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:56` |
| `UP-a7f85dec` | `net.minecraft.world.item.crafting.Ingredient` | `currentInvalidationCounter` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:57` |
| `UP-713602c4` | `net.minecraft.world.item.crafting.Ingredient` | `markValid()` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:65` |
| `UP-4a20ba45` | `net.minecraft.world.item.crafting.Ingredient` | `invalidate()` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:69` |
| `UP-c82f4193` | `net.minecraft.world.item.crafting.Ingredient` | `isSimple()` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:74` |
| `UP-f1430ed9` | `net.minecraft.world.item.crafting.Ingredient` | `isVanilla` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:78` |
| `UP-583e8c62` | `net.minecraft.world.item.crafting.Ingredient` | `isVanilla()` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:79` |
| `UP-79285292` | `net.minecraft.world.item.crafting.Ingredient` | `INVALIDATION_COUNTER` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:8` |
| `UP-3d16cb59` | `net.minecraft.world.item.crafting.Ingredient` | `serializer()` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:83` |
| `UP-d09f9684` | `net.minecraft.world.item.crafting.Ingredient` | `toString()` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:89` |
| `UP-e2d1070f` | `net.minecraft.world.item.crafting.Ingredient` | `invalidateAll()` | member | - | `net/minecraft/world/item/crafting/Ingredient.java:9` |
| `UP-296d6328` | `net.minecraft.world.item.crafting.Recipe` | `item` | member | - | `net/minecraft/world/item/crafting/Recipe.java:8` |
| `UP-a5c5eefb` | `net.minecraft.world.item.crafting.RecipeManager` | `RecipeManager(HolderLookup.Provider p_330459_,net.minecraftforge.common.crafting.conditions.ICondition.IContext context)` | member | - | `net/minecraft/world/item/crafting/RecipeManager.java:14` |
| `UP-8874e02d` | `net.minecraft.world.item.crafting.RecipeType` | `toString()` | member | - | `net/minecraft/world/item/crafting/RecipeType.java:12` |
| `UP-94ec564e` | `net.minecraft.world.item.crafting.RecipeType` | `simple(final ResourceLocation name)` | member | - | `net/minecraft/world/item/crafting/RecipeType.java:8` |
| `UP-1139d831` | `net.minecraft.world.item.crafting.RecipeType` | `toString` | member | - | `net/minecraft/world/item/crafting/RecipeType.java:9` |
| `UP-ba9a3d97` | `net.minecraft.world.item.crafting.ShapedRecipe` | `MAX_HEIGHT` | member | - | `net/minecraft/world/item/crafting/ShapedRecipe.java:10` |
| `UP-9972be4b` | `net.minecraft.world.item.crafting.ShapedRecipe` | `setCraftingSize(int width,int height)` | member | - | `net/minecraft/world/item/crafting/ShapedRecipe.java:17` |
| `UP-5f2c5857` | `net.minecraft.world.item.crafting.ShapedRecipe` | `getRecipeWidth()` | member | - | `net/minecraft/world/item/crafting/ShapedRecipe.java:28` |
| `UP-fc7e6dc5` | `net.minecraft.world.item.crafting.ShapedRecipe` | `getRecipeHeight()` | member | - | `net/minecraft/world/item/crafting/ShapedRecipe.java:33` |
| `UP-85f47b78` | `net.minecraft.world.item.crafting.ShapedRecipe` | `MAX_WIDTH` | member | - | `net/minecraft/world/item/crafting/ShapedRecipe.java:9` |
| `UP-2f376eb8` | `net.minecraft.world.item.crafting.ShapelessRecipe` | `isSimple` | member | - | `net/minecraft/world/item/crafting/ShapelessRecipe.java:7` |
| `UP-a1af6926` | `net.minecraft.world.item.crafting.ShulkerBoxColoring` | `block` | member | - | `net/minecraft/world/item/crafting/ShulkerBoxColoring.java:35` |
| `UP-8c56e9ca` | `net.minecraft.world.item.enchantment.EnchantmentHelper` | `i` | member | - | `net/minecraft/world/item/enchantment/EnchantmentHelper.java:33` |
| `UP-e083c13e` | `net.minecraft.world.item.enchantment.EnchantmentHelper` | `i` | member | - | `net/minecraft/world/item/enchantment/EnchantmentHelper.java:42` |
| `UP-e1aecc0e` | `net.minecraft.world.level.BaseSpawner` | `getSpawnerEntity()` | member | - | `net/minecraft/world/level/BaseSpawner.java:29` |
| `UP-8d9eff3f` | `net.minecraft.world.level.BaseSpawner` | `getSpawnerBlockEntity()` | member | - | `net/minecraft/world/level/BaseSpawner.java:34` |
| `UP-c3e42506` | `net.minecraft.world.level.DataPackConfig` | `addModPacks(List<String> modPacks)` | member | - | `net/minecraft/world/level/DataPackConfig.java:18` |
| `UP-67c080aa` | `net.minecraft.world.level.ForcedChunksSavedData` | `blockForcedChunks` | member | - | `net/minecraft/world/level/ForcedChunksSavedData.java:25` |
| `UP-c5db559a` | `net.minecraft.world.level.ForcedChunksSavedData` | `entityForcedChunks` | member | - | `net/minecraft/world/level/ForcedChunksSavedData.java:26` |
| `UP-010db2c9` | `net.minecraft.world.level.ForcedChunksSavedData` | `getBlockForcedChunks()` | member | - | `net/minecraft/world/level/ForcedChunksSavedData.java:28` |
| `UP-bd333a19` | `net.minecraft.world.level.ForcedChunksSavedData` | `getEntityForcedChunks()` | member | - | `net/minecraft/world/level/ForcedChunksSavedData.java:32` |
| `UP-5cb92286` | `net.minecraft.world.level.Level` | `restoringBlockSnapshots` | member | - | `net/minecraft/world/level/Level.java:16` |
| `UP-a983f5b8` | `net.minecraft.world.level.Level` | `captureBlockSnapshots` | member | - | `net/minecraft/world/level/Level.java:17` |
| `UP-c462e997` | `net.minecraft.world.level.Level` | `capturedBlockSnapshots` | member | - | `net/minecraft/world/level/Level.java:18` |
| `UP-4596b224` | `net.minecraft.world.level.Level` | `freshBlockEntities` | member | - | `net/minecraft/world/level/Level.java:19` |
| `UP-b0d3de39` | `net.minecraft.world.level.Level` | `pendingFreshBlockEntities` | member | - | `net/minecraft/world/level/Level.java:20` |
| `UP-815932d6` | `net.minecraft.world.level.Level` | `maxEntityRadius` | member | - | `net/minecraft/world/level/Level.java:217` |
| `UP-224b70d7` | `net.minecraft.world.level.Level` | `getMaxEntityRadius()` | member | - | `net/minecraft/world/level/Level.java:220` |
| `UP-1148da24` | `net.minecraft.world.level.Level` | `increaseMaxEntityRadius(double value)` | member | - | `net/minecraft/world/level/Level.java:225` |
| `UP-a9923e0b` | `net.minecraft.world.level.Level` | `blockSnapshot` | member | - | `net/minecraft/world/level/Level.java:38` |
| `UP-0ff10b31` | `net.minecraft.world.level.Level` | `old` | member | - | `net/minecraft/world/level/Level.java:44` |
| `UP-2f94a3e3` | `net.minecraft.world.level.Level` | `oldLight` | member | - | `net/minecraft/world/level/Level.java:45` |
| `UP-ac867f6c` | `net.minecraft.world.level.Level` | `oldOpacity` | member | - | `net/minecraft/world/level/Level.java:46` |
| `UP-a782aba6` | `net.minecraft.world.level.Level` | `markAndNotifyBlock(BlockPos p_46605_,@Nullable LevelChunk levelchunk,BlockState blockstate,BlockState p_46606_,int p_46607_,int p_46608_)` | member | - | `net/minecraft/world/level/Level.java:64` |
| `UP-bcba7bb0` | `net.minecraft.world.level.Level` | `block` | member | - | `net/minecraft/world/level/Level.java:65` |
| `UP-99890fa9` | `net.minecraft.world.level.Level` | `blockstate1` | member | - | `net/minecraft/world/level/Level.java:66` |
| `UP-cca3e6e2` | `net.minecraft.world.level.Level` | `addFreshBlockEntities(java.util.Collection<BlockEntity> beList)` | member | - | `net/minecraft/world/level/Level.java:95` |
| `UP-a3767e7d` | `net.minecraft.world.level.LevelSettings` | `lifecycle` | member | - | `net/minecraft/world/level/LevelSettings.java:10` |
| `UP-86514867` | `net.minecraft.world.level.LevelSettings` | `withLifecycle(com.mojang.serialization.Lifecycle lifecycle)` | member | - | `net/minecraft/world/level/LevelSettings.java:64` |
| `UP-002ff46d` | `net.minecraft.world.level.LevelSettings` | `getLifecycle()` | member | - | `net/minecraft/world/level/LevelSettings.java:68` |
| `UP-59ee6d8b` | `net.minecraft.world.level.NaturalSpawner` | `mobcategory` | member | - | `net/minecraft/world/level/NaturalSpawner.java:61` |
| `UP-2a532921` | `net.minecraft.world.level.NaturalSpawner` | `mobcategory` | member | - | `net/minecraft/world/level/NaturalSpawner.java:8` |
| `UP-5c43db1c` | `net.minecraft.world.level.biome.Biome` | `modifiableBiomeInfo` | member | - | `net/minecraft/world/level/biome/Biome.java:29` |
| `UP-30110df5` | `net.minecraft.world.level.biome.Biome` | `modifiableBiomeInfo()` | member | - | `net/minecraft/world/level/biome/Biome.java:69` |
| `UP-4b8e2821` | `net.minecraft.world.level.biome.Biome` | `getModifiedClimateSettings()` | member | - | `net/minecraft/world/level/biome/Biome.java:77` |
| `UP-4fb6720f` | `net.minecraft.world.level.biome.Biome` | `getModifiedSpecialEffects()` | member | - | `net/minecraft/world/level/biome/Biome.java:85` |
| `UP-11574d1e` | `net.minecraft.world.level.biome.BiomeGenerationSettings` | `getCarvingStages()` | member | - | `net/minecraft/world/level/biome/BiomeGenerationSettings.java:25` |
| `UP-37beb6a3` | `net.minecraft.world.level.biome.BiomeGenerationSettings` | `carversView` | member | - | `net/minecraft/world/level/biome/BiomeGenerationSettings.java:7` |
| `UP-d655ebdf` | `net.minecraft.world.level.biome.BiomeSpecialEffects` | `BY_NAME` | member | - | `net/minecraft/world/level/biome/BiomeSpecialEffects.java:22` |
| `UP-7cd943d0` | `net.minecraft.world.level.biome.BiomeSpecialEffects` | `delegate` | member | - | `net/minecraft/world/level/biome/BiomeSpecialEffects.java:23` |
| `UP-a091a9b8` | `net.minecraft.world.level.biome.BiomeSpecialEffects` | `modifyColor(double p_48065_,double p_48066_,int p_48067_)` | member | - | `net/minecraft/world/level/biome/BiomeSpecialEffects.java:26` |
| `UP-c84a660c` | `net.minecraft.world.level.biome.BiomeSpecialEffects` | `GrassColorModifier(String name,ColorModifier delegate)` | member | - | `net/minecraft/world/level/biome/BiomeSpecialEffects.java:38` |
| `UP-d79f9b89` | `net.minecraft.world.level.biome.BiomeSpecialEffects` | `create(String name,String id,ColorModifier delegate)` | member | - | `net/minecraft/world/level/biome/BiomeSpecialEffects.java:43` |
| `UP-babdf593` | `net.minecraft.world.level.biome.BiomeSpecialEffects` | `init()` | member | - | `net/minecraft/world/level/biome/BiomeSpecialEffects.java:48` |
| `UP-38d89008` | `net.minecraft.world.level.biome.BiomeSpecialEffects` | `byName(String name)` | member | - | `net/minecraft/world/level/biome/BiomeSpecialEffects.java:53` |
| `UP-e8f5651c` | `net.minecraft.world.level.biome.MobSpawnSettings` | `getSpawnerTypes()` | member | - | `net/minecraft/world/level/biome/MobSpawnSettings.java:27` |
| `UP-72a92331` | `net.minecraft.world.level.biome.MobSpawnSettings` | `getEntityTypes()` | member | - | `net/minecraft/world/level/biome/MobSpawnSettings.java:31` |
| `UP-f89ad175` | `net.minecraft.world.level.biome.MobSpawnSettings` | `typesView` | member | - | `net/minecraft/world/level/biome/MobSpawnSettings.java:7` |
| `UP-5b2ca422` | `net.minecraft.world.level.biome.MobSpawnSettings` | `costView` | member | - | `net/minecraft/world/level/biome/MobSpawnSettings.java:8` |
| `UP-0c2cb63e` | `net.minecraft.world.level.block.BambooStalkBlock` | `vanilla` | member | - | `net/minecraft/world/level/block/BambooStalkBlock.java:17` |
| `UP-b79776a7` | `net.minecraft.world.level.block.BambooStalkBlock` | `getPlant(BlockGetter world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/BambooStalkBlock.java:43` |
| `UP-9c1eac0a` | `net.minecraft.world.level.block.BambooStalkBlock` | `state` | member | - | `net/minecraft/world/level/block/BambooStalkBlock.java:44` |
| `UP-34ba7689` | `net.minecraft.world.level.block.BaseRailBlock` | `railshape` | member | - | `net/minecraft/world/level/block/BaseRailBlock.java:25` |
| `UP-5db85e29` | `net.minecraft.world.level.block.BaseRailBlock` | `isFlexibleRail(BlockState state,BlockGetter world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/BaseRailBlock.java:57` |
| `UP-15356911` | `net.minecraft.world.level.block.BaseRailBlock` | `getRailDirection(BlockState state,BlockGetter world,BlockPos pos,@org.jetbrains.annotations.Nullable net.minecraft.world.entity.vehicle.AbstractMinecart cart)` | member | - | `net/minecraft/world/level/block/BaseRailBlock.java:62` |
| `UP-f7a7704f` | `net.minecraft.world.level.block.Block` | `renderProperties` | member | - | `net/minecraft/world/level/block/Block.java:106` |
| `UP-32d7941b` | `net.minecraft.world.level.block.Block` | `getRenderPropertiesInternal()` | member | - | `net/minecraft/world/level/block/Block.java:112` |
| `UP-1ec1e3ef` | `net.minecraft.world.level.block.Block` | `initClient()` | member | - | `net/minecraft/world/level/block/Block.java:116` |
| `UP-78283ac5` | `net.minecraft.world.level.block.Block` | `initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientBlockExtensions> consumer)` | member | - | `net/minecraft/world/level/block/Block.java:128` |
| `UP-348ec642` | `net.minecraft.world.level.block.Block` | `canSustainPlant(BlockState state,BlockGetter world,BlockPos pos,Direction facing,net.minecraftforge.common.IPlantable plantable)` | member | - | `net/minecraft/world/level/block/Block.java:132` |
| `UP-c30505b3` | `net.minecraft.world.level.block.Block` | `BLOCK_STATE_REGISTRY` | member | - | `net/minecraft/world/level/block/Block.java:14` |
| `UP-db7d95bd` | `net.minecraft.world.level.block.Block` | `isBeach` | member | - | `net/minecraft/world/level/block/Block.java:155` |
| `UP-f8a41065` | `net.minecraft.world.level.block.Block` | `hasWater` | member | - | `net/minecraft/world/level/block/Block.java:156` |
| `UP-3891d7d3` | `net.minecraft.world.level.block.Block` | `adjacentBlockState` | member | - | `net/minecraft/world/level/block/Block.java:158` |
| `UP-d5ff5042` | `net.minecraft.world.level.block.Block` | `getSoundType(BlockState state,LevelReader level,BlockPos pos,@Nullable Entity entity)` | member | - | `net/minecraft/world/level/block/Block.java:171` |
| `UP-17b1fedd` | `net.minecraft.world.level.block.Block` | `dropResources(BlockState p_49882_,Level p_49883_,BlockPos p_49884_,@Nullable BlockEntity p_49885_,@Nullable Entity p_49886_,ItemStack p_49887_,boolean dropXp)` | member | - | `net/minecraft/world/level/block/Block.java:42` |
| `UP-928efac7` | `net.minecraft.world.level.block.BushBlock` | `getPlant(BlockGetter world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/BushBlock.java:29` |
| `UP-b10b72f3` | `net.minecraft.world.level.block.BushBlock` | `state` | member | - | `net/minecraft/world/level/block/BushBlock.java:30` |
| `UP-c8109ef7` | `net.minecraft.world.level.block.CactusBlock` | `getPlantType(BlockGetter world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/CactusBlock.java:53` |
| `UP-319886e9` | `net.minecraft.world.level.block.CactusBlock` | `getPlant(BlockGetter world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/CactusBlock.java:58` |
| `UP-50840172` | `net.minecraft.world.level.block.ChestBlock` | `rotated` | member | - | `net/minecraft/world/level/block/ChestBlock.java:8` |
| `UP-d4c4fca7` | `net.minecraft.world.level.block.ChorusPlantBlock` | `flag` | member | - | `net/minecraft/world/level/block/ChorusPlantBlock.java:19` |
| `UP-edd60529` | `net.minecraft.world.level.block.ComparatorBlock` | `onNeighborChange(BlockState state,net.minecraft.world.level.LevelReader world,BlockPos pos,BlockPos neighbor)` | member | - | `net/minecraft/world/level/block/ComparatorBlock.java:14` |
| `UP-2a7f7f78` | `net.minecraft.world.level.block.ComparatorBlock` | `getWeakChanges(BlockState state,net.minecraft.world.level.LevelReader world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/ComparatorBlock.java:9` |
| `UP-43180d33` | `net.minecraft.world.level.block.ConcretePowderBlock` | `shouldSolidify(BlockGetter p_52081_,BlockPos p_52082_,BlockState p_52083_,net.minecraft.world.level.material.FluidState fluidState)` | member | - | `net/minecraft/world/level/block/ConcretePowderBlock.java:16` |
| `UP-71e3dbe8` | `net.minecraft.world.level.block.ConcretePowderBlock` | `touchesLiquid(BlockGetter p_52065_,BlockPos p_52066_,BlockState state)` | member | - | `net/minecraft/world/level/block/ConcretePowderBlock.java:26` |
| `UP-f895212a` | `net.minecraft.world.level.block.CoralBlock` | `state` | member | - | `net/minecraft/world/level/block/CoralBlock.java:7` |
| `UP-54663c99` | `net.minecraft.world.level.block.DetectorRailBlock` | `registerDefaultState()` | member | - | `net/minecraft/world/level/block/DetectorRailBlock.java:10` |
| `UP-64e16557` | `net.minecraft.world.level.block.DetectorRailBlock` | `carts` | member | - | `net/minecraft/world/level/block/DetectorRailBlock.java:19` |
| `UP-3f5c0b49` | `net.minecraft.world.level.block.DetectorRailBlock` | `list1` | member | - | `net/minecraft/world/level/block/DetectorRailBlock.java:21` |
| `UP-1fc29386` | `net.minecraft.world.level.block.DropExperienceBlock` | `getExpDrop(BlockState state,net.minecraft.world.level.LevelReader level,net.minecraft.util.RandomSource randomSource,BlockPos pos,int fortuneLevel,int silkTouchLevel)` | member | - | `net/minecraft/world/level/block/DropExperienceBlock.java:14` |
| `UP-d2213e67` | `net.minecraft.world.level.block.FarmBlock` | `plant` | member | - | `net/minecraft/world/level/block/FarmBlock.java:20` |
| `UP-badb3d2b` | `net.minecraft.world.level.block.FarmBlock` | `state` | member | - | `net/minecraft/world/level/block/FarmBlock.java:21` |
| `UP-94d9982c` | `net.minecraft.world.level.block.FarmBlock` | `state` | member | - | `net/minecraft/world/level/block/FarmBlock.java:26` |
| `UP-65b7599e` | `net.minecraft.world.level.block.FenceGateBlock` | `FenceGateBlock(WoodType p_273340_,BlockBehaviour.Properties p_273352_,net.minecraft.sounds.SoundEvent openSound,net.minecraft.sounds.SoundEvent closeSound)` | member | - | `net/minecraft/world/level/block/FenceGateBlock.java:21` |
| `UP-1c6bdd36` | `net.minecraft.world.level.block.FenceGateBlock` | `openSound` | member | - | `net/minecraft/world/level/block/FenceGateBlock.java:7` |
| `UP-3c293c72` | `net.minecraft.world.level.block.FenceGateBlock` | `closeSound` | member | - | `net/minecraft/world/level/block/FenceGateBlock.java:8` |
| `UP-6a7ad9ad` | `net.minecraft.world.level.block.FireBlock` | `canCatchFire(BlockGetter world,BlockPos pos,Direction face)` | member | - | `net/minecraft/world/level/block/FireBlock.java:137` |
| `UP-68e2090e` | `net.minecraft.world.level.block.FireBlock` | `flag` | member | - | `net/minecraft/world/level/block/FireBlock.java:24` |
| `UP-f29fd9d7` | `net.minecraft.world.level.block.FireBlock` | `checkBurnOut(Level p_221151_,BlockPos p_221152_,int p_221153_,RandomSource p_221154_,int p_221155_,Direction face)` | member | - | `net/minecraft/world/level/block/FireBlock.java:76` |
| `UP-1a9f169c` | `net.minecraft.world.level.block.FireBlock` | `i` | member | - | `net/minecraft/world/level/block/FireBlock.java:77` |
| `UP-8e4d8357` | `net.minecraft.world.level.block.FlowerPotBlock` | `FlowerPotBlock(@org.jetbrains.annotations.Nullable java.util.function.Supplier<FlowerPotBlock> emptyPot,java.util.function.Supplier<? extends Block> p_53528_,BlockBehaviour.Properties properties)` | member | - | `net/minecraft/world/level/block/FlowerPotBlock.java:24` |
| `UP-57a6d78d` | `net.minecraft.world.level.block.FlowerPotBlock` | `fullPots` | member | - | `net/minecraft/world/level/block/FlowerPotBlock.java:69` |
| `UP-040bb988` | `net.minecraft.world.level.block.FlowerPotBlock` | `emptyPot` | member | - | `net/minecraft/world/level/block/FlowerPotBlock.java:70` |
| `UP-c2539a83` | `net.minecraft.world.level.block.FlowerPotBlock` | `flowerDelegate` | member | - | `net/minecraft/world/level/block/FlowerPotBlock.java:71` |
| `UP-f04a18e0` | `net.minecraft.world.level.block.FlowerPotBlock` | `getEmptyPot()` | member | - | `net/minecraft/world/level/block/FlowerPotBlock.java:73` |
| `UP-19f76839` | `net.minecraft.world.level.block.FlowerPotBlock` | `addPlant(net.minecraft.resources.ResourceLocation flower,java.util.function.Supplier<? extends Block> fullPot)` | member | - | `net/minecraft/world/level/block/FlowerPotBlock.java:77` |
| `UP-e107bfcb` | `net.minecraft.world.level.block.FlowerPotBlock` | `getFullPotsView()` | member | - | `net/minecraft/world/level/block/FlowerPotBlock.java:84` |
| `UP-7e11973a` | `net.minecraft.world.level.block.LiquidBlock` | `LiquidBlock(java.util.function.Supplier<? extends FlowingFluid> p_54694_,BlockBehaviour.Properties p_54695_)` | member | - | `net/minecraft/world/level/block/LiquidBlock.java:32` |
| `UP-f7e0adb8` | `net.minecraft.world.level.block.LiquidBlock` | `supplier` | member | - | `net/minecraft/world/level/block/LiquidBlock.java:78` |
| `UP-9b9c3beb` | `net.minecraft.world.level.block.LiquidBlock` | `getFluid()` | member | - | `net/minecraft/world/level/block/LiquidBlock.java:79` |
| `UP-61b4ae4e` | `net.minecraft.world.level.block.LiquidBlock` | `fluidStateCacheInitialized` | member | - | `net/minecraft/world/level/block/LiquidBlock.java:83` |
| `UP-f7919304` | `net.minecraft.world.level.block.LiquidBlock` | `initFluidStateCache()` | member | - | `net/minecraft/world/level/block/LiquidBlock.java:84` |
| `UP-0b5710f9` | `net.minecraft.world.level.block.LiquidBlock` | `fluid` | member | - | `net/minecraft/world/level/block/LiquidBlock.java:9` |
| `UP-a743b685` | `net.minecraft.world.level.block.NoteBlock` | `_new` | member | - | `net/minecraft/world/level/block/NoteBlock.java:8` |
| `UP-a85d88c4` | `net.minecraft.world.level.block.PoweredRailBlock` | `PoweredRailBlock(BlockBehaviour.Properties p_55218_,boolean isPoweredRail)` | member | - | `net/minecraft/world/level/block/PoweredRailBlock.java:18` |
| `UP-2cb6a6e5` | `net.minecraft.world.level.block.PoweredRailBlock` | `registerDefaultState()` | member | - | `net/minecraft/world/level/block/PoweredRailBlock.java:24` |
| `UP-c7aecb6c` | `net.minecraft.world.level.block.PoweredRailBlock` | `railshape` | member | - | `net/minecraft/world/level/block/PoweredRailBlock.java:33` |
| `UP-319d48ab` | `net.minecraft.world.level.block.PoweredRailBlock` | `railshape` | member | - | `net/minecraft/world/level/block/PoweredRailBlock.java:46` |
| `UP-758d9822` | `net.minecraft.world.level.block.PoweredRailBlock` | `isActivatorRail()` | member | - | `net/minecraft/world/level/block/PoweredRailBlock.java:86` |
| `UP-c08bab20` | `net.minecraft.world.level.block.RailState` | `railshape` | member | - | `net/minecraft/world/level/block/RailState.java:16` |
| `UP-b260f6f4` | `net.minecraft.world.level.block.RailState` | `canMakeSlopes` | member | - | `net/minecraft/world/level/block/RailState.java:7` |
| `UP-37c8d4cb` | `net.minecraft.world.level.block.RedStoneOreBlock` | `getExpDrop(BlockState state,net.minecraft.world.level.LevelReader world,RandomSource randomSource,BlockPos pos,int fortune,int silktouch)` | member | - | `net/minecraft/world/level/block/RedStoneOreBlock.java:18` |
| `UP-c6cbf19e` | `net.minecraft.world.level.block.RedStoneWireBlock` | `blockPosBelow` | member | - | `net/minecraft/world/level/block/RedStoneWireBlock.java:24` |
| `UP-d039bb35` | `net.minecraft.world.level.block.SculkCatalystBlock` | `getExpDrop(BlockState state,net.minecraft.world.level.LevelReader level,RandomSource randomSource,BlockPos pos,int fortuneLevel,int silkTouchLevel)` | member | - | `net/minecraft/world/level/block/SculkCatalystBlock.java:14` |
| `UP-c5e2a4ad` | `net.minecraft.world.level.block.SculkSensorBlock` | `getExpDrop(BlockState state,net.minecraft.world.level.LevelReader level,RandomSource randomSource,BlockPos pos,int fortuneLevel,int silkTouchLevel)` | member | - | `net/minecraft/world/level/block/SculkSensorBlock.java:14` |
| `UP-59385396` | `net.minecraft.world.level.block.SculkShriekerBlock` | `getExpDrop(BlockState state,net.minecraft.world.level.LevelReader level,RandomSource randomSource,BlockPos pos,int fortuneLevel,int silkTouchLevel)` | member | - | `net/minecraft/world/level/block/SculkShriekerBlock.java:19` |
| `UP-dd52cdaf` | `net.minecraft.world.level.block.SpawnerBlock` | `getExpDrop(BlockState state,net.minecraft.world.level.LevelReader world,net.minecraft.util.RandomSource randomSource,BlockPos pos,int fortune,int silktouch)` | member | - | `net/minecraft/world/level/block/SpawnerBlock.java:19` |
| `UP-b5fc5b10` | `net.minecraft.world.level.block.SpongeBlock` | `spongeState` | member | - | `net/minecraft/world/level/block/SpongeBlock.java:7` |
| `UP-ddf52aab` | `net.minecraft.world.level.block.StemBlock` | `getPlantType(BlockGetter world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/StemBlock.java:31` |
| `UP-4daf8978` | `net.minecraft.world.level.block.SugarCaneBlock` | `soil` | member | - | `net/minecraft/world/level/block/SugarCaneBlock.java:32` |
| `UP-174004fe` | `net.minecraft.world.level.block.SugarCaneBlock` | `getPlantType(BlockGetter world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/SugarCaneBlock.java:53` |
| `UP-68c3eda7` | `net.minecraft.world.level.block.SugarCaneBlock` | `getPlant(BlockGetter world,BlockPos pos)` | member | - | `net/minecraft/world/level/block/SugarCaneBlock.java:58` |
| `UP-11d072ab` | `net.minecraft.world.level.block.TntBlock` | `onCaughtFire(BlockState state,Level world,BlockPos pos,@Nullable net.minecraft.core.Direction face,@Nullable LivingEntity igniter)` | member | - | `net/minecraft/world/level/block/TntBlock.java:67` |
| `UP-29c6456e` | `net.minecraft.world.level.block.TrapDoorBlock` | `downPos` | member | - | `net/minecraft/world/level/block/TrapDoorBlock.java:11` |
| `UP-36ba09a6` | `net.minecraft.world.level.block.TrapDoorBlock` | `down` | member | - | `net/minecraft/world/level/block/TrapDoorBlock.java:12` |
| `UP-fd91f190` | `net.minecraft.world.level.block.TrapDoorBlock` | `isLadder(BlockState state,net.minecraft.world.level.LevelReader world,BlockPos pos,net.minecraft.world.entity.LivingEntity entity)` | member | - | `net/minecraft/world/level/block/TrapDoorBlock.java:9` |
| `UP-bcd81bff` | `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | `burn(RegistryAccess p_266740_,@Nullable RecipeHolder<?> p_299450_,NonNullList<ItemStack> p_267073_,int p_267157_)` | member | - | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java:118` |
| `UP-3df2c228` | `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | `itemstack1` | member | - | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java:122` |
| `UP-7aa5471f` | `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> capability,@Nullable Direction facing)` | member | - | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java:169` |
| `UP-447f13d7` | `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | `invalidateCaps()` | member | - | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java:181` |
| `UP-4141871f` | `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | `reviveCaps()` | member | - | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java:189` |
| `UP-26266c3e` | `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | `recipeType` | member | - | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java:7` |
| `UP-c87fe66b` | `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | `canBurn(RegistryAccess p_266924_,@Nullable RecipeHolder<?> p_299207_,NonNullList<ItemStack> p_155007_,int p_155008_)` | member | - | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java:94` |
| `UP-86216197` | `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | `itemstack` | member | - | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java:97` |
| `UP-eef44efb` | `net.minecraft.world.level.block.entity.BaseContainerBlockEntity` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> cap,@org.jetbrains.annotations.Nullable net.minecraft.core.Direction side)` | member | - | `net/minecraft/world/level/block/entity/BaseContainerBlockEntity.java:13` |
| `UP-52471aa3` | `net.minecraft.world.level.block.entity.BaseContainerBlockEntity` | `invalidateCaps()` | member | - | `net/minecraft/world/level/block/entity/BaseContainerBlockEntity.java:20` |
| `UP-3b6d2420` | `net.minecraft.world.level.block.entity.BaseContainerBlockEntity` | `reviveCaps()` | member | - | `net/minecraft/world/level/block/entity/BaseContainerBlockEntity.java:26` |
| `UP-12bc5777` | `net.minecraft.world.level.block.entity.BaseContainerBlockEntity` | `itemHandler` | member | - | `net/minecraft/world/level/block/entity/BaseContainerBlockEntity.java:8` |
| `UP-cc39cb80` | `net.minecraft.world.level.block.entity.BaseContainerBlockEntity` | `createUnSidedHandler()` | member | - | `net/minecraft/world/level/block/entity/BaseContainerBlockEntity.java:9` |
| `UP-491a44d6` | `net.minecraft.world.level.block.entity.BeaconBlockEntity` | `afloat` | member | - | `net/minecraft/world/level/block/entity/BeaconBlockEntity.java:9` |
| `UP-4f917eb1` | `net.minecraft.world.level.block.entity.BlockEntity` | `onChunkUnloaded()` | member | - | `net/minecraft/world/level/block/entity/BlockEntity.java:49` |
| `UP-8f9f76d3` | `net.minecraft.world.level.block.entity.BrewingStandBlockEntity` | `itemstack1` | member | - | `net/minecraft/world/level/block/entity/BrewingStandBlockEntity.java:13` |
| `UP-9f97c754` | `net.minecraft.world.level.block.entity.BrewingStandBlockEntity` | `potionbrewing` | member | - | `net/minecraft/world/level/block/entity/BrewingStandBlockEntity.java:30` |
| `UP-adc8d4cf` | `net.minecraft.world.level.block.entity.BrewingStandBlockEntity` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> capability,@Nullable Direction facing)` | member | - | `net/minecraft/world/level/block/entity/BrewingStandBlockEntity.java:45` |
| `UP-627b4a1c` | `net.minecraft.world.level.block.entity.BrewingStandBlockEntity` | `invalidateCaps()` | member | - | `net/minecraft/world/level/block/entity/BrewingStandBlockEntity.java:57` |
| `UP-8a34865f` | `net.minecraft.world.level.block.entity.BrewingStandBlockEntity` | `reviveCaps()` | member | - | `net/minecraft/world/level/block/entity/BrewingStandBlockEntity.java:65` |
| `UP-d8958bd9` | `net.minecraft.world.level.block.entity.ChestBlockEntity` | `setBlockState(BlockState p_155251_)` | member | - | `net/minecraft/world/level/block/entity/ChestBlockEntity.java:10` |
| `UP-6eb59eb8` | `net.minecraft.world.level.block.entity.ChestBlockEntity` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> cap,Direction side)` | member | - | `net/minecraft/world/level/block/entity/ChestBlockEntity.java:20` |
| `UP-2f38cf82` | `net.minecraft.world.level.block.entity.ChestBlockEntity` | `createHandler()` | member | - | `net/minecraft/world/level/block/entity/ChestBlockEntity.java:29` |
| `UP-c29c5d50` | `net.minecraft.world.level.block.entity.ChestBlockEntity` | `state` | member | - | `net/minecraft/world/level/block/entity/ChestBlockEntity.java:30` |
| `UP-bad6719b` | `net.minecraft.world.level.block.entity.ChestBlockEntity` | `inv` | member | - | `net/minecraft/world/level/block/entity/ChestBlockEntity.java:34` |
| `UP-572de991` | `net.minecraft.world.level.block.entity.ChestBlockEntity` | `invalidateCaps()` | member | - | `net/minecraft/world/level/block/entity/ChestBlockEntity.java:39` |
| `UP-3408cf8c` | `net.minecraft.world.level.block.entity.ChestBlockEntity` | `chestHandler` | member | - | `net/minecraft/world/level/block/entity/ChestBlockEntity.java:8` |
| `UP-7a7b4b51` | `net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity` | `getCapability(net.minecraftforge.common.capabilities.Capability<T> cap,@org.jetbrains.annotations.Nullable net.minecraft.core.Direction side)` | member | - | `net/minecraft/world/level/block/entity/ChiseledBookShelfBlockEntity.java:14` |
| `UP-921f1d2a` | `net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity` | `invalidateCaps()` | member | - | `net/minecraft/world/level/block/entity/ChiseledBookShelfBlockEntity.java:21` |
| `UP-1f7a6b3f` | `net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity` | `reviveCaps()` | member | - | `net/minecraft/world/level/block/entity/ChiseledBookShelfBlockEntity.java:27` |
| `UP-cd491aea` | `net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity` | `itemHandler` | member | - | `net/minecraft/world/level/block/entity/ChiseledBookShelfBlockEntity.java:8` |
| `UP-eaf01e1b` | `net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity` | `createUnSidedHandler()` | member | - | `net/minecraft/world/level/block/entity/ChiseledBookShelfBlockEntity.java:9` |
| `UP-b696a759` | `net.minecraft.world.level.block.entity.HangingSignBlockEntity` | `HangingSignBlockEntity(BlockEntityType<?> type,BlockPos pos,BlockState state)` | member | - | `net/minecraft/world/level/block/entity/HangingSignBlockEntity.java:7` |
| `UP-e7773723` | `net.minecraft.world.level.block.entity.HopperBlockEntity` | `ret` | member | - | `net/minecraft/world/level/block/entity/HopperBlockEntity.java:15` |
| `UP-30f10ca5` | `net.minecraft.world.level.block.entity.HopperBlockEntity` | `createUnSidedHandler()` | member | - | `net/minecraft/world/level/block/entity/HopperBlockEntity.java:27` |
| `UP-3404fa7c` | `net.minecraft.world.level.block.entity.HopperBlockEntity` | `getLastUpdateTime()` | member | - | `net/minecraft/world/level/block/entity/HopperBlockEntity.java:31` |
| `UP-3a460268` | `net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity` | `createUnSidedHandler()` | member | - | `net/minecraft/world/level/block/entity/ShulkerBoxBlockEntity.java:19` |
| `UP-ad5f5a5b` | `net.minecraft.world.level.block.entity.SignBlockEntity` | `getRenderBoundingBox()` | member | - | `net/minecraft/world/level/block/entity/SignBlockEntity.java:8` |
| `UP-89742c9b` | `net.minecraft.world.level.block.entity.SpawnerBlockEntity` | `getSpawnerBlockEntity()` | member | - | `net/minecraft/world/level/block/entity/SpawnerBlockEntity.java:11` |
| `UP-018ccc4f` | `net.minecraft.world.level.block.piston.PistonBaseBlock` | `rotate(BlockState state,net.minecraft.world.level.LevelAccessor world,BlockPos pos,Rotation direction)` | member | - | `net/minecraft/world/level/block/piston/PistonBaseBlock.java:34` |
| `UP-388440f9` | `net.minecraft.world.level.block.state.BlockBehaviour` | `reaction` | member | - | `net/minecraft/world/level/block/state/BlockBehaviour.java:138` |
| `UP-3382de36` | `net.minecraft.world.level.block.state.BlockBehaviour` | `lootTableSupplier` | member | - | `net/minecraft/world/level/block/state/BlockBehaviour.java:147` |
| `UP-489d02b4` | `net.minecraft.world.level.block.state.BlockBehaviour` | `lootTableCache` | member | - | `net/minecraft/world/level/block/state/BlockBehaviour.java:16` |
| `UP-2ca66cf2` | `net.minecraft.world.level.block.state.BlockBehaviour` | `lootFrom(java.util.function.Supplier<? extends Block> blockIn)` | member | - | `net/minecraft/world/level/block/state/BlockBehaviour.java:166` |
| `UP-e6a71e35` | `net.minecraft.world.level.block.state.BlockBehaviour` | `resourcelocation` | member | - | `net/minecraft/world/level/block/state/BlockBehaviour.java:23` |
| `UP-23d6e20a` | `net.minecraft.world.level.block.state.BlockBehaviour` | `i` | member | - | `net/minecraft/world/level/block/state/BlockBehaviour.java:64` |
| `UP-0003fe24` | `net.minecraft.world.level.block.state.BlockBehaviour` | `lootTableSupplier` | member | - | `net/minecraft/world/level/block/state/BlockBehaviour.java:7` |
| `UP-9c152bfd` | `net.minecraft.world.level.block.state.BlockBehaviour` | `isAir(BlockState state)` | member | - | `net/minecraft/world/level/block/state/BlockBehaviour.java:98` |
| `UP-01d3d929` | `net.minecraft.world.level.chunk.ChunkAccess` | `findBlocks(java.util.function.BiPredicate<BlockState, BlockPos> p_285343_,BiConsumer<BlockPos, BlockState> p_285030_)` | member | - | `net/minecraft/world/level/chunk/ChunkAccess.java:15` |
| `UP-246e5bbd` | `net.minecraft.world.level.chunk.ChunkAccess` | `getWorldForge()` | member | - | `net/minecraft/world/level/chunk/ChunkAccess.java:43` |
| `UP-80ede099` | `net.minecraft.world.level.chunk.ChunkGenerator` | `refreshFeaturesPerStep()` | member | - | `net/minecraft/world/level/chunk/ChunkGenerator.java:23` |
| `UP-781e1305` | `net.minecraft.world.level.chunk.ChunkGenerator` | `featuresPerStep` | member | - | `net/minecraft/world/level/chunk/ChunkGenerator.java:8` |
| `UP-cfdcceeb` | `net.minecraft.world.level.chunk.ImposterProtoChunk` | `findBlocks(java.util.function.BiPredicate<BlockState, BlockPos> p_285343_,BiConsumer<BlockPos, BlockState> p_285030_)` | member | - | `net/minecraft/world/level/chunk/ImposterProtoChunk.java:9` |
| `UP-8222a576` | `net.minecraft.world.level.chunk.LevelChunk` | `capProvider` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:112` |
| `UP-c1cef7ef` | `net.minecraft.world.level.chunk.LevelChunk` | `getCapability(@org.jetbrains.annotations.NotNull net.minecraftforge.common.capabilities.Capability<T> cap,@org.jetbrains.annotations.Nullable net.minecraft.core.Direction side)` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:116` |
| `UP-155ac116` | `net.minecraft.world.level.chunk.LevelChunk` | `areCapsCompatible(net.minecraftforge.common.capabilities.CapabilityProvider<LevelChunk> other)` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:121` |
| `UP-d71f6a36` | `net.minecraft.world.level.chunk.LevelChunk` | `areCapsCompatible(@org.jetbrains.annotations.Nullable net.minecraftforge.common.capabilities.CapabilityDispatcher other)` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:126` |
| `UP-a3147aaa` | `net.minecraft.world.level.chunk.LevelChunk` | `invalidateCaps()` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:131` |
| `UP-8a5eda5b` | `net.minecraft.world.level.chunk.LevelChunk` | `reviveCaps()` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:136` |
| `UP-4f367d01` | `net.minecraft.world.level.chunk.LevelChunk` | `writeCapsToNBT()` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:176` |
| `UP-98881bc5` | `net.minecraft.world.level.chunk.LevelChunk` | `readCapsFromNBT(CompoundTag tag)` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:187` |
| `UP-96945818` | `net.minecraft.world.level.chunk.LevelChunk` | `getWorldForge()` | member | - | `net/minecraft/world/level/chunk/LevelChunk.java:192` |
| `UP-80c1ab76` | `net.minecraft.world.level.chunk.storage.ChunkSerializer` | `capTag` | member | - | `net/minecraft/world/level/chunk/storage/ChunkSerializer.java:36` |
| `UP-aa3df0d7` | `net.minecraft.world.level.dimension.end.EndDragonFight` | `removePlayer(ServerPlayer player)` | member | - | `net/minecraft/world/level/dimension/end/EndDragonFight.java:11` |
| `UP-66d2bb90` | `net.minecraft.world.level.dimension.end.EndDragonFight` | `addPlayer(ServerPlayer player)` | member | - | `net/minecraft/world/level/dimension/end/EndDragonFight.java:7` |
| `UP-93b81e29` | `net.minecraft.world.level.entity.PersistentEntitySectionManager` | `addEntityWithoutEvent(T p_157539_,boolean p_157540_)` | member | - | `net/minecraft/world/level/entity/PersistentEntitySectionManager.java:18` |
| `UP-4b9a8bf2` | `net.minecraft.world.level.entity.PersistentEntitySectionManager` | `realEntity` | member | - | `net/minecraft/world/level/entity/PersistentEntitySectionManager.java:37` |
| `UP-c24fac90` | `net.minecraft.world.level.entity.PersistentEntitySectionManager` | `oldSectionKey` | member | - | `net/minecraft/world/level/entity/PersistentEntitySectionManager.java:51` |
| `UP-8e8e9ccc` | `net.minecraft.world.level.entity.PersistentEntitySectionManager` | `addNewEntityWithoutEvent(T entity)` | member | - | `net/minecraft/world/level/entity/PersistentEntitySectionManager.java:7` |
| `UP-779e9b75` | `net.minecraft.world.level.entity.TransientEntitySectionManager` | `oldSectionKey` | member | - | `net/minecraft/world/level/entity/TransientEntitySectionManager.java:21` |
| `UP-40db8c65` | `net.minecraft.world.level.entity.TransientEntitySectionManager` | `realEntity` | member | - | `net/minecraft/world/level/entity/TransientEntitySectionManager.java:7` |
| `UP-4df0ecd5` | `net.minecraft.world.level.levelgen.DebugLevelSource` | `initValidStates()` | member | - | `net/minecraft/world/level/levelgen/DebugLevelSource.java:8` |
| `UP-05e81da6` | `net.minecraft.world.level.levelgen.PhantomSpawner` | `l` | member | - | `net/minecraft/world/level/levelgen/PhantomSpawner.java:29` |
| `UP-0cc21d13` | `net.minecraft.world.level.levelgen.structure.Structure` | `settings` | member | - | `net/minecraft/world/level/levelgen/structure/Structure.java:10` |
| `UP-dcb49abb` | `net.minecraft.world.level.levelgen.structure.Structure` | `modifiableStructureInfo` | member | - | `net/minecraft/world/level/levelgen/structure/Structure.java:11` |
| `UP-12f6661d` | `net.minecraft.world.level.levelgen.structure.Structure` | `modifiableStructureInfo()` | member | - | `net/minecraft/world/level/levelgen/structure/Structure.java:57` |
| `UP-45c424b6` | `net.minecraft.world.level.levelgen.structure.Structure` | `getModifiedStructureSettings()` | member | - | `net/minecraft/world/level/levelgen/structure/Structure.java:64` |
| `UP-6aeee4ec` | `net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor` | `processEntity(LevelReader world,BlockPos seedPos,StructureTemplate.StructureEntityInfo rawEntityInfo,StructureTemplate.StructureEntityInfo entityInfo,StructurePlaceSettings placementSettings,StructureTemplate template)` | member | - | `net/minecraft/world/level/levelgen/structure/templatesystem/StructureProcessor.java:29` |
| `UP-0a62ad29` | `net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor` | `process(LevelReader level,BlockPos seed,BlockPos offset,StructureTemplate.StructureBlockInfo rawBlock,StructureTemplate.StructureBlockInfo block,StructurePlaceSettings settings,@Nullable StructureTemplate template)` | member | - | `net/minecraft/world/level/levelgen/structure/templatesystem/StructureProcessor.java:34` |
| `UP-f85c4985` | `net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate` | `processEntityInfos(@Nullable StructureTemplate template,LevelAccessor level,BlockPos seedPos,StructurePlaceSettings settings,List<StructureTemplate.StructureEntityInfo> entities)` | member | - | `net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate.java:103` |
| `UP-6d5138b5` | `net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate` | `processBlockInfos(ServerLevelAccessor p_278297_,BlockPos p_74519_,BlockPos p_74520_,StructurePlaceSettings p_74521_,List<StructureTemplate.StructureBlockInfo> p_74522_)` | member | - | `net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate.java:40` |
| `UP-02d925a2` | `net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate` | `addEntitiesToWorld(ServerLevelAccessor p_74524_,BlockPos p_74525_,StructurePlaceSettings placementIn)` | member | - | `net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate.java:68` |
| `UP-67d44751` | `net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate` | `transformedVec3d(StructurePlaceSettings placementIn,Vec3 pos)` | member | - | `net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate.java:7` |
| `UP-961f2348` | `net.minecraft.world.level.lighting.BlockLightEngine` | `i` | member | - | `net/minecraft/world/level/lighting/BlockLightEngine.java:17` |
| `UP-93818855` | `net.minecraft.world.level.lighting.BlockLightEngine` | `i` | member | - | `net/minecraft/world/level/lighting/BlockLightEngine.java:8` |
| `UP-595763fb` | `net.minecraft.world.level.material.FlowingFluid` | `canConvertToSource(FluidState state,Level level,BlockPos pos)` | member | - | `net/minecraft/world/level/material/FlowingFluid.java:26` |
| `UP-573c3b5a` | `net.minecraft.world.level.material.Fluid` | `forgeFluidType` | member | - | `net/minecraft/world/level/material/Fluid.java:18` |
| `UP-886b8b6d` | `net.minecraft.world.level.material.Fluid` | `getFluidType()` | member | - | `net/minecraft/world/level/material/Fluid.java:20` |
| `UP-af58cd4f` | `net.minecraft.world.level.material.LavaFluid` | `isFlammable(LevelReader p_76246_,BlockPos p_76247_,Direction face)` | member | - | `net/minecraft/world/level/material/LavaFluid.java:43` |
| `UP-351fd2f9` | `net.minecraft.world.level.pathfinder.PathType` | `getDanger()` | member | - | `net/minecraft/world/level/pathfinder/PathType.java:18` |
| `UP-a579483c` | `net.minecraft.world.level.pathfinder.PathType` | `create(String name,float malus)` | member | - | `net/minecraft/world/level/pathfinder/PathType.java:25` |
| `UP-b9267116` | `net.minecraft.world.level.portal.PortalShape` | `FRAME` | member | - | `net/minecraft/world/level/portal/PortalShape.java:8` |
| `UP-a044d910` | `net.minecraft.world.level.storage.LevelStorageSource` | `getWorldDir()` | member | - | `net/minecraft/world/level/storage/LevelStorageSource.java:29` |
| `UP-ef72caae` | `net.minecraft.world.level.storage.LevelStorageSource` | `getDataTagRaw(boolean fallback)` | member | - | `net/minecraft/world/level/storage/LevelStorageSource.java:7` |
| `UP-146466f7` | `net.minecraft.world.level.storage.LevelSummary` | `isLifecycleExperimental()` | member | - | `net/minecraft/world/level/storage/LevelSummary.java:20` |
| `UP-e5704e0f` | `net.minecraft.world.level.storage.PlayerDataStorage` | `getPlayerDataFolder()` | member | - | `net/minecraft/world/level/storage/PlayerDataStorage.java:28` |
| `UP-9e15711d` | `net.minecraft.world.level.storage.PrimaryLevelData` | `hasConfirmedExperimentalWarning()` | member | - | `net/minecraft/world/level/storage/PrimaryLevelData.java:34` |
| `UP-a279093c` | `net.minecraft.world.level.storage.PrimaryLevelData` | `confirmedExperimentalWarning` | member | - | `net/minecraft/world/level/storage/PrimaryLevelData.java:7` |
| `UP-2ae7ddb3` | `net.minecraft.world.level.storage.loot.LootContext` | `LootContext(LootParams p_287722_,RandomSource p_287702_,HolderGetter.Provider p_330439_,ResourceLocation queriedLootTableId)` | member | - | `net/minecraft/world/level/storage/loot/LootContext.java:13` |
| `UP-3096b41a` | `net.minecraft.world.level.storage.loot.LootContext` | `getLootingModifier()` | member | - | `net/minecraft/world/level/storage/loot/LootContext.java:25` |
| `UP-70ac8bc8` | `net.minecraft.world.level.storage.loot.LootContext` | `setQueriedLootTableId(ResourceLocation queriedLootTableId)` | member | - | `net/minecraft/world/level/storage/loot/LootContext.java:29` |
| `UP-fa3b8ecc` | `net.minecraft.world.level.storage.loot.LootContext` | `getQueriedLootTableId()` | member | - | `net/minecraft/world/level/storage/loot/LootContext.java:33` |
| `UP-56f0d9d3` | `net.minecraft.world.level.storage.loot.LootContext` | `Builder(LootContext context)` | member | - | `net/minecraft/world/level/storage/loot/LootContext.java:47` |
| `UP-a70aa06b` | `net.minecraft.world.level.storage.loot.LootContext` | `withQueriedLootTableId(ResourceLocation queriedLootTableId)` | member | - | `net/minecraft/world/level/storage/loot/LootContext.java:60` |
| `UP-d8275452` | `net.minecraft.world.level.storage.loot.LootContext` | `queriedLootTableId` | member | - | `net/minecraft/world/level/storage/loot/LootContext.java:7` |
| `UP-2807b7a9` | `net.minecraft.world.level.storage.loot.LootPool` | `CONDITIONAL_CODEC` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:14` |
| `UP-9c01904d` | `net.minecraft.world.level.storage.loot.LootPool` | `name` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:22` |
| `UP-9a0afde8` | `net.minecraft.world.level.storage.loot.LootPool` | `forge_condition` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:23` |
| `UP-9d9187f2` | `net.minecraft.world.level.storage.loot.LootPool` | `LootPool(List<LootPoolEntryContainer> p_298341_,List<LootItemCondition> p_297697_,List<LootItemFunction> p_299722_,NumberProvider p_165131_,NumberProvider p_165132_)` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:25` |
| `UP-d634452e` | `net.minecraft.world.level.storage.loot.LootPool` | `isFrozen` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:54` |
| `UP-acdc314a` | `net.minecraft.world.level.storage.loot.LootPool` | `checkFrozen()` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:57` |
| `UP-aae63beb` | `net.minecraft.world.level.storage.loot.LootPool` | `setName(final String name)` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:63` |
| `UP-c65cc865` | `net.minecraft.world.level.storage.loot.LootPool` | `name` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:80` |
| `UP-7fb51948` | `net.minecraft.world.level.storage.loot.LootPool` | `forge_condition` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:82` |
| `UP-aad5b344` | `net.minecraft.world.level.storage.loot.LootPool` | `name(String name)` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:90` |
| `UP-fd085642` | `net.minecraft.world.level.storage.loot.LootPool` | `when(net.minecraftforge.common.crafting.conditions.ICondition value)` | member | - | `net/minecraft/world/level/storage/loot/LootPool.java:95` |
| `UP-c5c0f05e` | `net.minecraft.world.level.storage.loot.LootTable` | `isFrozen` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:101` |
| `UP-ea2ef19f` | `net.minecraft.world.level.storage.loot.LootTable` | `freeze()` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:102` |
| `UP-b2af98c5` | `net.minecraft.world.level.storage.loot.LootTable` | `isFrozen()` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:107` |
| `UP-dfd662ac` | `net.minecraft.world.level.storage.loot.LootTable` | `checkFrozen()` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:111` |
| `UP-f8d529d1` | `net.minecraft.world.level.storage.loot.LootTable` | `lootTableId` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:69` |
| `UP-45def3ee` | `net.minecraft.world.level.storage.loot.LootTable` | `setLootTableId(final ResourceLocation id)` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:70` |
| `UP-3af20fdc` | `net.minecraft.world.level.storage.loot.LootTable` | `getLootTableId()` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:77` |
| `UP-8feef6e3` | `net.minecraft.world.level.storage.loot.LootTable` | `removePool(String name)` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:82` |
| `UP-aa29d3c7` | `net.minecraft.world.level.storage.loot.LootTable` | `addPool(LootPool pool)` | member | - | `net/minecraft/world/level/storage/loot/LootTable.java:93` |
| `UP-1feecd1e` | `net.minecraft.world.level.storage.loot.functions.LootingEnchantFunction` | `i` | member | - | `net/minecraft/world/level/storage/loot/functions/LootingEnchantFunction.java:8` |
| `UP-1b494ef2` | `net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithLootingCondition` | `i` | member | - | `net/minecraft/world/level/storage/loot/predicates/LootItemRandomChanceWithLootingCondition.java:13` |

## 改既有成员行为的条目（`behavior`）

这一栏不进「补丁层」：它改的是上游自己的调用链，我们的宿主按原版行为跑。列出来是为了让「上游改过这里」这件事可查——下一个人看到差异时不必再猜。

| 目标类 | 条目数 | 文件 |
| --- | --- | --- |
| `com.mojang.blaze3d.pipeline.RenderTarget` | 3 | `com/mojang/blaze3d/pipeline/RenderTarget.java` |
| `com.mojang.blaze3d.platform.GlStateManager` | 1 | `com/mojang/blaze3d/platform/GlStateManager.java` |
| `com.mojang.blaze3d.platform.Window` | 3 | `com/mojang/blaze3d/platform/Window.java` |
| `com.mojang.blaze3d.vertex.BufferBuilder` | 1 | `com/mojang/blaze3d/vertex/BufferBuilder.java` |
| `com.mojang.blaze3d.vertex.PoseStack` | 1 | `com/mojang/blaze3d/vertex/PoseStack.java` |
| `com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator` | 1 | `com/mojang/blaze3d/vertex/SheetedDecalTextureGenerator.java` |
| `com.mojang.blaze3d.vertex.VertexConsumer` | 2 | `com/mojang/blaze3d/vertex/VertexConsumer.java` |
| `com.mojang.blaze3d.vertex.VertexFormat` | 2 | `com/mojang/blaze3d/vertex/VertexFormat.java` |
| `com.mojang.math.Transformation` | 2 | `com/mojang/math/Transformation.java` |
| `com.mojang.realmsclient.gui.screens.RealmsGenericErrorScreen` | 1 | `com/mojang/realmsclient/gui/screens/RealmsGenericErrorScreen.java` |
| `net.minecraft.CrashReport` | 4 | `net/minecraft/CrashReport.java` |
| `net.minecraft.CrashReportCategory` | 3 | `net/minecraft/CrashReportCategory.java` |
| `net.minecraft.SharedConstants` | 1 | `net/minecraft/SharedConstants.java` |
| `net.minecraft.Util` | 1 | `net/minecraft/Util.java` |
| `net.minecraft.advancements.Advancement` | 1 | `net/minecraft/advancements/Advancement.java` |
| `net.minecraft.advancements.AdvancementRewards` | 1 | `net/minecraft/advancements/AdvancementRewards.java` |
| `net.minecraft.client.Camera` | 1 | `net/minecraft/client/Camera.java` |
| `net.minecraft.client.ClientBrandRetriever` | 1 | `net/minecraft/client/ClientBrandRetriever.java` |
| `net.minecraft.client.ClientRecipeBook` | 2 | `net/minecraft/client/ClientRecipeBook.java` |
| `net.minecraft.client.KeyMapping` | 8 | `net/minecraft/client/KeyMapping.java` |
| `net.minecraft.client.KeyboardHandler` | 3 | `net/minecraft/client/KeyboardHandler.java` |
| `net.minecraft.client.Minecraft` | 41 | `net/minecraft/client/Minecraft.java` |
| `net.minecraft.client.MouseHandler` | 7 | `net/minecraft/client/MouseHandler.java` |
| `net.minecraft.client.Options` | 8 | `net/minecraft/client/Options.java` |
| `net.minecraft.client.RecipeBookCategories` | 4 | `net/minecraft/client/RecipeBookCategories.java` |
| `net.minecraft.client.Screenshot` | 1 | `net/minecraft/client/Screenshot.java` |
| `net.minecraft.client.ToggleKeyMapping` | 2 | `net/minecraft/client/ToggleKeyMapping.java` |
| `net.minecraft.client.color.block.BlockColors` | 3 | `net/minecraft/client/color/block/BlockColors.java` |
| `net.minecraft.client.color.item.ItemColors` | 3 | `net/minecraft/client/color/item/ItemColors.java` |
| `net.minecraft.client.gui.Font` | 2 | `net/minecraft/client/gui/Font.java` |
| `net.minecraft.client.gui.Gui` | 11 | `net/minecraft/client/gui/Gui.java` |
| `net.minecraft.client.gui.GuiGraphics` | 9 | `net/minecraft/client/gui/GuiGraphics.java` |
| `net.minecraft.client.gui.components.AbstractButton` | 1 | `net/minecraft/client/gui/components/AbstractButton.java` |
| `net.minecraft.client.gui.components.AbstractWidget` | 1 | `net/minecraft/client/gui/components/AbstractWidget.java` |
| `net.minecraft.client.gui.components.BossHealthOverlay` | 1 | `net/minecraft/client/gui/components/BossHealthOverlay.java` |
| `net.minecraft.client.gui.components.Button` | 2 | `net/minecraft/client/gui/components/Button.java` |
| `net.minecraft.client.gui.components.DebugScreenOverlay` | 8 | `net/minecraft/client/gui/components/DebugScreenOverlay.java` |
| `net.minecraft.client.gui.components.toasts.ToastComponent` | 1 | `net/minecraft/client/gui/components/toasts/ToastComponent.java` |
| `net.minecraft.client.gui.screens.ChatScreen` | 1 | `net/minecraft/client/gui/screens/ChatScreen.java` |
| `net.minecraft.client.gui.screens.ConnectScreen` | 1 | `net/minecraft/client/gui/screens/ConnectScreen.java` |
| `net.minecraft.client.gui.screens.LoadingOverlay` | 2 | `net/minecraft/client/gui/screens/LoadingOverlay.java` |
| `net.minecraft.client.gui.screens.MenuScreens` | 1 | `net/minecraft/client/gui/screens/MenuScreens.java` |
| `net.minecraft.client.gui.screens.PauseScreen` | 1 | `net/minecraft/client/gui/screens/PauseScreen.java` |
| `net.minecraft.client.gui.screens.Screen` | 5 | `net/minecraft/client/gui/screens/Screen.java` |
| `net.minecraft.client.gui.screens.TitleScreen` | 4 | `net/minecraft/client/gui/screens/TitleScreen.java` |
| `net.minecraft.client.gui.screens.advancements.AdvancementTab` | 2 | `net/minecraft/client/gui/screens/advancements/AdvancementTab.java` |
| `net.minecraft.client.gui.screens.advancements.AdvancementsScreen` | 4 | `net/minecraft/client/gui/screens/advancements/AdvancementsScreen.java` |
| `net.minecraft.client.gui.screens.controls.KeyBindsList` | 4 | `net/minecraft/client/gui/screens/controls/KeyBindsList.java` |
| `net.minecraft.client.gui.screens.controls.KeyBindsScreen` | 3 | `net/minecraft/client/gui/screens/controls/KeyBindsScreen.java` |
| `net.minecraft.client.gui.screens.inventory.AbstractContainerScreen` | 13 | `net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.java` |
| `net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` | 24 | `net/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen.java` |
| `net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen` | 3 | `net/minecraft/client/gui/screens/inventory/EffectRenderingInventoryScreen.java` |
| `net.minecraft.client.gui.screens.inventory.EnchantmentScreen` | 3 | `net/minecraft/client/gui/screens/inventory/EnchantmentScreen.java` |
| `net.minecraft.client.gui.screens.inventory.HangingSignEditScreen` | 1 | `net/minecraft/client/gui/screens/inventory/HangingSignEditScreen.java` |
| `net.minecraft.client.gui.screens.inventory.MerchantScreen` | 1 | `net/minecraft/client/gui/screens/inventory/MerchantScreen.java` |
| `net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent` | 1 | `net/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent.java` |
| `net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil` | 2 | `net/minecraft/client/gui/screens/inventory/tooltip/TooltipRenderUtil.java` |
| `net.minecraft.client.gui.screens.multiplayer.ServerSelectionList` | 1 | `net/minecraft/client/gui/screens/multiplayer/ServerSelectionList.java` |
| `net.minecraft.client.gui.screens.packs.PackSelectionModel` | 2 | `net/minecraft/client/gui/screens/packs/PackSelectionModel.java` |
| `net.minecraft.client.gui.screens.packs.PackSelectionScreen` | 1 | `net/minecraft/client/gui/screens/packs/PackSelectionScreen.java` |
| `net.minecraft.client.gui.screens.recipebook.RecipeBookComponent` | 2 | `net/minecraft/client/gui/screens/recipebook/RecipeBookComponent.java` |
| `net.minecraft.client.gui.screens.worldselection.CreateWorldScreen` | 3 | `net/minecraft/client/gui/screens/worldselection/CreateWorldScreen.java` |
| `net.minecraft.client.gui.screens.worldselection.PresetEditor` | 1 | `net/minecraft/client/gui/screens/worldselection/PresetEditor.java` |
| `net.minecraft.client.gui.screens.worldselection.WorldCreationContext` | 1 | `net/minecraft/client/gui/screens/worldselection/WorldCreationContext.java` |
| `net.minecraft.client.gui.screens.worldselection.WorldCreationUiState` | 1 | `net/minecraft/client/gui/screens/worldselection/WorldCreationUiState.java` |
| `net.minecraft.client.gui.screens.worldselection.WorldOpenFlows` | 1 | `net/minecraft/client/gui/screens/worldselection/WorldOpenFlows.java` |
| `net.minecraft.client.gui.screens.worldselection.WorldSelectionList` | 2 | `net/minecraft/client/gui/screens/worldselection/WorldSelectionList.java` |
| `net.minecraft.client.main.Main` | 1 | `net/minecraft/client/main/Main.java` |
| `net.minecraft.client.model.HumanoidModel` | 4 | `net/minecraft/client/model/HumanoidModel.java` |
| `net.minecraft.client.model.geom.LayerDefinitions` | 1 | `net/minecraft/client/model/geom/LayerDefinitions.java` |
| `net.minecraft.client.model.geom.ModelLayers` | 1 | `net/minecraft/client/model/geom/ModelLayers.java` |
| `net.minecraft.client.multiplayer.AccountProfileKeyPairManager` | 1 | `net/minecraft/client/multiplayer/AccountProfileKeyPairManager.java` |
| `net.minecraft.client.multiplayer.ClientChunkCache` | 2 | `net/minecraft/client/multiplayer/ClientChunkCache.java` |
| `net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl` | 1 | `net/minecraft/client/multiplayer/ClientCommonPacketListenerImpl.java` |
| `net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl` | 1 | `net/minecraft/client/multiplayer/ClientConfigurationPacketListenerImpl.java` |
| `net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl` | 2 | `net/minecraft/client/multiplayer/ClientHandshakePacketListenerImpl.java` |
| `net.minecraft.client.multiplayer.ClientLevel` | 9 | `net/minecraft/client/multiplayer/ClientLevel.java` |
| `net.minecraft.client.multiplayer.ClientPacketListener` | 8 | `net/minecraft/client/multiplayer/ClientPacketListener.java` |
| `net.minecraft.client.multiplayer.MultiPlayerGameMode` | 17 | `net/minecraft/client/multiplayer/MultiPlayerGameMode.java` |
| `net.minecraft.client.multiplayer.PlayerInfo` | 1 | `net/minecraft/client/multiplayer/PlayerInfo.java` |
| `net.minecraft.client.multiplayer.ServerStatusPinger` | 1 | `net/minecraft/client/multiplayer/ServerStatusPinger.java` |
| `net.minecraft.client.multiplayer.TagCollector` | 1 | `net/minecraft/client/multiplayer/TagCollector.java` |
| `net.minecraft.client.multiplayer.chat.ChatListener` | 3 | `net/minecraft/client/multiplayer/chat/ChatListener.java` |
| `net.minecraft.client.multiplayer.resolver.AddressCheck` | 1 | `net/minecraft/client/multiplayer/resolver/AddressCheck.java` |
| `net.minecraft.client.particle.BreakingItemParticle` | 1 | `net/minecraft/client/particle/BreakingItemParticle.java` |
| `net.minecraft.client.particle.FireworkParticles` | 1 | `net/minecraft/client/particle/FireworkParticles.java` |
| `net.minecraft.client.particle.FlyTowardsPositionParticle` | 1 | `net/minecraft/client/particle/FlyTowardsPositionParticle.java` |
| `net.minecraft.client.particle.Particle` | 1 | `net/minecraft/client/particle/Particle.java` |
| `net.minecraft.client.particle.ParticleEngine` | 10 | `net/minecraft/client/particle/ParticleEngine.java` |
| `net.minecraft.client.particle.PortalParticle` | 1 | `net/minecraft/client/particle/PortalParticle.java` |
| `net.minecraft.client.particle.ReversePortalParticle` | 1 | `net/minecraft/client/particle/ReversePortalParticle.java` |
| `net.minecraft.client.particle.TerrainParticle` | 2 | `net/minecraft/client/particle/TerrainParticle.java` |
| `net.minecraft.client.particle.VibrationSignalParticle` | 1 | `net/minecraft/client/particle/VibrationSignalParticle.java` |
| `net.minecraft.client.player.AbstractClientPlayer` | 1 | `net/minecraft/client/player/AbstractClientPlayer.java` |
| `net.minecraft.client.player.LocalPlayer` | 10 | `net/minecraft/client/player/LocalPlayer.java` |
| `net.minecraft.client.player.RemotePlayer` | 1 | `net/minecraft/client/player/RemotePlayer.java` |
| `net.minecraft.client.renderer.DimensionSpecialEffects` | 2 | `net/minecraft/client/renderer/DimensionSpecialEffects.java` |
| `net.minecraft.client.renderer.EffectInstance` | 2 | `net/minecraft/client/renderer/EffectInstance.java` |
| `net.minecraft.client.renderer.FogRenderer` | 2 | `net/minecraft/client/renderer/FogRenderer.java` |
| `net.minecraft.client.renderer.GameRenderer` | 7 | `net/minecraft/client/renderer/GameRenderer.java` |
| `net.minecraft.client.renderer.ItemBlockRenderTypes` | 7 | `net/minecraft/client/renderer/ItemBlockRenderTypes.java` |
| `net.minecraft.client.renderer.ItemInHandRenderer` | 4 | `net/minecraft/client/renderer/ItemInHandRenderer.java` |
| `net.minecraft.client.renderer.LevelRenderer` | 25 | `net/minecraft/client/renderer/LevelRenderer.java` |
| `net.minecraft.client.renderer.LightTexture` | 2 | `net/minecraft/client/renderer/LightTexture.java` |
| `net.minecraft.client.renderer.PostChain` | 2 | `net/minecraft/client/renderer/PostChain.java` |
| `net.minecraft.client.renderer.RenderType` | 7 | `net/minecraft/client/renderer/RenderType.java` |
| `net.minecraft.client.renderer.ScreenEffectRenderer` | 4 | `net/minecraft/client/renderer/ScreenEffectRenderer.java` |
| `net.minecraft.client.renderer.ShaderInstance` | 5 | `net/minecraft/client/renderer/ShaderInstance.java` |
| `net.minecraft.client.renderer.Sheets` | 2 | `net/minecraft/client/renderer/Sheets.java` |
| `net.minecraft.client.renderer.SpriteCoordinateExpander` | 6 | `net/minecraft/client/renderer/SpriteCoordinateExpander.java` |
| `net.minecraft.client.renderer.block.BlockModelShaper` | 1 | `net/minecraft/client/renderer/block/BlockModelShaper.java` |
| `net.minecraft.client.renderer.block.BlockRenderDispatcher` | 6 | `net/minecraft/client/renderer/block/BlockRenderDispatcher.java` |
| `net.minecraft.client.renderer.block.LiquidBlockRenderer` | 8 | `net/minecraft/client/renderer/block/LiquidBlockRenderer.java` |
| `net.minecraft.client.renderer.block.ModelBlockRenderer` | 14 | `net/minecraft/client/renderer/block/ModelBlockRenderer.java` |
| `net.minecraft.client.renderer.block.model.BakedQuad` | 2 | `net/minecraft/client/renderer/block/model/BakedQuad.java` |
| `net.minecraft.client.renderer.block.model.BlockElement` | 3 | `net/minecraft/client/renderer/block/model/BlockElement.java` |
| `net.minecraft.client.renderer.block.model.BlockElementFace` | 2 | `net/minecraft/client/renderer/block/model/BlockElementFace.java` |
| `net.minecraft.client.renderer.block.model.BlockModel` | 7 | `net/minecraft/client/renderer/block/model/BlockModel.java` |
| `net.minecraft.client.renderer.block.model.FaceBakery` | 1 | `net/minecraft/client/renderer/block/model/FaceBakery.java` |
| `net.minecraft.client.renderer.block.model.ItemModelGenerator` | 1 | `net/minecraft/client/renderer/block/model/ItemModelGenerator.java` |
| `net.minecraft.client.renderer.block.model.ItemOverrides` | 4 | `net/minecraft/client/renderer/block/model/ItemOverrides.java` |
| `net.minecraft.client.renderer.block.model.ItemTransform` | 2 | `net/minecraft/client/renderer/block/model/ItemTransform.java` |
| `net.minecraft.client.renderer.block.model.ItemTransforms` | 6 | `net/minecraft/client/renderer/block/model/ItemTransforms.java` |
| `net.minecraft.client.renderer.block.model.MultiVariant` | 1 | `net/minecraft/client/renderer/block/model/MultiVariant.java` |
| `net.minecraft.client.renderer.blockentity.BlockEntityRenderers` | 1 | `net/minecraft/client/renderer/blockentity/BlockEntityRenderers.java` |
| `net.minecraft.client.renderer.blockentity.ChestRenderer` | 2 | `net/minecraft/client/renderer/blockentity/ChestRenderer.java` |
| `net.minecraft.client.renderer.blockentity.PistonHeadRenderer` | 3 | `net/minecraft/client/renderer/blockentity/PistonHeadRenderer.java` |
| `net.minecraft.client.renderer.blockentity.SkullBlockRenderer` | 1 | `net/minecraft/client/renderer/blockentity/SkullBlockRenderer.java` |
| `net.minecraft.client.renderer.chunk.RenderChunkRegion` | 1 | `net/minecraft/client/renderer/chunk/RenderChunkRegion.java` |
| `net.minecraft.client.renderer.chunk.SectionRenderDispatcher` | 9 | `net/minecraft/client/renderer/chunk/SectionRenderDispatcher.java` |
| `net.minecraft.client.renderer.culling.Frustum` | 1 | `net/minecraft/client/renderer/culling/Frustum.java` |
| `net.minecraft.client.renderer.entity.BoatRenderer` | 2 | `net/minecraft/client/renderer/entity/BoatRenderer.java` |
| `net.minecraft.client.renderer.entity.EntityRenderDispatcher` | 4 | `net/minecraft/client/renderer/entity/EntityRenderDispatcher.java` |
| `net.minecraft.client.renderer.entity.EntityRenderer` | 2 | `net/minecraft/client/renderer/entity/EntityRenderer.java` |
| `net.minecraft.client.renderer.entity.FallingBlockRenderer` | 1 | `net/minecraft/client/renderer/entity/FallingBlockRenderer.java` |
| `net.minecraft.client.renderer.entity.FishingHookRenderer` | 1 | `net/minecraft/client/renderer/entity/FishingHookRenderer.java` |
| `net.minecraft.client.renderer.entity.ItemFrameRenderer` | 3 | `net/minecraft/client/renderer/entity/ItemFrameRenderer.java` |
| `net.minecraft.client.renderer.entity.ItemRenderer` | 6 | `net/minecraft/client/renderer/entity/ItemRenderer.java` |
| `net.minecraft.client.renderer.entity.LivingEntityRenderer` | 3 | `net/minecraft/client/renderer/entity/LivingEntityRenderer.java` |
| `net.minecraft.client.renderer.entity.layers.ElytraLayer` | 3 | `net/minecraft/client/renderer/entity/layers/ElytraLayer.java` |
| `net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer` | 6 | `net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer.java` |
| `net.minecraft.client.renderer.entity.player.PlayerRenderer` | 4 | `net/minecraft/client/renderer/entity/player/PlayerRenderer.java` |
| `net.minecraft.client.renderer.item.ItemProperties` | 2 | `net/minecraft/client/renderer/item/ItemProperties.java` |
| `net.minecraft.client.renderer.texture.AbstractTexture` | 1 | `net/minecraft/client/renderer/texture/AbstractTexture.java` |
| `net.minecraft.client.renderer.texture.MipmapGenerator` | 2 | `net/minecraft/client/renderer/texture/MipmapGenerator.java` |
| `net.minecraft.client.renderer.texture.SpriteContents` | 6 | `net/minecraft/client/renderer/texture/SpriteContents.java` |
| `net.minecraft.client.renderer.texture.SpriteLoader` | 2 | `net/minecraft/client/renderer/texture/SpriteLoader.java` |
| `net.minecraft.client.renderer.texture.Stitcher` | 2 | `net/minecraft/client/renderer/texture/Stitcher.java` |
| `net.minecraft.client.renderer.texture.TextureAtlas` | 2 | `net/minecraft/client/renderer/texture/TextureAtlas.java` |
| `net.minecraft.client.renderer.texture.TextureAtlasSprite` | 1 | `net/minecraft/client/renderer/texture/TextureAtlasSprite.java` |
| `net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader` | 1 | `net/minecraft/client/renderer/texture/atlas/SpriteResourceLoader.java` |
| `net.minecraft.client.resources.language.ClientLanguage` | 1 | `net/minecraft/client/resources/language/ClientLanguage.java` |
| `net.minecraft.client.resources.language.I18n` | 1 | `net/minecraft/client/resources/language/I18n.java` |
| `net.minecraft.client.resources.language.LanguageManager` | 2 | `net/minecraft/client/resources/language/LanguageManager.java` |
| `net.minecraft.client.resources.model.BakedModel` | 2 | `net/minecraft/client/resources/model/BakedModel.java` |
| `net.minecraft.client.resources.model.ModelBaker` | 1 | `net/minecraft/client/resources/model/ModelBaker.java` |
| `net.minecraft.client.resources.model.ModelBakery` | 4 | `net/minecraft/client/resources/model/ModelBakery.java` |
| `net.minecraft.client.resources.model.ModelManager` | 7 | `net/minecraft/client/resources/model/ModelManager.java` |
| `net.minecraft.client.resources.model.MultiPartBakedModel` | 8 | `net/minecraft/client/resources/model/MultiPartBakedModel.java` |
| `net.minecraft.client.resources.model.SimpleBakedModel` | 5 | `net/minecraft/client/resources/model/SimpleBakedModel.java` |
| `net.minecraft.client.resources.model.WeightedBakedModel` | 5 | `net/minecraft/client/resources/model/WeightedBakedModel.java` |
| `net.minecraft.client.resources.sounds.SoundInstance` | 1 | `net/minecraft/client/resources/sounds/SoundInstance.java` |
| `net.minecraft.client.server.IntegratedServer` | 2 | `net/minecraft/client/server/IntegratedServer.java` |
| `net.minecraft.client.server.LanServerDetection` | 2 | `net/minecraft/client/server/LanServerDetection.java` |
| `net.minecraft.client.server.LanServerPinger` | 2 | `net/minecraft/client/server/LanServerPinger.java` |
| `net.minecraft.client.sounds.SoundEngine` | 4 | `net/minecraft/client/sounds/SoundEngine.java` |
| `net.minecraft.commands.CommandSourceStack` | 1 | `net/minecraft/commands/CommandSourceStack.java` |
| `net.minecraft.commands.Commands` | 4 | `net/minecraft/commands/Commands.java` |
| `net.minecraft.commands.arguments.EntityArgument` | 1 | `net/minecraft/commands/arguments/EntityArgument.java` |
| `net.minecraft.commands.arguments.MessageArgument` | 1 | `net/minecraft/commands/arguments/MessageArgument.java` |
| `net.minecraft.commands.arguments.ObjectiveArgument` | 2 | `net/minecraft/commands/arguments/ObjectiveArgument.java` |
| `net.minecraft.commands.arguments.ResourceLocationArgument` | 2 | `net/minecraft/commands/arguments/ResourceLocationArgument.java` |
| `net.minecraft.commands.arguments.TeamArgument` | 1 | `net/minecraft/commands/arguments/TeamArgument.java` |
| `net.minecraft.commands.arguments.coordinates.BlockPosArgument` | 1 | `net/minecraft/commands/arguments/coordinates/BlockPosArgument.java` |
| `net.minecraft.commands.arguments.selector.EntitySelector` | 1 | `net/minecraft/commands/arguments/selector/EntitySelector.java` |
| `net.minecraft.commands.arguments.selector.EntitySelectorParser` | 2 | `net/minecraft/commands/arguments/selector/EntitySelectorParser.java` |
| `net.minecraft.commands.synchronization.ArgumentTypeInfos` | 2 | `net/minecraft/commands/synchronization/ArgumentTypeInfos.java` |
| `net.minecraft.core.DefaultedMappedRegistry` | 1 | `net/minecraft/core/DefaultedMappedRegistry.java` |
| `net.minecraft.core.Holder` | 2 | `net/minecraft/core/Holder.java` |
| `net.minecraft.core.HolderSet` | 3 | `net/minecraft/core/HolderSet.java` |
| `net.minecraft.core.MappedRegistry` | 5 | `net/minecraft/core/MappedRegistry.java` |
| `net.minecraft.core.RegistrySetBuilder` | 5 | `net/minecraft/core/RegistrySetBuilder.java` |
| `net.minecraft.core.dispenser.BoatDispenseItemBehavior` | 2 | `net/minecraft/core/dispenser/BoatDispenseItemBehavior.java` |
| `net.minecraft.core.dispenser.DispenseItemBehavior` | 2 | `net/minecraft/core/dispenser/DispenseItemBehavior.java` |
| `net.minecraft.core.particles.BlockParticleOption` | 1 | `net/minecraft/core/particles/BlockParticleOption.java` |
| `net.minecraft.core.particles.ItemParticleOption` | 1 | `net/minecraft/core/particles/ItemParticleOption.java` |
| `net.minecraft.core.registries.BuiltInRegistries` | 2 | `net/minecraft/core/registries/BuiltInRegistries.java` |
| `net.minecraft.data.DataGenerator` | 2 | `net/minecraft/data/DataGenerator.java` |
| `net.minecraft.data.HashCache` | 3 | `net/minecraft/data/HashCache.java` |
| `net.minecraft.data.Main` | 3 | `net/minecraft/data/Main.java` |
| `net.minecraft.data.advancements.AdvancementProvider` | 1 | `net/minecraft/data/advancements/AdvancementProvider.java` |
| `net.minecraft.data.loot.BlockLootSubProvider` | 1 | `net/minecraft/data/loot/BlockLootSubProvider.java` |
| `net.minecraft.data.loot.EntityLootSubProvider` | 2 | `net/minecraft/data/loot/EntityLootSubProvider.java` |
| `net.minecraft.data.loot.LootTableProvider` | 3 | `net/minecraft/data/loot/LootTableProvider.java` |
| `net.minecraft.data.recipes.RecipeOutput` | 1 | `net/minecraft/data/recipes/RecipeOutput.java` |
| `net.minecraft.data.recipes.RecipeProvider` | 2 | `net/minecraft/data/recipes/RecipeProvider.java` |
| `net.minecraft.data.registries.RegistriesDatapackGenerator` | 3 | `net/minecraft/data/registries/RegistriesDatapackGenerator.java` |
| `net.minecraft.data.registries.RegistryPatchGenerator` | 1 | `net/minecraft/data/registries/RegistryPatchGenerator.java` |
| `net.minecraft.data.tags.BannerPatternTagsProvider` | 1 | `net/minecraft/data/tags/BannerPatternTagsProvider.java` |
| `net.minecraft.data.tags.BiomeTagsProvider` | 1 | `net/minecraft/data/tags/BiomeTagsProvider.java` |
| `net.minecraft.data.tags.CatVariantTagsProvider` | 1 | `net/minecraft/data/tags/CatVariantTagsProvider.java` |
| `net.minecraft.data.tags.DamageTypeTagsProvider` | 1 | `net/minecraft/data/tags/DamageTypeTagsProvider.java` |
| `net.minecraft.data.tags.EnchantmentTagsProvider` | 1 | `net/minecraft/data/tags/EnchantmentTagsProvider.java` |
| `net.minecraft.data.tags.EntityTypeTagsProvider` | 1 | `net/minecraft/data/tags/EntityTypeTagsProvider.java` |
| `net.minecraft.data.tags.FlatLevelGeneratorPresetTagsProvider` | 1 | `net/minecraft/data/tags/FlatLevelGeneratorPresetTagsProvider.java` |
| `net.minecraft.data.tags.FluidTagsProvider` | 1 | `net/minecraft/data/tags/FluidTagsProvider.java` |
| `net.minecraft.data.tags.GameEventTagsProvider` | 1 | `net/minecraft/data/tags/GameEventTagsProvider.java` |
| `net.minecraft.data.tags.InstrumentTagsProvider` | 1 | `net/minecraft/data/tags/InstrumentTagsProvider.java` |
| `net.minecraft.data.tags.IntrinsicHolderTagsProvider` | 2 | `net/minecraft/data/tags/IntrinsicHolderTagsProvider.java` |
| `net.minecraft.data.tags.ItemTagsProvider` | 1 | `net/minecraft/data/tags/ItemTagsProvider.java` |
| `net.minecraft.data.tags.PaintingVariantTagsProvider` | 1 | `net/minecraft/data/tags/PaintingVariantTagsProvider.java` |
| `net.minecraft.data.tags.PoiTypeTagsProvider` | 1 | `net/minecraft/data/tags/PoiTypeTagsProvider.java` |
| `net.minecraft.data.tags.StructureTagsProvider` | 1 | `net/minecraft/data/tags/StructureTagsProvider.java` |
| `net.minecraft.data.tags.TagsProvider` | 8 | `net/minecraft/data/tags/TagsProvider.java` |
| `net.minecraft.data.tags.WorldPresetTagsProvider` | 1 | `net/minecraft/data/tags/WorldPresetTagsProvider.java` |
| `net.minecraft.data.worldgen.BootstrapContext` | 1 | `net/minecraft/data/worldgen/BootstrapContext.java` |
| `net.minecraft.gametest.framework.GameTestHelper` | 2 | `net/minecraft/gametest/framework/GameTestHelper.java` |
| `net.minecraft.gametest.framework.GameTestRegistry` | 6 | `net/minecraft/gametest/framework/GameTestRegistry.java` |
| `net.minecraft.locale.Language` | 3 | `net/minecraft/locale/Language.java` |
| `net.minecraft.nbt.CompoundTag` | 1 | `net/minecraft/nbt/CompoundTag.java` |
| `net.minecraft.network.CompressionEncoder` | 1 | `net/minecraft/network/CompressionEncoder.java` |
| `net.minecraft.network.Connection` | 11 | `net/minecraft/network/Connection.java` |
| `net.minecraft.network.FriendlyByteBuf` | 1 | `net/minecraft/network/FriendlyByteBuf.java` |
| `net.minecraft.network.RegistryFriendlyByteBuf` | 1 | `net/minecraft/network/RegistryFriendlyByteBuf.java` |
| `net.minecraft.network.chat.contents.TranslatableContents` | 1 | `net/minecraft/network/chat/contents/TranslatableContents.java` |
| `net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket` | 2 | `net/minecraft/network/protocol/common/ClientboundCustomPayloadPacket.java` |
| `net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket` | 1 | `net/minecraft/network/protocol/common/ServerboundCustomPayloadPacket.java` |
| `net.minecraft.network.protocol.login.custom.DiscardedQueryAnswerPayload` | 2 | `net/minecraft/network/protocol/login/custom/DiscardedQueryAnswerPayload.java` |
| `net.minecraft.network.protocol.login.custom.DiscardedQueryPayload` | 1 | `net/minecraft/network/protocol/login/custom/DiscardedQueryPayload.java` |
| `net.minecraft.network.protocol.status.ClientboundStatusResponsePacket` | 1 | `net/minecraft/network/protocol/status/ClientboundStatusResponsePacket.java` |
| `net.minecraft.network.protocol.status.ServerStatus` | 2 | `net/minecraft/network/protocol/status/ServerStatus.java` |
| `net.minecraft.network.syncher.EntityDataSerializers` | 1 | `net/minecraft/network/syncher/EntityDataSerializers.java` |
| `net.minecraft.network.syncher.SynchedEntityData` | 2 | `net/minecraft/network/syncher/SynchedEntityData.java` |
| `net.minecraft.recipebook.PlaceRecipe` | 1 | `net/minecraft/recipebook/PlaceRecipe.java` |
| `net.minecraft.resources.DelegatingOps` | 2 | `net/minecraft/resources/DelegatingOps.java` |
| `net.minecraft.resources.HolderSetCodec` | 4 | `net/minecraft/resources/HolderSetCodec.java` |
| `net.minecraft.resources.RegistryDataLoader` | 8 | `net/minecraft/resources/RegistryDataLoader.java` |
| `net.minecraft.resources.RegistryOps` | 1 | `net/minecraft/resources/RegistryOps.java` |
| `net.minecraft.resources.ResourceKey` | 2 | `net/minecraft/resources/ResourceKey.java` |
| `net.minecraft.resources.ResourceLocation` | 4 | `net/minecraft/resources/ResourceLocation.java` |
| `net.minecraft.server.Bootstrap` | 2 | `net/minecraft/server/Bootstrap.java` |
| `net.minecraft.server.Eula` | 1 | `net/minecraft/server/Eula.java` |
| `net.minecraft.server.Main` | 9 | `net/minecraft/server/Main.java` |
| `net.minecraft.server.MinecraftServer` | 20 | `net/minecraft/server/MinecraftServer.java` |
| `net.minecraft.server.PlayerAdvancements` | 3 | `net/minecraft/server/PlayerAdvancements.java` |
| `net.minecraft.server.ReloadableServerResources` | 4 | `net/minecraft/server/ReloadableServerResources.java` |
| `net.minecraft.server.ServerAdvancementManager` | 2 | `net/minecraft/server/ServerAdvancementManager.java` |
| `net.minecraft.server.advancements.AdvancementVisibilityEvaluator` | 1 | `net/minecraft/server/advancements/AdvancementVisibilityEvaluator.java` |
| `net.minecraft.server.commands.SpreadPlayersCommand` | 1 | `net/minecraft/server/commands/SpreadPlayersCommand.java` |
| `net.minecraft.server.commands.TeleportCommand` | 1 | `net/minecraft/server/commands/TeleportCommand.java` |
| `net.minecraft.server.dedicated.DedicatedServer` | 6 | `net/minecraft/server/dedicated/DedicatedServer.java` |
| `net.minecraft.server.dedicated.ServerWatchdog` | 1 | `net/minecraft/server/dedicated/ServerWatchdog.java` |
| `net.minecraft.server.dedicated.Settings` | 1 | `net/minecraft/server/dedicated/Settings.java` |
| `net.minecraft.server.gui.MinecraftServerGui` | 2 | `net/minecraft/server/gui/MinecraftServerGui.java` |
| `net.minecraft.server.level.ChunkHolder` | 1 | `net/minecraft/server/level/ChunkHolder.java` |
| `net.minecraft.server.level.ChunkMap` | 5 | `net/minecraft/server/level/ChunkMap.java` |
| `net.minecraft.server.level.DistanceManager` | 4 | `net/minecraft/server/level/DistanceManager.java` |
| `net.minecraft.server.level.ServerChunkCache` | 3 | `net/minecraft/server/level/ServerChunkCache.java` |
| `net.minecraft.server.level.ServerEntity` | 2 | `net/minecraft/server/level/ServerEntity.java` |
| `net.minecraft.server.level.ServerLevel` | 20 | `net/minecraft/server/level/ServerLevel.java` |
| `net.minecraft.server.level.ServerPlayer` | 21 | `net/minecraft/server/level/ServerPlayer.java` |
| `net.minecraft.server.level.ServerPlayerGameMode` | 11 | `net/minecraft/server/level/ServerPlayerGameMode.java` |
| `net.minecraft.server.level.Ticket` | 5 | `net/minecraft/server/level/Ticket.java` |
| `net.minecraft.server.level.WorldGenRegion` | 1 | `net/minecraft/server/level/WorldGenRegion.java` |
| `net.minecraft.server.network.ConfigurationTask` | 1 | `net/minecraft/server/network/ConfigurationTask.java` |
| `net.minecraft.server.network.MemoryServerHandshakePacketListenerImpl` | 1 | `net/minecraft/server/network/MemoryServerHandshakePacketListenerImpl.java` |
| `net.minecraft.server.network.PlayerChunkSender` | 2 | `net/minecraft/server/network/PlayerChunkSender.java` |
| `net.minecraft.server.network.ServerCommonPacketListenerImpl` | 2 | `net/minecraft/server/network/ServerCommonPacketListenerImpl.java` |
| `net.minecraft.server.network.ServerConfigurationPacketListenerImpl` | 3 | `net/minecraft/server/network/ServerConfigurationPacketListenerImpl.java` |
| `net.minecraft.server.network.ServerConnectionListener` | 3 | `net/minecraft/server/network/ServerConnectionListener.java` |
| `net.minecraft.server.network.ServerGamePacketListenerImpl` | 4 | `net/minecraft/server/network/ServerGamePacketListenerImpl.java` |
| `net.minecraft.server.network.ServerHandshakePacketListenerImpl` | 2 | `net/minecraft/server/network/ServerHandshakePacketListenerImpl.java` |
| `net.minecraft.server.network.ServerLoginPacketListenerImpl` | 3 | `net/minecraft/server/network/ServerLoginPacketListenerImpl.java` |
| `net.minecraft.server.network.ServerStatusPacketListenerImpl` | 2 | `net/minecraft/server/network/ServerStatusPacketListenerImpl.java` |
| `net.minecraft.server.packs.AbstractPackResources` | 1 | `net/minecraft/server/packs/AbstractPackResources.java` |
| `net.minecraft.server.packs.PackResources` | 1 | `net/minecraft/server/packs/PackResources.java` |
| `net.minecraft.server.packs.repository.Pack` | 5 | `net/minecraft/server/packs/repository/Pack.java` |
| `net.minecraft.server.packs.repository.PackDetector` | 2 | `net/minecraft/server/packs/repository/PackDetector.java` |
| `net.minecraft.server.packs.repository.PackRepository` | 2 | `net/minecraft/server/packs/repository/PackRepository.java` |
| `net.minecraft.server.packs.repository.ServerPacksSource` | 1 | `net/minecraft/server/packs/repository/ServerPacksSource.java` |
| `net.minecraft.server.packs.resources.FallbackResourceManager` | 2 | `net/minecraft/server/packs/resources/FallbackResourceManager.java` |
| `net.minecraft.server.packs.resources.ReloadableResourceManager` | 1 | `net/minecraft/server/packs/resources/ReloadableResourceManager.java` |
| `net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener` | 1 | `net/minecraft/server/packs/resources/SimpleJsonResourceReloadListener.java` |
| `net.minecraft.server.players.PlayerList` | 13 | `net/minecraft/server/players/PlayerList.java` |
| `net.minecraft.server.rcon.RconConsoleSource` | 1 | `net/minecraft/server/rcon/RconConsoleSource.java` |
| `net.minecraft.server.rcon.thread.RconClient` | 2 | `net/minecraft/server/rcon/thread/RconClient.java` |
| `net.minecraft.stats.RecipeBookSettings` | 3 | `net/minecraft/stats/RecipeBookSettings.java` |
| `net.minecraft.tags.BlockTags` | 1 | `net/minecraft/tags/BlockTags.java` |
| `net.minecraft.tags.FluidTags` | 1 | `net/minecraft/tags/FluidTags.java` |
| `net.minecraft.tags.ItemTags` | 1 | `net/minecraft/tags/ItemTags.java` |
| `net.minecraft.tags.TagBuilder` | 2 | `net/minecraft/tags/TagBuilder.java` |
| `net.minecraft.tags.TagEntry` | 1 | `net/minecraft/tags/TagEntry.java` |
| `net.minecraft.tags.TagFile` | 1 | `net/minecraft/tags/TagFile.java` |
| `net.minecraft.tags.TagLoader` | 5 | `net/minecraft/tags/TagLoader.java` |
| `net.minecraft.tags.TagManager` | 1 | `net/minecraft/tags/TagManager.java` |
| `net.minecraft.util.SpawnUtil` | 1 | `net/minecraft/util/SpawnUtil.java` |
| `net.minecraft.util.datafix.fixes.StructuresBecomeConfiguredFix` | 1 | `net/minecraft/util/datafix/fixes/StructuresBecomeConfiguredFix.java` |
| `net.minecraft.util.datafix.schemas.V2832` | 2 | `net/minecraft/util/datafix/schemas/V2832.java` |
| `net.minecraft.world.effect.MobEffect` | 3 | `net/minecraft/world/effect/MobEffect.java` |
| `net.minecraft.world.entity.Entity` | 44 | `net/minecraft/world/entity/Entity.java` |
| `net.minecraft.world.entity.EntityType` | 8 | `net/minecraft/world/entity/EntityType.java` |
| `net.minecraft.world.entity.ExperienceOrb` | 4 | `net/minecraft/world/entity/ExperienceOrb.java` |
| `net.minecraft.world.entity.FlyingMob` | 1 | `net/minecraft/world/entity/FlyingMob.java` |
| `net.minecraft.world.entity.LightningBolt` | 2 | `net/minecraft/world/entity/LightningBolt.java` |
| `net.minecraft.world.entity.LivingEntity` | 63 | `net/minecraft/world/entity/LivingEntity.java` |
| `net.minecraft.world.entity.Mob` | 10 | `net/minecraft/world/entity/Mob.java` |
| `net.minecraft.world.entity.MobCategory` | 3 | `net/minecraft/world/entity/MobCategory.java` |
| `net.minecraft.world.entity.Shearable` | 1 | `net/minecraft/world/entity/Shearable.java` |
| `net.minecraft.world.entity.SpawnPlacementTypes` | 1 | `net/minecraft/world/entity/SpawnPlacementTypes.java` |
| `net.minecraft.world.entity.SpawnPlacements` | 3 | `net/minecraft/world/entity/SpawnPlacements.java` |
| `net.minecraft.world.entity.TamableAnimal` | 1 | `net/minecraft/world/entity/TamableAnimal.java` |
| `net.minecraft.world.entity.ai.Brain` | 1 | `net/minecraft/world/entity/ai/Brain.java` |
| `net.minecraft.world.entity.ai.attributes.AttributeSupplier` | 2 | `net/minecraft/world/entity/ai/attributes/AttributeSupplier.java` |
| `net.minecraft.world.entity.ai.attributes.DefaultAttributes` | 1 | `net/minecraft/world/entity/ai/attributes/DefaultAttributes.java` |
| `net.minecraft.world.entity.ai.behavior.CrossbowAttack` | 3 | `net/minecraft/world/entity/ai/behavior/CrossbowAttack.java` |
| `net.minecraft.world.entity.ai.behavior.HarvestFarmland` | 2 | `net/minecraft/world/entity/ai/behavior/HarvestFarmland.java` |
| `net.minecraft.world.entity.ai.behavior.StartAttacking` | 1 | `net/minecraft/world/entity/ai/behavior/StartAttacking.java` |
| `net.minecraft.world.entity.ai.behavior.Swim` | 1 | `net/minecraft/world/entity/ai/behavior/Swim.java` |
| `net.minecraft.world.entity.ai.goal.BreakDoorGoal` | 1 | `net/minecraft/world/entity/ai/goal/BreakDoorGoal.java` |
| `net.minecraft.world.entity.ai.goal.EatBlockGoal` | 2 | `net/minecraft/world/entity/ai/goal/EatBlockGoal.java` |
| `net.minecraft.world.entity.ai.goal.FloatGoal` | 1 | `net/minecraft/world/entity/ai/goal/FloatGoal.java` |
| `net.minecraft.world.entity.ai.goal.MeleeAttackGoal` | 2 | `net/minecraft/world/entity/ai/goal/MeleeAttackGoal.java` |
| `net.minecraft.world.entity.ai.goal.RangedBowAttackGoal` | 4 | `net/minecraft/world/entity/ai/goal/RangedBowAttackGoal.java` |
| `net.minecraft.world.entity.ai.goal.RangedCrossbowAttackGoal` | 2 | `net/minecraft/world/entity/ai/goal/RangedCrossbowAttackGoal.java` |
| `net.minecraft.world.entity.ai.goal.RemoveBlockGoal` | 2 | `net/minecraft/world/entity/ai/goal/RemoveBlockGoal.java` |
| `net.minecraft.world.entity.ai.goal.RunAroundLikeCrazyGoal` | 1 | `net/minecraft/world/entity/ai/goal/RunAroundLikeCrazyGoal.java` |
| `net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal` | 1 | `net/minecraft/world/entity/ai/goal/target/HurtByTargetGoal.java` |
| `net.minecraft.world.entity.ai.navigation.PathNavigation` | 3 | `net/minecraft/world/entity/ai/navigation/PathNavigation.java` |
| `net.minecraft.world.entity.ai.navigation.WallClimberNavigation` | 1 | `net/minecraft/world/entity/ai/navigation/WallClimberNavigation.java` |
| `net.minecraft.world.entity.ai.village.VillageSiege` | 2 | `net/minecraft/world/entity/ai/village/VillageSiege.java` |
| `net.minecraft.world.entity.ai.village.poi.PoiTypes` | 2 | `net/minecraft/world/entity/ai/village/poi/PoiTypes.java` |
| `net.minecraft.world.entity.animal.Animal` | 1 | `net/minecraft/world/entity/animal/Animal.java` |
| `net.minecraft.world.entity.animal.Bee` | 3 | `net/minecraft/world/entity/animal/Bee.java` |
| `net.minecraft.world.entity.animal.Cat` | 3 | `net/minecraft/world/entity/animal/Cat.java` |
| `net.minecraft.world.entity.animal.Fox` | 4 | `net/minecraft/world/entity/animal/Fox.java` |
| `net.minecraft.world.entity.animal.MushroomCow` | 4 | `net/minecraft/world/entity/animal/MushroomCow.java` |
| `net.minecraft.world.entity.animal.Ocelot` | 1 | `net/minecraft/world/entity/animal/Ocelot.java` |
| `net.minecraft.world.entity.animal.Parrot` | 1 | `net/minecraft/world/entity/animal/Parrot.java` |
| `net.minecraft.world.entity.animal.Pig` | 2 | `net/minecraft/world/entity/animal/Pig.java` |
| `net.minecraft.world.entity.animal.Rabbit` | 1 | `net/minecraft/world/entity/animal/Rabbit.java` |
| `net.minecraft.world.entity.animal.Sheep` | 4 | `net/minecraft/world/entity/animal/Sheep.java` |
| `net.minecraft.world.entity.animal.SnowGolem` | 5 | `net/minecraft/world/entity/animal/SnowGolem.java` |
| `net.minecraft.world.entity.animal.Wolf` | 5 | `net/minecraft/world/entity/animal/Wolf.java` |
| `net.minecraft.world.entity.animal.allay.Allay` | 1 | `net/minecraft/world/entity/animal/allay/Allay.java` |
| `net.minecraft.world.entity.animal.camel.Camel` | 1 | `net/minecraft/world/entity/animal/camel/Camel.java` |
| `net.minecraft.world.entity.animal.frog.Tadpole` | 2 | `net/minecraft/world/entity/animal/frog/Tadpole.java` |
| `net.minecraft.world.entity.animal.horse.AbstractHorse` | 5 | `net/minecraft/world/entity/animal/horse/AbstractHorse.java` |
| `net.minecraft.world.entity.animal.horse.Llama` | 1 | `net/minecraft/world/entity/animal/horse/Llama.java` |
| `net.minecraft.world.entity.animal.horse.SkeletonTrapGoal` | 4 | `net/minecraft/world/entity/animal/horse/SkeletonTrapGoal.java` |
| `net.minecraft.world.entity.animal.sniffer.Sniffer` | 1 | `net/minecraft/world/entity/animal/sniffer/Sniffer.java` |
| `net.minecraft.world.entity.boss.EnderDragonPart` | 2 | `net/minecraft/world/entity/boss/EnderDragonPart.java` |
| `net.minecraft.world.entity.boss.enderdragon.EnderDragon` | 7 | `net/minecraft/world/entity/boss/enderdragon/EnderDragon.java` |
| `net.minecraft.world.entity.boss.wither.WitherBoss` | 3 | `net/minecraft/world/entity/boss/wither/WitherBoss.java` |
| `net.minecraft.world.entity.decoration.ArmorStand` | 1 | `net/minecraft/world/entity/decoration/ArmorStand.java` |
| `net.minecraft.world.entity.decoration.HangingEntity` | 1 | `net/minecraft/world/entity/decoration/HangingEntity.java` |
| `net.minecraft.world.entity.item.FallingBlockEntity` | 2 | `net/minecraft/world/entity/item/FallingBlockEntity.java` |
| `net.minecraft.world.entity.item.ItemEntity` | 14 | `net/minecraft/world/entity/item/ItemEntity.java` |
| `net.minecraft.world.entity.monster.AbstractSkeleton` | 2 | `net/minecraft/world/entity/monster/AbstractSkeleton.java` |
| `net.minecraft.world.entity.monster.Bogged` | 4 | `net/minecraft/world/entity/monster/Bogged.java` |
| `net.minecraft.world.entity.monster.CrossbowAttackMob` | 1 | `net/minecraft/world/entity/monster/CrossbowAttackMob.java` |
| `net.minecraft.world.entity.monster.EnderMan` | 8 | `net/minecraft/world/entity/monster/EnderMan.java` |
| `net.minecraft.world.entity.monster.Evoker` | 1 | `net/minecraft/world/entity/monster/Evoker.java` |
| `net.minecraft.world.entity.monster.Husk` | 1 | `net/minecraft/world/entity/monster/Husk.java` |
| `net.minecraft.world.entity.monster.Illusioner` | 1 | `net/minecraft/world/entity/monster/Illusioner.java` |
| `net.minecraft.world.entity.monster.MagmaCube` | 1 | `net/minecraft/world/entity/monster/MagmaCube.java` |
| `net.minecraft.world.entity.monster.Monster` | 1 | `net/minecraft/world/entity/monster/Monster.java` |
| `net.minecraft.world.entity.monster.Pillager` | 1 | `net/minecraft/world/entity/monster/Pillager.java` |
| `net.minecraft.world.entity.monster.Ravager` | 1 | `net/minecraft/world/entity/monster/Ravager.java` |
| `net.minecraft.world.entity.monster.Shulker` | 1 | `net/minecraft/world/entity/monster/Shulker.java` |
| `net.minecraft.world.entity.monster.Silverfish` | 2 | `net/minecraft/world/entity/monster/Silverfish.java` |
| `net.minecraft.world.entity.monster.Skeleton` | 1 | `net/minecraft/world/entity/monster/Skeleton.java` |
| `net.minecraft.world.entity.monster.Slime` | 6 | `net/minecraft/world/entity/monster/Slime.java` |
| `net.minecraft.world.entity.monster.Spider` | 1 | `net/minecraft/world/entity/monster/Spider.java` |
| `net.minecraft.world.entity.monster.Zombie` | 7 | `net/minecraft/world/entity/monster/Zombie.java` |
| `net.minecraft.world.entity.monster.ZombieVillager` | 2 | `net/minecraft/world/entity/monster/ZombieVillager.java` |
| `net.minecraft.world.entity.monster.hoglin.Hoglin` | 2 | `net/minecraft/world/entity/monster/hoglin/Hoglin.java` |
| `net.minecraft.world.entity.monster.piglin.AbstractPiglin` | 2 | `net/minecraft/world/entity/monster/piglin/AbstractPiglin.java` |
| `net.minecraft.world.entity.monster.piglin.Piglin` | 3 | `net/minecraft/world/entity/monster/piglin/Piglin.java` |
| `net.minecraft.world.entity.monster.piglin.PiglinAi` | 3 | `net/minecraft/world/entity/monster/piglin/PiglinAi.java` |
| `net.minecraft.world.entity.monster.piglin.StopHoldingItemIfNoLongerAdmiring` | 1 | `net/minecraft/world/entity/monster/piglin/StopHoldingItemIfNoLongerAdmiring.java` |
| `net.minecraft.world.entity.npc.AbstractVillager` | 2 | `net/minecraft/world/entity/npc/AbstractVillager.java` |
| `net.minecraft.world.entity.npc.CatSpawner` | 1 | `net/minecraft/world/entity/npc/CatSpawner.java` |
| `net.minecraft.world.entity.npc.Villager` | 4 | `net/minecraft/world/entity/npc/Villager.java` |
| `net.minecraft.world.entity.npc.VillagerTrades` | 2 | `net/minecraft/world/entity/npc/VillagerTrades.java` |
| `net.minecraft.world.entity.npc.VillagerType` | 1 | `net/minecraft/world/entity/npc/VillagerType.java` |
| `net.minecraft.world.entity.player.Inventory` | 3 | `net/minecraft/world/entity/player/Inventory.java` |
| `net.minecraft.world.entity.player.Player` | 41 | `net/minecraft/world/entity/player/Player.java` |
| `net.minecraft.world.entity.projectile.AbstractArrow` | 5 | `net/minecraft/world/entity/projectile/AbstractArrow.java` |
| `net.minecraft.world.entity.projectile.AbstractHurtingProjectile` | 1 | `net/minecraft/world/entity/projectile/AbstractHurtingProjectile.java` |
| `net.minecraft.world.entity.projectile.FireworkRocketEntity` | 1 | `net/minecraft/world/entity/projectile/FireworkRocketEntity.java` |
| `net.minecraft.world.entity.projectile.FishingHook` | 5 | `net/minecraft/world/entity/projectile/FishingHook.java` |
| `net.minecraft.world.entity.projectile.LargeFireball` | 1 | `net/minecraft/world/entity/projectile/LargeFireball.java` |
| `net.minecraft.world.entity.projectile.LlamaSpit` | 1 | `net/minecraft/world/entity/projectile/LlamaSpit.java` |
| `net.minecraft.world.entity.projectile.Projectile` | 1 | `net/minecraft/world/entity/projectile/Projectile.java` |
| `net.minecraft.world.entity.projectile.ProjectileUtil` | 2 | `net/minecraft/world/entity/projectile/ProjectileUtil.java` |
| `net.minecraft.world.entity.projectile.ShulkerBullet` | 1 | `net/minecraft/world/entity/projectile/ShulkerBullet.java` |
| `net.minecraft.world.entity.projectile.SmallFireball` | 1 | `net/minecraft/world/entity/projectile/SmallFireball.java` |
| `net.minecraft.world.entity.projectile.ThrowableProjectile` | 1 | `net/minecraft/world/entity/projectile/ThrowableProjectile.java` |
| `net.minecraft.world.entity.projectile.ThrownEnderpearl` | 3 | `net/minecraft/world/entity/projectile/ThrownEnderpearl.java` |
| `net.minecraft.world.entity.projectile.WitherSkull` | 1 | `net/minecraft/world/entity/projectile/WitherSkull.java` |
| `net.minecraft.world.entity.raid.Raid` | 2 | `net/minecraft/world/entity/raid/Raid.java` |
| `net.minecraft.world.entity.vehicle.AbstractMinecart` | 18 | `net/minecraft/world/entity/vehicle/AbstractMinecart.java` |
| `net.minecraft.world.entity.vehicle.AbstractMinecartContainer` | 2 | `net/minecraft/world/entity/vehicle/AbstractMinecartContainer.java` |
| `net.minecraft.world.entity.vehicle.Boat` | 7 | `net/minecraft/world/entity/vehicle/Boat.java` |
| `net.minecraft.world.entity.vehicle.ChestBoat` | 1 | `net/minecraft/world/entity/vehicle/ChestBoat.java` |
| `net.minecraft.world.entity.vehicle.ContainerEntity` | 1 | `net/minecraft/world/entity/vehicle/ContainerEntity.java` |
| `net.minecraft.world.entity.vehicle.Minecart` | 1 | `net/minecraft/world/entity/vehicle/Minecart.java` |
| `net.minecraft.world.entity.vehicle.MinecartCommandBlock` | 1 | `net/minecraft/world/entity/vehicle/MinecartCommandBlock.java` |
| `net.minecraft.world.entity.vehicle.MinecartFurnace` | 2 | `net/minecraft/world/entity/vehicle/MinecartFurnace.java` |
| `net.minecraft.world.entity.vehicle.MinecartSpawner` | 1 | `net/minecraft/world/entity/vehicle/MinecartSpawner.java` |
| `net.minecraft.world.inventory.AbstractContainerMenu` | 2 | `net/minecraft/world/inventory/AbstractContainerMenu.java` |
| `net.minecraft.world.inventory.AbstractFurnaceMenu` | 1 | `net/minecraft/world/inventory/AbstractFurnaceMenu.java` |
| `net.minecraft.world.inventory.AnvilMenu` | 6 | `net/minecraft/world/inventory/AnvilMenu.java` |
| `net.minecraft.world.inventory.BeaconMenu` | 1 | `net/minecraft/world/inventory/BeaconMenu.java` |
| `net.minecraft.world.inventory.BrewingStandMenu` | 4 | `net/minecraft/world/inventory/BrewingStandMenu.java` |
| `net.minecraft.world.inventory.EnchantmentMenu` | 3 | `net/minecraft/world/inventory/EnchantmentMenu.java` |
| `net.minecraft.world.inventory.FurnaceResultSlot` | 1 | `net/minecraft/world/inventory/FurnaceResultSlot.java` |
| `net.minecraft.world.inventory.GrindstoneMenu` | 5 | `net/minecraft/world/inventory/GrindstoneMenu.java` |
| `net.minecraft.world.inventory.InventoryMenu` | 1 | `net/minecraft/world/inventory/InventoryMenu.java` |
| `net.minecraft.world.inventory.MenuType` | 2 | `net/minecraft/world/inventory/MenuType.java` |
| `net.minecraft.world.inventory.RecipeBookMenu` | 1 | `net/minecraft/world/inventory/RecipeBookMenu.java` |
| `net.minecraft.world.inventory.RecipeBookType` | 1 | `net/minecraft/world/inventory/RecipeBookType.java` |
| `net.minecraft.world.inventory.ResultSlot` | 2 | `net/minecraft/world/inventory/ResultSlot.java` |
| `net.minecraft.world.inventory.Slot` | 2 | `net/minecraft/world/inventory/Slot.java` |
| `net.minecraft.world.item.AnimalArmorItem` | 2 | `net/minecraft/world/item/AnimalArmorItem.java` |
| `net.minecraft.world.item.ArmorMaterial` | 1 | `net/minecraft/world/item/ArmorMaterial.java` |
| `net.minecraft.world.item.ArrowItem` | 1 | `net/minecraft/world/item/ArrowItem.java` |
| `net.minecraft.world.item.AxeItem` | 2 | `net/minecraft/world/item/AxeItem.java` |
| `net.minecraft.world.item.BlockItem` | 3 | `net/minecraft/world/item/BlockItem.java` |
| `net.minecraft.world.item.BoneMealItem` | 2 | `net/minecraft/world/item/BoneMealItem.java` |
| `net.minecraft.world.item.BowItem` | 2 | `net/minecraft/world/item/BowItem.java` |
| `net.minecraft.world.item.BucketItem` | 7 | `net/minecraft/world/item/BucketItem.java` |
| `net.minecraft.world.item.BundleItem` | 2 | `net/minecraft/world/item/BundleItem.java` |
| `net.minecraft.world.item.ChorusFruitItem` | 1 | `net/minecraft/world/item/ChorusFruitItem.java` |
| `net.minecraft.world.item.CreativeModeTab` | 8 | `net/minecraft/world/item/CreativeModeTab.java` |
| `net.minecraft.world.item.CrossbowItem` | 1 | `net/minecraft/world/item/CrossbowItem.java` |
| `net.minecraft.world.item.DispensibleContainerItem` | 1 | `net/minecraft/world/item/DispensibleContainerItem.java` |
| `net.minecraft.world.item.DyeColor` | 2 | `net/minecraft/world/item/DyeColor.java` |
| `net.minecraft.world.item.ElytraItem` | 1 | `net/minecraft/world/item/ElytraItem.java` |
| `net.minecraft.world.item.FishingRodItem` | 2 | `net/minecraft/world/item/FishingRodItem.java` |
| `net.minecraft.world.item.HoeItem` | 3 | `net/minecraft/world/item/HoeItem.java` |
| `net.minecraft.world.item.Item` | 7 | `net/minecraft/world/item/Item.java` |
| `net.minecraft.world.item.ItemDisplayContext` | 4 | `net/minecraft/world/item/ItemDisplayContext.java` |
| `net.minecraft.world.item.ItemStack` | 7 | `net/minecraft/world/item/ItemStack.java` |
| `net.minecraft.world.item.Items` | 2 | `net/minecraft/world/item/Items.java` |
| `net.minecraft.world.item.MinecartItem` | 2 | `net/minecraft/world/item/MinecartItem.java` |
| `net.minecraft.world.item.MobBucketItem` | 6 | `net/minecraft/world/item/MobBucketItem.java` |
| `net.minecraft.world.item.PickaxeItem` | 1 | `net/minecraft/world/item/PickaxeItem.java` |
| `net.minecraft.world.item.ProjectileWeaponItem` | 3 | `net/minecraft/world/item/ProjectileWeaponItem.java` |
| `net.minecraft.world.item.RecordItem` | 2 | `net/minecraft/world/item/RecordItem.java` |
| `net.minecraft.world.item.ShearsItem` | 1 | `net/minecraft/world/item/ShearsItem.java` |
| `net.minecraft.world.item.ShieldItem` | 1 | `net/minecraft/world/item/ShieldItem.java` |
| `net.minecraft.world.item.ShovelItem` | 2 | `net/minecraft/world/item/ShovelItem.java` |
| `net.minecraft.world.item.SpawnEggItem` | 5 | `net/minecraft/world/item/SpawnEggItem.java` |
| `net.minecraft.world.item.StandingAndWallBlockItem` | 1 | `net/minecraft/world/item/StandingAndWallBlockItem.java` |
| `net.minecraft.world.item.SwordItem` | 1 | `net/minecraft/world/item/SwordItem.java` |
| `net.minecraft.world.item.UseAnim` | 1 | `net/minecraft/world/item/UseAnim.java` |
| `net.minecraft.world.item.alchemy.PotionBrewing` | 6 | `net/minecraft/world/item/alchemy/PotionBrewing.java` |
| `net.minecraft.world.item.crafting.BannerDuplicateRecipe` | 1 | `net/minecraft/world/item/crafting/BannerDuplicateRecipe.java` |
| `net.minecraft.world.item.crafting.BookCloningRecipe` | 1 | `net/minecraft/world/item/crafting/BookCloningRecipe.java` |
| `net.minecraft.world.item.crafting.Ingredient` | 6 | `net/minecraft/world/item/crafting/Ingredient.java` |
| `net.minecraft.world.item.crafting.Recipe` | 2 | `net/minecraft/world/item/crafting/Recipe.java` |
| `net.minecraft.world.item.crafting.RecipeManager` | 2 | `net/minecraft/world/item/crafting/RecipeManager.java` |
| `net.minecraft.world.item.crafting.RecipeType` | 1 | `net/minecraft/world/item/crafting/RecipeType.java` |
| `net.minecraft.world.item.crafting.ShapedRecipe` | 2 | `net/minecraft/world/item/crafting/ShapedRecipe.java` |
| `net.minecraft.world.item.crafting.ShapedRecipePattern` | 2 | `net/minecraft/world/item/crafting/ShapedRecipePattern.java` |
| `net.minecraft.world.item.crafting.ShapelessRecipe` | 3 | `net/minecraft/world/item/crafting/ShapelessRecipe.java` |
| `net.minecraft.world.item.crafting.ShulkerBoxColoring` | 4 | `net/minecraft/world/item/crafting/ShulkerBoxColoring.java` |
| `net.minecraft.world.item.crafting.SmithingTransformRecipe` | 1 | `net/minecraft/world/item/crafting/SmithingTransformRecipe.java` |
| `net.minecraft.world.item.crafting.SmithingTrimRecipe` | 1 | `net/minecraft/world/item/crafting/SmithingTrimRecipe.java` |
| `net.minecraft.world.item.enchantment.Enchantment` | 2 | `net/minecraft/world/item/enchantment/Enchantment.java` |
| `net.minecraft.world.item.enchantment.EnchantmentHelper` | 6 | `net/minecraft/world/item/enchantment/EnchantmentHelper.java` |
| `net.minecraft.world.item.enchantment.FrostWalkerEnchantment` | 1 | `net/minecraft/world/item/enchantment/FrostWalkerEnchantment.java` |
| `net.minecraft.world.level.BaseSpawner` | 3 | `net/minecraft/world/level/BaseSpawner.java` |
| `net.minecraft.world.level.BlockAndTintGetter` | 1 | `net/minecraft/world/level/BlockAndTintGetter.java` |
| `net.minecraft.world.level.BlockGetter` | 2 | `net/minecraft/world/level/BlockGetter.java` |
| `net.minecraft.world.level.DataPackConfig` | 2 | `net/minecraft/world/level/DataPackConfig.java` |
| `net.minecraft.world.level.Explosion` | 1 | `net/minecraft/world/level/Explosion.java` |
| `net.minecraft.world.level.ExplosionDamageCalculator` | 1 | `net/minecraft/world/level/ExplosionDamageCalculator.java` |
| `net.minecraft.world.level.ForcedChunksSavedData` | 2 | `net/minecraft/world/level/ForcedChunksSavedData.java` |
| `net.minecraft.world.level.Level` | 15 | `net/minecraft/world/level/Level.java` |
| `net.minecraft.world.level.LevelReader` | 1 | `net/minecraft/world/level/LevelReader.java` |
| `net.minecraft.world.level.LevelSettings` | 7 | `net/minecraft/world/level/LevelSettings.java` |
| `net.minecraft.world.level.NaturalSpawner` | 6 | `net/minecraft/world/level/NaturalSpawner.java` |
| `net.minecraft.world.level.SignalGetter` | 1 | `net/minecraft/world/level/SignalGetter.java` |
| `net.minecraft.world.level.biome.Biome` | 6 | `net/minecraft/world/level/biome/Biome.java` |
| `net.minecraft.world.level.biome.BiomeGenerationSettings` | 2 | `net/minecraft/world/level/biome/BiomeGenerationSettings.java` |
| `net.minecraft.world.level.biome.BiomeSpecialEffects` | 3 | `net/minecraft/world/level/biome/BiomeSpecialEffects.java` |
| `net.minecraft.world.level.biome.MobSpawnSettings` | 2 | `net/minecraft/world/level/biome/MobSpawnSettings.java` |
| `net.minecraft.world.level.block.BambooSaplingBlock` | 1 | `net/minecraft/world/level/block/BambooSaplingBlock.java` |
| `net.minecraft.world.level.block.BambooStalkBlock` | 4 | `net/minecraft/world/level/block/BambooStalkBlock.java` |
| `net.minecraft.world.level.block.BaseFireBlock` | 2 | `net/minecraft/world/level/block/BaseFireBlock.java` |
| `net.minecraft.world.level.block.BaseRailBlock` | 6 | `net/minecraft/world/level/block/BaseRailBlock.java` |
| `net.minecraft.world.level.block.BeehiveBlock` | 1 | `net/minecraft/world/level/block/BeehiveBlock.java` |
| `net.minecraft.world.level.block.Block` | 11 | `net/minecraft/world/level/block/Block.java` |
| `net.minecraft.world.level.block.Blocks` | 2 | `net/minecraft/world/level/block/Blocks.java` |
| `net.minecraft.world.level.block.BucketPickup` | 1 | `net/minecraft/world/level/block/BucketPickup.java` |
| `net.minecraft.world.level.block.BushBlock` | 3 | `net/minecraft/world/level/block/BushBlock.java` |
| `net.minecraft.world.level.block.CactusBlock` | 6 | `net/minecraft/world/level/block/CactusBlock.java` |
| `net.minecraft.world.level.block.CampfireBlock` | 1 | `net/minecraft/world/level/block/CampfireBlock.java` |
| `net.minecraft.world.level.block.ChestBlock` | 1 | `net/minecraft/world/level/block/ChestBlock.java` |
| `net.minecraft.world.level.block.ChorusFlowerBlock` | 5 | `net/minecraft/world/level/block/ChorusFlowerBlock.java` |
| `net.minecraft.world.level.block.ChorusPlantBlock` | 3 | `net/minecraft/world/level/block/ChorusPlantBlock.java` |
| `net.minecraft.world.level.block.CocoaBlock` | 2 | `net/minecraft/world/level/block/CocoaBlock.java` |
| `net.minecraft.world.level.block.ComparatorBlock` | 1 | `net/minecraft/world/level/block/ComparatorBlock.java` |
| `net.minecraft.world.level.block.ConcretePowderBlock` | 4 | `net/minecraft/world/level/block/ConcretePowderBlock.java` |
| `net.minecraft.world.level.block.CoralBlock` | 1 | `net/minecraft/world/level/block/CoralBlock.java` |
| `net.minecraft.world.level.block.CropBlock` | 3 | `net/minecraft/world/level/block/CropBlock.java` |
| `net.minecraft.world.level.block.DeadBushBlock` | 1 | `net/minecraft/world/level/block/DeadBushBlock.java` |
| `net.minecraft.world.level.block.DetectorRailBlock` | 3 | `net/minecraft/world/level/block/DetectorRailBlock.java` |
| `net.minecraft.world.level.block.DiodeBlock` | 1 | `net/minecraft/world/level/block/DiodeBlock.java` |
| `net.minecraft.world.level.block.DoublePlantBlock` | 1 | `net/minecraft/world/level/block/DoublePlantBlock.java` |
| `net.minecraft.world.level.block.DropExperienceBlock` | 1 | `net/minecraft/world/level/block/DropExperienceBlock.java` |
| `net.minecraft.world.level.block.DropperBlock` | 1 | `net/minecraft/world/level/block/DropperBlock.java` |
| `net.minecraft.world.level.block.EnchantingTableBlock` | 1 | `net/minecraft/world/level/block/EnchantingTableBlock.java` |
| `net.minecraft.world.level.block.FarmBlock` | 2 | `net/minecraft/world/level/block/FarmBlock.java` |
| `net.minecraft.world.level.block.FenceGateBlock` | 4 | `net/minecraft/world/level/block/FenceGateBlock.java` |
| `net.minecraft.world.level.block.FireBlock` | 10 | `net/minecraft/world/level/block/FireBlock.java` |
| `net.minecraft.world.level.block.FlowerPotBlock` | 5 | `net/minecraft/world/level/block/FlowerPotBlock.java` |
| `net.minecraft.world.level.block.FungusBlock` | 1 | `net/minecraft/world/level/block/FungusBlock.java` |
| `net.minecraft.world.level.block.GrowingPlantHeadBlock` | 2 | `net/minecraft/world/level/block/GrowingPlantHeadBlock.java` |
| `net.minecraft.world.level.block.LeavesBlock` | 1 | `net/minecraft/world/level/block/LeavesBlock.java` |
| `net.minecraft.world.level.block.LiquidBlock` | 7 | `net/minecraft/world/level/block/LiquidBlock.java` |
| `net.minecraft.world.level.block.MushroomBlock` | 2 | `net/minecraft/world/level/block/MushroomBlock.java` |
| `net.minecraft.world.level.block.NetherWartBlock` | 1 | `net/minecraft/world/level/block/NetherWartBlock.java` |
| `net.minecraft.world.level.block.NoteBlock` | 2 | `net/minecraft/world/level/block/NoteBlock.java` |
| `net.minecraft.world.level.block.PowderSnowBlock` | 1 | `net/minecraft/world/level/block/PowderSnowBlock.java` |
| `net.minecraft.world.level.block.PoweredRailBlock` | 9 | `net/minecraft/world/level/block/PoweredRailBlock.java` |
| `net.minecraft.world.level.block.PumpkinBlock` | 1 | `net/minecraft/world/level/block/PumpkinBlock.java` |
| `net.minecraft.world.level.block.RailState` | 7 | `net/minecraft/world/level/block/RailState.java` |
| `net.minecraft.world.level.block.RedStoneOreBlock` | 2 | `net/minecraft/world/level/block/RedStoneOreBlock.java` |
| `net.minecraft.world.level.block.RedStoneWireBlock` | 2 | `net/minecraft/world/level/block/RedStoneWireBlock.java` |
| `net.minecraft.world.level.block.SaplingBlock` | 1 | `net/minecraft/world/level/block/SaplingBlock.java` |
| `net.minecraft.world.level.block.SculkCatalystBlock` | 1 | `net/minecraft/world/level/block/SculkCatalystBlock.java` |
| `net.minecraft.world.level.block.SculkSensorBlock` | 1 | `net/minecraft/world/level/block/SculkSensorBlock.java` |
| `net.minecraft.world.level.block.SculkShriekerBlock` | 2 | `net/minecraft/world/level/block/SculkShriekerBlock.java` |
| `net.minecraft.world.level.block.SeagrassBlock` | 1 | `net/minecraft/world/level/block/SeagrassBlock.java` |
| `net.minecraft.world.level.block.SoundType` | 1 | `net/minecraft/world/level/block/SoundType.java` |
| `net.minecraft.world.level.block.SpawnerBlock` | 2 | `net/minecraft/world/level/block/SpawnerBlock.java` |
| `net.minecraft.world.level.block.SpongeBlock` | 1 | `net/minecraft/world/level/block/SpongeBlock.java` |
| `net.minecraft.world.level.block.SpreadingSnowyDirtBlock` | 1 | `net/minecraft/world/level/block/SpreadingSnowyDirtBlock.java` |
| `net.minecraft.world.level.block.StemBlock` | 3 | `net/minecraft/world/level/block/StemBlock.java` |
| `net.minecraft.world.level.block.SugarCaneBlock` | 5 | `net/minecraft/world/level/block/SugarCaneBlock.java` |
| `net.minecraft.world.level.block.SweetBerryBushBlock` | 2 | `net/minecraft/world/level/block/SweetBerryBushBlock.java` |
| `net.minecraft.world.level.block.TallGrassBlock` | 1 | `net/minecraft/world/level/block/TallGrassBlock.java` |
| `net.minecraft.world.level.block.TntBlock` | 7 | `net/minecraft/world/level/block/TntBlock.java` |
| `net.minecraft.world.level.block.TrapDoorBlock` | 1 | `net/minecraft/world/level/block/TrapDoorBlock.java` |
| `net.minecraft.world.level.block.TripWireBlock` | 1 | `net/minecraft/world/level/block/TripWireBlock.java` |
| `net.minecraft.world.level.block.TripWireHookBlock` | 1 | `net/minecraft/world/level/block/TripWireHookBlock.java` |
| `net.minecraft.world.level.block.TurtleEggBlock` | 1 | `net/minecraft/world/level/block/TurtleEggBlock.java` |
| `net.minecraft.world.level.block.VineBlock` | 2 | `net/minecraft/world/level/block/VineBlock.java` |
| `net.minecraft.world.level.block.WebBlock` | 1 | `net/minecraft/world/level/block/WebBlock.java` |
| `net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity` | 13 | `net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java` |
| `net.minecraft.world.level.block.entity.BaseContainerBlockEntity` | 1 | `net/minecraft/world/level/block/entity/BaseContainerBlockEntity.java` |
| `net.minecraft.world.level.block.entity.BeaconBlockEntity` | 2 | `net/minecraft/world/level/block/entity/BeaconBlockEntity.java` |
| `net.minecraft.world.level.block.entity.BlockEntity` | 5 | `net/minecraft/world/level/block/entity/BlockEntity.java` |
| `net.minecraft.world.level.block.entity.BrewingStandBlockEntity` | 4 | `net/minecraft/world/level/block/entity/BrewingStandBlockEntity.java` |
| `net.minecraft.world.level.block.entity.ChestBlockEntity` | 1 | `net/minecraft/world/level/block/entity/ChestBlockEntity.java` |
| `net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity` | 1 | `net/minecraft/world/level/block/entity/ChiseledBookShelfBlockEntity.java` |
| `net.minecraft.world.level.block.entity.ConduitBlockEntity` | 1 | `net/minecraft/world/level/block/entity/ConduitBlockEntity.java` |
| `net.minecraft.world.level.block.entity.HangingSignBlockEntity` | 1 | `net/minecraft/world/level/block/entity/HangingSignBlockEntity.java` |
| `net.minecraft.world.level.block.entity.HopperBlockEntity` | 3 | `net/minecraft/world/level/block/entity/HopperBlockEntity.java` |
| `net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity` | 2 | `net/minecraft/world/level/block/entity/ShulkerBoxBlockEntity.java` |
| `net.minecraft.world.level.block.entity.SignBlockEntity` | 1 | `net/minecraft/world/level/block/entity/SignBlockEntity.java` |
| `net.minecraft.world.level.block.entity.SpawnerBlockEntity` | 1 | `net/minecraft/world/level/block/entity/SpawnerBlockEntity.java` |
| `net.minecraft.world.level.block.grower.TreeGrower` | 1 | `net/minecraft/world/level/block/grower/TreeGrower.java` |
| `net.minecraft.world.level.block.piston.PistonBaseBlock` | 4 | `net/minecraft/world/level/block/piston/PistonBaseBlock.java` |
| `net.minecraft.world.level.block.piston.PistonMovingBlockEntity` | 1 | `net/minecraft/world/level/block/piston/PistonMovingBlockEntity.java` |
| `net.minecraft.world.level.block.piston.PistonStructureResolver` | 8 | `net/minecraft/world/level/block/piston/PistonStructureResolver.java` |
| `net.minecraft.world.level.block.state.BlockBehaviour` | 13 | `net/minecraft/world/level/block/state/BlockBehaviour.java` |
| `net.minecraft.world.level.block.state.BlockState` | 1 | `net/minecraft/world/level/block/state/BlockState.java` |
| `net.minecraft.world.level.chunk.ChunkAccess` | 3 | `net/minecraft/world/level/chunk/ChunkAccess.java` |
| `net.minecraft.world.level.chunk.ChunkGenerator` | 2 | `net/minecraft/world/level/chunk/ChunkGenerator.java` |
| `net.minecraft.world.level.chunk.ImposterProtoChunk` | 1 | `net/minecraft/world/level/chunk/ImposterProtoChunk.java` |
| `net.minecraft.world.level.chunk.LevelChunk` | 14 | `net/minecraft/world/level/chunk/LevelChunk.java` |
| `net.minecraft.world.level.chunk.PalettedContainer` | 1 | `net/minecraft/world/level/chunk/PalettedContainer.java` |
| `net.minecraft.world.level.chunk.storage.ChunkSerializer` | 4 | `net/minecraft/world/level/chunk/storage/ChunkSerializer.java` |
| `net.minecraft.world.level.chunk.storage.EntityStorage` | 1 | `net/minecraft/world/level/chunk/storage/EntityStorage.java` |
| `net.minecraft.world.level.dimension.end.EndDragonFight` | 1 | `net/minecraft/world/level/dimension/end/EndDragonFight.java` |
| `net.minecraft.world.level.entity.PersistentEntitySectionManager` | 4 | `net/minecraft/world/level/entity/PersistentEntitySectionManager.java` |
| `net.minecraft.world.level.entity.TransientEntitySectionManager` | 2 | `net/minecraft/world/level/entity/TransientEntitySectionManager.java` |
| `net.minecraft.world.level.levelgen.Beardifier` | 1 | `net/minecraft/world/level/levelgen/Beardifier.java` |
| `net.minecraft.world.level.levelgen.DebugLevelSource` | 1 | `net/minecraft/world/level/levelgen/DebugLevelSource.java` |
| `net.minecraft.world.level.levelgen.PhantomSpawner` | 3 | `net/minecraft/world/level/levelgen/PhantomSpawner.java` |
| `net.minecraft.world.level.levelgen.WorldDimensions` | 1 | `net/minecraft/world/level/levelgen/WorldDimensions.java` |
| `net.minecraft.world.level.levelgen.feature.Feature` | 1 | `net/minecraft/world/level/levelgen/feature/Feature.java` |
| `net.minecraft.world.level.levelgen.feature.MonsterRoomFeature` | 1 | `net/minecraft/world/level/levelgen/feature/MonsterRoomFeature.java` |
| `net.minecraft.world.level.levelgen.feature.treedecorators.AlterGroundDecorator` | 1 | `net/minecraft/world/level/levelgen/feature/treedecorators/AlterGroundDecorator.java` |
| `net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer` | 1 | `net/minecraft/world/level/levelgen/feature/trunkplacers/TrunkPlacer.java` |
| `net.minecraft.world.level.levelgen.structure.Structure` | 3 | `net/minecraft/world/level/levelgen/structure/Structure.java` |
| `net.minecraft.world.level.levelgen.structure.StructurePiece` | 1 | `net/minecraft/world/level/levelgen/structure/StructurePiece.java` |
| `net.minecraft.world.level.levelgen.structure.StructureStart` | 1 | `net/minecraft/world/level/levelgen/structure/StructureStart.java` |
| `net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor` | 2 | `net/minecraft/world/level/levelgen/structure/templatesystem/StructureProcessor.java` |
| `net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate` | 9 | `net/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate.java` |
| `net.minecraft.world.level.lighting.BlockLightEngine` | 2 | `net/minecraft/world/level/lighting/BlockLightEngine.java` |
| `net.minecraft.world.level.lighting.LightEngine` | 1 | `net/minecraft/world/level/lighting/LightEngine.java` |
| `net.minecraft.world.level.material.FlowingFluid` | 3 | `net/minecraft/world/level/material/FlowingFluid.java` |
| `net.minecraft.world.level.material.Fluid` | 2 | `net/minecraft/world/level/material/Fluid.java` |
| `net.minecraft.world.level.material.FluidState` | 2 | `net/minecraft/world/level/material/FluidState.java` |
| `net.minecraft.world.level.material.LavaFluid` | 5 | `net/minecraft/world/level/material/LavaFluid.java` |
| `net.minecraft.world.level.pathfinder.PathType` | 2 | `net/minecraft/world/level/pathfinder/PathType.java` |
| `net.minecraft.world.level.pathfinder.WalkNodeEvaluator` | 4 | `net/minecraft/world/level/pathfinder/WalkNodeEvaluator.java` |
| `net.minecraft.world.level.portal.PortalForcer` | 1 | `net/minecraft/world/level/portal/PortalForcer.java` |
| `net.minecraft.world.level.portal.PortalShape` | 1 | `net/minecraft/world/level/portal/PortalShape.java` |
| `net.minecraft.world.level.storage.DimensionDataStorage` | 2 | `net/minecraft/world/level/storage/DimensionDataStorage.java` |
| `net.minecraft.world.level.storage.LevelStorageSource` | 3 | `net/minecraft/world/level/storage/LevelStorageSource.java` |
| `net.minecraft.world.level.storage.LevelSummary` | 2 | `net/minecraft/world/level/storage/LevelSummary.java` |
| `net.minecraft.world.level.storage.PlayerDataStorage` | 3 | `net/minecraft/world/level/storage/PlayerDataStorage.java` |
| `net.minecraft.world.level.storage.PrimaryLevelData` | 3 | `net/minecraft/world/level/storage/PrimaryLevelData.java` |
| `net.minecraft.world.level.storage.loot.LootContext` | 4 | `net/minecraft/world/level/storage/loot/LootContext.java` |
| `net.minecraft.world.level.storage.loot.LootDataType` | 1 | `net/minecraft/world/level/storage/loot/LootDataType.java` |
| `net.minecraft.world.level.storage.loot.LootParams` | 1 | `net/minecraft/world/level/storage/loot/LootParams.java` |
| `net.minecraft.world.level.storage.loot.LootPool` | 5 | `net/minecraft/world/level/storage/loot/LootPool.java` |
| `net.minecraft.world.level.storage.loot.LootTable` | 8 | `net/minecraft/world/level/storage/loot/LootTable.java` |
| `net.minecraft.world.level.storage.loot.functions.LootingEnchantFunction` | 1 | `net/minecraft/world/level/storage/loot/functions/LootingEnchantFunction.java` |
| `net.minecraft.world.level.storage.loot.functions.SmeltItemFunction` | 1 | `net/minecraft/world/level/storage/loot/functions/SmeltItemFunction.java` |
| `net.minecraft.world.level.storage.loot.parameters.LootContextParamSets` | 2 | `net/minecraft/world/level/storage/loot/parameters/LootContextParamSets.java` |
| `net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithLootingCondition` | 2 | `net/minecraft/world/level/storage/loot/predicates/LootItemRandomChanceWithLootingCondition.java` |
| `net.minecraft.world.level.storage.loot.providers.nbt.ContextNbtProvider` | 1 | `net/minecraft/world/level/storage/loot/providers/nbt/ContextNbtProvider.java` |

