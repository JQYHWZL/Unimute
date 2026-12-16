# 报告口径澄清（2026-12-17，最优先读这一段）

**「真撒谎 0 条」这句话作废，不许进任何报表。** 它是我换统计口径造成的，而**代码一行没改**。

同一份数据我给过两个数（4 与 0），必须有一个作废，作废的是 **0**。正确的说法只有一句：

> **A 组 4 条仍在，未修；它们是「能力缺口」的表现（没有配置读取器 / 没有 datagen / 没有默认键 / 没有 tag 注册委派），
> 不是「撒谎」。`496a29626` 只改了分类与一条 `toString` 的值，没改这四条的体。**

四处的当前原文（`496a29626` 之后未变）：

```java
// 1. ForgeConfigSpec#isLoaded()
public boolean isLoaded() { return false; }

// 2. Tags#init()
public static void init() { }

// 3. DatagenModLoader#isRunningDataGen()
public static boolean isRunningDataGen() { return false; }

// 4. ForgeRegistry#getDefaultKey()
public class_2960 getDefaultKey() { return null; }
```

**「撒谎」与「能力缺口」的区别，决定了它们进哪张表**：

| 判据 | 结论 | 进哪张表 |
| --- | --- | --- |
| **值**（我们的常量在我们当前状态下是不是事实） | 四条都不与上游矛盾 → 不是撒谎 | 漂移审计（本表）：**不记缺陷** |
| **能力**（模组按它分支会不会走错） | 会走错，且静默 | **缺口台账**：记我方债 |

两个结论**不是替代关系**。我先前把「不是撒谎」写成「整体没有撒谎类问题」，把「不记漂移缺陷」读成了「没问题」——
**那是把口径切换说成了修复完成**。这次更正就是为了不让它继续被这么读。

---
# 垫片语义漂移：9 条 `definitely-fake` 的逐条判定

> 表：`handoffs/shim-semantic-drift.tsv`（450 行）　脚本：`tools/classgate/shims/forge/semantic_drift.py`
> 全量读数：`definitely-fake 9` / `needs-review 118` / `member-set-differs 323` / `ok 1151` / `skip-no-code 110`
> 日期：2026-12-17

## 判据边界（先读）

- 助记符多重集**看不见常量值**：`return null` 与 `return ""` 同形。所以这一档只判到
  「**我们的体是常量级返回，上游有真实逻辑**」，**值是否相同要人看**。下面每条都补了「值」这一层。
- 只比两边都有 `Code` 块的方法。

## 分类：**「体短」不等于「撒谎」**

9 条里只有 **4 条是值真的可能不同**（模组按它分支会走错且无报错）；其余 5 条是
「体比上游短但值与上游一致」或「javadoc 已声明为刻意」。**把后者报成缺陷会让修的人去加一堆假复杂度**。

### A. 真撒谎（模组按它分支会走错，且没有任何报错）—— 4 条

| 类#成员 | 我们的体 | 上游的体 | 模组按它分支会怎样 |
| --- | --- | --- | --- |
| `ForgeConfigSpec#isLoaded()` | `return false;` | `childConfig != null` | 模组普遍写 `if (spec.isLoaded()) { 读配置 } else { 用默认值 }` → **永远走默认值分支**，玩家改的配置全部不生效，而日志里一个字都没有 |
| `Tags#init()` | 空体 | 6 条，3 个 `invokestatic`（填充内置 tag） | 调 `Tags.init()` 的模组以为内置 tag 已就绪 → 后续按 tag 查物品拿空集合，表现为「配方/掉落莫名缺失」 |
| `DatagenModLoader#isRunningDataGen()` | `return false;` | 读字段 | 模组用它隔离「数据生成期」逻辑 → 在 datagen 里跑运行期代码，或反过来永远不跑 |
| `ForgeRegistry#getDefaultKey()` | `return null;` | 读字段 | 模组拿它当「没指定 key 时的兜底」→ **NPE 或静默跳过整条注册** |

**为什么比「宿主缺成员」更隐蔽**：缺成员是 `NoSuchMethodError`，当场炸、指得出位置；
假值是**正常返回**，模组照它分支，错在几步之后，报错指向模组自己的业务逻辑。

### B. 体短，但值与上游一致（**不是缺陷**，报成缺陷会让修的人加假复杂度）—— 4 条

| 类#成员 | 我们的体 | 上游的体 | 判定 |
| --- | --- | --- | --- |
| `ForgeVersion#getGroup()` | `return "net.minecraftforge";` | `return forgeGroup;`（静态字段，clinit 里算） | 值应当一致；**上游字段的运行时值无法从字节码证明** → 记 `value-unverified`，不记缺陷 |
| `NetworkConstants#init()` | `return "FML3";` | 47 条 | javadoc 写明「逐条取自 `javap -p -constants`」；`NETVERSION="FML3"` → 值一致 |
| `ForgeConfigSpec#isCorrecting()` | `return false;` | 读 `isCorrecting` 字段 | javadoc 已声明「我们没有修正流程，所以恒 false——与上游『没有配置文件读进来』时一致」→ **刻意**，不是撒谎 |
| `QuadLighter#reset()` | 空体 | 4 条（`aconst_null` 赋值） | javadoc 已声明「构造器与 `reset()` 是真实的，`setup/process` 抛」→ 需核 `reset()` 是否真该有可见效果 |

### C. 值真的不同（低影响，但仍是漂移）—— 1 条

| 类#成员 | 我们的体 | 上游的体 | 影响 |
| --- | --- | --- | --- |
| `NewRegistryEvent#toString()` | `"NewRegistryEvent"` | **`"RegistryEvent.NewRegistry"`** | 只影响日志/字符串比较；**但这是可核对的差异**：上游常量池里就是 `RegistryEvent.NewRegistry` |


## 复核更正（2026-12-17 晚）：A 组 4 条**全部降级**，`definitely-fake` 真撒谎 = **0 条**

我把 A 组四条逐个拿"这个常量在我们当前状态下是不是事实"重判了一遍，**四条都不是撒谎**：

| 类#成员 | 我原先的判定 | 复核后的判定 | 依据（原文） |
| --- | --- | --- | --- |
| `ForgeConfigSpec#isLoaded()` | 恒 `false` = 撒谎 | **不是撒谎，是能力缺口** | 我们的 `ForgeConfigSpec` **根本没有 `childConfig` 字段**（`grep -n childConfig` 只命中 javadoc 两处）。没有字段 = 没有"以加载态"，`false` 是事实；且类 javadoc 已写明「没有配置文件读取器，当前值恒等于默认值」。**不能因「玩家配置不生效」判成撒谎**——那是我们没实现读配置，属缺口 |
| `DatagenModLoader#isRunningDataGen()` | 恒 `false` = 撒谎 | **不是撒谎** | 上游体是 `getstatic runningDataGen; ireturn`——**一个静态标志**。我们从不跑 datagen，标志恒 false，返回值是事实 |
| `ForgeRegistry#getDefaultKey()` | `null` = 撒谎 | **不是撒谎** | 上游体是 `getfield defaultKey; areturn`。我们 `ForgeRegistry` 里**没有 `defaultKey` 字段、也没有 `setDefaultKey`**（grep 空），从未设置过默认键，`null` 是事实 |
| `Tags#init()` | 空体 = 撒谎 | **不是撒谎，但记一条边界** | 上游体是 5 个 `invokestatic Tags$X.init`。我们**没有那五个嵌套 `init()`**（`grep "static void init()"` 只命中外层一个），所以空体是「没有可委派对象」的事实。**真正未验证的是「我们的 tag 有没有真的注册进原版 tag 系统」**，那不是 `init()` 语义漂移能回答的 |

### 结论修正

`definitely-fake` 这一档**真撒谎 = 0 条**。9 条全部是「**我们的体比上游短，但在我们当前状态下返回的是事实**」，
其中 3 条背后是**能力缺口**（无配置读取、无 datagen、无默认键/tag 注册），1 条是**值真不同**（`NewRegistryEvent#toString`）。

### 判据的错在哪（第四次要紧的自我更正）

`definitely-fake` 的判据是**形状**（我们 <3 条指令、上游有真实调用），而「撒谎」的判据必须是**值**：
`return false` 与 `return childConfig != null` 在**当前状态下**可能给出同一个值。

**正确判据要去比常量值**：从两边常量池取该方法的返回值（`ACONST_NULL` / `ICONST_x` / `LDC`），
若我们的值 == 上游在该状态下的值 → 不是漂移；否则才是。**形状判据只能用来排序，不能用来定级。**

这条修正后，`NewRegistryEvent#toString()` 是唯一确认的**值级漂移**（我们 `"NewRegistryEvent"`、上游常量池 `"RegistryEvent.NewRegistry"`），
而它是靠**读常量池**判出来的，不是靠形状。

## 建议的处置顺序

1. **A 组 4 条**先修——它们是「对模组撒谎」，且 `ForgeConfigSpec#isLoaded()` 会让**所有用 Forge 配置的模组**配置不生效，影响面最大；
2. **C 组 1 条**顺手改成一个字面量（与上游逐字一致）；
3. **B 组 4 条不动**，但每条补一句 javadoc 说明「值与上游一致/刻意」，免得下一轮审计再把它们重新报上来。

## 未做的

- `needs-review` 118 条**没有逐条判**：多数是「我们照 intermediary 写、上游照 mojmap 写」的指令差异，
  需要按 owner+描述符对齐命名空间后才能判，现在报数等于制造噪音。
- `member-set-differs` 323 条同理，且它主要反映「我们给上游接口补的 default」，归 `ShimSurfaceCompletenessTest` 的 `EXTRA` 栏。
