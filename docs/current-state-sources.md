# README 里每个数字的出处

这份文件回答一个问题：`README.md` 里写的数，是在哪棵树上、用哪条命令、读哪个文件得到的。
规矩只有一条：**写不出命令的数不进 README**；写得出但这次没重跑的，标「按 sha 记录」，并给出 sha。

所有命令都在仓库根目录执行，本机不跑 gradle。

## 一、版本线

```bash
# versionLines / knownVersions / minecraftVersions 三个数对不对齐
python -c "
import json
d=json.load(open('contracts/version-identity.json',encoding='utf-8'))
print('knownVersions', d['identities'][0]['knownVersions'])
print('versionLines', [r['version'] for r in d['versionLines']['rows']])
print('minecraftVersions', [r['version'] for r in d['minecraftVersions']['rows']])
"
# knownVersions ['1.20.1','1.21.1','26.1','26.3-snapshot-2']
# versionLines ['1.21.1','26.3-snapshot-2'] / minecraftVersions 同四个号

# 版本表登记与落盘：manifest 54 条，磁盘 3 张，51 条带 absent
cd libs/version-tables && python -c "
import json,os
m=json.load(open('manifest.json',encoding='utf-8'))
t=m['tables']
print('registered',len(t))
print('shipped',[x['version'] for x in t if os.path.exists(x['path'])])
print('absent-key',sum(1 for x in t if 'absent' in x))
"

# 映射表：6 张（official-mojmap-intermediary / official-srg / mojmap-intermediary /
# mojmap-srg / srg-intermediary / yarn-intermediary），都是 1.20.1 那一条线用的
ls libs/maps/*.tiny
find libs/version-tables/1.21.1/maps -name '*.tiny'   # 3 张，1.21.1

# 宿主索引产物清单：两条都是 1.21.1、index.kind=SKELETON（键里带点，必须按字符串取）
python -c "
import json
d=json.load(open('libs/version-tables/host-jars.json',encoding='utf-8'))
print([(h['version'], h.get('index.kind'), h.get('source.classes')) for h in d['hostJars']])
"
# [('1.21.1','SKELETON','8269'), ('1.21.1','SKELETON','8269')]

# 符号表：三份随仓，各类数与成员数以各自 provenance 里的 scope 行为准
# （此前 README 写的「32979 行类」对不上任何一份 provenance，已改成这里能算出来的数）
python - <<'PY'
import json,glob
for p in sorted(glob.glob('src/main/resources/symtab/*.provenance.json')):
    d=json.load(open(p,encoding='utf-8')); s=d['scope']
    print(d['version'], 'scannedClasses', s['scannedClasses'], 'scannedMembers', s['scannedMembers'])
PY
# 1.20.1 7436 / 96612 · 1.21.1 8269 / 111338 · 26.3-snapshot-2 11028 / 145697

# 产品真能服务的版本（classpath 上的档案索引）
cat src/main/resources/dev/unimute/version/profiles/index.json
```

「1.20.1 的宿主索引不落地」的依据是装载完成点自己从宿主 jar 现建：
`src/main/java/dev/unimute/host/LoaderMain.java:680`（`JarInjectionTargetRegistry.fromHostJar`）。

## 二、能力现状（P0 五条与能力范围）

```bash
# P0-1 唯一性：计划期照实写 not-collected，判定挪到入口点之后的运行期读回
sed -n '1082,1095p' src/main/java/dev/unimute/host/LoaderPipeline.java   # FactSheet.collected / notCollected
sed -n '20,45p'  src/main/java/dev/unimute/host/RegistrationUniqueness.java  # uniqueness.facts=… state=collected
grep -n "RegistryReadback" src/main/java/dev/unimute/host/HostRunner.java | head -5

# P0-2 装载顺序第 1 档有了实现与摘要行
grep -n "registersIntoVanillaRegistry\|load-order tier1" src/main/java/dev/unimute/host/LoadOrderFacts.java

# P0-3 返回值强转：一个判据、两处消费
grep -rln "ReturnConversion" src/main/java/dev/unimute/inject/

# P0-4 映射表随包：清单 + 资源 + jar 检查（一只 jar 一份判据，三只产物各核一次）
grep -n "generateMapsManifest\|unimute-maps.properties\|verifyShippedMaps\|verifyShippedArtifacts\|JAR_MAPS_COUNTS" build.gradle

# P0-5 Forge 系身份进了生产路径
grep -n "ForgeLineIdentity" src/main/java/dev/unimute/convert/LoaderClaims.java

# 事件投递：ForgeEventFactory 里 public static 且方法体里有 EVENT_BUS.post 的方法
# （一次性脚本，逻辑照抄：按花括号深度切方法体，再在 src/main/java 别的文件里找调用方）
python "$HOME/.capy/work/readme-facts/ev.py" .
```

事件投递的读数（本次实跑）：投递方法 101 个、其中 24 个在别的文件里有调用方；
被投递的事件类型 92 个、其中 19 个至少有一条可达投递路径。
`host/PostedForgeEvents` 里的「我们真的投过」表 15 条、「我们不代投递」表 1 条。

垫片覆盖面两栏：

```bash
# 成员级：上行链路自带的棘轮基线（随 61861fb5b 按实测下调，2026-12-21）
grep -E '^(missing|extra)\.' libs/shim-surface/shim-surface-fill-baseline.txt
# missing.total=1503 / missing.open=917 / extra.total=290 / extra.open=75

# 类级：按上游 API 范围逐类核过（审计交接表，未入库）
python -c "
import csv,collections
rows=list(csv.DictReader(open(r'$HOME/.capy/artifacts/captain-p1knad/handoffs/UNIM-211/class-support-all.tsv',encoding='utf-8'),delimiter='\t'))
print(len(rows), collections.Counter(r['we_have'] for r in rows))
"
# 4615 {'no': 3517, 'yes': 1098}
```

访问放宽（AW）判定档：产出点在 `preflight/host/JarInjectionTargetRegistry.java:708`
（`accessOf(targetClass, member, AccessWidenerView.of(declarations))`）。
真实件上的读数按 `docs/known-gaps.md` G-19 的 sha 记录：`lithium.accesswidener` 30 条声明 → `WIDENED` 12、
`architectury.accessWidener` 366 条 → `WIDENED` 128，与「交出声明」的对照组 0 形成对照。本次没有重跑。

资源包监听器：

```bash
grep -n "implements class_3302" src/main/java/dev/unimute/host/builtin/ReloadListenerFanout.java
grep -n "ReloadListeners.addTo" src/main/java/dev/unimute/host/builtin/ResourceReloadDispatch.java
grep -rn "onResourceReload" src/main/java | wc -l   # 只有定义一处，产品 0 调用 → 服务端仍无派发点
```

## 三、45 个真实模组的判定结果分布

取自 CI，不是本机重算。README 现在引的是**最近一发**：运行 `50679421664`、提交 `2851425e2`（2026-12-21），
作业 `batch acceptance (plan face, not a required check)`（job `156384838211`）的原样输出行（同日更早一发
`50675480654` / `e238db745`、job `156374562734` 的数与它完全相同）：

```
ACCEPTANCE_BATCH group=all fabric-api-staged=yes total=45 PLAN_OK=4 PLAN_PARTIAL=39 REFUSED_OURS=0 REFUSED_MOD=0 DID_NOT_RUN=0 NOT_MEASURED=2 plan_ok_rate=0.0889(仅计划阶段，不是装载通过率)
```

同一作业随后红在**轧账**，原始两行：

```
对账：分组 measured 合计=43，整体 measured=43，清单件数=45 -> RECONCILE_FAILED（分组合计 / 整体 / 清单三者对不上）
REPORT_FAILED kind=reconcile detail=group-sum-mismatch-or-count-drift
```

两件 `NOT_MEASURED` 的件名从同一份作业日志里取（`gaps=0 exit=1`，即计划判定 PASS 但注入面没评估）：
`solmaid-1.1.1-1.20.1.jar`、`waystones-forge-1.20.1-14.1.21.jar`。7 件「结构性依赖（0 权重）」的名单也是同一段日志：

```bash
gh run view --job 156384838211 -R JQYHWZL/Unimute --log | grep -E 'ACCEPTANCE_BATCH|NOT_MEASURED|结构性依赖|RECONCILE|REPORT_FAILED'
```

**上一次轧账通过的一发**是运行 `50597380559`、提交 `19c9b230`（2026-12-20），作业结论 success，原样输出行：

```
ACCEPTANCE_BATCH group=all fabric-api-staged=yes total=45 PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 DID_NOT_RUN=0 NOT_MEASURED=0 plan_ok_rate=0.0889(仅计划阶段，不是装载通过率)
```

逐件的类别来自同一发的 `judge-summary-latest` 模组文件（`summary.tsv`，45 行）：

```bash
gh run download 50488326870 -n judge-summary-latest -D <dir>   # 该文件的 zip 里有同名条目，gh 直接解会报 file exists
gh api repos/JQYHWZL/Unimute/actions/artifacts/17309514971/zip > judge-summary.zip && unzip -q judge-summary.zip
python -c "
import csv,collections
rows=list(csv.DictReader(open('summary.tsv',encoding='utf-8'),delimiter='\t'))
print(collections.Counter(r['class'] for r in rows))
"
# PLAN_PARTIAL 25 / REFUSED_MOD_DEPENDENCY 8 / REFUSED_MOD_DEFECT 7 / PLAN_OK 4 / REFUSED_OURS 1
```

**那 7 件 `REFUSED_MOD_DEFECT` 的类别标签是错的**（2026-12-20 逐件解码，同一发 artifact `judge-summary-latest`）：

```bash
# 只看拒绝件：class 列与真正解码出来的码并排
python -c "
import csv
rows=list(csv.DictReader(open('summary.tsv',encoding='utf-8'),delimiter='	'))
for r in rows:
    if r['class'].startswith('REFUSED'):
        print(r['class'], '|', r['artifact'], '|', r['first-code'] or r['structural'])
"
# REFUSED_MOD_DEFECT  Steam_Rails… / createaddition… / True_POWER_of_Maid… / solmaid…
#                    supplementaries… / waystones… / iris…      → 七行都是 first-code=structural=DEPENDENCY_MISSING
# REFUSED_MOD_DEPENDENCY  Botania / architectury / continuity / geckolib / indium / jei / sodium-extra / yacl
```

也就是说：按码看，15 件整件拒绝**全部**是 `DEPENDENCY_MISSING`。`REFUSED_MOD_DEFECT` 这个类别是判分脚本把所有对不上的码归进空码那一类：
`scripts/judge-corpus.sh` 的 `classify()`（`:192-214`）对 `DEPENDENCY_MISSING` 本来会打 `REFUSED_MOD_DEPENDENCY`（`:204-206`），
但落在这 7 行上的 `code` 是空串，`case "$code"` 直接落到 `*) printf 'REFUSED_MOD_DEFECT'`（`:207`）。**这是判分脚本的缺陷，归脚本维护方**；
在它修好之前，README 只引用 CI 打印的五个类别，不给折算比率。

### 三之二、同一批 45 件的装载阶段（真装配，不启动游戏）

上面那一节是**转换阶段（计划阶段）**；装载阶段是同一发 CI 里的另一个作业，**两栏不许相加或相减**。
README 开头「两种读数」表第二行取自这里：

| 项 | 值 |
| --- | --- |
| run / head | `50669174444` / `bb8b6813c2628bec28ca8a015474aa4c2927d300`（2026-12-20T20:12Z，北京 2026-12-21 04:12） |
| 作业 | `load-side acceptance (assemble only, dispatch only, not a required check)`，job `156352456235`。这一发**作业结论是 failure**，红在同一份报表的轧账（`REPORT_FAILED kind=reconcile`，清单 45 vs measured 43），装载面本身四个数加起来正好 45 |
| 原样行（只抄数字） | `装载面分码分布：total=45 \| LOAD_OK=0 PARTIAL_LOAD=27 REFUSED=18 DID_NOT_RUN=0 NOT_MEASURED=0 other=0；partial-report-artifacts=27 件（债），gap-detail-lines=1137 行（GAP 明细），not-effective-lines=1794(18 件未测到)` |
| 读数 | 零缺口 **0** 件；进入运行期但带未生效明细 **27** 件；装配阶段被拒 **18** 件；合计 45（这一栏 45 件全测到） |
| 同源凭据（作业日志原文） | `COMPARABILITY corpus=45 manifest_sha256=65a19912a94d58bd17b089c64de73798020649dcd5eacdf153c6f26ae0244009 dist=build/loader-dist/unimute-loader.jar mappings=build/loader-dist/official-mojmap-intermediary-d725f882.tiny ns_plan=45 ns_load=45 missing=none` / `LOAD_SIDE_FABRIC_API needed=yes present=yes corpus-has-jar=yes` |
| 今天有没有新读数 | **没有。** 该作业已改成只在 `workflow_dispatch` 上跑（`ci.yml` 的 `load-side acceptance` 作业头部注释写明理由：它是最长的一件，实测 32.8 / 32.9 / 47.0 分钟），今日主干 `e238db745` 没派发过。`ci.yml` 的规矩是「要引用装载面读数写进文档/报表之前必须派一发新的」，本文引用的是最后一发的原样行，并写明它所在的 sha |
| 逐件明细 | 同一发 artifact `load-side-acceptance-bb8b6813c…` 里的 `load-side/summary-load.tsv`、`load-side/logs/*.detail.txt`、`load-side/injection-summary.txt`；`gh run download 50669174444 -R JQYHWZL/Unimute -n load-side-acceptance-bb8b6813c2628bec28ca8a015474aa4c2927d300 -D <目录>` |
| 上一次读数（不许相减） | `0 / 30 / 15`：run `50597380559` / head `19c9b230`（2026-12-20，作业 success）。再上一次是 `1 / 28 / 16`：run `49551657526` / head `e4fe5c49`（2026-12-15，测试模组清单 `67d2c544…`、`dist=a8b091…`）。三发之间的件数与清单 sha 各不相同，只并列、不相减 |
| 复算命令 | `bash scripts/load-side-acceptance.sh --corpus … --dist build/loader-dist --host … --mappings … --libraries … --out <目录>`，再按存档里的 `load-face-distribution.md` §4 的 `awk` 分类 |

装载阶段「进入运行期但带未生效明细」里还要分两档（存档里的 `load-face-distribution.md` §2）：未实现项在 `Kind.GAP` 明细里的（`gap-detail-lines>0`）与未实现项不在明细里的（`gap-detail-lines=0` 而 `not-effective-lines>0`）。两档都是还没实现的部分，不许合并成「部分可用」。本发 `partial-report-artifacts=27`、`gap-detail-lines=1137`，逐件分档要从 artifact 的 `summary-load.tsv` 逐行数，不在本机重算。

### 三之三、沙箱启动那一发是 `mods=none`（不装任何模组）

README 里凡是提到「沙箱启动」的地方，指的只有这一发，它**只证明启动链路**：

| 项 | 值 |
| --- | --- |
| run / head | `49551685264` / `e4fe5c49…`（2026-12-15，结论 success） |
| 报表原文 | `"artifacts" : [ ]`、`"clientDeclarations" : { "mods" : [ ] }`（`unimute-report-49551685264`） |
| 日志证据 | `SANDBOX_VERDICT verdict=RAN_HANDOVER judgement=goal … main_exceptions=0 atlas=12 spawn=35 brand_leaks=0` |
| 它能证明什么 | 1.20.1 在隔离目录里起得来、走到主循环（`verdict=RAN_HANDOVER`、`main_exceptions=0`、`atlas=12`、`spawn=35`）、没有模组时品牌不泄漏。**「谁拉起来的」写在这里**：该次作业用 `scripts/entry-jar.sh` 打出入口 jar，并以 `--entry-jar dist-entry.jar` 启动（作业日志 `UNIMUTE_BUILD … source=entry-jar id=1c7055ec69a3`）；它不证明模组入口点被执行 |
| 它不能证明什么 | **任何「模组能跑」的判断**；也不能替代上面 45 件的装载阶段读数——那一发一个模组都没装 |
| 原始读数 | 那一发 artifact 的 `mods=none` 读数；本机存档见 `two-face-reading-e4fe5c49.md` 的同一节 |

## 四、45 个玩家意外场景

读数在 `$HOME/.capy/artifacts/captain-p1knad/logs/robustness-final-merged/{table.txt,results.tsv}`：
被验加载器 jar sha256 `38f33d97…`，对应提交 `da843491c`（在 `main` 的祖先链上）。

```bash
python -c "
import collections
rows=[l.rstrip('\n').split('\t') for l in open('results.tsv',encoding='utf-8')]
print(len(rows), collections.Counter(r[3] for r in rows), 'crash', sum(1 for r in rows if r[6]=='yes'))
"
# 45 {'REFUSED': 18, 'PASS_GAPS': 15, 'USAGE': 6, '未取到': 3, 'KILLED': 2, 'NORUN': 1} crash 0
```

重跑命令：`bash scripts/robustness/run-all.sh --dist <loader-dist> --libraries … --host … --mappings … --corpus ~/.capy/work/corpus1201 --work <目录>`。
场景说明见 `docs/robustness-scenarios.md`。

## 五、构建与验证

```bash
grep -n "name: freeze" -A 3 .github/workflows/ci.yml          # freeze 只在 dispatch + reason 时跑
grep -n "Compile and static check" .github/workflows/ci.yml   # build 作业的第一道
gh run list --branch main --workflow ci --limit 5 --json headSha,conclusion
```

今天的读数：最近一次完成的 `main` 运行是 `50679421664`（`2851425e2`），`build` 作业红在**冒烟那一步**，不在编译、静态检查或测试
（`Compile and static check`、`Modifier parity`、`Test`、`Host index` 全 success）。冒烟那一步的原样行（job `156381368645`）：

```
assembly-line=static-member-patch skipped reason=no-demanded-members table-rows=16
run-verdict=PASS balm-forge-1.20.1-7.3.44.jar mods=balm,kuma_api units=1
LOADER_DIST_FAILED kind=skip-without-pass run-exit=1 verdict=PASS balm-forge-1.20.1-7.3.44.jar
```

上一发（`50675480654` / `e238db745`）在同一步骤红在 `kind=no-assembly-line run-exit=0`。两发的判据都在
`.github/workflows/ci.yml` 的 `Smoke:` 步里；产品那一边的产出点与合法结局见
`src/main/java/dev/unimute/host/patch/HostPatches.java:158`（`skipped reason=…` 与 `installed … donors=present` 是两种不同结局）。

**中间还有一发整发没起来**（这条要单独记，它不是红）：run `50678803920`（`fb19c06d8`）一个作业都没启动，
GitHub 的结论是「This run likely failed because of a workflow file issue」——`.github/workflows/ci.yml:780` 里一个
`0x01` 控制字符让整份工作流读不进去（`python -c "import yaml;yaml.safe_load(open(...))"` 在那一版上报
`unacceptable character #x0001`）。已由 `2851425e2` 改回 `\1` 并加 `WORKFLOW-YAML-INVALID` 检查规则。
**判读规矩**：`main` 红之前先看那一发的作业清单是不是空的；空的就是「没跑起来」，既不是通过也不是失败。

同一天的 `batch acceptance (plan face)` 作业红在报表轧账（见 §三）。取法：

```bash
gh run list --branch main --workflow ci --limit 12 --json databaseId,headSha,status,conclusion \
  --jq '.[] | select(.status=="completed") | "\(.databaseId) \(.headSha[0:10]) \(.conclusion)"' | head -3
gh run view <run_id> --json jobs --jq '.jobs[] | select(.name=="build") | .databaseId'
gh run view --job <job_id> --log-failed | grep -E "error:|\[SC0|FAILED" | head -10
```

## 六、身份红线（SC011 / CLS-033）

```bash
# 条款
python -c "
import json
for c in json.load(open('contracts/clauses.json',encoding='utf-8'))['clauses']:
    if c.get('id')=='CLS-033': print(c['title'])
"
# 规则本身与「不豁免」那一行
grep -n "SC011" src/main/java/dev/unimute/check/RuleId.java src/main/java/dev/unimute/check/RuleScanner.java | head -5
sed -n '127,131p' src/main/java/dev/unimute/check/RuleScanner.java          # SC001、SC005–SC011 一律不豁免
# 唯一合法形态：带指纹的数据表，今天 5 条
grep -c "new Entry(" src/main/java/dev/unimute/plan/ModIdentityBranch.java
python -c "
import re
s=open('src/main/java/dev/unimute/plan/ModIdentityBranch.java',encoding='utf-8').read()
print(re.findall(r'new Entry\(\s*\"([a-z_]+)\"', s))
"
```

条目必须四件齐：`modId`、`artifact`、`artifactSha256`（64 位小写十六进制）、`evidence`（≥ 32 字符的一段可复核证据）。
`SC011` 同时管两件事——匹配位置里的身份字面量（`==`/`equals`/`contains`/`get`/`Set`/`Map`/`switch case`）与条目四件齐备。

## 七、归因三桶与主仪表

```bash
# 折法只在一处；三条反虚低判据写在这个类的 javadoc 里
sed -n '1,60p' src/main/java/dev/unimute/failure/DashboardBucket.java
# 口径三条不变量（件数 = clean + 三桶；没判定结果不进分母；分母是全部已判定件）
sed -n '1,30p' src/main/java/dev/unimute/failure/DashboardCensus.java
# 产物里的逐件行与汇总行
grep -n "attrib=\|attrib-summary" src/main/java/dev/unimute/host/LoaderMain.java | head -5
# 一条命令算占比（只计件、不重判）
python tools/batchload/buckets.py <产物文件> [--json]
```

`tools/batchload/buckets.py` 的三种拒绝出数：缺 `attrib=` → 退出 3（未取到）；被拒或带缺口却 `attrib=none` → 4；
产物自述与实算不一致 → 5。分母为 0 写「未取到」，不写 0.0。

## 八、覆盖率口径与今天的读数

口径（可以从代码与产物里各自读到）：

```bash
# 成员翻译的自证行：请求数 / 翻出数 / 三条缺失分列（refmap-absent、refmap-nokey、srg-miss、mojmap-miss、not-covered）
sed -n '111,124p' src/main/java/dev/unimute/host/HostNamespaceTranslation.java
# 三条缺失分列的来源提交
git show --stat 4905da501 | head -12
```

**今天的读数不在本机重算的范围内。** README 里那几个数（6696 / 6842 / 97.87% / 42 件中 23 件 / 7604 / 无 refmap 4 件）
出自负责该线的读数；重算它需要一次**带注入阶段**的装载（自证行只在成员翻译真的走到时打印），
本机既没有可跑的 loader 发行件，也不跑 gradle，所以记「未取到」而不是在这里二次推算。
要重算：拿一发 `load-side acceptance` 的产物，把逐件 `injection member-projection requested=… translated=… via-refmap=…`
那一行按件求和——`requested` 是分母，`translated` 是分子，逐件比较是否相等得到「满命中」的件数。

我在本机试过一条看起来更省事的替代路径，记在这里免得下次再试：直接数测试模组集合里的 `*.refmap.json`
（先只数顶层得 1216 条 / 20 件，再递归进嵌套 jar 得 1347 条 / 21 件）。
那是 refmap 文件里登记的条目数，不是产品路径上「成员引用」的条数——两个数差一个数量级以上的原因，
是产品只在真的走到成员翻译时才计数。所以这两组不能互相校验，也不能拿它们替代上面那一栏。

## 九、`mods/` 的输入形态判定与分拣

七个形态、判据只看条目名与条目内容（不看扩展名），源在类注释里就是那张表：

```bash
sed -n '1,75p' src/main/java/dev/unimute/convert/InputKind.java     # 七种 Kind 与两条顺序判断
grep -n 'case RESOURCE_PACK\|case DATA_PACK\|case SHADER_PACK\|case COMPOSITE\|case UNKNOWN' \
  src/main/java/dev/unimute/host/InputSorting.java                   # 各形态搬到哪个目录
grep -n 'INPUT_KIND_NOT_A_MOD\|NESTED_DEPTH_LIMIT_EXCEEDED' \
  src/main/java/dev/unimute/host/InputSorting.java                   # 拒绝码的产出点
grep -n 'InputSorting' src/main/java/dev/unimute/boot/UnimuteEntry.java:147   # 唯一调用点（分拣只发生一次）
```

四条限额（导出字节数、嵌套包声明的解压总量、压缩比、递归深度）在
`InputSorting.Limits` / `InputSorting.DEFAULT_LIMITS` 里，超限一律带码拒绝，不给静默回退。

分拣事实行的形状（`InputSorting.summaryLines`）：

```
input kind=<Kind> artifact=<文件名> code=INPUT_KIND_NOT_A_MOD moved=<目录>/<文件名> note=<给玩家的那句话>
```

**「今天没接上」这一条也要能查**：分拣行只被 `boot/UnimuteEntry.java:179` 打到标准输出，
`unimute-report.json` 的写入方（`failure/LoadReport`）里没有任何分拣字段。判法：

```bash
grep -rn 'InputSorting\|inputSort' src/main/java | grep -v UnimuteEntry   # 期望：只剩 CapabilityGapCodes 的 javadoc
```

## 十、垫片：定长签名与 52 条修饰符对齐

**定长签名**：上游 `Logger` 的 `p0`…`p9` 十个重载在
`src/main/java/org/apache/logging/log4j/Logger.java`（类注释与「定长形参族」那一段写了为什么 `varargs` 不能顶：
`invokeinterface log(Level,String,Object,Object)` 是定长那条，少一条就是运行期 `NoSuchMethodError`）。

这一族的检查规则（本机可跑，**`ci.yml` 里还没有它这一步**）：

```bash
python tools/lint/varargs-signature-debt.py --repo=. --corpus-refs=<测试模组引用面 json> --prove
# varargs-signature-debt: baseline=shim-upstream-surface-fe28d5b9.tsv.gz
#   classes=3471 members=19973 debt=0 corpus-referenced=0
# PROVE ok: the checker reports exactly the injected row
```

退出码 `0` 干净 / `1` 有缺口 / `2` 输入有问题（先跑 `compileJava`）。逐族现状、62 条剩余成员与 11 条
`log4j-core` 引用的归属见 `docs/log4j-shim-surface.md`。

**52 条修饰符**：判据是 CI 的 `Modifier parity` 步骤，不是任何一份清单。今天的原样末行
（run `50675480654` / head `e238db745`，step 10，2026-12-20T20:34Z）：

```
OK: compared=5550 mismatches=0 missing=0 excess=0 excepted=11 excess-registered=36 stale-exceptions=0 stale-entries=0 upstream_source=baseline+jar
```

取法与逐条改法：`docs/shim-modifier-excess.md`；本机复跑命令（与 CI 同一份 baseline / 例外表）：

```bash
bash scripts/gradle-with-retry.sh --max-workers=1 compileJava
python3 tools/classgate/shims/fabric/check_modifiers.py \
  --baseline libs/shim-upstream-surface-fe28d5b9.tsv.gz \
  --classes build/classes/java/main \
  --exceptions tools/classgate/shims/fabric/modifier-exceptions.tsv
```

52 = 本批 28 + 前几批 27（旧清单里 3 个坐标被重复登记，所以「凑够 52」的数法永远对不上；以检查规则为准）。

## 十一、校验用的哈希链

```bash
python - <<'PY'
import json
d=json.load(open('contracts/frozen-chain.json',encoding='utf-8'))
e=d['entries']
print('entries',len(e))
print('last',e[-1]['seq'],e[-1]['version'],e[-1]['commit'][:9])
print('boundary',d['historyRewrite'].get('atEntrySeq'))
PY
# entries 424 / last 424 1.2.451 bb8b6813c / boundary 180
```

每条的 `previousEntrySha256` 指向上一条；重算只在 CI 的 `freeze` 作业（`workflow_dispatch` + `reason`），
本机没有任何产出一份冻结清单的路径。README 里那句「只许追加边界条目、不许重算旧条目」的完整口径见
`AGENTS.md`「校验用的哈希链只许 append 边界」一节。

## 十二、今天的未完成项（README「今天的未完成项」表逐行）

| README 那行 | 取法 |
| --- | --- |
| 访问放宽 `declared=1858 applied=0` | **按 sha 记录，本机不可重算**：run `50606189131` / head `e39b6aa1a`（2026-12-20）整批装配的汇总行，原始日志归档在 `~/.capy/artifacts/captain-p1knad/logs/UNIM-286/`。它只在整批（一次装配 45 件）时打印，本机跑不了 gradle 也没有可跑的 loader 发行件；单件装载面打出来的永远是 `declared=0`（单件不带别的模组文件的放宽声明），**不能拿它冒充这一行**。要今天这一行，须派发一发 `load-side acceptance` 并取批面的汇总行 |
| 零缺口的模组文件 0 件 | §三之二的 `LOAD_OK=0`（同一发里 `total=45` 的四个数相加等于 45，可直接核） |
| log4j 还剩 62 条成员 / 测试模组 11 条引用 | **可重跑**：数字出在仓内 `docs/log4j-shim-surface.md` §1 与 §5（上游 `log4j-api-2.19.0.jar` 189 类、`Logger` 383 成员；双方都声明了的 31 个类里缺 62 条；测试模组里 93 条 distinct 引用满足 82、剩 11 条全在 `log4j-core`）。上游成员面与测试模组引用面的取法在那一份的 §6；扫描脚本与中间产物是证据、未入仓，放在 `~/.capy/work/p1knad/log4j-scan/`。`Logger` 的 383/383 是把这一批补齐的提交 `7a0ffa32b`（2026-12-21 05:12）|
| 分拣行没进 `unimute-report.json` | §九 最后那条 `grep` |

## 不在本文档里的数

README 里凡是没有写数字的地方，都是本次拿不到、也不想用纸面推算顶替的：
真实模组集合上的 `load-order tier1 yes=…`、`build/libs/*.jar` 里的映射表条数、AW 的 `WIDENED` 计数（本轮未重跑）、
覆盖率那五个数的本机重算、今天主干上的装载面读数（作业只在 dispatch 上跑，今天没派发）。
这些要么需要一次本机构建，要么需要一次真实启动或一次手动派发——按纪律都不在这次的范围里。

**其中三组已经明确「等批面判分修好后统一重出」，不再单起运行**（2026-12-21 定）：

| 组 | README 里的位置 | 今天的状态 | 为什么现在不跑 |
| --- | --- | --- | --- |
| 事件投递四项（101 投递方法 / 24 有调用方 / 92 事件类型 / 19 可达） | 「其余已实现的能力范围」第一段 | 描述，非读数（统计日期与命令未入库） | 数一次要整批装配，且判分口径未定，跑出来的分布不可比 |
| 类级垫片覆盖（上游 4615 / 有 1098 / 缺 3517） | 「垫片覆盖范围」第二行 | 描述，非读数（来源是一份未入库的交接表） | 同上；且这三个数按上游 API 范围算，换一次上游基线就变 |
| 两处时长（`load-side acceptance` 32.8 / 32.9 / 47.0 分钟、`pr-light` 2.48 分钟） | 「构建与验证」两段 | 描述，非读数（没有 run id） | 时长只在对应作业真的跑过时才有；按一次作业取一次，不单独补 |

**为什么不单起一次运行**：取舍数这件事该由**一条流水线统一做**，而不是为一个数字单独起一次运行。
批面判分脚本现在正红——它的口径与退出码不一致（`scripts/judge-corpus.sh:197-202` 记着 2026-12-12 那次
「带 32 条债的制品在逐件行上写 `gaps=0` 被判成 PASS」）——此刻跑出来的数不可信，等它修好后一次重出这三组。

## 数字会腐烂：引用一个数就要带上算它的命令

同一个数在提交正文里写一次，就会自己变成新事实——**没有人会回去核它**。2026-12-21 抓到一例：

- `ForgeVanillaPatchTable` 那一组，提交 `53f285e41` 的正文写「那 19 条」；
- 同一天按 `grep -o "new Entry(" src/main/java/dev/unimute/inject/patch/ForgeVanillaPatchTable.java | wc -l` 数是 **14**；
- 这条数进过 `docs/corrections.md` 与 `docs/tlm-accessor-mod-defect.md` 的更正块，两处都按「19」写着——**它已经不成立了，而它看着像事实**。

规矩：**历史叙述里的数字，要么连命令一起给，要么删掉。** 改法只有两种，别选第三种（把数留在原地等它过期）：

1. 换成「连命令一起给」：写清读哪个文件、用什么命令数、数出来是多少；
2. 删数：写成「那一组」「一次统计」，并把取法留给有命令的那一处。

对本仓已经发生过的事，这条同样适用——`docs/corrections.md` 里凡带数字的读数都按【凭据】/【自述】标了出处
与复现命令，就是这条规矩的落地形态。

## 十三、README 口径变更记录（2026-12-21）

改 `README.md` 之前先看这张表：每一行是一次口径变更，左栏是**旧说法哪里不贴实际**，右栏是今天写在正文里的样子。
表的作用只有一个——同一个坑不要踩两次。

| # | 位置 | 旧说法哪里不贴实际 | 今天正文怎么写 |
| --- | --- | --- | --- |
| 1 | 开头 | 没有「尚未稳定」的正面声明，读者会把下面的读数读成可用性 | 「尚未稳定，没有可玩版本」一段，并写明读数只说明「哪一步算得出来 / 装进去了 / 还没做」 |
| 2 | 词表 | 缺四个今天的词，玩家与作者读到正文会卡住 | 补「输入形态」「复合包」「垫片定长签名」「校验用的哈希链」 |
| 3 | 新增「`mods/` 里放错东西会怎样」 | 正文里完全没有输入形态判定这件已落地的产品行为；旧口径还是「不是模组 → `MOD_METADATA_MISSING`」 | 七种形态判据表、只扫 `mods/`、搬到对应目录、光影包只搬运不加载、玩家管理的包只登记不应用、复合包逐个导出、四条限额、不覆盖同名；并写明分拣行还没进 `unimute-report.json` |
| 4 | 两种读数两栏表（结构保留） | 旧值 plan 4/25/1/15、load 0/30/15 都是 12-20 那棵树上的 | plan 取 `50679421664`/`2851425e2`（4 干净 / 39 带缺口 / 2 没测到 / 0 拒绝）并写明轧账未过；load 取 `50669174444`/`bb8b6813c`（0 / 27 / 18）并写明它不是今日主干、作业只在 dispatch 上跑 |
| 5 | 「四句必须一起读」第 3 句 | 旧文件只警告「跨树不许相减」，没警告「同一批件换了判定规则」 | 写明 25→39、15→0 主要是口径变化（必需依赖缺失从整件拒绝改成缺口继续加载，另在 0 权重栏点名 7 件），不是好转 |
| 6 | 版本线 | `libs/maps/` 写「五张」，实际 6 张；符号表写「32979 行类」，对不上任何一份 provenance | 六张并列出文件名；类/成员数改按 `src/main/resources/symtab/*.provenance.json` 的 `scope` 行（7436/96612、8269/111338、11028/145697） |
| 7 | 新增「垫片：按上游签名逐条实现」 | 正文没有「52 条修饰符对齐」与「定长签名不能拿 varargs 顶」，读者会以为垫片面只是「差得多」 | `Modifier parity` 原文、52=28+27 的来由、`Logger` 的 `p0`…`p9`、`tools/lint/varargs-signature-debt.py` 的读数与 `--prove` |
| 8 | 新增「今天的未完成项」四条 | 旧文件把 AW、零缺口件、log4j、分拣行散在「未验证」里且无读数 | 四条硬缺口逐条带读数与出处（`declared=1858 applied=0`、`LOAD_OK=0`、log4j 62 条成员 + 11 条 `log4j-core` 引用、分拣行未接） |
| 9 | 垫片覆盖范围 | 成员级 1480/930/246/89 已过期 | 棘轮基线现值 1503/917/290/75（随 `61861fb5b`）；log4j 一行改成 62 条成员 + 11 条 `log4j-core` 引用 |
| 10 | 拦截能力 | 五类判定结果表是 12-20 的（含「那 7 件标签是错的」那一段），今天 `REFUSED_*` 归零，读者会以为修好了 | 换成今天的五类（4/39/0/0/2），点名 2 件 `NOT_MEASURED` 与 7 件结构性依赖，写明这一发不构成可引用分布 |
| 11 | 归因 | 「落地程度 vs 判定结果」两条轴只写在 `AGENTS.md` 里 | 搬进正文一张四行表（`FULLY_EFFECTIVE` 今天 0 件） |
| 12 | 构建与验证 | 旧文件写「`main` 头上 `build` 红在 `:test`，5 failed」——那是 `50597380559` 的事；今天测试是绿的，红在冒烟；另外今天还有一发整发没起来 | 区分「跑起来红在冒烟」与「整发没起来」两件事，给出两发冒烟原样行（`no-assembly-line`、`skip-without-pass`）与 `ci.yml:780` 的 `0x01` 事故（已由 `2851425e2` 修） |
| 13 | 新增「校验用的哈希链」段 | 校验用的哈希链机制在正文里没有，读者不知道 `frozen-*.json` 为什么不能手改 | 424 条 / 末条 seq 424 / 版本 1.2.451 / 边界 seq 180；只许追加边界、只在 CI 重算 |
| 14 | 架构表 | 少了今天新增的「输入分拣」一层 | 补一行（`convert/InputKind` + `host/InputSorting`） |
| 15 | 每节末 | 旧文件通篇没有「读者据此能做什么」 | 每个 `##` 小节末尾一行「据此能做什么」；答不出来的判断句删掉 |
| 16 | 新增「可选加速文件」+ 词表一行 + 文档清单一行（`docs/corrections.md`） | 正文没有解释这个词，读者会把「往 jar 里多放几个文件」读成一种新格式或新 API，或者读成加载器可以自己往里加文件 | 四条边界：不是新格式/新标准/新 API，不要求作者改代码；对他方必须惰性无害（最坏只是被忽略）；默认关闭、由作者自己放进去，静默加入算事故；对外只叫「可选加速文件」。并写明本文读数取自没有加速文件的那条路径 |
| 17 | 通篇「能 / 支持 / 已验证」的扫一轮 | 六处肯定句没有读数：标题「支持的三种输入格式」与「三类文件都会被读」、P0 表三行只写「已实现」、事件投递四个数、类级垫片覆盖那行的读数不在仓里、两处「实测」时长没有 run id | 标题去掉「支持的」；写明 45 件里没有 NeoForge 产物（`grep -ci neoforge scripts/corpus-1201.tsv` → 0）；P0 三行补 `known-gaps.md` G-15 / G-18 / G-24 的用例数与日志原样行；投递四数标「统计日期与命令未入库，只当描述」；类级那行标「读数不在仓里」；两处时长标「没有 run id，只当描述」；G-31 / G-35 / G-36 的读数补进资源包监听器与垫片覆盖两段 |

同一次变更里删掉的三类内容，理由也留在这里：

- **「那 7 件 `REFUSED_MOD_DEFECT` 的类别标签是错的」整段**：今天的判分不再把这 7 件记成拒绝（记进 0 权重结构性依赖栏），
  前提不存在了，留着会让人以为今天还有 7 件标签错。
- **`plan_ok_rate=0.0889` 的换算展开**：替换成一句「这一发轧账未过，不给比率」——今天这一发的比率本来就不该被引用。
- **「覆盖面本身是这个小头」这类判断句**：答不出「读者据此能做什么」。

**`README.en.md` 与本文暂时不同步**：它顶部有一条「旧版、数字未更新、以中文版为准」的声明，
逐句更新排在数值定稿之后一次做（中英两份分别刷新会产生两份不同的「今天」）。
