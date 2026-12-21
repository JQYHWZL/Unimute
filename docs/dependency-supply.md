# 缺依赖补齐 与 功能按需下载：设计与分阶段实现

本文解决两件相邻的事，它们共用一套「内容寻址 + 离线优先」的骨架：

1. **缺依赖怎么处理**：默认只报告，报告必须精确到能照着装；补齐是一个由用户显式触发、可用离线方式完成的可选动作。
2. **功能按需下载**：把「可选能力」从发行件里挪出去，按清单取用；**判定面（转换、预检、注入、归因）一律不依赖下载**。

两条红线先行，后文所有设计都是它们的推论：

- **启动主路径里不许出现任何网络访问。** 不是「默认不联网」，是「没有那条代码路径」。
- **下载来的东西不许改变判定口径。** 它能决定「我们怎么跑」，不能决定「我们怎么判」。

本文的落地边界写在第 9 节：本轮只有第一部分的最小实现（报告精确化）是真代码，其余是设计。

---

## 1. 现状与缺口

| 事实 | 位置 | 后果 |
| --- | --- | --- |
| 缺必需依赖记 `DEPENDENCY_MISSING`，归因 `ENVIRONMENT`（四档归因的第四档，2026-12-20 裁定） | `depend/DependencyGraph.java#missing`、`failure/Attribution.java#EnvironmentFact` | 归因对了：玩家不会被指去找模组作者 |
| 判决行只写到「要什么范围、装进同一个集合」 | `RefusalLine` 的 ENVIRONMENT 指路只校验「装/升级/对齐/调大」四种动词之一 | **能说清缺什么，说不出怎么装**：没有建议版本、没有来源、没有哈希、没有目标目录 |
| 制品里没有任何「从哪下载」的信息，且我们不在启动期联网 | 全仓零 `java.net.http` / `HttpURLConnection` / `Socket` | 来源只能来自**离线清单**，不能来自查询 |
| 可选能力（渲染钩子、事件桥、实验性适配）与判定面在同一次发行里 | `host/**`、`adapt/**` | 发行体随能力线性膨胀；试验性能力只能等整包发版 |

所以第一部分的真问题是**报告的信息量**，不是归因；第二部分的真问题是**把「可选能力」与「判定面」在结构上切开**。

---

## 2. 不变量（四条，改动必须先改这一节）

| # | 不变量 | 机械判据 |
| --- | --- | --- |
| I1 | `src/main/java` 里不存在任何网络访问代码 | 源码扫描：`java.net.http`、`HttpURLConnection`、`new Socket` 零命中（今天零命中）；`openConnection()` 只允许在 `"jar".equals(url.getProtocol())` 分支里出现（读制品自身条目的 `JarURLConnection`，全仓今天恰好一处，`preflight/host/HostIndexJarBuilder.java:2669`，不发网络请求）；将来网络代码只允许出现在 `supply/fetch/**`，且该包只由命令行入口调用 |
| I2 | 补齐/下载只在用户显式动作后才发生 | 唯一入口是命令行子命令（`supply fetch` / `supply install` / `feature add`）；加载路径不引用 `supply/fetch/**` |
| I3 | 判定面（`convert/**`、`preflight/**`、`inject/**`、`decision/**`、`check/**`、`failure/**`、`depend/**`、`ir/**`、`contract/**`）不引用任何「可选能力」与「下载」类型 | 依赖方向单向：判定面 → 不依赖 `host/feature/**`；反向引用一律是缺陷 |
| I4 | 报告与失败码都必须能在断网机器上产出 | 报告路径只读本地判决、本地制品、本地清单文件 |

---

## 3. 第一部分 · 缺依赖

### 3.1 默认只报告，不下载

默认行为写死在**代码结构**里而不是一个开关的默认值：报告路径（`depend/MissingDependencyPlan`）只读三样东西——判决记录、本次转换结果、一份本地 JSON 清单。它没有能力发起请求，所以「默认不下载」不依赖任何人记得把开关关掉。

### 3.2 报告：六栏，少一栏就算记录错误

一条缺失给出六栏（这不是「最好都有」，是构造即校验——`Need` 的紧凑构造器缺任一栏直接抛）：

| 栏 | 含义 | 取不到时怎么写 |
| --- | --- | --- |
| `missingModId` | 缺的是哪个 id | 不可能为空（判决记录里必有） |
| `谁在依赖它` | 制品文件名 + 声明方 id/版本 + 依赖性质 + 声明范围 + 声明位置（`fabric.mod.json#/depends/x`） | 制品名写 `（未取到制品名）`，位置用归因里的安装侧事实 |
| `建议版本` | 具体版本号，或「满足 ⟪范围⟫ 的任一版本」 | **不许编具体版本号** |
| `来源` | `modrinth|curseforge` + project id + version id（清单条目还给文件名字节数与落地页） | 写「未收录」并写出这一栏本应是什么 |
| `校验和` | 文件字节的 `sha256` | 写「未收录（没有哈希就无法安全下载）」 |
| `目标目录` | `<gameDir>/mods`，取不到时写相对形态 `mods/` | 不许留空，不许替玩家猜绝对路径 |

真实渲染（由本轮实现产生，输入是一件声明了 `cloth-config ">=11.0.0"` 与 `create "[0.5.1,)"` 的制品，清单只收录了 `create 0.5.1`）：

```text
need=cloth-config
  谁在依赖它: createaddition-1.20.1-1.2.4.jar（createaddition 1.20.1-1.2.4）声明 REQUIRED，范围 ">=11.0.0"，位置 fabric.mod.json#/depends/cloth-config
  建议版本: 满足 ">=11.0.0" 的任一版本 —— 本地供应清单未收录 cloth-config，我们不代填版本号
  来源: 未收录 cloth-config：这一栏本应写 modrinth|curseforge 的 project id 与 version id、文件字节数与 sha256；没有条目时写「未收录」而不是编一个项目号
  校验和: 未收录（没有哈希就无法安全下载，本件只能手工取并在页面核对）
  目标目录: mods/
  照装: 取 cloth-config 满足 ">=11.0.0" 的任一版本（来源清单未收录，需手工取，取到后在页面核对哈希），放进 mods/；cloth-config 与本件模组必须同时出现在同一个加载集合里
  指路: 装 cloth-config 满足 ">=11.0.0" 的任一版本，放进 mods/（来源清单未收录，需手工取）；模组本身没有写错——声明必需依赖是正常写法，装齐后重新启动即可
----
need=create
  谁在依赖它: createaddition-1.20.1-1.2.4.jar（createaddition 1.20.1-1.2.4）声明 REQUIRED，范围 "[0.5.1,)"，位置 fabric.mod.json#/depends/create
  建议版本: 0.5.1 —— 供应清单命中的那一版，在全部 1 条声明范围里都确定成立
  来源: 来源清单条目：modrinth project=LNytGWDc version=fN3rQ1xA
  校验和: sha256=7777777777777777777777777777777777777777777777777777777777777777（create-1.20.1-0.5.1.jar，15234567 字节；下载后核对，不符即删）
  目标目录: mods/
  照装: 取 create 0.5.1（modrinth project=LNytGWDc version=fN3rQ1xA 文件 create-1.20.1-0.5.1.jar 15234567 字节），核 sha256=7777…7777，放进 mods/；create 与本件模组必须同时出现在同一个加载集合里
  指路: 装 create 0.5.1，放进 mods/（modrinth project=LNytGWDc version=fN3rQ1xA，sha256=7777…7777）；模组本身没有写错——声明必需依赖是正常写法，装齐后重新启动即可
```

三条取舍：

- **建议版本只在「全部声明范围里都确定成立」时才写具体号。** 判不了（`VersionRange.Match.UNCERTAIN`，例如 `0.5.1.f` 之于 `[0.5.1,)`）不算成立——把「我们判不了」当「可以装」，玩家装上去之后撞的错更难查。范围求值仍只有一份实现（`VersionRange`），本类不写第二份。
- **同一件缺失被多件制品声明时合并成一条**，`谁在依赖它` 列全。分开列会给出两条互相矛盾的安装指令（各按自己的范围给版本），而玩家只能装一份。
- **`来源` 与 `校验和` 是「未收录」而不是空**：空栏会被读成「不需要」，而真实含义是「我们手上没有这一格」。

### 3.3 离线供应清单（`supply/dependency-index.json`）

清单**入库**，格式固定，`DependencySupplyIndex.parse` 逐条校验：

```json
{
  "indexVersion": 1,
  "entries": [
    {
      "modId": "create",
      "source": "modrinth",
      "projectId": "LNytGWDc",
      "versionId": "fN3rQ1xA",
      "version": "0.5.1",
      "sha256": "7777…7777",
      "sizeBytes": 15234567,
      "fileName": "create-1.20.1-0.5.1.jar",
      "page": "https://modrinth.com/mod/create-fabric/version/fN3rQ1xA"
    }
  ]
}
```

校验规则（任一条不满足 → 拒绝整份清单，带具体条目下标，不静默跳过）：

| 字段 | 规则 | 为什么 |
| --- | --- | --- |
| `indexVersion` | 必须等于 `1` | 按未知版本读会把新字段当成不存在 |
| `source` | 只认 `modrinth` / `curseforge` | 猜站点会把玩家引到错的来源 |
| `sha256` | 64 位小写十六进制，**必填** | 没有哈希的条目能报告、不能下载；两种条目混在同一张表里，读的人分不出来。所以在读取时就拒，而不是等到下载时才发现不知道该比什么 |
| `sizeBytes` | 正整数 | 下载前要能说「多大」 |
| `page` | 可选；写了必须是 `https://` | **我们不推导 URL 形状**：推导错的地址让玩家看到别人的页面，而我们收不到任何反馈 |
| `entries` | 同一个 `modId` 允许多条，按版本从新到旧排 | 建议版本要在候选里按范围挑 |

空清单（`{"indexVersion":1,"entries":[]}`）与文件不存在**都是合法状态**：报告仍然完整，`来源` 一栏如实写「未收录」。发行件不预置任何条目也成立——这比编一个项目号有用。

清单从哪读（调用方决定，两个位置都是本地的）：

1. 玩家覆盖：`<gameDir>/unimute/supply/dependency-index.json`（先试）
2. 发行件自带：`<loader-dist>/supply/dependency-index.json`

### 3.4 可选自动补齐（显式开关，默认关）

```text
unimute supply report   --plan <out.json>      # 只读本地判决，写「需要哪些件」
unimute supply fetch    --plan <in.json> --out supply/cache    # 唯一联网的命令
unimute supply install  --from supply/cache    # 只读本地缓存，逐条核哈希
```

四条硬规矩：

1. **开关默认关，且关的时候连命令都不存在路径**：`supply.autoFill=false` 时 `install` 不代为触发任何下载；`fetch` 永远要人手打。
2. **打印将要做什么，再问一次**：`fetch` 在建立任何连接之前先打印整张计划——`modId`、站点/项目/版本、文件名与字节数、`sha256`、目标目录——然后等一次显式确认（`--yes` 或交互确认）。计划与执行是同一份数据结构，不是两段各自拼的文本。
3. **内容寻址 + 哈希固定**：下载落到临时文件 → 算 sha256 → 与清单逐字节比对 → 不符**删除临时文件**并带 `SUPPLY_HASH_MISMATCH` 拒绝；相符才改名成 `supply/cache/<sha256>.jar`。缓存目录里的文件名就是哈希，因此「缓存里这份是谁」不需要额外索引。
4. **失败分层报**：四种结局四个码（见 3.6），不合并成「补齐失败」。

**离线预取路径**（这是自动补齐的对等物，不是补充）：`supply report` 在离线机产出计划 → 把 `plan.json` 拷到联网机 → `supply fetch` 只下载、绝不安装 → 把 `supply/cache/` 整个拷回 → 离线机 `supply install --from supply/cache`。三步都只读本地文件；第三步的核验与在线路径**是同一份代码**，不因为「离线」而降级。

### 3.5 补齐之后判决怎么变

**不变。** 判决在补齐之前就已经定了（`ENVIRONMENT` / `DEPENDENCY_MISSING`，整件拒）。补齐是**后置动作**：装齐后重新启动，那一件自然变成 `PASS`。报告里的写法是保留原判决 + 附一行补齐结果，不改写归因——把「装上了」写成「原来的判决错了」，等于把一次正常的安装动作记成我们的判据缺陷。

### 3.6 失败码表（第一部分）

四个下载侧失败码**不进 `failure/Refusals`**——沿用 `docs/installer-codes.md` 已有的分界：那是「加载器的整件拒绝码表」，混进去会把拒绝分母带歪。它们属于操作码，落在 `supply/Codes`，与 `install/InstallCodes` 同级。**登记一个码就要有产出点与一条用例**，所以下面每一行都注明「登记时机」。

| 码 | 触发 | 玩家要做什么 | 状态 |
| --- | --- | --- | --- |
| `SUPPLY_NETWORK_UNREACHABLE` | 连接失败 / DNS / 超时 / TLS | 检查网络后重试；或用离线预取路径 | 未登记（实现 `fetch` 时登记） |
| `SUPPLY_METADATA_NO_HASH` | 清单条目缺 `sha256`，或不是 64 位十六进制；或上游元数据没给哈希 | 我们补清单；玩家不需要做任何事 | **本轮已在校验层拒绝同形态**（抛 `IllegalArgumentException`，无码）；登记成码与 `fetch` 一起做 |
| `SUPPLY_HASH_MISMATCH` | 下载/缓存字节的 sha256 与清单不符 | 我们查来源；不要手工放进 mods | 未登记 |
| `SUPPLY_NO_MATCHING_VERSION` | 清单里没有落在声明范围里的版本 | 我们补一条落在范围内的版本 | 未登记（报告侧今天已有同义说法，但**不是**码） |

第二档操作码（同一张表，实现时一并登记）：

| 码 | 触发 | 状态 |
| --- | --- | --- |
| `SUPPLY_INDEX_UNREADABLE` | 清单文件不是合法 JSON / `indexVersion` 不认 / 条目字段坏了 | 本轮抛 `IllegalArgumentException`（带条目下标），未成码 |
| `SUPPLY_CACHE_INCOMPLETE` | `install --from` 的缓存里缺某个 `<sha256>.jar` | 未登记 |
| `SUPPLY_PLAN_UNREADABLE` | `plan.json` 坏了或版本不认 | 未登记 |

**与四档归因的关系**：上面这些码**一个都不产生制品归因**。它们描述的是「我们这一次替玩家取件」这件事的结局，与「这个制品该怎么判」正交。判据只有一条：`supply` 的任何结局都不得写入 `Attribution`。

---

## 4. 第二部分 · 功能按需下载

### 4.1 先划一刀：核心判据不得依赖下载

这条是第二部分全部设计的前提，所以它必须是一条**结构约束**，不是一句原则：

| 层 | 允许依赖下载物？ | 判据 |
| --- | --- | --- |
| 判定面：`convert/**`、`depend/**`、`ir/**`、`preflight/**`、`inject/**`、`decision/**`、`check/**`、`failure/**`、`contract/**`、`schema/**` | **否** | 这些包编译期不得引用 `host/feature/**` 或 `supply/**`；判据是「删掉整个 `host/feature/**` 与 `supply/**` 后，判定面仍能编译并通过全部判定用例」 |
| 可选能力：某类渲染钩子、某类事件桥、实验性适配 | 是 | 它们只决定「跑起来之后多出什么效果」 |

为什么必须是结构约束：只要判定面能引用可选模块，那么「没下载那个模块」就会变成一种判定差异——同两件制品在两台机器上得到不同判决，而报表无法分辨这是能力差异还是判据差异。这是最贵的一种不一致：它让所有跨机器对比失效。

**结构性保证**（比纪律可靠）：可选模块在 `InstallPlan → preflight → 判决` **全部完成之后**才被加载（`host` 的宿主装配末期），因此模块在物理上不可能参与判决；再加一条加载期校验（4.4 的 `FEATURE_MODULE_FORBIDDEN_SURFACE`）作为第二道。

### 4.2 形式：清单入库 + 内容寻址的模块包

```json
{
  "manifestVersion": 1,
  "features": [
    {
      "id": "render-hooks-1201",
      "moduleSha256": "9f2c…c41a",
      "moduleFileName": "9f2c…c41a.jar",
      "version": "1.2.0",
      "loader": { "min": "0.1.0-beta1", "max": "0.1.x" },
      "contributes": ["host/render/**"],
      "requires": ["minecraft=1.20.1"]
    }
  ]
}
```

- 清单 `supply/features.json` **入库**（因此它的改动走 review，与代码同一套审计）。
- 模块包文件名 = 内容 sha256（`<sha256>.jar`），与依赖缓存同一套内容寻址规则：同一份字节在任何目录下都叫同一个名字，缓存里「有没有」可以用文件名判定。
- `contributes` 是**声明式的**：模块只能往宿主注册表加条目（钩子/桥/适配），不能替换已有的判据或宿主组件。

### 4.3 加载流程与「缺席留痕」

```mermaid
flowchart TD
  A[读取查询清单 features.json] --> B{本地缓存里有<br/>moduleSha256.jar?}
  B -- 有 --> C[核 sha256]
  B -- 没有 --> D{用户显式点过<br/>feature add?}
  D -- 没有 --> E[status=ABSENT<br/>reason=not-cached]
  D -- 有 --> F[fetch: 打印计划→下载→核哈希]
  F -- 失败 --> G[status=ABSENT<br/>reason=&lt;码&gt;]
  F -- 成功 --> C
  C -- 不符 --> H[删缓存件<br/>status=REFUSED<br/>SUPPLY_HASH_MISMATCH]
  C -- 相符 --> I{加载器版本<br/>在区间内?}
  I -- 不在 --> J[status=REFUSED<br/>FEATURE_MODULE_INCOMPATIBLE]
  I -- 在 --> K[加载模块<br/>status=ACTIVE]
```

**不许静默降级**的形式是写死在数据里的：每个清单条目在启动摘要与 `unimute-report.json` 里都占一行，取值只能是 `ACTIVE` / `ABSENT` / `REFUSED` 之一，`ABSENT` 必须带 `reason`（`not-cached` 或失败码）。三件事因此无法发生：没加载却看起来正常、失败被合并成「没有这个功能」、以及报表读起来像「一切按计划」。

启动摘要里落在既有的那一节——「本次加载我们放弃了什么」。

### 4.4 版本与兼容

- 模块声明 `loader.min` / `loader.max`，与加载器自己的版本表（`contracts/**` 的身份表）比较；**答不出依据的版本号不许出现在这张表里**（AGENTS.md 已有这条）。
- 不交集 → `FEATURE_MODULE_INCOMPATIBLE`，拒绝加载该模块并说明「模块要 X–Y，我们是 Z」。**不降级、不忽略、不猜**。
- `requires` 的键（如 `minecraft=1.20.1`）与依赖同用 `VersionRange` 求值，不写第二套。
- **下载物不许改变判定口径**的三条落实：① 加载时机在判决之后（4.1）；② 模块字节里禁止出现判定面的包名（`dev/unimute/decision/`、`dev/unimute/failure/`、`dev/unimute/check/`、`dev/unimute/convert/`…），加载前扫常量池，命中即 `FEATURE_MODULE_FORBIDDEN_SURFACE`；③ 清单只登记模块**声明**的能力，宿主不因模块存在而改变任何 `Attribution`。

### 4.5 安全边界：哈希管什么、不管什么

必须说清楚，否则「有哈希」会被读成「可信」：

| 情形 | 发生什么 |
| --- | --- |
| 只替换了模块字节 | 哈希不符 → 删除 + `SUPPLY_HASH_MISMATCH`，什么都不加载。**这是哈希真正挡住的那一类。** |
| 只改了清单里的条目（指向另一个版本/项目），哈希没跟着改 | 下载结果与哈希不符 → 同上。 |
| 清单与模块**同时**被改成自洽的一对 | **哈希挡不住**：我们下载并加载攻击者的字节。哈希证明的是「这份字节与清单说的一致」，不是「清单说的是对的」。 |
| 判定被篡改的锚是什么 | **git 里的清单 + review**。它是我们唯一真正的信任锚；sha256 只承担传输与缓存的完整性。 |
| 签名（未做） | 理想情况：清单与模块各带一份 Ed25519/minisign 签名，公钥烘进 loader jar。做了它，「清单被篡改」才会从「挡不住」变成「拒绝」。 |

**威胁模型边界**（与项目既有口径一致）：能改写我们本地 `.jar`、伪造构建环境的人不在范围内——那类攻击等价于直接改判据。哈希与签名针对的是传输、镜像、以及「玩家自己拷来的一份被换过的缓存」。

---

## 5. 四档归因在这两件事上怎么用

| 情形 | 归因 | 码 | 结局 |
| --- | --- | --- | --- |
| 本次装载集合里没有这件必需依赖 | `ENVIRONMENT` | `DEPENDENCY_MISSING` | 整件拒；不进通过率分子；四项「非我方问题」之一 |
| 手上有同名件但版本/来源格式不合范围 | `ENVIRONMENT` | `DEPENDENCY_MISSING`（detail 写明「装错了版本」） | 同上（玩家换版本） |
| 我们没看全六档（夹带/垫片未参与判定） | `LOADER_DEFECT`（我方债） | `DEPENDENCY_UNRESOLVABLE` | **不阻断**，记一行 |
| 平台自带模块我们还没提供 | `LOADER_DEFECT`（我方债） | `DEPENDENCY_UNRESOLVABLE` | 不阻断，记缺口 |
| 两个模组真冲突（最小冲突集成立） | `MOD_CONFLICT` | `DEPENDENCY_CONFLICT` | 双方都拒 |
| `provides` 占了别人的真 id | `MOD_CONFLICT` | `PROVIDES_IMPERSONATES` | 拒绝 |
| 补齐失败（网络/哈希/无版本） | **不产生制品归因** | `SUPPLY_*` | 操作结局，不构成制品判决 |
| 可选能力缺席 | **不产生制品归因** | `FEATURE_*` | 记在「放弃了什么」一节，不拒制品 |

两条容易弄错、这里写死：

1. **缺口是债，不是通过。** `ENVIRONMENT` 不进分子，但它也**不是** `LOADER_DEFECT`：缺的是「这一次装了哪些件」，我们的判据没错。把它折成我方债会让玩家以为等我们修就行。
2. **「我们判不了」与「模组要求不满足」必须分开。** 版本范围语法坏了、限定符不认识——今天是 `DEPENDENCY_RANGE_UNPARSEABLE`，走的是能力缺口通道（我方债）。而 AGENTS.md 的版本区间口径要求「语法就是坏的 → 拒，归 `MOD_DEFECT`」。**这两处今天不一致，是既有问题，本文不改**（改它要动 `depend/**` 的判定面，属于「要动先报」）。登记在这里，等主导者裁。

---

## 6. 失败码总表（两部分合并）

| 码 | 部分 | 产出点 | 进 `Refusals` | 状态 |
| --- | --- | --- | --- | --- |
| `DEPENDENCY_MISSING` | 一 | `depend/DependencyGraph#missing` | 是 | 已落地 |
| `DEPENDENCY_RANGE_UNPARSEABLE` | 一 | `depend/DependencyGraph#unparseable/#uncertain` | 否（能力缺口码） | 已落地 |
| `SUPPLY_NETWORK_UNREACHABLE` | 一 | `supply/fetch` | 否 | 设计 |
| `SUPPLY_METADATA_NO_HASH` | 一 | `supply/fetch` + 清单校验 | 否 | 设计（校验层已拒同形态） |
| `SUPPLY_HASH_MISMATCH` | 一 | `supply/fetch`、`supply/cache` | 否 | 设计 |
| `SUPPLY_NO_MATCHING_VERSION` | 一 | `depend/MissingDependencyPlan` 与 `supply/fetch` | 否 | 设计 |
| `FEATURE_MODULE_ABSENT` | 二 | `host/feature` 装配 | 否 | 设计 |
| `FEATURE_MODULE_INCOMPATIBLE` | 二 | `host/feature` 装配 | 否 | 设计 |
| `FEATURE_MODULE_FORBIDDEN_SURFACE` | 二 | `host/feature` 加载前扫描 | 否 | 设计 |
| `FEATURE_MANIFEST_DUPLICATE_ID` | 二 | 清单校验 | 否 | 设计 |

`Refusals` / `CapabilityGapCodes` / `docs/refusal-codes.json` 的登记权在 `主`；本表是**申请**，不是登记。新增任何一行时，必须同时给出产出点与一条用例——码表不是注释。

---

## 7. 离线路径（两部分共用）

| 步 | 命令 | 读 | 写 | 联网 |
| --- | --- | --- | --- | --- |
| 1 | `unimute supply report --plan plan.json` | 本地判决 + 本地清单 | `plan.json` | 否 |
| 2 | `unimute supply fetch --plan plan.json --out supply/cache` | `plan.json` | `<sha256>.jar` | **是（唯一）** |
| 3 | `unimute supply install --from supply/cache` | 缓存 + 清单 | `mods/` | 否 |
| 4′ | `unimute feature add render-hooks-1201` | `features.json` | `supply/modules/<sha256>.jar` | 是 |

第 2、4′ 是同一份 `fetch` 实现（同一套「计划 → 确认 → 下载 → 核哈希 → 内容寻址落盘」），不是两套。

---

## 8. 哪些我们现在不做（明确列表）

| 不做 | 理由 | 触发的条件 |
| --- | --- | --- |
| **默认自动下载** | 违反 I1/I2。且「缺依赖」的多数场景玩家本来就要装别的模组，替他自动装等于替他做安装决定 | 只在用户显式开 `supply.autoFill` **且**每次确认之后才可能 |
| **签名基础设施** | 需要密钥管理、轮换、吊销、离线签名流程；比分发本身重 | 有了对外分发的第三方清单之后 |
| **可信时间戳 / 透明日志（TUF 式）** | 同上；单发行方、清单在 git 里 review，收益不足以抵成本 | 出现第二个发行方或镜像站 |
| **在线查询（Modrinth/CurseForge API）** | 启动期不联网；报告要能在断网机产出 | 只在 `supply fetch` 内，作为清单未收录时的可选回退（默认关） |
| **自动解压/自动启用可选模块** | 模块 MUST 只按清单加载；自动检索 mods 目录会让「谁加载了什么」不可审计 | 不做 |
| **把可选模块作为判定面的一部分** | 直接违反 4.1 | 不做 |
| **补齐失败时的自动重试/镜像切换** | 重试掩盖「网络不可达」这个真实结局；镜像引入第二信任源 | 不做 |
| **`DEPENDENCY_RANGE_UNPARSEABLE` 的归因改正** | 要动 `depend/**` 判定面（第 5 节第 2 条） | 主导者裁定后单独一派 |
| **启动期读取玩家覆盖的清单文件** | 读一个玩家可编辑的外部文件必然要有 catch，而 `SC002` 只认「抛」或「进拒绝汇」；「进拒绝汇」需要一枚已登记码（建议 `SUPPLY_INDEX_UNREADABLE`），登记权在 `主`。粗放做法是让一个坏清单把整场启动打死，那与「可选增强」的分量不成比例 | 该码登记后接上，见第 9 节 |

---

## 9. 本轮的落地边界

### 9.1 真代码（新增文件，未动既有判定面）

| 文件 | 作用 |
| --- | --- |
| `src/main/java/dev/unimute/depend/DependencySupplyIndex.java` | 离线供应清单：`parse/load`、逐条校验、按版本排序的候选；**不联网** |
| `src/main/java/dev/unimute/depend/MissingDependencyPlan.java` | 判决 → 照装条目（六栏）+ 整段渲染 + 可直接作为 `RefusalLine` 指路的 `fixText()` |
| `src/main/java/dev/unimute/host/MissingDependencyLedger.java` | 本次启动的清单快照（一次装填、多处读取）：报告在一次启动里要写四份，写盘点都不在合成点上，逐个加参数就有四个「忘了传就传空」 |
| `src/test/java/dev/unimute/depend/MissingDependencyPlanTest.java` | 10 条用例：三缺件逐条可照装、渲染每栏都在、两条声明合并、指路过四段式契约、空清单不编字段、空目录拒绝、清单缺哈希/未知站点/未知格式版本被拒、候选排序 |
| `src/test/java/dev/unimute/host/MissingDependencySectionTest.java` | 4 条用例：报告文件里那一段六栏齐全、空清单仍写空数组（= 算过）、空清单记录表留一行「本次无缺失」、有缺件时逐行印出并装填快照 |

### 9.1.1 接线（2026-12-20 主导者批准后落地）

两处既有文件各改一处，都不动判定：

- `host/HostLauncher.java`：`ReportSource` 增加 `refusals()`（整批被拒 + 局部被拒 + 已交付失败，三路合并的**唯一**读取点），
  `assemble` 在「本次加载我们放弃了什么」之后调 `reportMissingDependencies(...)`：算一次、装进快照、逐行印出；
  整批被拒那条路（缺依赖最常见的结局）同样调它，否则玩家最需要的那一段恰好缺席。
- `host/LoadReportWriter.java`：写盘处新增 `missingDependencies` 根键（与 `clauseGaps`、`clientDeclarations` 同级，
  不塞进 `LoadReport`——那是「一件制品一行」的形状，而照装清单是跨制品的）。**一栏永不缺席**：
  空数组 = 我们算过、确实没有缺件；没有这一栏 = 这一节没跑。

两条约束都是主导者点名的：**只印「怎么装」，不印「建议你装什么」**（前者是制品自己声明的必需依赖，后者才是替玩家做决定）；
**空清单时整节不印，但记录表留一行 `missing-dependencies none`**（那一行唯一的用途是让「确实没有」与「这一节没跑」分得开）。

**还没接的一格**：启动期不读 `<gameDir>/unimute/supply/dependency-index.json`，清单以
`DependencySupplyIndex.empty()` 传入，于是「来源 / 校验和」两栏如实写「未收录」。原因在 8 节那张表里：
读一个玩家可编辑的文件必然要有 `catch`，`SC002` 只认「抛」或「进拒绝汇」，而后者需要一枚已登记码
（`SUPPLY_INDEX_UNREADABLE`），登记权在 `主`。接上之后这一格只改一个入参，报告与摘要的形状不变。

### 9.2 验证（本机，未跑 gradle）

```text
javac（新增与改动的类 + 可达闭包，1107 个 class）
StaticCheckMain src/main/java
  → OK: 0 findings — 规则 SC001..SC011 全部通过（整树，与 CI 同一范围）
JUnit（junit-platform-launcher 直跑两个用例类）
  → MissingDependencyPlanTest 10/10、MissingDependencySectionTest 4/4
```

**裸 javac 整树有两个卡点，都与本轮无关**：① `widenCompileView` 生成的编译可见面与 Mixin 注解处理器参数只有 gradle 有；
② 既有代码里 `host/arbitration/Arbitrator.java:664` 的 `switch (refusal.attribution())` 没有 `EnvironmentFact` 这一档
（`50f12a370` 加第四档归因时漏改），sealed 的 `switch` 因此不穷尽、**整树编译在此报错**。
按分工它属于 `主`/仲裁线，本轮不擅自改；建议补的一行是
`case Attribution.EnvironmentFact environment -> List.of(environment.missingModId());`——
仲裁的参与者是「缺的那一件」，不是声明方。

没有验证的部分，如实写在下面：

- **整树 javac 未做**：它需要 gradle 的 `widenCompileView` 生成的编译可见面与 Mixin 注解处理器参数；裸 `javac` 会在那两处先失败（1088 条错误，与本轮改动无关）。按项目纪律本机不跑 gradle，整树编译与全量测试由 CI 负责。
- `MissingDependencyPlan` **未接线**到任何产品路径：`supply/**` 不存在，`supply/fetch` 的四个码、`features.json`、模块加载、签名全部只是设计。
- 「四档归因」那张表里，除 `DEPENDENCY_MISSING` 与 `DEPENDENCY_CONFLICT` 两行外，其余行的归属是按现有代码读出来的，本轮没有重新实测。

---

## 10. 分阶段实现顺序

| 阶段 | 内容 | 需要动什么 | 出口判据 |
| --- | --- | --- | --- |
| P0（本轮） | 报告精确化 + 离线清单读取 | 只新增文件 | 用例全绿；`staticCheck` 0 findings |
| P1（本轮） | 把报告接进 `LoadReportWriter` 与启动摘要 | 既有文件 2 处（`HostLauncher`、`LoadReportWriter`） | 报告 JSON 与摘要里出现同一段文本；空清单时记录表有一行 `none` |
| P1.5 | 启动期读取玩家清单（需 `SUPPLY_INDEX_UNREADABLE` 登记） | 一处入参 | 坏清单不打死启动，且在记录表里点名 |
| P2 | `supply report/fetch/install` 三个子命令 + 四个码 | `supply/**` 新增、`supply/Codes` 登记 | 断网机跑完三步；哈希不符时缓存里不留残件 |
| P3 | `features.json` + 模块加载 + 兼容区间 + 禁用面扫描 | `host/feature/**` | 删掉 `host/feature/**` 后判定面用例全绿（I3 的可执行形式） |
| P4 | 签名 | 密钥 + 校验器 | 清单被改成自洽一对时仍被拒 |

每一阶段的验收都由审查员做；本机只做「编译 + 本包用例 + staticCheck」这一档（项目纪律）。
