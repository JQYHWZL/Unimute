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

# 映射表
ls libs/maps/*.tiny              # 5 张，都是 1.20.1
find libs/version-tables/1.21.1/maps -name '*.tiny'   # 3 张，1.21.1

# 宿主索引产物清单
python -c "import json;d=json.load(open('libs/version-tables/host-jars.json'));print([(h['version'],h['index.kind']) for h in d['hostJars']])"

# 产品真能服务的版本（classpath 上的档案索引）
cat src/main/resources/dev/unimute/version/profiles/index.json
```

「1.20.1 的宿主索引不落地」的依据是装配点自己从宿主 jar 现建：
`src/main/java/dev/unimute/host/LoaderMain.java:680`（`JarInjectionTargetRegistry.fromHostJar`）。

## 二、能力现状（P0 五条与能力范围）

```bash
# P0-1 唯一性：计划期照实写 not-collected，判决挪到入口点之后的运行期读回
sed -n '1082,1095p' src/main/java/dev/unimute/host/LoaderPipeline.java   # FactSheet.collected / notCollected
sed -n '20,45p'  src/main/java/dev/unimute/host/RegistrationUniqueness.java  # uniqueness.facts=… state=collected
grep -n "RegistryReadback" src/main/java/dev/unimute/host/HostRunner.java | head -5

# P0-2 装载顺序第 1 档有了实现与摘要行
grep -n "registersIntoVanillaRegistry\|load-order tier1" src/main/java/dev/unimute/host/LoadOrderFacts.java

# P0-3 返回值强转：一个判据、两处消费
grep -rln "ReturnConversion" src/main/java/dev/unimute/inject/

# P0-4 映射表随包：清单 + 资源 + jar 闸门（一只 jar 一份判据，三只产物各核一次）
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
# 成员级：上行链路自带的棘轮基线
cat libs/shim-surface/shim-surface-fill-baseline.txt | head -6
# missing.total=1480 / missing.open=930 / extra.total=246 / extra.open=89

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

## 三、45 个真实模组的判决分布

取自 CI，不是本机重算。README 现在引的是运行 `50597380559`、提交 `19c9b230`（2026-12-20），
作业 `batch acceptance (plan face)` 的原样输出行：

```
measured=45 | PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 DID_NOT_RUN=0 NOT_MEASURED=0 other=0
# （该行的中文标签用了内部词，此处只抄数字，原样行见上面那个 run 的作业日志）
```

同一组五个数在 `main` 上一次全绿（运行 `50488326870`、提交 `ecfa81fdf0`，2026-12-19）上也是这样，那次的原样输出行：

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

也就是说：按码看，15 件整件拒绝**全部**是 `DEPENDENCY_MISSING`。`REFUSED_MOD_DEFECT` 这个类别是判分脚本的空码兜底：
`scripts/judge-corpus.sh` 的 `classify()`（`:192-214`）对 `DEPENDENCY_MISSING` 本来会打 `REFUSED_MOD_DEPENDENCY`（`:204-206`），
但落在这 7 行上的 `code` 是空串，`case "$code"` 直接落到 `*) printf 'REFUSED_MOD_DEFECT'`（`:207`）。**这是判分脚本的缺陷，归脚本维护方**；
在它修好之前，README 只引用 CI 打印的五个类别，不给折算比率。

### 三之二、同一批 45 件的装载阶段（真装配，不启动游戏）

上面那一节是**转换阶段（计划阶段）**；装载阶段是同一发 CI 里的另一个作业，**两栏不许相加或相减**。
README 开头「两种读数」表第二行取自这里：

| 项 | 值 |
| --- | --- |
| run / head | `50597380559` / `19c9b23042da9d8b8e4dbf16f90bee276cbb865a`（2026-12-20） |
| 作业 | `load-side acceptance`（同一发里结论 success；同发的 `build` 作业红在 `:test`，与本读数无关，见 README「怎么读今天的 CI」） |
| 原样行（只抄数字） | `total=45 \| LOAD_OK=0 PARTIAL_LOAD=30 REFUSED=15 DID_NOT_RUN=0 NOT_MEASURED=0 other=0；partial-report-artifacts=30 件，gap-detail-lines=1931 行，not-effective-lines=2746(15 件未测到)` |
| 读数 | 全生效 **0** 件；进入运行期但带未生效明细 **30** 件；装配阶段被拒 **15** 件；合计 45 |
| 同源凭据（作业日志原文） | `COMPARABILITY corpus=45 manifest_sha256=65a19912a94d58bd17b089c64de73798020649dcd5eacdf153c6f26ae0244009 dist=build/loader-dist/unimute-loader.jar …` / `dist=unimute-loader.jar sha256=f965f885affc847b7a7282b7e3bc99098080a69c76a1b9eb31931c3764f1bfd7` / `LOAD_SIDE_FABRIC_API needed=yes present=yes corpus-has-jar=yes` |
| 逐件明细 | 同一发 artifact 里的 `load-side/logs/*.detail.txt` 与 `load-side/summary-load.tsv`；按码口径与复算步骤见 `handoffs/load-face-distribution.md` §4（该文的数字是 2026-12-13 那一版 `1 / 28 / 16`，只作形态对照） |
| 上一次读数（不许相减） | `1 / 28 / 16`：run `49551657526` / head `e4fe5c49`（2026-12-15，测试模组清单 `67d2c544…`、`dist=a8b091…`） |
| 复算命令 | `bash scripts/load-side-acceptance.sh --corpus … --dist build/loader-dist --host … --mappings … --libraries … --out <目录>`，再按 `handoffs/load-face-distribution.md` §4 的 `awk` 分类 |

装载阶段「进入运行期但带未生效明细」里还要分两档（`handoffs/load-face-distribution.md` §2）：未实现项在 `Kind.GAP` 明细里的（`gap-detail-lines>0`）与未实现项不在明细里的（`gap-detail-lines=0` 而 `not-effective-lines>0`）。两档都是还没实现的部分，不许合并成「部分可用」。本发 `partial-report-artifacts=30`、`gap-detail-lines=1931`，逐件分档要从 artifact 的 `summary-load.tsv` 逐行数，不在本机重算。

### 三之三、沙箱启动那一发是 `mods=none`（不装任何模组）

README 里凡是提到「沙箱启动」的地方，指的只有这一发，它**只证明启动链路**：

| 项 | 值 |
| --- | --- |
| run / head | `49551685264` / `e4fe5c49…`（2026-12-15，结论 success） |
| 报表原文 | `"artifacts" : [ ]`、`"clientDeclarations" : { "mods" : [ ] }`（`unimute-report-49551685264`） |
| 日志证据 | `SANDBOX_VERDICT verdict=RAN_HANDOVER judgement=goal … main_exceptions=0 atlas=12 spawn=35 brand_leaks=0` |
| 它能证明什么 | 1.20.1 在隔离目录里起得来、走到主循环（`verdict=RAN_HANDOVER`、`main_exceptions=0`、`atlas=12`、`spawn=35`）、没有模组时品牌不泄漏。**「谁拉起来的」写在这里**：该次作业用 `scripts/entry-jar.sh` 打出入口 jar，并以 `--entry-jar dist-entry.jar` 启动（作业日志 `UNIMUTE_BUILD … source=entry-jar id=1c7055ec69a3`）；它不证明模组入口点被执行 |
| 它不能证明什么 | **任何「模组能跑」的判断**；也不能替代上面 45 件的装载阶段读数——那一发一个模组都没装 |
| 原始读数 | `handoffs/two-face-reading-e4fe5c49.md` 里 `mods=none` 的那一节 |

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

今天的读数：最近一次完成的 `main` 运行是 `50520493642`（`f55b67af0d`），`build` 作业红在 `staticCheck`——
`src/main/java/dev/unimute/failure/AttributionTable.java:265`（SC003）、
`src/main/java/dev/unimute/host/cli/TableVerify.java:182`（SC002）与 `:254`（SC003），
随后 `StaticCheckRulesTest#mainSourcesProduceZeroFindings`、`CompatContractTest`、`ContractIntegrityTest` 一并红。
取法：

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
# 口径三条不变量（件数 = clean + 三桶；没判决不进分母；分母是全部判决件）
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

## 不在本文档里的数

README 里凡是没有写数字的地方，都是本次拿不到、也不想用纸面推算顶替的：
真实模组集合上的 `load-order tier1 yes=…`、`build/libs/*.jar` 里的映射表条数、AW 的 `WIDENED` 计数（本轮未重跑）、
覆盖率那五个数的本机重算。
这些要么需要一次本机构建，要么需要一次真实启动——按纪律都不在这次的范围里。
