# 两面读数 · main @ 00ca57a8（2026-12-14）

同一 head 派两发，**互不替代**：

| 面 | run | 结论 | 产物 |
| --- | --- | --- | --- |
| 装载面 + 落地面（45 件真实制品） | `49401038955` | completed/success | `load-side-acceptance-00ca57a8…`（含 `two-face/`、`runs/*/unimute-report.json`、逐件 `logs/*.detail.txt`） |
| 沙箱面（`mods=none`，只验启动链路） | `49401064278` | completed/success | `unimute-report-49401064278`、`sandbox-logs-49401064278` |

## 同源凭据（不是注释，是断言）

- `head` = `00ca57a83031626d55d06df0ad1be8edab4cf8ed`
- `evidence.corpus` = `67d2c5442334b185c3467f45eba09992054fc1dc5eb628e0d6bf3ad088bf5f73`（artifacts=45）
- `evidence.dist` = `340fd292b8255b6fac866081416671cec8a1d23d9fa647e1ed24c84a1dce8fe7`
- `evidence.namespace` = fed=45（判据 `scripts/lib/artifact-namespace.sh`）
- 输入 sha256（表 B 全部由此算出，无一栏手写）：
  - `summary-load.tsv` = `cec5f39dd333f799a647b53cd376fd0e06826e069b15c870e18fd7c48303b721`
  - 逐件明细目录 `load-side/logs` = `da8a5fbfca3f3b64e69d4f9e0842dd922d9649350e58cd5dc03cd0cca8a1d4a5`
  - 逐件报表目录 `load-side/runs`（45 份 `unimute-report.json`，含 `clientDeclarations`）= `50f63b157758e3bc3adf0a2e07eab0615cbe8d93724cb2b4abd8327253f6a135`
  - 沙箱 `unimute-report.json` = `c8ce386889ffb2643fb809a62b1e4dbe8b8093b25f3c3ee7ca43cdcb9277e514`
- 生成命令原文（复制即可复算；目录摘要用相对名，换机器不变）：

```bash
# 计划面 × 装载面（CI 当场产出，45 件）
bash scripts/two-face-table.sh --plan <judge-summary.tsv> --load build/load-side/summary-load.tsv --dist <loader-dist> --out build/two-face

# 装载面逐件 + 按码 + 落地面（本文件表 B 与同名 .tsv 的来源；两次运行逐字节相同）
bash scripts/two-face-report.sh --summary <load-side>/summary-load.tsv --details <load-side>/logs --report <load-side>/runs --run-id 49401038955 --head 00ca57a83031626d55d06df0ad1be8edab4cf8ed --out handoffs/two-face-reading-00ca57a8.tsv
```

## 表 A：计划面 vs 装载面（45 件）

逐行从 run 产物 `two-face/per-artifact.tsv`（sha256 `fd527108647179548dccec6529b8d63eb9d0232dedde68d3b5ef791f1218b327`）搬运，未手改、未重排；原表另存 `handoffs/two-face-reading-00ca57a8-per-artifact.tsv`。`two-face.md` 的 sha256 = `01a2032c86a3edc9f2dab98a5372f8a79cdc92300c98d334620643d9db5bb44b`。

| 件 | 计划面 | 装载面 | partial-report-artifacts | gap-detail-lines | 首条缺口码 | namespace |
| --- | --- | --- | --- | --- | --- | --- |
| `BadOptimizations-3.0.1-1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 2 | LOADER_FAMILY_AMBIGUOUS | mojmap |
| `Botania-1.20.1-456-FABRIC.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `FarmersDelight-1.20.1-1.3.4.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 131 | EVENT_UNMAPPED | mojmap |
| `Jade-1.20.1-Forge-11.13.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | mojmap |
| `Patchouli-1.20.1-85-FABRIC.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 4 | EVENT_UNMAPPED | intermediary |
| `Patchouli-1.20.1-85-FORGE.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 12 | EVENT_UNMAPPED | mojmap |
| `Placebo-1.20.1-8.6.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 18 | EVENT_UNMAPPED | mojmap |
| `PuzzlesLib-v8.1.36-1.20.1-Forge.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 13 | EVENT_UNMAPPED | mojmap |
| `Steam_Rails-1.7.3+forge-mc1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap |
| `True_POWER_of_Maid-1.20.1-1.2.3.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap |
| `appleskin-fabric-mc1.20.1-2.5.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 3 | NESTED_JAR_UNSUPPORTED | intermediary |
| `architectury-9.2.14-fabric.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `architectury-9.2.14-forge.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 124 | EVENT_UNMAPPED | mojmap |
| `balm-forge-1.20.1-7.3.44.jar` | PLAN_OK | **PARTIAL_LOAD** | 2 | 15 | EVENT_UNMAPPED | mojmap |
| `c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 11 | 0 | - | intermediary |
| `cloth-config-11.1.136-forge.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 0 | - | mojmap |
| `continuity-3.0.0+1.20.1.forge.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | mojmap |
| `create-1.20.1-6.0.8.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 259 | EVENT_UNMAPPED | mojmap |
| `create-fabric-6.0.8.1+build.1744-mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 20 | 89 | ARG_TRANSFORM_UNIMPLEMENTED | intermediary |
| `createaddition-fabric+1.20.1-1.3.4.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary |
| `curios-forge-5.14.1+1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 20 | EVENT_UNMAPPED | mojmap |
| `embeddium-0.3.31+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 17 | EVENT_UNMAPPED | mojmap |
| `entityculling-forge-1.12.2-mc1.20.1.jar` | PLAN_PARTIAL | **REFUSED** | - | - | - | mojmap |
| `fabric-api-0.92.12+1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 44 | 74 | EVENT_UNMAPPED | intermediary |
| `fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar` | PLAN_PARTIAL | **PASS** | 0 | 0 | - | intermediary |
| `geckolib-fabric-1.20.1-4.8.6.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `geckolib-forge-1.20.1-4.8.6.jar` | PLAN_OK | **PARTIAL_LOAD** | 1 | 8 | EVENT_UNMAPPED | mojmap |
| `indium-1.0.36+mc1.20.1.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `iris-1.7.6+mc1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary |
| `jei-1.20.1-fabric-15.75.0.243.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `journeymap-forge-1.20.1-6.0.8.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 34 | EVENT_UNMAPPED | mojmap |
| `krypton-0.2.3.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | intermediary |
| `lithium-fabric-mc1.20.1-0.11.4.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 0 | - | intermediary |
| `modernfix-forge-5.28.9+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 11 | EVENT_UNMAPPED | mojmap |
| `modmenu-7.2.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 5 | 9 | EVENT_UNMAPPED | intermediary |
| `oculus-mc1.20.1-1.8.0.jar` | REFUSED_OURS | **PARTIAL_LOAD** | 1 | 1 | NESTED_LIBRARY_SKIPPED | mojmap |
| `sodium-extra-0.5.9+mc1.20.1.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | intermediary |
| `sodium-fabric-0.5.13+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 4 | 2 | CLIENT_UNMAPPED | intermediary |
| `solmaid-1.1.1-1.20.1.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap |
| `supplementaries-1.20-3.1.45-fabric.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | intermediary |
| `touhoulittlemaid-1.5.3-forge+mc1.20.1.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 1 | 211 | EVENT_UNMAPPED | mojmap |
| `trinkets-3.7.2.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 3 | 7 | EVENT_UNMAPPED | intermediary |
| `waystones-forge-1.20.1-14.1.21.jar` | REFUSED_MOD_DEFECT | **REFUSED** | - | - | - | mojmap |
| `xaerominimap-forge-1.20.1-26.6.0.jar` | PLAN_PARTIAL | **PARTIAL_LOAD** | 2 | 34 | EVENT_UNMAPPED | mojmap |
| `yet_another_config_lib_v3-3.6.6+1.20.1-fabric.jar` | REFUSED_MOD_DEPENDENCY | **REFUSED** | - | - | - | mojmap |

### 分组（原样）

- 计划面：`measured=45 PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 NOT_RUN=0 NOT_MEASURED=0`
- 装载面：`measured=45 PASS(load)=1 PARTIAL_LOAD=28 REFUSED=16 DID_NOT_RUN=0`
- 头条四行：`PASS(load)=1` / `PLAN_OK=4` / `DID_NOT_RUN=0（分母成立）load_rate=0.0222` / `DIVERGENT=4`

## 表 B：装载面按码 + 落地面（本脚本算出）

完整表见 `handoffs/two-face-reading-00ca57a8.tsv`（两次运行 `cmp` 逐字节相同）。要点：

- 按码前四（本发）：`EVENT_UNMAPPED 542` / `CLIENT_UNMAPPED 456`（CR002,CR003,CR005）/ `REGISTRY_UNMAPPED 65` / `NESTED_JAR_UNSUPPORTED 18`。
- 自洽校验：`gap-lines(summary 第 4 列之和)=1098` == `kind=GAP(detail 行数)=1098` → `OK`。
- 落地面：`report-files=45 report-artifacts=183 report-jars=45`。
- **客户端声明两列**：`client-jars=45 client-mods=166 absent-jars=0 checked=166 unchecked=0 mismatched=0`
  —— 166 条 `clientDeclarations.mods[]` 全部与逐件 stdout 的 `client declarations mod=…` 行逐字对上。
  这两列直接取自 json 的那个对象（不重算），`N/A(unscanned)` 与 `closure` 四态原样透出，例如
  `create=299` / `create=partial,nested-unscanned=4`、`flywheel=N/A(unscanned)` / `flywheel=unscanned`。

## 沙箱面（`mods=none`，只证启动链路，不当装载面通过）

```
SANDBOX_VERDICT verdict=RAN_HANDOVER judgement=goal elapsed=99s stop=goal crash_source=none exit=6 child_exit=none progress_steps=12 main_exceptions=0 refusal=none atlas=12 spawn=63 tick_lines=0 brand_leaks=0 brand_surface=46
SANDBOX_EVIDENCE verdict=pass machine=cloud ok=4/4 other-exception=3
JUDGEMENT goal 判决行=STOP_GOAL reached=world-ticks:20 ticks=2397 after=98s note=进世界并累计走够 20 个客户端刻之后主动停；停点之后的运行（更多刻/帧、世界内后续阶段）本次未观察
```

报表原文（这一版 `phase=shutdown`，且 `clientDeclarations` 键在、`mods` 为空——本发没装模组）：

```json
{
  "reportVersion" : 1,
  "run" : {
    "pid" : 4153,
    "jvmStartedAtMillis" : 1797284980170
  },
  "verdictCounts" : {
    "FULLY_EFFECTIVE" : 0,
    "PARTIALLY_EFFECTIVE" : 0,
    "REFUSED" : 0,
    "UNKNOWN" : 0
  },
  "codeCounts" : { },
  "artifacts" : [ ],
  "phase" : "shutdown",
  "clientDeclarations" : {
    "mods" : [ ]
  },
  "clauseGaps" : [ ]
}```

## 读表须知（四句，缺一不可）

1. **本发是哪组语料**：表 A/B 是 45 件真实制品整体装载（`corpus=67d2c5…`，`dist=340fd2…`）；沙箱那一发是 `mods=none`（`artifacts:[]`、`clientDeclarations.mods:[]`）。两种表**不许**并成一张，也不许拿沙箱的 `verdict=pass` 去替 45 件的装载面。
2. **逐件 ≠ 逐行**：`partial-report-artifacts`（件数）与 `gap-detail-lines`（行数）是两个分母；`partial-report-artifacts=44` 的 `fabric-api` 是**件**，`EVENT_UNMAPPED 542` 那类是**行**。两列不许互算，也不许相加。
3. **哪些栏是 `N/A`／`-` 及原因**：计划面判 `REFUSED_MOD_*` 的 15 件在装载面没有缺口读数（装载那一步根本没走到），落地面两列为 `-`；本发没有 `N/A(unscanned)` 栏，也没有 `N/A(absent-in-report)`（45 份报表全部带 `clientDeclarations` 键）；沙箱发 `artifacts:[]`，落地面记 `无行`（是「没有制品」，不是「零缺口」）。
4. **跨表只同 `digest` + 同 dist `sha256` 才算趋势**：本表 `head=00ca57a8`、`dist=340fd292…`；上一份权威表是 `head=51d154cb`、`dist=ced9129a…`，**两个 dist 不同，数字只作形态对照，不许相减**。本发 `gap-lines=1098`（上一份 1078，差 20），差异归到哪一件必须先按同一 dist 重跑才说得清。

## 这一轮修的读数缺陷（同 PR）

`scripts/two-face-report.sh` 新增 `clientDeclarations` 两列 + 与 stdout 逐字对账：不一致时逐条 `#CLIENTMISMATCH` 并 `exit≠0`；旧产物（无该键）记 `N/A(absent-in-report)` 不发散成 0。本机证伪：把 `create-1.20.1-6.0.8` 报表里 `flywheel` 的 `modelUnreferenced` 从 `N/A(unscanned)` 改成 `0` → `mismatched=1`、`#CLIENTMISMATCH … json=0 stdout=N/A(unscanned)`、`rc=1`。
