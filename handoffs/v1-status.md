# v1 收尾状态（2026-12-14，只写事实，不写计划）

口径：**「已合」≠「能力验过」**。每一摊分两栏——合并事实与读数；读数一律带 `run id + head`，取不到的写「未取到」并指明缺什么。本表不含任何预测、不含目标值。

| 摊 | 现在到哪一步 | 关键读数（run id + head） | 还差什么 | 卡在谁 |
| --- | --- | --- | --- | --- |
| 1. 读数器三栏 + `#580` 重跑 | 已合：`#580`（读侧三处列名新名优先、旧名回退，第 3 列位置不变；merged 2026-12-13T15:30:54Z） | 26 件 `PARTIAL_LOAD` / Σ `gap-lines` 2162 / Σ `not-effective-lines` 3106 —— run `49114973489` / head `118075d49ecb0385eb09edb049195954dcfa66cb`（artifact `16678422025`，`load-side/summary-load.tsv` sha256 `c093773cccfbb9774c1a77273f1b779a933b3f91f7dbd898c84da261633aea0a`）。**该组数为改名列之前的树**（这一发 13:23Z 创建，`#580` 15:30Z 才合入）；`#580` 之后的同口径三栏**未取到** | `#580` 落地后的那一发读数（同口径三栏） | 下一发 load-side dispatch |
| 2. 依赖提供方版本 | 已合：JiJ 嵌套提供者、`provides` 次序（相关合并 `#621`「依赖归因 / JiJ / 占位符」，merged；逐笔归属未在仓内取到原文） | **未取到**（现状待新读数确认，仓内没有绑定该结论的 run id） | 一次带 run+head 的依赖面读数 | L2 出读数 |
| 3. 渲染面（v1 **做真渲染**，原口径作废） | 四阶段：**R1** 钩子（内置注入源，只证明被调用）→ **R2** `elements` → `UnbakedModel` → **R3** 喂 provider → **④** 三件 CR005 归零 + 无新异常。**当前在阶段①**：`#673`（分支 `feat/model-bakery-hook`，OPEN），只证明钩子被调用 | **CR005 保持 2277 未动**（`CLIENT_UNMAPPED` 2277 行的口径见 §口径，artifact `16690841738` / run `49143079832` / head `31c846af9`）；阶段①尚无读数 → **未取到** | 阶段①合入并出一次「钩子被调用」的 run 读数，然后 R2 才有分母 | L5 + L4（`feat/model-bakery-hook` 归属线程） |
| 4. 家族歧义 / 继承余量 | 已收口（按 Captain）：家族歧义 2 件全留痕、继承 6 行归视野、`cofh` 类改判可选缺席。相关合并：`#541`（成员候选各走继承链）。继承三档分类原挂在 `#648`（当前 OPEN、CI failed），**已重切为 `batch/52b-freeze`**（head `223e49abefb9f35ca7efded42bd4c8254decc068`，含两条既有用例的夹具命名空间修正） | 三个计数**未取到**（仓内无绑定 run 的原文）；**「继承 6 行归视野」以 52b 合入后的读数为准，当前未取到** | 52b 合入 + 一次带 run+head 的读数（家族歧义 2 / 继承 6 行 / cofh 改判） | L3/L2 读数；52b 归属线程 |
| 5. 安装程序端到端 | 半装回滚在 `#650`（**OPEN，未合**） | **未取到**：CI 上两次启动还没跑过 | `#650` 合入 + 一次真实启动器端到端（装一次 → 版本列表出现 → 启动） | L6 + 一台真实启动器 |
| 6. 发行件与发布说明 | 已合：可复现 dist、版本 / 校验和 / 说明生成、发布说明定稿（`#653`，merged） | 演练 run `49139840103` / head `e765a43c07f524aafbcdb37e5da8a128901caf8f`：`placeholders_resolved=9`、`remaining=0`、`evidence_absent=0`、`known_gaps_rows=41==41`、`signing_disclaimer=present`、版本三同源、`sha256sum -c` 三行 OK | **tag 与 release 未做** | 用户点头 |
| 7. MixinExtras 收口 | G-29 已进 `docs/known-gaps.md`；`#628` 已合（不再静默 `continue`，改带码拒绝 + 全限定名 + 三条守卫用例；merged 2026-12-13T16:21:38Z） | 注入面正向证据**未取到**（`--run` 路径 `classes=0`，不可观测——零的语义取决于分母，这里分母是 0） | 一次注入面正向读数，并入发布闸门启动 | L4 / 发布闸门 |
| 8. `net/fabricmc/fabric/**` 同名垫片 | 只撤了 `fabric/api/event/**`（比如事件 API 那一批）；**其余仍是我们提供的同名垫片** | 计数：`find src/main/java/net/fabricmc/fabric -name '*.java' | wc -l` = **75**（文件面证据，不是 run 读数）。其中 `net/fabricmc/fabric/api/client/model/loading/v1/ModelModifier.java:6-9` 的四个 phase 常量**是 `null`**、构造器直接抛 `SHIM_MEMBER_UNIMPLEMENTED`（`:12-13`）——是**错误的副本**，不是上游语义 本批新增 16 个（#795）：`net/fabricmc/fabric/api/renderer/v1/Renderer`、`RendererAccess`、
  `material/{BlendMode,MaterialFinder,MaterialView,RenderMaterial}`、
  `mesh/{Mesh,MeshBuilder,MutableQuadView,QuadEmitter,QuadView}`、
  `model/{FabricBakedModel,ForwardingBakedModel,SpriteFinder,WrapperBakedModel}`、
  `render/RenderContext`（共 16 个，#795）。| | 按命名空间三分原则逐个判定「模组自带 / 我们垫」，`null` 常量那类先删或改成真语义；每撤一个配一条「模组自带时走模组定义」的用例 | L5（`net/fabricmc/**`）+ L2 判定归属 |
| 9. `gameTest` 在 CI 上 | **历史上从未跑通过**；今天已到**第 6 发**，逐次补 classpath 坐标：429 → slf4j → bootstrapped → netty → failureaccess → netty 族 5 枚 | 我能核到的一发：run `49141326615` / head `9f6dbb5e2e45b872bc009a8206d50f96072b90d2` —— `20 tests completed, 4 failed`，4 红全是 `NoClassDefFoundError`（classpath 缺件，非断言失败）。**其余五发的 run id 未取到**（按 Captain 口述记，未在仓内落盘） | 六发全绿的第一次；本轮只到「缺件逐个补齐」 | L6（CI 作业）+ 各批补坐标的归属线程 |

## 口径：`CLIENT_UNMAPPED` 2277 行怎么读（写死，防止被合并或抹掉）

- **2277 = `CR005` 1962 + `CR002` 313 + `CR003` 2**（合计 2277，口径由项目经理给出；仓内**没有落盘逐码表**，记「未取到逐码原文」——要下钻必须先补这份表）。
- **七档分档不许合并成一个「渲染面」总数**：`elements` 1235 / `render_type` 121 / `minecraft:geometry` 115 / `ambientocclusion` 112 / `loader` 106 / `display` 17 / `overrides` 13（详见 `docs/known-gaps.md` G-32）。
- **不许靠「解析即抹除计数」让它降下来**：2277 是债的计数，不是待优化指标；解析一下就从缺口里划掉，是拿数字换假绿。
- 当前状态：v1 做真渲染（阶段①进行中），**CR005 保持 2277 未动**；阶段④的目标才是 CR005 归零 + 无新异常，且需一次带 `run id + head` 的读数。

## 本表的已知薄弱点（照实记，不掩饰）

1. **第 1 摊的时序**：那组三栏读数出自 `#580` 合入之前的一发；表里没有把它当作「重跑后的数」。要引「改名列之后」的数，必须等下一发 dispatch。
2. **第 3 摊的 460**：有 run 与 head，但**逐条明细当时没上传**，所以这个数只能当形态对照，不能下钻到件。
3. **第 2、4 摊的读数**：仓内没有绑定 run 的原文，全部记「未取到」；第 4 摊的三个计数与「继承 6 行归视野」以 52b 合入后的读数为准。
4. **第 9 摊的六发**：我只核到其中一发（`49141326615` / head `9f6dbb5e…`）；其余五发的 run id 未在仓内落盘，**未取到**。
5. **`CLIENT_UNMAPPED` 的逐码表**：`CR005 1962 + CR002 313 + CR003 2 = 2277` 由项目经理给出，仓内没有落盘逐码表；**未取到逐码原文**，要下钻先补这份表。

**这批垫片的两种处境必须分开读**（2026-12-16，145 提问后落的档）：
- **没装 fabric-api 时**：`net/fabricmc/fabric/**` 这批是我们**唯一的实现**——有用，模组能链接、能跑；
- **装了 fabric-api 时**：上游是一个**模组**，同一个 FQN 上游有自己的真实现；而现在的 `EXCLUSIVE_PREFIXES` 让**我们的垫片赢**（`HostClassLoader.java:726-728` → `defineExclusive` → `findClass`；`:1056-1062` 的 `ownBytes` 链里**没有** `modClass`），于是模组拿到的是我们的桩而不是上游实现。**这条正在由 174 改成「`fabric/**` 模组优先、`api/**`+`loader/**` 垫片独占」**；改完之前，新加同族垫片会把这条债做大。
- 逐类清单（我们垫的 FQN × 上游 fabric-api 0.92.12 里的同名类）：`handoffs/fabric-api-overlapping-shims.tsv`，实测**重叠 75 个 / 上游没有的 0 个**——所以「模组自带 ⇒ 模组赢」那条用例的真实输入候选就是这 75 个。
