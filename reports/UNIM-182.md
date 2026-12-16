# UNIM-182 读数：Forge 给原版类补的成员（普查）

> 表：`handoffs/forge-vanilla-member-patches.tsv`　脚本：`tools/classgate/shims/forge/forge_patch_census.py`
> 语料：`~/.capy/work/corpus1201-dl`（**45 件 1.20.1 制品**）　宿主：`libs/minecraft-1.20.1-intermediary.jar`
> 日期：2026-12-17　head：`5689021d2`

## 一句话

`getCapability` 是唯一的生态级高频补丁成员：**45 件里有 20 次引用，落在 11 个 owner 上，但真正的补丁点只有 3 个**
（`ItemStack` / `BlockEntity` / `Entity`），其余 8 个是继承来的。`getTickTime` / `getLastUpdateTime` 在语料里 **0 引用**。

## 数字

| member | 命中 owner 数 | 引用件数合计 | 是否生态级 |
| --- | ---: | ---: | --- |
| `getCapability` | 11 | **20** | **是** |
| `getTickTime` | 1 | 0 | 否 |
| `getLastUpdateTime` | 1 | 0 | 否 |

### `getCapability` 按 owner（原样）

```
net/minecraft/world/item/ItemStack                      4
net/minecraft/world/level/block/entity/BlockEntity      3
net/minecraft/world/entity/Entity                       2
net/minecraft/world/entity/LivingEntity                 2     继承 Entity
net/minecraft/client/player/LocalPlayer                 1     继承 Player → Entity
net/minecraft/server/level/ServerPlayer                 1     同上
net/minecraft/world/entity/Mob                          1     继承 LivingEntity
net/minecraft/world/entity/TamableAnimal                1     继承
net/minecraft/world/entity/player/Player                1     继承
net/minecraft/world/entity/vehicle/AbstractMinecart     1     继承
net/minecraft/world/level/block/entity/HopperBlockEntity 1    继承 BlockEntity
```

### 按方法名聚合（同一口径的另一种切法）

| 方法名 | 引用件数合计 | 独立补丁点 |
| --- | ---: | ---: |
| `getCapability` | 20 | **3** |
| `getTickTime` | 0 | 1 |
| `getLastUpdateTime` | 0 | 1 |

**实现量按「根」算，不是按「owner 命中数」算**：做成 3 处，另外 8 个 owner 靠继承自动成立。


## 按签名细分（2026-12-17 补，Captain 要求）

`getCapability` 有**两个不同签名**，模组调哪一个就得有哪一个，只补一个会在运行期 `NoSuchMethodError`：

```
(A) (Capability;)                        LazyOptional
(B) (Capability; Direction;)             LazyOptional
```

按 (owner, 签名) 拆开后的真实引用面 —— **补丁点按根算是 5 个 (类 × 签名)**：

| 根类 | 签名 | 引用件数 |
| --- | --- | ---: |
| `ItemStack` | (A) | 4 |
| `BlockEntity` | (B) | 3 |
| `BlockEntity` | (A) | 2 |
| `Entity` | (A) | 2 |
| `Entity` | (B) | 1 |

其余 8 个 owner 全是这两个签名的**继承**投影，不构成独立补丁点：

```
LivingEntity   (A) 2      LocalPlayer (A) 1      ServerPlayer (A) 1
Mob            (A) 1      TamableAnimal (B) 1    Player (A) 1
Player         (B) 1      AbstractMinecart (A) 1 HopperBlockEntity (A) 1
```

**这条细分的用处**：`BlockEntity` 与 `Entity` 各要**两个重载**，只补 (A) 会让调用 (B) 的 4 件制品在运行期炸；
`ItemStack` 只要 (A)。如果按「11 个 owner」或「只有 1 个签名」去做，都会少补一处。

> `Entity` 的 (B) 签名没有直接命中，是从 `Player`/`TamableAnimal` 引用 (B) 反推出来的——
> 它们继承自 `Entity`，如果 `Entity` 上没有这个重载，那 2 处引用就无处可落。这条记「反推」，不记「实测」。


## `referenced_by` 列（2026-12-17 补，Captain 要求）

普查原本只有两个来源：**Forge 接口声明** + **语料调用面**。两者都会漏掉**只被我们自己的垫片调用**的那一族。
补第三列 `referenced_by = corpus | our-shims | both`：

| 成员 | owner（forge） | referenced_by | 说明 |
| --- | --- | --- | --- |
| `getCapability`（5 个签名） | `ItemStack` / `BlockEntity` / `Entity` | `corpus` | 20 次语料引用 |
| `getTickTime` | `MinecraftServer` | `corpus` | 语料 0 引用（只被我们的 `TPSCommand` 用，见下） |
| `getLastUpdateTime` | `HopperBlockEntity` | `corpus` | 语料 0 引用 |
| **`getQueriedLootTableId`** | **`LootContext`** | **`our-shims`** | **语料 0 引用，但我们自己的垫片在调** |

### 新增的那一行：`getQueriedLootTableId`

证据：

```
$ javap -p -cp libs/minecraft-1.20.1-intermediary.jar net.minecraft.class_47 | grep -c getQueriedLootTableId
0                                              ← 宿主（vanilla-intermediary）面上没有
$ grep -rln "getQueriedLootTableId" src/main/java/net/minecraftforge/
src/main/java/net/minecraftforge/common/loot/LootContextPatchFace.java
src/main/java/net/minecraftforge/common/loot/LootTableIdCondition.java   ← 我们自己的垫片在调
$ 上游 universal jar 里含该名字的类
['net/minecraftforge/common/loot/LootTableIdCondition.class']            ← 无 IForge* 接口声明
```

- `origin` = `patch(反推)`：没有 `IForge*` 接口声明，是 Forge 给 `LootContext` 打的补丁方法；
- **本机 `classInitProbe` 里 `net.minecraftforge.common.loot.LootTableIdCondition` 报 `NoSuchMethodError: class_47.getQueriedLootTableId()`** —— 这就是它在运行期真炸过的证据；
- `artifacts.referencing = 0`（45 件语料里没人调），所以**只扫语料的普查会让它整条消失**。

### 方法论的修正

「普查有两个来源」是错的，应该是**三个**：Forge 接口声明 / 语料调用面 / **我们自己的垫片**。
前两个都可能漏掉「只有我们自己碰」的那一族，而那一族恰好会在 `classInitProbe` 或启动期直接炸在垫片自己身上。

## 证据与边界

- **两个来源都扫了**：`IForgeItem` / `IForgeBlockEntity` / `IForgeEntity` 的接口声明（来源 A）+ 45 件制品的常量池 `Methodref`/`InterfaceMethodref`（来源 B）。只扫 A 会漏掉没有接口的补丁，只扫 B 会漏掉「声明了但语料没用到」的。
- **AT 清单（`accesstransformer.cfg` / 补丁包）本环境取不到**，所以 `getTickTime` / `getLastUpdateTime` 的 `origin` 写 `patch(反推)`、`forge.declared_at` 写 `unverified`。**这不是「Forge 没有」，是「我们没取到」。**
- `descriptor` 列留空：只统计了 owner+name，没区分 `getCapability(Capability, Direction)` 与 `getCapability(Capability)` 两个重载。
- **语料只有 45 件 1.20.1 制品**，这些数只说明「我们手上这批里有多少」，不代表全部 Forge 生态。

## 复算

```bash
python tools/classgate/shims/forge/forge_patch_census.py --corpus ~/.capy/work/corpus1201-dl
```

耗时 38.6 秒。**前三版都跑不完，根因是把「逐类起 `javap` 进程」当成扫 jar 的办法**（v1 逐类 1805s 超时、v2 宿主全类同样超时）；v3 换成纯 Python 常量池扫描 + 宿主面懒加载落盘后才成形。

## 对下一步的建议

1. **`getCapability` 单独做能力项**（3 个根，收益最大）。
2. **`getTickTime` / `getLastUpdateTime` 不单独立项**，跟「原版类补丁」的通用机制一起做——它们语料 0 引用，只卡住命令族两个类。

## 对上游表面的影响

`getCapability` 缺失的后果是 `NoSuchMethodError`，而报错会指向模组。这是 Forge 生态最常见的注册入口之一，属于「玩家以为是模组坏了、其实是我们没做」那一类——按仓库口径是**我方债**，不是模组缺陷。
