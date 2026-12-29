# 45 件真实制品重跑读数（run45-r7，2026-12-29）

- **基线**：`main` @ `e21d99c12`（CI run 52430100050 已绿）。
- **语料**：45 件真实下载模组（`scripts/corpus-1201.tsv` 登记，下载来源 Modrinth；逐件 sha256/sha512 由
  `bash scripts/fetch-mc-corpus.sh --ledger-only --into C:/Users/Administrator/.capy/work/corpus1201` 核对，
  `MC_CORPUS ok count=45`，ledger fingerprint `9146244115cf0f57122173d0ffa482b3f4fa35b5`）。
  这是样本读数，不是全网通过率。
- **发行件**：`build/loader-dist`（`unimute-loader.jar` sha256 `ee81c8704dfaf5609244440339c024fca2d3943f0a221dcf8c1959d0182abfda`，
  deps=10，`official-mojmap-intermediary-d725f882.tiny` sha256 `d725f882fa627d7353354fe208ba577b11edb6dd306a3f5c1f9c22b96f010176`）。
- **命令**：`bash docs/acceptance/run-45.sh --dist <M>/build/loader-dist --libraries D:/Minecraft/meta/libraries
  --host <M>/build/mojang-inputs/artifacts/1.20.1/client.jar --mappings <M>/build/loader-dist/official-mojmap-intermediary-d725f882.tiny
  --version-json <M>/build/mojang-inputs/artifacts/1.20.1/version.json --corpus C:/Users/Administrator/.capy/work/corpus1201
  --closure C:/Users/Administrator/.capy/work/patches/companions-45.tsv --out C:/Users/Administrator/.capy/work/run45-r7 --timeout 240`
- **实证口径**：逐件一个 JVM，串行；跑完 `./gradlew --stop` 后 java 进程 0。未改 `contracts/**`、`schema/**`。

## 一、总览（真实下载模组，45 件）

| 判决 | 件数 | 说明 |
| --- | --- | --- |
| `pass`（verdict=PASS） | 3 | 其中 **真通过（check-true-pass 机检）= 1**：cloth-config-11.1.136-forge；另两件（geckolib-forge、Patchouli-85-FORGE）判决 PASS 但 DEBT / 注入拒绝仍计（见下） |
| 有缺口（gaps） | 7 | oculus、sodium-fabric、krypton、architectury-forge、fabric-language-kotlin、Jade、Placebo |
| 被拒（refused） | 34 | 见首码聚类 |
| 崩溃（crashed） | 1 | create-fabric-6.0.8.1（exit=3，`[INTERNAL_DEFECT]`，`TRACE_INVALID`，`LoaderMain.requireSelfConsistentTrace`） |

旧读数 `run45-final3`：pass 2 / gaps 4 / refused 32 / crashed 7；严格真通过同为 1（cloth-config-11.1.136-forge）。

## 二、被拒件按首码聚类（34 件）

| 首码 | 件数 |
| --- | --- |
| `DEPENDENCY_MISSING` | 9 |
| `SHIM_MEMBER_UNIMPLEMENTED` | 5 |
| `MIXIN_REQUIRED_TARGET_UNRESOLVED` | 5 |
| `MOD_CLASS_LINK_FAILED` | 5 |
| `MOD_CLASS_INIT_FAILED` | 3 |
| `MOD_CLASS_UNRESOLVED` | 2 |
| `ENTRYPOINT_INVOCATION_FAILED` | 2 |
| `ENTRYPOINT_UNEXPECTED_FAILURE` | 1 |
| `MIXIN_SLOT_EXCLUSIVE_CONFLICT` | 1 |
| `EVENT_DISPATCH_FAILED` | 1 |

崩溃件（1）：`create-fabric-6.0.8.1+build.1744-mc1.20.1` → `IllegalStateException / TRACE_INVALID`
（`LoaderMain.requireSelfConsistentTrace(LoaderMain.java:1590)`）。

## 三、逐件与 `run45-final3` 对比

45 件中 **14 件有变化**：

| 件 | 旧 | 新 | 判定 |
| --- | --- | --- | --- |
| solmaid-1.1.1 | crashed（ServiceConfigurationError） | refused（SHIM_MEMBER_UNIMPLEMENTED） | 变好 |
| oculus-1.8.0 | crashed（ServiceConfigurationError） | gaps | 变好 |
| sodium-fabric-0.5.13 | refused（SHIM_MEMBER_UNIMPLEMENTED） | gaps | 变好 |
| geckolib-forge-4.8.6 | refused（SHIM_MEMBER_UNIMPLEMENTED） | pass（判决 PASS，仍 DEBT/注入拒绝 3 条，机检不算真通过） | 变好 |
| krypton-0.2.3 | refused（SHIM_MEMBER_UNIMPLEMENTED） | gaps | 变好 |
| Botania-1.20.1-456 | crashed（ServiceConfigurationError） | refused（MOD_CLASS_INIT_FAILED） | 变好 |
| continuity-3.0.0 | crashed（ServiceConfigurationError） | refused（MOD_CLASS_LINK_FAILED） | 变好 |
| curios-5.14.1 | crashed（ServiceConfigurationError） | refused（MOD_CLASS_INIT_FAILED） | 变好 |
| modmenu-7.2.2 | crashed（ServiceConfigurationError） | refused（SHIM_MEMBER_UNIMPLEMENTED） | 变好 |
| architectury-9.2.14-fabric | refused（SHIM_MEMBER_UNIMPLEMENTED） | refused（MOD_CLASS_LINK_FAILED） | 码变（仍拒） |
| balm-forge-7.3.44 | refused（SHIM_MEMBER_UNIMPLEMENTED） | refused（MOD_CLASS_INIT_FAILED） | 码变（仍拒） |
| entityculling-forge-1.12.2 | refused（SHIM_MEMBER_UNIMPLEMENTED） | refused（ENTRYPOINT_INVOCATION_FAILED） | 码变（仍拒） |
| fabric-api-0.92.12 | refused（SHIM_MEMBER_UNIMPLEMENTED） | refused（MOD_CLASS_LINK_FAILED） | 码变（仍拒） |
| geckolib-fabric-4.8.6 | refused（SHIM_MEMBER_UNIMPLEMENTED） | refused（MOD_CLASS_LINK_FAILED） | 码变（仍拒） |

其余 31 件逐件判决与首码不变。崩溃件从 7 降到 1（仅剩 create-fabric）；`SHIM_MEMBER_UNIMPLEMENTED` 从 11 降到 5。
两件 `pass` 判决但非真通过：geckolib-forge-4.8.6（`DEBT_PRESENT, INJECTION_REFUSED`，injection refused=3）、
Patchouli-1.20.1-85-FORGE（`DEBT_PRESENT, INJECTION_REFUSED`，injection refused=16）。

## 四、重跑备注

- `krypton-0.2.3` 的首轮结果被一次误杀中断（exit=127），已用 `--only krypton-0.2.3.jar` 单独重跑（exit=0，gaps，61s）并合并回 `run45-r7` 读数。
- 逐件用时合计约 2233 秒（不含重跑）。
