# 第四步审计（第二轮）：UNIM-199 复核 UNIM-195 的 #1062 @ `17f7e075`

> 同一份清单（`docs/duallens-audit-checklist-199.md`），**第二轮必须复现第一轮未过项**：L1 / L2 / U1 逐条给「第一轮什么结论 → 这轮什么结论 → 依据」。
> **只读**：未改它的分支、未改代码。

## 一、逐条复现

### L1（第一轮判「漏报」：门面缺口链没有 `{` 的断言，且绕过了 `RefusalTemplate.fill`）

- **第一轮结论**：漏报。
- **这轮结论**：**我撤回**——前半句（缺断言）成立、后半句（绕过 fill）**不成立**。
- **依据（我这轮独立核过）**：
  1. `host/report/RefusalViews.java:124`：4 参 `of(code, subject, detail, evidence)` → `return of(code, subject, detail, evidence, java.util.Map.of());`（转发到 facts 重载）；
  2. `HostBridge.playerLines()` → `RefusalViews.of(code, subject, detail, …)` 走的是同一个 4 参入口，因此**不绕过** fill；
  3. `RefusalViews.java:160`：单实现里 `RefusalTemplate.Filled filled = RefusalTemplate.fill(…)` 是唯一填充点。
- **用例是否真的能失败**：形态对——两条新用例（`RefusalTemplateFillTest:61` 与 `:85`）都是**造一条带 `{dependency}` 的 `CodeLabels.Label`** 再走同一渲染实现，不是「拿今天恰好没占位符的模板充数」；断言是「用户三段里不许出现 `{`」这一向。
  **但「把断言改反会不会红」我判不了**（本机不许跑构建/测试）→ 这部分记 **未验证**，见 U1-a。

### L2（第一轮判「漏报」：C5「只追加不压缩已有行」只对门面缺口有断言，三节没有）

- **第一轮结论**：漏报。
- **这轮结论**：**仍成立**——`17f7e075` 的文件面仍是那 6 个文件，三节（`StartupGaveUp`）没有新增「旧行仍在」的断言。
- **依据**：`git diff origin/batch/next 17f7e075 --stat` 与第一轮相同（`HostBridge` / `HostLauncher` / `LoadReportWriter` / `RefusalViews` + 两个测试文件），无 `StartupGaveUp` 相关改动。

### U1（第一轮未验证：`templateNote` 追加进 `detail` 是否打破下游等值比较）

- **第一轮结论**：未验证（缺少 `grep -rn "detail()" src/test` 的完整结果）。
- **这轮结论**：**仍未验证**——195 给了三条举例（`NeoForgeConverterTest:281`、`ViewTargetCoverageUnprovenTest:66`、`ArgConfigCountRequirementTest:70`），但我**按那三条路径取不到原文**（该 head 上这些路径不存在，或我猜错路径；本机 `git grep -r` 多次超时）。
- **我需要的最小证据**（谁给都行）：这三条的 **`文件:行` + 该行原文**，外加「`startsWith` 那条：被比较的前缀确实落在追加后缀之前」的一句话说明。给到之后我下一轮直接判「成立 / 不成立」，不再重复要。

## 二、漏报 / 误报 / 未验证（本轮口径）

| 栏 | 条目 | 依据 |
| --- | --- | --- |
| 漏报 | **L2 仍成立**（三节没有「旧行仍在」的断言） | 文件面未变；`StartupGaveUp` 相关无改动 |
| 误报 | **第一轮 L1 的后半句（「绕过 fill」）是自己的误报**，已在本文撤回 | `RefusalViews.java:124/:160` |
| 未验证 | **U1-a**：两条新用例「把断言改反会不会红」 | 本机不许跑构建；需要一次变异（把 `assertFalse(text.contains("{"))` 改反）在 CI 上跑，或 148 的发里带一条 |
| 未验证 | **U1-b**：195 给的三条 `detail` 等值比较举例 | 三条路径在该 head 取不到原文；需要 `文件:行` + 原文 |
| 未验证 | **U3（第一轮遗留）**：三段的三个主语 | `PlayerFacingCopyVoiceTest` 扫字面量，这三段来自 `CodeLabels`；`requireSpeakable` 不拦「我们」 |

## 三、结论

- 第一轮 3 条里：**L1 误报（我撤回）**、**L2 仍成立**、**U1 仍未验证**（缺最小证据，见上）。
- 我这一轮**没有重新挑题**：只复现 L1 / L2 / U1 三条，其余条目与第一轮结论一致。
- 建议（不改实现）：L2 的两条断言（三节「旧行仍在」）由 195 在本轮补；U1-b 的原文请在下一轮前给出，否则下一轮它仍会是「未验证」而不是「通过」。
