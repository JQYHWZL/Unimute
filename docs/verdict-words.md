# 判决词形（唯一说法）

进程 stdout 上有两类词，**名字不许混用**：

| 词 | 出现在什么时候 | 谁读它 |
| --- | --- | --- |
| `PLAN=PASS <artifact> mods=… units=…` | 转换与预检通过了，但**还没有走到注入装配** | 人读；**不许**当通过率用 |
| `PLAN=REFUSED …` | 保留词位（当前转换面的拒绝直接印终态 `REFUSED`，见下） | — |
| `PASS` | **终态**：装进了运行期、`gaps=0` | 判分脚本 |
| `PASS_WITH_GAPS` | **终态**：装进了运行期、有缺口（我们自己的问题；**不进通过率分子**，但「装上了」） | 判分脚本 |
| `REFUSED` | **终态**：**没进运行期**（只允许模组↔模组冲突 / 同 modId 重复件 / 文件物理坏） | 判分脚本 |

三者与 `LoadReport` 的三态一一对应：`PASS` ↔ `FULLY_EFFECTIVE`、`PASS_WITH_GAPS` ↔ `PARTIALLY_EFFECTIVE`、
`REFUSED` ↔ 没进运行期（按码归因）。

**用 `REFUSED` 表示「有缺口」是事故**：那种件其实被装上并继续加载了（用户口径：缺口默认继续加载），
记成 `REFUSED` 会让读者以为我们没装它，也会让「45 件全通过」的分母算错——把装上了的件从分母里拿掉，等于自欺。

## 规矩

1. **判分脚本只认终态词**：`grep -E '^(PASS_WITH_GAPS|PASS|REFUSED) '`。`PLAN=` 开头的行不匹配这条正则，天然被排除。
2. **终态词只在真的走到终态之后印**。`PASS` 尤其如此：它必须排在注入装配之后。
3. 一条制品在整条流水线里最多出现一行终态词。转换面通过的件记在 `PLAN=PASS`，终态再记一次 `PASS`。

## 为什么要有这一条（真实事故）

`PASS <artifact>` 曾经印在 `switch (verdict)` 之前，而注入装配在这之后还会拒绝（`refuseInjection` →
`EXIT_REFUSED`）。判分脚本按「首个 `PASS`/`REFUSED` 行」取数，于是**一件「转换过、注入被拒」的制品在报表里
成了 PASS**：账面比事实好看，玩家看到的却是加载失败。

修法就是这一页：转换面只印 `PLAN=PASS`，终态 `PASS` 由 `LoaderMain#printTerminalPass` 在流水线真的走完之后印。
自测方式：拿一件真实制品跑 `LoaderMain --run`，stdout 里应能看到 `PLAN=PASS <artifact> …` 在前、
终态 `PASS <artifact> …`（或 `REFUSED …`）在后，且两者**不会同时出现**于同一件失败制品的账上。
