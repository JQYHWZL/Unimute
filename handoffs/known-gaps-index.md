# known-gaps 索引：交接与最后状态（2026-12-13 回填）

`docs/known-gaps.md` 的「缺口索引」不是叙述的副本，而是**下一轮派活的来源**。这份交接只记两件事：**索引现在的契约是什么**、**它此刻的状态是什么**。状态以后有变，只改本文件的表与 `docs/known-gaps.md` 的表，两处必须同笔改。

## 契约（改索引必须守的四条）

1. **表头固定六列**：编号 / 一句话缺口 / 归属线程层 / 证伪形态 / 验证入口 / 状态。**证伪形态只写「跑哪条命令、看哪一行出现/不出现」**。
2. **状态只有三档**：`open` / `fixed(<sha> + 证据)` / `无入口`。没有「待确认」「部分」。`fixed` 的括号里必须能指到 sha 与读数；`无入口` 是债本身，必须列进「## 无入口」汇总节。
3. **锚点是显式的**：每条前面一行 `<a id="g-NN"></a>`，不依赖标题自动锚点（§九 出现三次，标题锚点会撞 `-1`/`-2`）。
4. **机械判据在 `scripts/known-gaps-check.sh`**（不进必需检查集）：行数必须等于脚本里的 `expected`、编号不重复、状态三档、`open`/`fixed` 行的验证入口必须指向真实存在的测试类/脚本/CI 作业、`无入口` 行必须出现在汇总节、每个编号必须有锚点。**新增一行就把脚本里的 `expected` 一起加**——`expected` 是硬编码的，不同步会让闸门红在「行数不对」而不是「内容不对」。

## 最后状态（main，2026-12-13 回填）

- 表行数 **28**（`G-01`…`G-28`），锚点 28 个，脚本 `expected=28`。
- 分档：**`open` 12 / `fixed` 4 / `无入口` 12**。
- 「## 无入口」汇总节 **12** 行，与 `无入口` 计数一致。

| 编号 | 状态 | 一句话 |
| --- | --- | --- |
| G-01 | `open` | 注入改写只剩 `@ModifyArgs` 一族（缺 `Args` 垫片）与 MixinExtras 族；`@ModifyArg`/`@ModifyConstant` 已有落地用例（2026-12-13 核） |
| G-02 | `无入口` | 启动插件阶段看见了但没有阶段可落 |
| G-03 | `open` | 入口点描述符里某类参数宿主提供不了实参 |
| G-04 | `无入口` | 成员级「加载器视野没覆盖到这个拼写」 |
| G-05 | `open` | 类级「加载器说不了它在不在」 |
| G-06 | `无入口` | 打包启动里条款表取不到 |
| G-07 | `open` | Forge 制品的 SRG 成员命名空间没投影到选择器与 `@Shadow` |
| G-08 | `open` | 25 个真实客户端类没被 mojmap 覆盖（7436 → 7411） |
| G-09 | `fixed(ea9e61d2b + 三件 renamed=0)` | P5 命名空间误改名 |
| G-10 | `无入口` | `Code` 字节直接比较缺自写 class 读取器 |
| G-11 | `无入口` | 同一落点两条注入的指令级合成 |
| G-12 | `fixed(b68d53a38 + d31ab40c6 + 用例 3 绿 + 36-A-boot.log:4971)` | `abandonedLines()` 接进启动摘要与 Mods 屏 |
| G-13 | `无入口` | `GapLedger#reconcile` 对账恒等 |
| G-14 | `fixed(cd725b1c6 + 三档实跑 REFUSED/CRASHED/DID_NOT_RUN)` | sandbox 归因不再把 `exit=1` 当拒绝 |
| G-15 | `无入口` | 装载顺序第 1 档生产恒为假阴性 |
| G-16 | `无入口` | 残留门结局③没在真实输入上分过类 |
| G-17 | `无入口` | `PLAN_REGISTRATION_ID_TWICE` 生产不可达 |
| G-18 | `fixed(0b7844e94)` | 1.20.1 Forge 系身份分不清 Forge 与 NeoForge（逐件 `judge` 接进 `LoaderClaims.select`，三档 FORGE / NEOFORGE / AMBIGUOUS 都判过；纯声明件产出 `LOADER_FAMILY_AMBIGUOUS`） |
| G-19 | `open` | Access Widener 判定档 `WIDENED` 未接线 |
| G-20 | `无入口` | `net.neoforged` 垫片暂不实现（等符号级触发条件） |
| G-21 | `open` | `LOADER_FAMILY_AMBIGUOUS` 归档口径 |
| G-34 | `fixed(0b7844e94)` | gradle 发行件（`build/libs/*.jar`）里一份映射表都没有 |
| G-22 | `无入口` | 安装程序未在真实启动器端到端验证 |
| G-23 | `open` | `semantic` 包已删，发行件不得带回来（闸门未在 dist 上跑过） |
| G-24 | `无入口` | `coerceReturnType` 无读者、返回值不强转 |
| G-25 | `open` | 形状档案反向闸门 |
| G-26 | `open` | `ENTRYPOINT_INACCESSIBLE` 当前形态不可达 |
| G-27 | `open` | 成员名写 mojmap、索引是 intermediary 时裸名与带描述符引用对不上（modernfix 121 条假缺口） |
| G-28 | `fixed(09b2bd1d3 + modernfix 成员级 8→0、32 件 MEMBER_UNRESOLVED 13→0 / MEMBER_NOT_PROVEN 0→13、合计 gaps 542→542)` | Forge 追加成员被报成模组写错成员 |

> G-28 的读数里 `gaps` 合计没降（542→542）：那是**换桶**（`MEMBER_UNRESOLVED` 13→0，同时 `MEMBER_NOT_PROVEN` 0→13），不是修复量。引用时按「净降 X、翻向 Y」写，不许只报净降。

## 谁改过、改了什么

| 笔 | 内容 |
| --- | --- |
| #507（`b0f68c236`） | 建表 26 行 + 26 个锚点 + `scripts/known-gaps-check.sh` |
| #511（`84099651c`） | 复核 G-01/G-12/G-14：两条按证据转 `fixed`，G-01 按半笔写实 |
| `34121f0c9` | 登记 G-27（成员名命名空间），`expected` 26→27 |
| `7c7a92fbc` | G-27 修好并转 `fixed`，新增 G-28（Forge 追加成员），`expected` 27→28 |

## 下一轮怎么用

1. 先看「## 无入口」那一节：那是**没有入口的债**，每条都写着缺什么入口、谁去建。建好入口就把状态从 `无入口` 改成 `open`。
2. 再按 `open` 行的「证伪形态」直接跑；跑出读数就按 `fixed(<sha> + 证据)` 回填，并在「复核结果」节留原文。
3. 改完三处必须同步：`docs/known-gaps.md` 的表、`## 无入口` 汇总节（若动了 `无入口`）、本文件的表与分档计数。
