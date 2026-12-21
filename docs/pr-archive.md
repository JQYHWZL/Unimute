# 远端分支删除记录表（已并入 `main` 的旧分支）

> **2026-12-21 的历史改写推翻了这段原有的结论。** 那次改写（`git filter-repo`）是为了把内部文档从
> **全部**历史里移除。改写之后，**改写前已合并 PR 的 merge commit 不再属于主干的祖先链**：
> `gh api repos/JQYHWZL/Unimute/compare/193d1a36...main`（#1307）与
> `…/compare/bb876811...main`（#1301）都返回 `diverged`。PR 页面本身还在，但页面里的提交是孤儿；
> **这次改写的代价就是这些引用失效**——下表那一列「`git merge-base --is-ancestor <sha> origin/main` exit 0」
> 是改写**之前**的读数，无法在原 sha 上复核。
>
> 旧结论（改写前成立，2026-12-21 改写后**作废**，保留备查）：**删的是分支指针，不是提交**——当时每个
> 分支的 tip 都在 `main` 的祖先链上，提交本身一个都没少，改动内容全在 `main` 的历史里；
> 分支被删掉后无法 `git switch <branch>`，但内容与历史都不受影响，GitHub 上的 PR 一条都没删，
> 页面上仍可看到合并记录与 diff。旧文给出的用法（`git switch --detach <sha>` / `git log --oneline <sha>`）
> 在改写之后指向的是孤儿提交，不再是主干上的那一段。

## 判定口径

只删满足下面全部条件的分支，缺一条就不删（进「跳过清单」）：

1. tips 在 `origin/main` 的祖先链上 —— 逐条以 `git merge-base --is-ancestor <sha> origin/main` 证明，退出码 `0` 才算；
2. 不是 `main` 本身；
3. 不是任何**开着的 PR** 的 head 分支（本次只有 #1262 开着，head 为 `fix/audit-24-high-closeout`，已跳过）。

不删 PR、不删 issue、不删 tag（仓库本无 tag）、不改历史、不碰 `main`，删除逐条执行 `git push origin --delete <branch>`，
不使用通配。

## 删除记录（32 条，全部成功）

| # | 分支 | tip sha | 证明：`git merge-base --is-ancestor <sha> origin/main` | 对应 PR | 删除日期 | 删除结果 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | `capy/getcontainer-fmlmodcontainer` | `54d8faa780602618f38ab04b124c7ea73738f287` | exit 0（是 `origin/main` 的祖先） | #1279（MERGED） | 2026-12-21 | 成功（exit 0） |
| 2 | `ci/main-wall-clock` | `225f6ca0d5ebae6199bc2b35702946267b08bb81` | exit 0（是 `origin/main` 的祖先） | #1274（MERGED） | 2026-12-21 | 成功（exit 0） |
| 3 | `docs/upstream-behavior-tier` | `df3719f2b39e02a7e2ecdb2dc74b01b6195a6505` | exit 0（是 `origin/main` 的祖先） | 无（未找到以该分支为 head 的 PR） | 2026-12-21 | 成功（exit 0） |
| 4 | `feat/event-c-bucket-anchors` | `3cbe138a58ea80571ab3c156f88c6213180a95f0` | exit 0（是 `origin/main` 的祖先） | #1294（MERGED） | 2026-12-21 | 成功（exit 0） |
| 5 | `feat/event-game-anchors` | `8a771cc99ab362bde1d709b4511f9c8be0b65069` | exit 0（是 `origin/main` 的祖先） | #1271（CLOSED）、#1272（MERGED） | 2026-12-21 | 成功（exit 0） |
| 6 | `feat/internal-api-face-round2` | `da92ec9de068a11c6d4354db64a7ec40d6b5ac37` | exit 0（是 `origin/main` 的祖先） | #1291（MERGED） | 2026-12-21 | 成功（exit 0） |
| 7 | `feat/upstream-patch-layer` | `6df4b590923a840fded793402be52e888c265146` | exit 0（是 `origin/main` 的祖先） | #1277（MERGED）、#1282（MERGED） | 2026-12-21 | 成功（exit 0） |
| 8 | `fix/attrib-and-strings` | `18301615196ef85508d07a6f57f0942d018ad1af` | exit 0（是 `origin/main` 的祖先） | #1306（MERGED）、#1307（MERGED） | 2026-12-21 | 成功（exit 0） |
| 9 | `fix/aw-applied-and-interface-injection` | `5132f88971c2cec84c8fd32f97ff02a02eb92cd1` | exit 0（是 `origin/main` 的祖先） | #1270（MERGED） | 2026-12-21 | 成功（exit 0） |
| 10 | `fix/compile-view-ingredient` | `c101c385992e7e9800ea97a79ce0c5879ca15742` | exit 0（是 `origin/main` 的祖先） | #1292（MERGED） | 2026-12-21 | 成功（exit 0） |
| 11 | `fix/env-ratchet-reds` | `825ffdfc07acd5acf3fe5e116a43ef13af2894b4` | exit 0（是 `origin/main` 的祖先） | #1268（MERGED） | 2026-12-21 | 成功（exit 0） |
| 12 | `fix/handoff-stale-refs` | `5ff93e4c2738a52816841ac8e31f4ec7ba597425` | exit 0（是 `origin/main` 的祖先） | #1305（MERGED） | 2026-12-21 | 成功（exit 0） |
| 13 | `fix/inject-corpus-loader-detect` | `30797068e1c18d87f63929a0d28fbfa49e2f47c1` | exit 0（是 `origin/main` 的祖先） | #1237（MERGED） | 2026-12-21 | 成功（exit 0） |
| 14 | `fix/interface-shim-absent` | `8f5404b6054fcb7e5fde6926ccdd3a64fd9ff161` | exit 0（是 `origin/main` 的祖先） | #1286（MERGED） | 2026-12-21 | 成功（exit 0） |
| 15 | `fix/main-nonfrozen-red` | `74183988510aa9c1778f02e7cb73c0e16b7acf33` | exit 0（是 `origin/main` 的祖先） | #1288（MERGED） | 2026-12-21 | 成功（exit 0） |
| 16 | `fix/member-owner-relocation` | `3858ccb8e3b14373a9b67c21802d7d76082a3a5b` | exit 0（是 `origin/main` 的祖先） | #1276（MERGED） | 2026-12-21 | 成功（exit 0） |
| 17 | `fix/no-hardcoded-paths` | `b4f31ae4a6182861b3d343d8b509dddc96cbe52b` | exit 0（是 `origin/main` 的祖先） | #1293（MERGED）、#1296（MERGED）、#1297（MERGED） | 2026-12-21 | 成功（exit 0） |
| 18 | `fix/records-amend-amd2001` | `5aab8bc39552f60aaa1c770afd8b7dde97ec5783` | exit 0（是 `origin/main` 的祖先） | #1295（MERGED）、#1299（MERGED） | 2026-12-21 | 成功（exit 0） |
| 19 | `fix/records-chain-bytes` | `624d01e88674a1854bb73a0516459803b283e8d4` | exit 0（是 `origin/main` 的祖先） | #1300（MERGED） | 2026-12-21 | 成功（exit 0） |
| 20 | `fix/restore-ingredient-shims` | `1192e398ddfd41b53e45f72a0220a4fb0beb6869` | exit 0（是 `origin/main` 的祖先） | #1298（MERGED） | 2026-12-21 | 成功（exit 0） |
| 21 | `fix/version-table-classpath` | `6e8b3f193d1b3ada0d7ffedc7d801446d11ad35f` | exit 0（是 `origin/main` 的祖先） | #1285（MERGED） | 2026-12-21 | 成功（exit 0） |
| 22 | `fix/version-table-sc003` | `d7a616480f2d4a753c9eedede5bea1d063771b76` | exit 0（是 `origin/main` 的祖先） | #1287（MERGED） | 2026-12-21 | 成功（exit 0） |
| 23 | `fix/view-patches-single-pipeline` | `9b2d651a92925082851b04ced7c0820956a344ea` | exit 0（是 `origin/main` 的祖先） | #1273（MERGED） | 2026-12-21 | 成功（exit 0） |
| 24 | `freeze/ratchet-00fcfdb0` | `58f3a73b40ff97734569898d482fced64f149d2c` | exit 0（是 `origin/main` 的祖先） | #1301（MERGED） | 2026-12-21 | 成功（exit 0） |
| 25 | `lane/l3-member-projection` | `22329da5fea20dcf014d1d5047229014370986e9` | exit 0（是 `origin/main` 的祖先） | #1303（MERGED） | 2026-12-21 | 成功（exit 0） |
| 26 | `lane/l3-member-projection-followup` | `75a87c845156c564830714df6c61cba4616c827d` | exit 0（是 `origin/main` 的祖先） | #1304（MERGED） | 2026-12-21 | 成功（exit 0） |
| 27 | `layer/L4-plugin-verdict-plan` | `811e920840f24152c9423394e29ec4209962b358` | exit 0（是 `origin/main` 的祖先） | #1281（MERGED）、#1283（MERGED） | 2026-12-21 | 成功（exit 0） |
| 28 | `revert/temporarily-drop-ingredient-shims` | `fad15fcea56398e785e8ba45d4f7cbb1cbfd56c2` | exit 0（是 `origin/main` 的祖先） | #1284（MERGED） | 2026-12-21 | 成功（exit 0） |
| 29 | `shim/fluid-type-registry` | `69c8bcd76fb6a8210bd4e6877bb15fc5ebc8819d` | exit 0（是 `origin/main` 的祖先） | #1289（MERGED） | 2026-12-21 | 成功（exit 0） |
| 30 | `shim/forge-ingredient-set` | `21d327a233fff6d52aed5ddbba836a2ac54a41c9` | exit 0（是 `origin/main` 的祖先） | #1290（MERGED） | 2026-12-21 | 成功（exit 0） |
| 31 | `shim/forge-interface-injection` | `e5c06a5c4286b85fbb67265afa50c0fb78f4cdb7` | exit 0（是 `origin/main` 的祖先） | #1275（MERGED） | 2026-12-21 | 成功（exit 0） |
| 32 | `shim/internal-api-face` | `ba1d1ed1d813705ed9a7021a990c0e926716eaf2` | exit 0（是 `origin/main` 的祖先） | #1280（MERGED） | 2026-12-21 | 成功（exit 0） |

全部 32 条删除命令退出码均为 `0`，删除后 `git ls-remote --heads origin` 由 **64** 条降为 **32** 条。

## 跳过清单（31 条，保留不动）

这些分支**不满足**上面第 1 条：它们的 tip 不在 `origin/main` 的祖先链上，`git merge-base --is-ancestor` 返回非零。
原因分两类，都按要求原样记下，一条都没删：

- **开着的 PR 的 head**：#1262 → `fix/audit-24-high-closeout`（删掉它会让开着的 PR 失去 head 分支）。
- **有提交不在 `main` 上**：tips 未被证明在祖先链上，**证明不了就不删**。

「`git cherry` 等价/未等价」是补充观测，不是删除依据：它按补丁等价性（squash 合并会命中等价）统计
「不在 `main` 的提交」里有几条在 `main` 有等价补丁。合并提交不计入 `git cherry`，所以 `0 / 0` 只表示
「多出来的那条是合并提交」，**不等于已证明并入**——这一类一律留待人工确认，本次同样一条没删。

| 分支 | tip sha | `merge-base --is-ancestor` | 不在 `main` 上的提交数 | `git cherry` 等价/未等价 | 对应 PR | 保留理由 |
| --- | --- | --- | --- | --- | --- | --- |
| `audit/completeness` | `7b42ea3e1cca15dc8b781ec18e7c7ccbe4e9306e` | 非零 | 4 | 0 / 4 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `audit/hidden-errors` | `58ba74b84352c8a2b55dfcfdfd06e3bc013c3642` | 非零 | 3 | 0 / 3 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `b1a/p0-4-p0-5` | `452bb9e0251be631108b1dcae5b857020719aba9` | 非零 | 1 | 0 / 1 | #1152（MERGED） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `chore/handoffs-prose-and-gate` | `28f8896190d951767d908b949ee1813ed6992078` | 非零 | 1 | 0 / 1 | #1255（CLOSED） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `docs/readme-status-and-readability` | `aa28c2f3cb06d70a40ab085160763afe8182c284` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `feat/c-bucket-plain-logs` | `bb2e43db0d9eef0b4a2816bde192a81a1428ba52` | 非零 | 2 | 0 / 2 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `feat/early-intervention` | `baa47036421e95085509fec799993d28c7bf3a3c` | 非零 | 1 | 0 / 0 | #1278（MERGED） | tip 非 `main` 祖先；`git cherry` 无未等价提交（剩余为合并提交）→ 疑似已并入，待人工确认，本次不删 |
| `feat/environment-kind` | `4e5f9132da2277317b9f51286f79e051b6f1fde9` | 非零 | 1 | 1 / 0 | #1246（CLOSED） | tip 非 `main` 祖先；`git cherry` 无未等价提交（剩余为合并提交）→ 疑似已并入，待人工确认，本次不删 |
| `feat/frozen-surface-add-vs-modify` | `b20a8cac4f0f90cb116e93aa876d8abc0d54075c` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `fix/L4-intrinsic-self-merge` | `9a1715274769fd74918d2d79153eb6c0b04ca952` | 非零 | 2 | 0 / 2 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `fix/adapter-removal-table-guards` | `36cfb9ec4e5aedd97ab1046cb5aa0c8d7e147128` | 非零 | 1 | 0 / 1 | #1225（CLOSED） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `fix/audit-24-high-closeout` | `7ae588312931334fd71bf408ba5ffd93d8e4c7d5` | 非零 | 2 | 0 / 2 | #1262（OPEN） | 开着的 PR #1262 的 head 分支 |
| `fix/chunk-fixtures-no-commons` | `4b884ccb2bb8b7fc84c524d26475245746d87d0b` | 非零 | 1 | 1 / 0 | #1123（MERGED） | tip 非 `main` 祖先；`git cherry` 无未等价提交（剩余为合并提交）→ 疑似已并入，待人工确认，本次不删 |
| `fix/fml-container-type` | `1ba3ad4bb488e57805f5fb2920c3e4be2bc0b903` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `fix/hook-target-names` | `a65005b505dfa57d1a142707b40074e12ab982d6` | 非零 | 1 | 0 / 1 | #1121（MERGED） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `fix/l6-sandbox-no-cygpath-dep` | `43b6a5acc9eb4623ccfce31a8bf26caceee0b381` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `fix/log4j-strings-real` | `656350733ab106f128606f7e1a2a1030f70b842d` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `fix/skip-debt-paydown` | `0e2efb427e7b354a3afde40e50b77f4fcc1eb165` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `freeze/six-files-043ed53e` | `f7b2cfa83386af809dee5e207c81a950dc0af32e` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `freeze/six-files-63c34d32` | `8e530e42c470d914e05a5fb611ce91bf2d28007c` | 非零 | 2 | 0 / 2 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `freeze/six-files-f82d5a75` | `bb9725637fbf652be35d2c886e2d51c9df8fefe4` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `h10/canharvest-delegate` | `9a59ac4425932fa4a6123c2ae16d3e9a7c65dd0e` | 非零 | 1 | 0 / 1 | #1078（CLOSED） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `l1/listener-failed` | `8970d197af55be0a1bad34978da9496d342f38ae` | 非零 | 1 | 0 / 1 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `l2/undeclared-form-wiring` | `963fb7c39472fb8e6850fe357332594b273d6105` | 非零 | 3 | 0 / 3 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `l5/arbitration-before-plan` | `d990df09298f69f08bf65b40c14014a52837ea2e` | 非零 | 5 | 0 / 3 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `l5/format-prompt-install-2` | `c1273fdd695c81c1ffafdf820c1e0e3c75bb5596` | 非零 | 15 | 0 / 12 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `l5/lifecycle-alias` | `58eea60a187292857dc3df91569d165d67f7e1ad` | 非零 | 3 | 0 / 3 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `lane/b/configured-model-builder` | `81f74d368bf365efccd8316ccbfcd5009edd739f` | 非零 | 4 | 0 / 4 | #891（CLOSED） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `layer/L2-convert-r2` | `5388d033df157b1bd46575dbf053c059286de96b` | 非零 | 2 | 0 / 2 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `layer/L4-accessor-invoker-r2` | `57f64f35d9cba52facba9746db897b294bf5acfa` | 非零 | 6 | 0 / 6 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |
| `layer/forge-client-api` | `e1c553e76c70447de729c3c763fed7e2f40bd5b2` | 非零 | 12 | 0 / 12 | 无（未找到以该分支为 head 的 PR） | tip 非 `main` 祖先（含未并入提交），未证明即不删 |

## 备份（删除之前完成）

删除前对**全仓所有 refs**做了 bundle 备份，放在 E 盘（C 盘不留副本）：

```
路径   : E:\CapyData\.capy\backups\unimute-20261221-1348.bundle
大小   : 196,803,057 字节（约 187.7 MiB）
sha256 : 16b14cd98f1730e8178af6d6124d66c1228f3f328010ce5493a94c7c0739065f
生成   : git bundle create <bundle> --all
校验   : git bundle verify <bundle>  →  "The bundle records a complete history."
```

同目录留了 `unimute-20261221-1348.bundle.sha256` 与 `unimute-20261221-1348.bundle.verify.txt`。
需要恢复某个被删分支时：

```bash
git fetch E:/CapyData/.capy/backups/unimute-20261221-1348.bundle 'refs/heads/<branch>:refs/heads/<branch>'
```

## 前后对照

| 项 | 删除前 | 删除后 |
| --- | --- | --- |
| 远端分支数（`git ls-remote --heads origin \| wc -l`） | 64 | 32 |
| 其中 tip 是 `origin/main` 祖先 | 33（含 `main`） | 1（只剩 `main`） |
| 删除的分支 | — | 32 |
| 跳过（未证明/开着 PR） | — | 31 |
| `origin/main` tip | `2d56889a1`（开工时） | 本记录表的提交（fast-forward 追加，未 force-push） |
| PR / issue / tag | 1305 / 3 / 0 | 一条未删（1305 PR、3 issue、0 tag 全在） |

关于 `main` 的说明（避免误读上表）：本线程对 `main` 的改动**只有新增 `docs/pr-archive.md` 一个文件**，
全部是 fast-forward 追加，没有 force-push、没有重写历史。`main` 在这段时间里一直有别的线程在推进
（本线程开工到收尾之间就发生了多次，含文档与源码改动），所以**不要拿「今天的 `main` tip」与上表核对**。
核对本线程那几笔请点对点看提交本身，与时间无关：

```bash
git log --oneline --first-parent -- docs/pr-archive.md   # 本记录表的每一条都只动这一个文件
git show --stat <该笔 sha>                               # 每笔都是 1 file changed，无 src/** 变更
```

已知的三笔：`ccf251c1d`（记录表本体 +138 行）、`82273322b`（前后对照订正 +6/−1）、以及本段落所在的订正笔。
