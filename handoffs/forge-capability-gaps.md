# Forge 垫片的四条能力缺口（记缺口台账，不记漂移缺陷）

> 来源：`handoffs/shim-semantic-drift-findings.md` 的 A 组。
> 判定：**不是语义漂移**（值不与上游矛盾），**是能力缺口**（我们没实现它背后那件事）。
> 归因：**我方债**。改这四个方法的体治不了根——根在「我们没做那件事」。

| # | 垫片成员 | 当前体 | 上游为什么不矛盾 | **根因（真正要补的能力）** |
| --- | --- | --- | --- | --- |
| 1 | `ForgeConfigSpec#isLoaded()` | `return false;` | 我们的 `ForgeConfigSpec` **没有 `childConfig` 字段**，从未「以加载态」；`false` 是事实 | **没有配置文件读取器**（上游走 nightconfig，`childConfig` 由读文件产生） |
| 2 | `DatagenModLoader#isRunningDataGen()` | `return false;` | 上游是 `getstatic runningDataGen` 一个静态标志；我们从不跑 datagen | **没有 datagen 运行器**（`begin()` 已抛并留痕） |
| 3 | `ForgeRegistry#getDefaultKey()` | `return null;` | 上游是 `getfield defaultKey`；我们**没有该字段、也没有 `setDefaultKey`** | **没有「默认键」概念**（注册表构建期不记默认键） |
| 4 | `Tags#init()` | 空体 | 上游委派 5 个 `Tags$X.init`；我们**没有那五个嵌套 `init()`** | **~~没有 tag 注册委派~~ → 已判死：没问题**（见下节实测） |


## 第 4 条已判死：`Tags#init()` 空体**不是缺口**（2026-12-17，172 沙箱探针）

游戏内实读（第三发探针）：

```
Blocks.LOGS = 40
Items.LOGS  = 40
```

**原版 tag 系统被填充了**，我们的空 `Tags.init()` 不影响原版 tag 可用。
上游那 5 个 `Tags$X.init` 做的是与内置 tag 有关的绑定，**在我们这套宿主里由别处成立**（探针第三发坐实）。

所以：**四条缺口 → 三条**（config / datagen / default-key）+ **一条未验证**。

### 仍为未验证的那一格

**「模组自己声明的自定义 tag 是否进集合」**——本次 45 件语料里没有自己声明 tag 的制品，所以没有样本。
这一格不是缺口、也不是没问题，是**未验证**；要有声明 tag 的制品进来才能判。

### 一条可复用的实验事实（以后写运行期探针必须照做）

**tag 是进世界之后才绑定的**：探针第 1–4 轮 `present=false`，第 5 轮才 `size=40`。
**只读一次会把「还没绑定」误判成「空」。** 凡是「运行期有没有 X」的探针，一律**轮询到稳定或超时**，
并把「第几轮才出现」记进证据——那一列本身就能区分「没有」与「还没到」。

### 前两发的失败也要记：那是探针错，不是产品缺陷

前两发报 `NoSuchMethodError`，根因是**探针自己把名字与描述符混在两套命名空间**：
`getTag` 是 mojmap 名、`class_6862` 是 intermediary 名，两者不同源。调用点换成 `method_40266` 后解析成功。
**产品无缺陷**；这条与 187 的「索引没丢继承」结论一致。

## 必须补的告知：启动摘要各一行（**一次启动一行，不是每次调用一行**）

三条都**静默**：模组按它们分支会走错，而日志里什么都没有。按仓库口径「默认宽松 + 响亮」，要求：

```
capability-degraded=forge-config      —— 配置读取器未承载，本次所有 Forge 配置按默认值运行
capability-degraded=datagen           —— datagen 运行器未承载，isRunningDataGen() 恒 false
capability-degraded=default-key       —— 注册表默认键未承载，getDefaultKey() 恒 null
```

- **落点**：启动摘要里「本次放弃了什么」那一节的既有格式；
- **执行方**：`dev/unimute/**` 与 `host/**` 归 145 / 174 —— **本泳道只写这张表，那一行由 174 接**；
- **为什么一次启动一行**：这三条的状态在整次启动内是常量；每次调用打一行会把日志淹掉，而玩家要的是「本次我少了什么」。

## 为什么这里不写用例

四条都构造不了：`ForgeConfigSpec` / `ForgeRegistry` 要带注册表状态的对象，另两条是静态态；
且 `libs/minecraft-1.20.1-intermediary.jar` 在 `build.gradle:81` 是 `compileOnly`，
**测试运行期加载不到 MC 类型**（实测 `NoClassDefFoundError: net/minecraft/class_1792`）。
所以**四条均无本包用例，需沙箱验证**。不硬造用例。

## 与漂移审计的关系（两张表，不是替代）

| 判据 | 结论 | 记在哪 |
| --- | --- | --- |
| **值**：我们的常量在当前状态下是不是事实 | 是 → 不是撒谎 | 漂移审计不记缺陷 |
| **能力**：模组按它分支会不会走错且静默 | 会 → 我方债 | **本表（缺口台账）** |

**「不记漂移缺陷」不等于「没问题」。** 这一步转换是本轮最大的一个错，已单独澄清。
