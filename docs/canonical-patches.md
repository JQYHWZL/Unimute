# 规范补丁：按功能归一 Forge / NeoForge 的补丁

**一句话**：不再照搬 Forge 的补丁表、也不再照搬 NeoForge 的补丁表，而是按「补丁做什么」写一套自己的补丁；
一条规范补丁在**同一行**里带两家加载器的别名与模组侧参数，并靠 MC 版本参数化去适配跨版本。

机器可读：`rules/canonical-patches.tsv`（29 行、25 个功能）；成员对齐映射：`rules/canonical-patch-members.tsv`；
复核脚本：`tools/canonical-patches/check_canonical_patches.py`；读取与解析：`dev.unimute.inject.patch.canonical.CanonicalPatchTable`。

## schema（14 列，TAB 分隔，`#` 开头为注释）

| 列 | 含义 | 例 |
| --- | --- | --- |
| `function_id` | 功能 id，只描述「做什么」，不含上游类名；段内允许小写下划线 | `block.break.hook`、`living.use_item_start` |
| `mc_version` | 这一行适用的 MC 版本；**目标与别名按版本写行** | `1.20.1`、`1.21.1` |
| `target_class` | 原版目标类的 mojmap 名 | `net.minecraft.server.level.ServerPlayerGameMode` |
| `target_member` | 目标方法/字段；类级补丁写 `-` | `destroyBlock`、`<init>`、`-` |
| `target_descriptor` | 目标方法 JVM 描述符（mojmap）；类级写 `-` | `(Lnet/minecraft/core/BlockPos;)Z` |
| `position` | 注入位置（大写词；沿用注入点面的 `HEAD`/`BEFORE_INVOKE`/`AFTER_INVOKE` 等） | `HEAD`、`CLASS_DECL`、`CTOR_TAIL`、`METHOD_DECL` |
| `hook_signature` | 本补丁注入的调用/声明形态（取自上游补丁的新增行） | `int exp = ...ForgeHooks.onBlockBreakEvent(...); if (exp == -1) return false;` |
| `forge_alias` | Forge 的钩子别名 `类#方法(描述符)`；无则 `-` | `net.minecraftforge.event.ForgeEventFactory#onLivingDeath(...)Z` |
| `forge_mod_param` | Forge 的模组侧接法：事件类 / 接口 / 回调 + 事件总线 | `net.minecraftforge.event.entity.living.LivingDeathEvent@MinecraftForge.EVENT_BUS(cancellable)` |
| `forge_evidence` | Forge 来源证据 `<patches 相对路径>:<行号>` | `patches/minecraft/.../ServerPlayerGameMode.java.patch:27` |
| `neoforge_alias` | NeoForge 的钩子别名；无则 `-` | `net.neoforged.neoforge.common.CommonHooks#fireBlockBreak(...)L...BreakEvent;` |
| `neoforge_mod_param` | NeoForge 的模组侧接法 | `net.neoforged.neoforge.event.level.BlockEvent$BreakEvent@NeoForge.EVENT_BUS(cancellable)` |
| `neoforge_evidence` | NeoForge 来源证据 `<patches 相对路径>:<行号>` | `patches/net/minecraft/.../ServerPlayerGameMode.java.patch:38` |
| `summary` | 一句话人读说明 | `方块破坏前的可取消钩子：钩子返回 -1 即取消破坏` |

规则（`CanonicalPatch` 构造器与 `CanonicalPatchTable.parse` 强制）：

1. `function_id` 形态 `a.b`（至少一段点号，段内可含下划线）；`mc_version` 形态 `1.20.1`；`position` 为大写下划线词。
2. 一个原版坐标（`mc_version + target_class + target_member + target_descriptor + position`）**只属于一个功能 id**；
   两个功能抢同一坐标时建表抛 `CANONICAL_PATCH_CONFLICT`，不覆盖、不先到者胜。
3. 两家别名允许缺一个（写 `-`），但该家的三列（alias / mod_param / evidence）必须同有同无，不许半填。
4. `CLASS_DECL` 行的 `target_member` 必须是 `-`。
5. 同一 `(function_id, 合键)` 不许出现两次。

## 已铺开的功能（25 个功能 / 29 行）

**钩子类（22 个功能，1.20.1 Forge 与 NeoForge 同一行两列）**：目标取自注入点面（417）的 Forge 1.20.1 字节差集，
NeoForge 1.20.1 一行由同一份补丁文件里的同名调用行核对。选样口径：1.20.1 两家补丁树都有的 loader hook，
且模组侧事件被 45 件真实语料引用过的优先（`~/.capy/work/corpus1201-dl` 常量池扫描）。

| 功能 id | 目标原版坐标 | Forge/NeoForge 1.20.1 别名 |
| --- | --- | --- |
| `block.break.hook` | `ServerPlayerGameMode#destroyBlock@HEAD` | `ForgeHooks#onBlockBreakEvent` |
| `living.damage.hook` | `LivingEntity#actuallyHurt@HEAD` | `ForgeHooks#onLivingHurt` |
| `player.left_click_block` | `ServerPlayerGameMode#handleBlockBreakAction@BEFORE_INVOKE` | `ForgeEventFactory#onLeftClickBlock` |
| `player.right_click_block` | `ServerPlayerGameMode#useItemOn@AFTER_INVOKE` | `ForgeHooks#onRightClickBlock` |
| `player.attack_target` | `Player#attack@BEFORE_INVOKE` | `ForgeHooks#onPlayerAttackTarget` |
| `player.logged_in` / `player.logged_out` / `player.respawn` | `PlayerList#placeNewPlayer` / `remove` / `respawn` | `ForgeEventFactory#firePlayerLoggedIn` / `LoggedOut` / `firePlayerRespawnEvent` |
| `player.clone` | `ServerPlayer#restoreFrom@AFTER_INVOKE` | `ForgeEventFactory#onPlayerClone` |
| `item.tooltip` | `ItemStack#getTooltipLines@AFTER_INVOKE` | `ForgeEventFactory#onItemTooltip` |
| `living.death` / `living.drops` / `living.jump` / `living.knockback` | `LivingEntity#die` / `dropAllDeathLoot` / `jumpFromGround` / `knockback` | `ForgeEventFactory#onLivingDeath` / `ForgeEventFactory#onLivingDrops` / `ForgeHooks#onLivingJump` / `ForgeEventFactory#onLivingKnockBack` |
| `living.use_item_start` / `_tick` / `_finish` / `_stop` | `LivingEntity#startUsingItem` / `updateUsingItem` / `completeUsingItem` / `releaseUsingItem` | `ForgeEventFactory#onItemUseStart` / `onItemUseTick` / `onItemUseFinish` / `onUseItemStop` |
| `explosion.start` / `explosion.detonate` | `Level#explode` / `Explosion#explode` | `ForgeEventFactory#onExplosionStart` / `onExplosionDetonate` |
| `creative_tab.build_contents` | `CreativeModeTab#buildContents@AFTER_INVOKE` | `ForgeHooks#onCreativeModeTabBuildContents` |

**能力成员类（4 个功能，1.20.1 两家同一行）**：`entity.capability.attach`（Entity 类声明 + 构造器）、
`blockentity.capability.attach`、`itemstack.capability.attach`、`levelchunk.capability.attach`（均为 `CLASS_DECL`，
别名 `net.minecraftforge.common.capabilities.ICapabilityProvider#getCapability(Capability, Direction)LazyOptional`）。

**跨版本参数化（原有的 3 行）**：`block.break.hook@1.21.1`（NeoForge 改名 `CommonHooks#fireBlockBreak`）、
`living.damage.hook@1.21.1`（`CommonHooks#onLivingDamagePre`）、`entity.capability.attach@1.21.1`
（`Entity#getCapability(EntityCapability, Object)Object`，描述符与 1.20.1 不同）。Forge 1.21.1 本机无上游树，别名列写 `-`。

## 与 416 补丁成员表对齐

- `rules/canonical-patch-members.tsv` 把规范补丁 id 按 ``mc_version + member_name + owner_prefix`` 映射到
  416 的表（`src/main/resources/patched-members/forge-1.20.1-<sha8>.tsv`）的 `canonical_patch_id` 列；
  未命中的行保留 `member.<name>` 兜底 id。
- 当前对齐 29 行：`getCapability` / `invalidateCaps` / `reviveCaps` 按所属类归到
  `entity.capability.attach`（12 行）、`blockentity.capability.attach`（14 行）、
  `itemstack.capability.attach`（2 行）、`levelchunk.capability.attach`（1 行）。
- `tools/patched-members/gen.py` 已加 `--canonical-patches` / `--canonical-members`，重新生成时套同一套映射；
  映射里的 id 不在规范补丁表里时生成失败。
- 判据：`CanonicalPatchTableTest#patchedMemberTableCanonicalIdsMatchCanonicalFunctions` 与
  `check_canonical_patches.py` 的 `patched_members_aligned` 读数。成员表换 sha 后文件名与 `manifest.properties` 一并更新。

## 判据（可执行）

| 判据 | 执行器 | 期望 |
| --- | --- | --- |
| 一条规范补丁能解析到 Forge 的钩子 | `CanonicalPatchTableTest#canonicalBlockBreakResolvesToForgeHook` | `block.break.hook@1.20.1` → `ForgeHooks#onBlockBreakEvent`，证据 `...:27` |
| 同一条能解析到 NeoForge 的钩子 | `CanonicalPatchTableTest#sameCanonicalPatchResolvesToNeoForgeHook` | 同一合键两家都命中；`1.21.1` → `CommonHooks#fireBlockBreak` |
| 跨版本（1.20.1 → 1.21.1）目标与别名都能对上 | `CanonicalPatchTableTest#targetSurvivesAcrossVersionsAndAliasIsParameterized` | 目标坐标跨版本一致、别名按版本不同；能力功能的描述符按版本不同 |
| **同一处原版位置只应用一次；两家别名合并成一条** | `CanonicalPatchTableTest#bothLoaderAliasesCollapseToOneApplication` | `applications("1.20.1", [FORGE, NEOFORGE])` 每个合键只有一条，`loaders` 列覆盖它的加载器；别名缺失的一家不贡献应用项 |
| 两个功能抢同一原版位置 | `CanonicalPatchTableTest#twoFunctionsOnSameSiteAreRejected` | 建表抛 `CANONICAL_PATCH_CONFLICT`，消息同时含两个功能 id |
| 铺开后的常用钩子两家都能解析 | `CanonicalPatchTableTest#expandedTableResolvesCommonHooksForBothLoaders` | 6 个代表功能在 FORGE/NEOFORGE 各命中 1 处 |
| 与 416 的表对齐 | `CanonicalPatchTableTest#patchedMemberTableCanonicalIdsMatchCanonicalFunctions` | 非 `member.*` 的 id 都能在规范补丁表查到；≥29 行已对齐 |
| 证据可复算 | `python tools/canonical-patches/check_canonical_patches.py` | `OK rows=29 functions=25 conflicts=0 evidence=55/55 patched_members_aligned=29` |

## 复核证据

```bash
python tools/canonical-patches/check_canonical_patches.py \
    --tsv rules/canonical-patches.tsv \
    --forge-1201 ~/.capy/work/src-read/MinecraftForge-1.20.x \
    --neoforge-1201 ~/.capy/work/neoforge-src/NeoForge-1.20.1 \
    --neoforge-1211 ~/.capy/work/neoforge-src/NeoForge-1.21.1
```

脚本逐条打开 `<上游树>/<evidence 路径>`，核对那一行是补丁新增行（`+`）且含钩子方法名或签名标识符。

## 范围与未验证项

- 每个功能目前只列主落点一行；同一功能在原版里往往有多处（例如 `LivingEntity.java.patch` 里 `onLivingHurt` 有 2 处），
  其余落点还等下一段补齐，不算全量。
- 1.21.1 只有原有的 3 个功能有行；其余 22 个功能的 1.21.1 行未铺（缺 Forge 1.21.1 上游树、NeoForge 1.21.1 未逐条核）。
- `applications` 尚未接进宿主的注入流水线，只提供解析、合键与对齐判据。
- 文件证据是上游 `.patch` 的行号；未取字节偏移（`.patch` 行号已能 `sed -n` 复算，字节偏移待有打后字节时再补）。
