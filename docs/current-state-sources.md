# README 里每个数字的出处

这份文件回答一个问题：`README.md` 里写的数，是在哪棵树上、用哪条命令、读哪个文件得到的。
规矩只有一条：**写不出命令的数不进 README**；写得出但这次没重跑的，标「按 sha 记录」，并给出 sha。

所有命令都在仓库根目录执行，本机不跑 gradle。

## 一、版本线

```bash
# versionLines / knownVersions
python -c "import json;d=json.load(open('contracts/version-identity.json',encoding='utf-8'));print(list(d['versionLines']), d['identities'][0]['knownVersions'])"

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

## 二、能力现状（P0 五条与能力面）

```bash
# P0-1 唯一性事实源默认为空，台账写 not-collected
sed -n '128,137p' src/main/java/dev/unimute/host/LoaderPipeline.java
sed -n '1476,1484p' src/main/java/dev/unimute/host/LoaderPipeline.java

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
cat handoffs/shim-surface-fill-baseline.txt | head -6
# missing.total=1480 / missing.open=930 / extra.total=246 / extra.open=89

# 类级：按上游 API 面逐类核过（审计交接表，未入库）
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

## 三、45 件真实语料的判决分布

取自 CI，不是本机重算。运行 `50488326870`、提交 `ecfa81fdf0`（`main` 上最近一次全绿），
作业 `batch acceptance (plan face)` 的原样输出行：

```
ACCEPTANCE_BATCH group=all fabric-api-staged=yes total=45 PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 DID_NOT_RUN=0 NOT_MEASURED=0 plan_ok_rate=0.0889(仅计划阶段，不是装载通过率)
```

逐件的类别来自同一发的 `judge-summary-latest` 制品（`summary.tsv`，45 行）：

```bash
gh run download 50488326870 -n judge-summary-latest -D <dir>   # 该制品的 zip 里有同名条目，gh 直接解会报 file exists
gh api repos/JQYHWZL/Unimute/actions/artifacts/17309514971/zip > judge-summary.zip && unzip -q judge-summary.zip
python -c "
import csv,collections
rows=list(csv.DictReader(open('summary.tsv',encoding='utf-8'),delimiter='\t'))
print(collections.Counter(r['class'] for r in rows))
"
# PLAN_PARTIAL 25 / REFUSED_MOD_DEPENDENCY 8 / REFUSED_MOD_DEFECT 7 / PLAN_OK 4 / REFUSED_OURS 1
```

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

最近三次 `main` 上的 `ci` 都在 `build` 作业红，根因是
`src/main/java/dev/unimute/host/builtin/ReloadListenerFanout.java:5-7` 引用 `net.minecraft` 包，
而主源码集没有客户端类型（那是 `gameTest` 源码集的 classpath）。
取法：

```bash
gh run view <run_id> --json jobs --jq '.jobs[] | select(.name=="build") | .databaseId'
gh run view --job <job_id> --log-failed | grep -E "error:" | head
```

## 不在本文档里的数

README 里凡是没有写数字的地方，都是本次拿不到、也不想用纸面推算顶替的：
真实语料上的 `load-order tier1 yes=…`、`build/libs/*.jar` 里的映射表条数、AW 的 `WIDENED` 计数（本轮未重跑）。
这些要么需要一次本机构建，要么需要一次真实启动——按纪律都不在这次的范围里。
