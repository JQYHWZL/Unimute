# 语料配套：声明 `REQUIRED fabric-api` 的制品必须与 `fabric-api` 同组（需求，交 UNIM-159 落）

**背景（用户 2026-12-13 口径）**：`fabric-api` **不再是平台身份**。`DependencyGraph.java:184` 把 `fabric-api` / `fabric`
从 `PLATFORM_IDENTITIES` 撤掉——原因：Fabric API 由 `fabric-api` 那个独立模组提供，我们不再替它垫类。
撤掉后，**声明 `REQUIRED fabric-api` 而集合里没有它的制品会按依赖缺失被拒**，这是正确行为。

**推论**：验收语料必须配套。否则那些制品被拒是**语料缺件**，不是产品问题——绝不能把它报成通过率下降。

## 1. 规则（判据）

1. 任何一组（`all` / `maid` / `create` / `render` / `overall` / `overall-family-dedup`）里，只要**有一件制品在
   `fabric.mod.json` 的 `depends` 里声明了 `fabric-api`**，该组的装载集合**必须同时放入**
   `fabric-api-0.92.12+1.20.1.jar`（语料里已有这份）。
2. 报表必须单列一栏 **`fabric-api-staged=yes|no`**（按组），与该组的 `total` 并列。
3. `fabric-api-staged=no` 时，该组任何"通过率下降/缺口变多"的读数**必须同屏带一句**：
   「**语料未含 fabric-api，该组读点不可比**」。
4. `fabric-api` 这份制品**本身仍算一件制品**（进分母）；family-dedup 规则不得把它当重复件丢掉。

## 2. 需要配套的制品（45 件里声明 `REQUIRED fabric-api` 的 9 件，原文区间）

| 制品 | 声明 |
| --- | --- |
| `Botania-1.20.1-456-FABRIC.jar` | `fabric-api` `>=0.92` |
| `appleskin-fabric-mc1.20.1-2.5.2.jar` | `fabric-api` `*` |
| `architectury-9.2.14-fabric.jar` | `fabric-api` `>=0.66.0` |
| `continuity-3.0.0+1.20.1.forge.jar` | `fabric-api` `>=0.89.0`（Forge 制品，但带 fabric 面描述符） |
| `create-fabric-6.0.8.1+build.1744-mc1.20.1.jar` | `fabric-api` `>=0.92.6+1.20.1` |
| `geckolib-fabric-1.20.1-4.8.6.jar` | `fabric-api` `>=0.92.0+1.20.1` |
| `jei-1.20.1-fabric-15.75.0.243.jar` | `fabric-api` `>=0.92.11+1.20.1` |
| `sodium-extra-0.5.9+mc1.20.1.jar` | `fabric-api` `*` |
| `yet_another_config_lib_v3-3.6.6+1.20.1-fabric.jar` | `fabric-api` `>=0.92.0+1.20.1` |

（另有 6 件**提到** `fabric` 但不在 `depends` 的 `fabric-api` 键上：`Patchouli-FABRIC`、`iris`、`sodium-fabric`、
`supplementaries-fabric`、`trinkets`、`fabric-language-kotlin`——它们不触发本规则，但补进 `fabric-api` 不影响判决。）

## 3. 落点（UNIM-159，`scripts/**`）

| 位置 | 改什么 |
| --- | --- |
| `scripts/acceptance-run.sh` 的 `stage()` 选择逻辑 | 组内命中上面 9 件之一时，额外 stage `fabric-api-0.92.12+1.20.1.jar`（若语料里有）；把 `fabric-api-staged` 写进 `<group>/README.txt` 与 `ACCEPTANCE_BATCH` 行 |
| `scripts/acceptance-ci-report.sh` | 报表加 `fabric-api-staged=` 栏；`no` 时附上面那句「读点不可比」 |
| `scripts/load-side-acceptance.sh` | 装载面同一组也要放入该 jar（两面同源） |

**不要做的**：不许把 `fabric-api` 重新塞回 `PLATFORM_IDENTITIES`；不许在缺件时"忽略该依赖"——缺件就是语料问题，报出来。

## 4. 过渡期口径（在落地之前）

在 `fabric-api-staged` 栏出现之前，任何组读数（含 CI 的 `load-side-acceptance` 与 `batch-acceptance`）若要对外引用，
必须带一句「**语料未含 fabric-api，该组读点不可比**」；`all` 组本身含该 jar，不受影响。
