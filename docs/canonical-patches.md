# 规范补丁：按功能归一 Forge / NeoForge 的补丁

**一句话**：不再照搬 Forge 的补丁表、也不再照搬 NeoForge 的补丁表，而是按「补丁做什么」写一套自己的补丁；
一条规范补丁在**同一行**里带两家加载器的别名与模组侧参数，并靠 MC 版本参数化去适配跨版本。

机器可读：`rules/canonical-patches.tsv`（7 行、3 个功能）；复核脚本：`tools/canonical-patches/check_canonical_patches.py`；
读取与解析：`dev.unimute.inject.patch.canonical.CanonicalPatchTable`。

## schema（14 列，TAB 分隔，`#` 开头为注释）

| 列 | 含义 | 例 |
| --- | --- | --- |
| `function_id` | 功能 id，只描述「做什么」，不含上游类名 | `block.break.hook`、`entity.capability.attach`、`living.damage.hook` |
| `mc_version` | 这一行适用的 MC 版本；**目标与别名按版本写行** | `1.20.1`、`1.21.1` |
| `target_class` | 原版目标类的 mojmap 名 | `net.minecraft.server.level.ServerPlayerGameMode` |
| `target_member` | 目标方法/字段；类级补丁写 `-` | `destroyBlock`、`<init>`、`-` |
| `target_descriptor` | 目标方法 JVM 描述符；类级写 `-` | `(Lnet/minecraft/core/BlockPos;)Z` |
| `position` | 注入位置（大写词） | `HEAD`、`CLASS_DECL`、`CTOR_TAIL`、`METHOD_DECL`、`AFTER_ARMOR_MAGIC_ABSORB` |
| `hook_signature` | 本补丁注入的调用/声明形态 | `int exp = ...ForgeHooks.onBlockBreakEvent(...); if (exp == -1) return false;` |
| `forge_alias` | Forge 的钩子别名 `类#方法(描述符)`；无则 `-` | `net.minecraftforge.common.ForgeHooks#onBlockBreakEvent(...)I` |
| `forge_mod_param` | Forge 的模组侧接法：事件类 / 接口 / 回调 + 事件总线 | `net.minecraftforge.event.level.BlockEvent$BreakEvent@MinecraftForge.EVENT_BUS(...)` |
| `forge_evidence` | Forge 来源证据 `<patches 相对路径>:<行号>` | `patches/minecraft/.../ServerPlayerGameMode.java.patch:27` |
| `neoforge_alias` | NeoForge 的钩子别名；无则 `-` | `net.neoforged.neoforge.common.CommonHooks#fireBlockBreak(...)L...BreakEvent;` |
| `neoforge_mod_param` | NeoForge 的模组侧接法 | `net.neoforged.neoforge.event.level.BlockEvent$BreakEvent@NeoForge.EVENT_BUS(...)` |
| `neoforge_evidence` | NeoForge 来源证据 `<patches 相对路径>:<行号>` | `patches/net/minecraft/.../ServerPlayerGameMode.java.patch:38` |
| `summary` | 一句话人读说明 | `方块破坏前的可取消钩子：钩子返回 -1 即取消破坏` |

规则（`CanonicalPatch` 构造器与 `CanonicalPatchTable.parse` 强制）：

1. `function_id` 形态 `a.b`（至少一段点号）；`mc_version` 形态 `1.20.1`；`position` 为大写下划线词。
2. 一个原版坐标（`mc_version + target_class + target_member + target_descriptor + position`）**只属于一个功能 id**；
   两个功能抢同一坐标时建表抛 `CANONICAL_PATCH_CONFLICT`，不覆盖、不先到者胜。
3. 两家别名允许缺一个（写 `-`），但该家的三列（alias / mod_param / evidence）必须同有同无，不许半填。
4. `CLASS_DECL` 行的 `target_member` 必须是 `-`。
5. 同一 `(function_id, 合键)` 不许出现两次。

## 三条样板

| 功能 id | 版本 | 目标原版坐标 | Forge 别名 | NeoForge 别名 |
| --- | --- | --- | --- | --- |
| `block.break.hook` | 1.20.1 | `ServerPlayerGameMode#destroyBlock(Lnet/minecraft/core/BlockPos;)Z@HEAD` | `ForgeHooks#onBlockBreakEvent` | `ForgeHooks#onBlockBreakEvent`（Forge 1.20.1 名；NeoForge 1.20.1 仍用 `net.minecraftforge` 包） |
| `block.break.hook` | 1.21.1 | 同上（描述符不变） | `-`（本机无 Forge 1.21.1 上游树） | `CommonHooks#fireBlockBreak(..., BlockState)` |
| `entity.capability.attach` | 1.20.1 | `Entity@CLASS_DECL` + `Entity#<init>(EntityType, Level)V@CTOR_TAIL` | `ICapabilityProvider#getCapability(Capability, Direction)` + `CapabilityProvider#gatherCapabilities()V` | 同 Forge（NeoForge 1.20.1 同包名） |
| `entity.capability.attach` | 1.21.1 | `Entity#getCapability(EntityCapability, Object)Object@METHOD_DECL` | `-` | `EntityCapability#getCapability(Entity, Object)` |
| `living.damage.hook` | 1.20.1 | `LivingEntity#actuallyHurt(DamageSource, float)V@HEAD` | `ForgeHooks#onLivingHurt` | `ForgeHooks#onLivingHurt` |
| `living.damage.hook` | 1.21.1 | 同上（描述符不变，位置按 1.21.1 写为 `AFTER_ARMOR_MAGIC_ABSORB`） | `-` | `CommonHooks#onLivingDamagePre` |

注意一处事实更正：1.20.1 的方块破坏钩子落在 `ServerPlayerGameMode.destroyBlock`（不是 `Block.breakBlock`——
1.20.1 里它叫 `Block#playerWillDestroy`/`Block#destroy`，且没有这个钩子调用）。行号证据见 TSV。

## 判据（可执行）

| 判据 | 执行器 | 期望 |
| --- | --- | --- |
| 一条规范补丁能解析到 Forge 的钩子 | `CanonicalPatchTableTest#canonicalBlockBreakResolvesToForgeHook` | `block.break.hook@1.20.1` → `ForgeHooks#onBlockBreakEvent`，证据 `...:27` |
| 同一条能解析到 NeoForge 的钩子 | `CanonicalPatchTableTest#sameCanonicalPatchResolvesToNeoForgeHook` | 同一合键两家都命中；`1.21.1` → `CommonHooks#fireBlockBreak` |
| 跨版本（1.20.1 → 1.21.1）目标与别名都能对上 | `CanonicalPatchTableTest#targetSurvivesAcrossVersionsAndAliasIsParameterized` | `block.break.hook` / `living.damage.hook` 目标坐标跨版本一致、别名按版本不同；`entity.capability.attach` 描述符按版本不同 |
| **同一处原版位置只应用一次；两家别名合并成一条** | `CanonicalPatchTableTest#bothLoaderAliasesCollapseToOneApplication` | `applications("1.20.1", [FORGE, NEOFORGE])` 每个合键只有一条，`block.break.hook` 只有一条且 `loaders=[FORGE, NEOFORGE]`；别名缺失的一家不贡献应用项 |
| 两个功能抢同一原版位置 | `CanonicalPatchTableTest#twoFunctionsOnSameSiteAreRejected` | 建表抛 `CANONICAL_PATCH_CONFLICT`，消息同时含两个功能 id |
| 证据可复算 | `python tools/canonical-patches/check_canonical_patches.py` | `OK rows=7 functions=3 conflicts=0 evidence=11/11` |

「冲突」的结论写死为一条：

> 规范补丁按**原版坐标合键**（`mc_version|target_class#target_member+descriptor@position`）合并；
> 两家加载器的别名只是同一个合键上的两个名字，不是两条补丁——一次加载只落一次。
> 不同功能 id 抢同一个合键属于配置错误，建表即失败。

## 复核证据

```bash
python tools/canonical-patches/check_canonical_patches.py \
    --tsv rules/canonical-patches.tsv \
    --forge-1201 ~/.capy/work/src-read/MinecraftForge-1.20.x \
    --neoforge-1201 ~/.capy/work/neoforge-src/NeoForge-1.20.1 \
    --neoforge-1211 ~/.capy/work/neoforge-src/NeoForge-1.21.1
```

脚本逐条打开 `<上游树>/<evidence 路径>`，核对该行号是补丁新增行（`+`）且含钩子方法名或签名标识符。

## 范围与未验证项

- 本次只铺 3 条样板（7 行），不是全量；`applications` 尚未接进宿主的注入流水线，只提供解析与合键判据。
- Forge 1.21.1 与其它 MC 版本没有本机上游树，对应别名列写 `-` 并注明；不是「不存在」。
- 文件证据是上游 `.patch` 的行号；未取字节偏移（`.patch` 行号已能 `sed -n` 复算，字节偏移待有打后字节时再补）。
