# 第四步审计（第一轮）：UNIM-199 复核 UNIM-195 的实现

> 对象：PR `#1062`，head `1fb3e65`，文件 **修改 6 / 新增 0 / 删除 0**
> （`host/HostBridge.java`、`host/HostLauncher.java`、`host/LoadReportWriter.java`、`host/report/RefusalViews.java`、
> `test/.../failure/RefusalViewsTest.java`、`test/.../host/FacadeGapReachesAbandonedSummaryTest.java`）。
> 依据：**原始需求**（用户三段 原因/定位/动作、动作祈使句、无码、无 `class_\d+`、无 `{…}`；开发者视图留 `template-unfilled:`；启动摘要玩家知情且不压缩已有行）+ `docs/duallens-audit-checklist-199.md`。
> **只读复核**：未改它的分支、未改代码。

## 0. 两处必核（主导者点名）

| 必核 | 结论 | 证据 |
| --- | --- | --- |
| ① `FacadeGap.playerLines()` 是从同一份 `code/subject/detail` 现算，还是另存了一份文案 | **现算，没有第二份文案** | `host/HostBridge.java:97-103`：`RefusalViews.of(code, subject, detail, "宿主界面缺失：…").user().map(User::lines)`；`code/subject/detail` 就是记录自身的字段，没有新字段、没有字面量副本 |
| ② `abandoned-host` 既有检索键的内容与顺序一字未变 | **成立，且是纯追加** | `host/HostLauncher.java:1385-1389` 的 diff 只有 `+` 行：先 `abandoned-host-player …` 三段、再原来的 `out.accept("abandoned-host " + gap.line())`。既有键 `abandoned-host <码>` 的内容与位置都没动 |

## 1. 漏报（需求里有、实现没做到）

| # | 漏报 | 位置 | 失效形态 |
| --- | --- | --- | --- |
| L1 | **A4「无 `{…}`」在界面缺失这条链上没有断言**。新增的用例只钉了 A3（内部类名）与「无码」 | `test/.../host/FacadeGapReachesAbandonedSummaryTest.java:78-113`；`test/.../failure/RefusalViewsTest.java:86-99` | 这条链**不走 `RefusalTemplate.fill`**（`RefusalViews.of(code,subject,detail,evidence)` 不带 `facts`），所以「无 `{`」完全靠「`CodeLabels` 今天恰好没有占位符」。哪天有模板带占位符，界面缺失的三段会原样把 `{mod}` 印给玩家，而**没有任何用例会红** |
| L2 | **C5「只追加不压缩已有行」只对界面缺失一处有断言**，三节（`StartupGaveUp`）没有 | `host/HostLauncher.java:1382-1391`（三节与界面缺失相邻）；新用例 `…addingPlayerLinesDoesNotChangeTheExistingAbandonedHostSet` | 三节将来被合并/截断（例如「为控长度把 11 条压成一句」）时没有任何用例红——而这正是 C5 要防的形态 |
| L3 | **A5「动作祈使句」没有用例**，且这条链的文案来自 `CodeLabels.fix`，今天未必是祈使句 | `host/report/RefusalViews.java`（`of(...)` → `CodeLabels`） | 行动句写成陈述句（「这个模组可能会失败」）时三段仍齐全、仍无码，清单 A5 只有「人读」这一栏，没有机械判据 |

## 2. 误报（实现做了但清单里没有对应核法，或核法本身失效）

| # | 清单条目的问题 | 位置 | 失效形态 |
| --- | --- | --- | --- |
| M1 | **清单 A1 的核法会误判这条新链**：新行带固定前缀 `abandoned-host-player `，按 A1 现文「第一行应当是 `原因：…`」去核会判红，而实现是对的 | 实现 `host/HostLauncher.java:1386`；清单 `docs/duallens-audit-checklist-199.md` A1 | 审计员照清单核 → 假红 → 有人去「修」实现把前缀去掉，反而破坏了「既有检索键不变」之外的新键 `abandoned-host-player`。**清单需补一句：允许行前缀，三段按去掉前缀后判** |
| M2 | **清单缺「玩家看到的界面新行必须有屏幕消费者」这一条**：`abandoned-host-player` 今天只有日志读者，Mods 屏没接 | 实现侧无（属范围）；清单 `C1` 只要求「三节 + 逐条在摘要里」 | 玩家看到的界面文案只写进了日志，屏上仍看不到——清单却会因为「摘要里有这 3 行」判过。这是**清单的假绿**，不是实现的缺陷 |

## 3. 未验证（我无法从代码与日志判定，逐条写缺什么证据）

| # | 待验项 | 缺什么证据 |
| --- | --- | --- |
| U1 | `templateNote(refusal)` 追加进 `detail` 后，**有没有下游按 `detail` 做等值比较**（trace / golden / 报告快照）会被这条后缀打破 | 需要 `grep -rn "detail()" src/test` 的**完整结果**（今天这台设备上 `grep -r` 多次超时，我只跑到部分）；或一次成功 CI 的失败清单 |
| U2 | 界面缺失三段的**祈使句**是否成立（A5） | 需要人读 `CodeLabels.fix` 里该码对应的那一句原文；代码判定不了「是不是祈使句」 |
| U3 | 三段的**主语只许加载器/模组/游戏**（A6）在新链上是否成立 | `PlayerFacingCopyVoiceTest` 扫的是**字面量清单**，而这三段的文案来自 `CodeLabels`（不在其扫描范围）；需要确认 `CodeLabels` 自身的 `requireSpeakable` 是否覆盖第一人称（它覆盖码形态与黑名单词，不覆盖「我们」） |

## 4. 结论（不给总分，按清单逐条）

- 两处必核**都成立**：文案现算、既有键一字未动（纯追加）。
- **L1 / L2 属还没实现的功能，建议在本轮补两条用例**（`{` 的断言；三节「旧行仍在」），成本各一行；
- **M1 / M2 是清单缺陷**，我下一版清单补这两句（不改实现）；
- **U1-U3 记未验证**，U1 影响范围最大（`detail` 被下游等值比较的话，追加后缀会把旧快照打破）。

> 两轮不一致时按失效处理：本轮我判 L1/L2 为「漏报」，若第二轮判「不成立」，请写出它在哪里被覆盖——**不按多数票**。
