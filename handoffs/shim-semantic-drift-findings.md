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

## 建议的处置顺序

1. **A 组 4 条**先修——它们是「对模组撒谎」，且 `ForgeConfigSpec#isLoaded()` 会让**所有用 Forge 配置的模组**配置不生效，影响面最大；
2. **C 组 1 条**顺手改成一个字面量（与上游逐字一致）；
3. **B 组 4 条不动**，但每条补一句 javadoc 说明「值与上游一致/刻意」，免得下一轮审计再把它们重新报上来。

## 未做的

- `needs-review` 118 条**没有逐条判**：多数是「我们照 intermediary 写、上游照 mojmap 写」的指令差异，
  需要按 owner+描述符对齐命名空间后才能判，现在报数等于制造噪音。
- `member-set-differs` 323 条同理，且它主要反映「我们给上游接口补的 default」，归 `ShimSurfaceCompletenessTest` 的 `EXTRA` 栏。
