# 名称口径规则（P-08）与按用途查名字（P-11）

本页说明两件互相咬合的事：

- **P-08 规则**：本仓源码里的 Minecraft 类型名只能用**对应版本编译视图**的命名口径（intermediary），
  不许裸写 mojmap 短名/全名。
- **P-11 工具**：`libs/name-purpose/**` 是按用途查名字的小库（版本 × 用途 × 规范名 → 三种命名层/外层链/
  存在性），配套查询库、生成器、可读对照表与 CI 校验。

## 1　三种命名层与「视图存在性」

| 字段 | 含义 | 例（1.21.1） |
| --- | --- | --- |
| `mojmap` | 上游官方（Mojang）映射名；模组作者与世界打交道的名字 | `net/minecraft/client/gui/LayeredDraw$Layer` |
| `intermediary` | 本仓编译视图与运行期的名字 | `net/minecraft/class_9080$class_9081` |
| `official` | 原版混淆 jar 里的内部名 | `fib$a` |
| `outerChain` | 内嵌类的外层链（intermediary 形式） | `net/minecraft/class_9080` |
| `shimPrefixes` | 该用途适用的垫片前缀 | `net/neoforged/`, `net/minecraftforge/` |
| `existsInViewJar` | **对应版本视图 jar 里有没有这个条目** | 见下 |

`existsInViewJar` 必须和「名字写错」分开看：

- `false` + 该版本 `mojmap`/`intermediary` 为 `—` → **这个类在这个 MC 版本里根本不存在**（换实现/加版本分支/补垫片）。
- `true` 但仍编译报「缺类」→ 名字写法/import 错了，改名字或 import 就行。

生成物里逐版本写明存在性来源：1.20.1 直接读 `libs/minecraft-1.20.1-intermediary.jar` 的 zip 条目；
1.21.1 没有入库视图 jar，故用仓内由同一 jar 生成的 symtab（`C` 行），并在
`libs/name-purpose/manifest.json` 的 `versions.<v>.existence.kind` 里标成 `symtab`。两种来源不混写。

> 约束：本库**不读不写 Mojang 原始映射表**。输入是仓内已有的派生 tiny 表（`libs/maps/official-mojmap-intermediary-*.tiny`
> 与 `libs/version-tables/1.21.1/maps/official-mojmap-intermediary-*.tiny`），入库的是按用途筛过的派生元数据
> （`purpose` 表 326 行 × 2 版）与校验摘要，不是原始映射表。

## 2　P-08 规则（写进 `AGENTS.md` 第 11 条）

参与编译的源码——`src/main/java/**`，含 `net/neoforged/**` 与全部垫片源码——**禁止**：

- 裸写 mojmap 短名：`LayeredDraw`、`PlayerSkin.Model`、`DeltaTracker`、`GuiLayerManager` 这类；
- 裸写 mojmap 全名：`net.minecraft.client.gui.LayeredDraw` 这类；
- 在 `net.neoforged` / `net.minecraftforge` 命名空间里 import mojmap 类。

**正确写法**：写对应版本编译视图的 intermediary 全名（嵌套类用 `Outer.Inner`，Java 源码里不能用 `$`），
或显式 import 该 intermediary 类后再用其简单名：

```java
import net.minecraft.class_332;                       // GuiGraphics（1.20.1 视图）
import net.minecraft.class_2556.class_7602;           // 嵌套类也可以这样 import
public void f(class_332 g) { ... }
```

为什么是硬规则：本仓的编译视图是 intermediary（类名 `class_NNNN`），mojmap 名在**任何**视图下都编不过；
编译期它看起来像「缺类」，实际是「映射口径错了」——修法完全不同（前者要补类/换视图，后者改名字）。
当前这棵树上 `net/neoforged/**` 还剩 111 处 / 20 个文件（见第 5 节清单），暂时只列不修。

## 3　查询：按用途查名字

```bash
# 按 (版本, 用途, 规范名) 查三种命名层与存在性
python tools/name-purpose/name_lookup.py --version 1.21.1 --purpose gui-layer --canonical LayeredDraw.Layer

# 直接取某一层的名字（--flavor mojmap|intermediary|official|canonical）
python tools/name-purpose/name_lookup.py --version 1.21.1 --purpose player-skin --canonical PlayerSkin --flavor intermediary

# 该版本不存在的类也会有一行：mapped=no、existsInViewJar=false
python tools/name-purpose/name_lookup.py --version 1.20.1 --purpose gui-layer --canonical LayeredDraw.Layer

# 列用途 / 列规范名
python tools/name-purpose/name_lookup.py --version 1.21.1 --list-purposes
python tools/name-purpose/name_lookup.py --version 1.21.1 --purpose gui-layer --list-canonical
```

Python 侧：

```python
from name_lookup import lookup

row = lookup("1.21.1", "gui-layer", "LayeredDraw.Layer")
row["intermediary"]          # net/minecraft/class_9080$class_9081
row["outerChain"]            # net/minecraft/class_9080
row["existsInViewJar"]       # True
row = lookup("1.20.1", "gui-layer", "LayeredDraw.Layer", preferred_flavor="intermediary")  # ValueError：该版本没有
```

用途类别由 `libs/name-purpose/taxonomy.json` 定义（`gui-layer` / `player-skin` / `render-stage` /
`item-creative-tab` / `entity-render` / `registry`），信号是对 mojmap FQN 的正则；改用途 = 改这张表后重跑生成器：

```bash
python tools/name-purpose/gen_name_purpose.py            # 重写 libs/name-purpose/** 与 docs/name-purpose-crosswalk.md
python tools/name-purpose/gen_name_purpose.py --check    # 只核对生成物是否最新（CI 用）
```

可读对照表：`docs/name-purpose-crosswalk.md`（生成物，别手改）。

## 4　校验：源码名字是否对得上视图（可在 CI 跑）

```bash
python tools/check/name_flavor_check.py --root . --out build/name-flavor.tsv
python tools/check/name_flavor_check.py --self-test
# 1.21.1 线单独编译时按路径指定目标版本：
python tools/check/name_flavor_check.py --root . --version-map 'src/main/java/net/neoforged/=1.21.1' --version-map '*=1.20.1'
```

四类命中（不合并计数）：

| kind | 含义 | 默认是否拦 |
| --- | --- | --- |
| `intermediary-absent` | 源码引用的 `class_NNNN` 在目标版本视图里没有 | 拦 |
| `intermediary-version-mismatch` | 目标版本没有、另一版本有（版本口径串了） | 拦 |
| `mojmap-fqn` | 源码写了 mojmap 全名 | 拦 |
| `bare-mojmap` | 源码裸写 mojmap 简单名（P-08 存量） | 只报；`--fail-on all` 才拦 |

解析口径：`class_A.class_B` / `class_A$class_B` 解析为二进制名 `net/minecraft/class_A$class_B`；
`import net.minecraft.class_A.class_B;` 后裸用的 `class_B` 也按 import 解析；注释与字符串不参与扫描；
同包顶层类型、本文件声明、显式/通配 import、`implements/extends` 带进来的内嵌类型都算已解析。

CI 上是一个轻量作业 `name-flavor`（纯 Python，不起 JVM）：先跑 `gen_name_purpose.py --check`，再跑
`name_flavor_check.py --self-test`，最后跑校验（默认拦前三类）。它挂在 push / PR / dispatch 上；
一旦 `bare-mojmap` 清零，把 `bare-mojmap` 加进 `--fail-on` 即可当严格闸。

## 5　当前存量（2026-12-26 扫描）

命令：`python tools/check/name_flavor_check.py --root . --out build/name-flavor.tsv`
读数：`files=3189 refs=13500 findings=111 intermediary-absent=0 intermediary-version-mismatch=0 mojmap-fqn=0 bare-mojmap=111`。

逐树：

| 源码树 | bare-mojmap 条数 | 文件数 |
| --- | ---: | ---: |
| `src/main/java/net/neoforged/**` | **111** | **20** |
| `src/main/java/net/minecraftforge/**` | 0 | 0 |
| `src/main/java/net/fabricmc/**` | 0 | 0 |
| `src/main/java/org/spongepowered/**` | 0 | 0 |
| `src/main/java/org/apache/**` | 0 | 0 |
| `src/main/java/cpw/**` | 0 | 0 |
| `src/main/java/net/minecraft/**` | 0 | 0 |
| `src/main/java/dev/unimute/**`（产品代码，非垫片） | 0 | 0 |

按名字聚合（18 个名字）：

| mojmap 裸名 | 条数 |
| --- | ---: |
| `DeltaTracker` | 23 |
| `ItemAttributeModifiers` | 22 |
| `LayeredDraw` | 12 |
| `EquipmentSlotGroup` | 9 |
| `ClientInformation` | 6 |
| `SpawnPlacementType` | 5 |
| `ItemInteractionResult` | 5 |
| `AdvancementHolder` | 5 |
| `PlayerSkin` | 4 |
| `ByteBufferBuilder` | 4 |
| `RecipeHolder` | 3 |
| `ItemEnchantments` | 3 |
| `DataComponentPatch` | 3 |
| `ChunkType` | 3 |
| `PackSelectionConfig` | 1 |
| `PackLocationInfo` | 1 |
| `KnownPack` | 1 |
| `DataComponents` | 1 |

按文件聚合（20 个文件）：

| 文件 | 条数 |
| --- | ---: |
| `src/main/java/net/neoforged/neoforge/event/ItemAttributeModifierEvent.java` | 25 |
| `src/main/java/net/neoforged/neoforge/client/event/RenderGuiLayerEvent.java` | 10 |
| `src/main/java/net/neoforged/neoforge/client/event/RegisterGuiLayersEvent.java` | 7 |
| `src/main/java/net/neoforged/neoforge/event/entity/player/ClientInformationUpdatedEvent.java` | 6 |
| `src/main/java/net/neoforged/neoforge/event/entity/player/UseItemOnBlockEvent.java` | 5 |
| `src/main/java/net/neoforged/neoforge/event/entity/player/AdvancementEvent.java` | 5 |
| `src/main/java/net/neoforged/neoforge/event/entity/RegisterSpawnPlacementsEvent.java` | 5 |
| `src/main/java/net/neoforged/neoforge/client/event/RenderHighlightEvent.java` | 5 |
| `src/main/java/net/neoforged/neoforge/client/event/RenderGuiEvent.java` | 5 |
| `src/main/java/net/neoforged/neoforge/client/event/RenderFrameEvent.java` | 5 |
| `src/main/java/net/neoforged/neoforge/client/event/GatherSkippedAttributeTooltipsEvent.java` | 5 |
| `src/main/java/net/neoforged/neoforge/client/event/RegisterRenderBuffersEvent.java` | 4 |
| `src/main/java/net/neoforged/neoforge/client/event/EntityRenderersEvent.java` | 4 |
| `src/main/java/net/neoforged/neoforge/event/level/ChunkDataEvent.java` | 3 |
| `src/main/java/net/neoforged/neoforge/event/enchanting/GetEnchantmentLevelEvent.java` | 3 |
| `src/main/java/net/neoforged/neoforge/event/ModifyDefaultComponentsEvent.java` | 3 |
| `src/main/java/net/neoforged/neoforge/event/AddPackFindersEvent.java` | 3 |
| `src/main/java/net/neoforged/neoforge/client/event/RenderLevelStageEvent.java` | 3 |
| `src/main/java/net/neoforged/neoforge/client/event/RegisterRecipeBookCategoriesEvent.java` | 3 |
| `src/main/java/net/neoforged/neoforge/client/event/AddAttributeTooltipsEvent.java` | 2 |

这轮**只列清单，不改业务方法**。逐行明细用上面那条扫描命令自己生成（TSV 列：`kind file line symbol targetVersion detail suggestion source`）。
