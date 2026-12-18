# 1.21.1 服务就绪清单

> **本清单里任何一格写「就绪」都必须带一条可复算的证据命令；没有证据的格子只能写「未验」。**

结论一句话：**1.21.1 现在不能开。** 映射表、宿主索引、AT 承载面三块数据已经齐到可以量，
但产品**没有**按版本取成套映射表的能力（`#939` 未合）、没有 1.21.1 的零模组引导链证据，
服务面闸门（`index.json` + `supportedVersions()`）也**必须**保持只答 1.20.1——这一格是硬约束，不是待办。

## 总表

| # | 面 | 现状 | 判据（怎么验的 / 证据在哪） | 缺什么才能开 |
| --- | --- | --- | --- | --- |
| 1 | **映射表（版本成套）** | 三张表已在仓：`official-mojmap-intermediary-33d365d0`（8254 类 / 76989 成员）、`mojmap-srg-4273cfaa`、`srg-intermediary-a4bc5988`，清单 `libs/version-tables/maps-1.21.1/manifest.json` 按 `version + from/to` 登记 | 清单本体 + `docs/at-patch-surface-1.21.1.md` §八。实跑：以这三张表为输入，395 条 AT 全部承载（见第 2 格） | **产品还不按版本取成套表**：`ModProjectionTables.companion()`（`ModProjectionTables.java:92-106`）用 `MappingTables.find("srg-intermediary-")` 做**全局前缀搜索**，只看 `libs/maps/` 与 classpath、**不看给定表所在目录**——表留在 `libs/version-tables/maps-1.21.1/` 时装不上配套（缺席，或命中 1.20.1 那张）。归 176 的 `#939`。另：运行里必须打出**自证行** `projection-set primary=… sha8=…`，`git grep -n "projection-set" origin/main -- src` 现在是**空**（未验/缺） |
| 2 | **AT / inline patch 承载面** | **395 / 395**（类级 57 / 字段 116 / 方法 222），`TABLE_GAP=0`、`ABSENT_EVERYWHERE=0`；补丁面另计 11 类 + 1591 成员 + 569 处 access 放宽 | 命令见 §复算 A；三档读数 `188/206/1 → 188/0/207 → 395/0/0`（缺表 / 缺拼写反查 / 修好后）。修好拼写反查的是 `#942`。**前提**：这一发是在 `-Dunimute.mapsDir` 指向**临时成套表拷贝**下取得的（原因见第 1 格） | 第 1 格的成套表选择落地后，同一个数要在**不设 `mapsDir`** 的默认路径上复现；届时复核判据是 `CARRIED + TABLE_GAP + ABSENT_EVERYWHERE == 395` 且 `TABLE_GAP == 0` |
| 3 | **宿主索引** | 两个命名空间各一条：mojmap `1.21.1-52.1.20-mojmap-c5f39228.jar`、intermediary `client-intermediary-4c74a547.jar`（后者 `reproducible: no` + 原因） | `HostJarManifestTest` 三条判据（按内容寻址 / 源 jar 对得上 / 重建不出来就要说）；清单 `libs/version-tables/host-jars.json`（2 条，2231 字节，blob `7d78d247`，与 `1cb24ce9a` 逐字节一致） | 中继那条的输入 `mojmap-intermediary-d858585c.tiny` **不在 `libs/maps/`**，从仓里的输入复现不出来（`reproducible: no` 是有意登记）。补法是 #915 那条三列表路线 |
| 4 | **profiles（档案目录）** | `libs/version-tables/profiles/1.21.1.json` 存在，但**零读者** | `libs/version-tables/profiles/README.md`「谁在读这份目录」一节：读 `profiles/*.json` 的入口只有 `ProfileSpecs`（classpath `dev/unimute/version/profiles/index.json` 或 `-Dunimute.profiles.dir`），`libs/version-tables/profiles/` 不在 classpath，`build.gradle` 零引用 | 无（这一格本来就不该被当成「可以服务」的信号）。要服务某版本，唯一动作是往 `resources/.../profiles/index.json` 加一行 |
| 5 | **服务面闸门** | `profiles/index.json` 只有 `1.20.1`；`supportedVersions()` == `{1.20.1}` | 两处守卫：`SecondVersionLineProfileTest.java:113`（`onlyServableVersionsAreListedInTheShippedIndex`）、`HostJarManifestTest.java:106`（`oneTwoOneOneHasBothNamespacesButStillIsNotServed`）；两处都断言 `Set.of("1.20.1")` | **不需要开**。任何 PR 把 1.21.1 写进 `index.json` 都等于对玩家撒谎，两处守卫会直接红 |
| 6 | **余量与债** | ① C 一步未做：`forge-52.1.20-ca17680a.cfg` + `.properties` + `index.txt` 行（`1.21.1-forge-52.1.20 forge-52.1.20-ca17680a.cfg`）② 183 的 9 条 SRG 名对账未完成 ③ 高版本 API 债未清 ④ 1.21.1 零模组引导链**未验** | ① 抽取与两向对账已预演过（`docs/at-assets/extract-forge-at.sh`，`entry.sha256=ca17680a… / 48981 B / 395 条`）② `207 − 198 = 9`，都是不写描述符的 SRG 字段 ③ `docs/neo-forge-capabilities.md` 的 6 件真实 1.21.1 制品：**1 Planned / 5 Refused**（`UNMAPPED_DECLARATIONS` ×4、`NEOFORGE_ENTRYPOINT_AMBIGUOUS` ×1，G1–G7 未清）；那批是 round 4 的 host，1.21.1 索引尚未接进预检 ④ 无 | ① 等第 1 格（`#939`）+ `#935` 落 main ② 等 183 贴名单 ③ 逐条 G 编号清账 ④ 用我们的 `boot/**` 在 1.21.1 上跑一次零模组启动（`RAN_HANDOVER` + `atlas=12` + spawn 单调 + `main_exceptions=0` + `host-patch none targets=0`） |

## 复算

**A. AT 承载面（第 2 格）** —— 需要三张表成套可见：

```bash
mkdir -p ~/.capy/work/maps-1211-assembled
cp libs/version-tables/maps-1.21.1/*.tiny libs/version-tables/maps-1.21.1/*.properties \
   ~/.capy/work/maps-1211-assembled/
java -Dunimute.repoRoot=$PWD -Dunimute.mapsDir=~/.capy/work/maps-1211-assembled \
  -cp build/classes/java/main:<asm>:<jackson-*>\; \
  dev.unimute.preflight.host.AccessTransformerSurfaceMain \
  --version 1.21.1 \
  --client  <mojmap 命名的 1.21.1 客户端 jar> \
  --patched <forge-1.21.1-52.1.20-client.jar> \
  --table   ~/.capy/work/maps-1211-assembled/official-mojmap-intermediary-33d365d0.tiny \
  --at      <52.1.20 的 accesstransformer.cfg> \
  --out     ~/.capy/work/at-surface-52120
```

**注意客户端 jar 必须是 mojmap 命名的那一份**：Mojang 原始 `client.jar` 是混淆名（`a.class`），
喂错那一份时每一条 AT 都会变成「字节里没有」（工具会带 `HOST_INDEX_PROVENANCE_MISMATCH` 拒，覆盖率 1.0000 vs 0.0000）。

**B. 服务面（第 5 格）**

```bash
git show origin/main:src/main/resources/dev/unimute/version/profiles/index.json | grep -c '"version"'
grep -n "Set.of(\"1.20.1\")" src/test/java/dev/unimute/preflight/version/SecondVersionLineProfileTest.java
grep -n "Set.of(\"1.20.1\")" src/test/java/dev/unimute/preflight/host/HostJarManifestTest.java
```

**C. 档案目录零读者（第 4 格）**

```bash
grep -rn "version-tables/profiles" --include=*.java --include=*.gradle . | grep -v "^./build/"
```

## 开服务之前必须同时成立的四条

1. `projection-set primary=… sha8=…` 自证行在默认路径上打得出来（第 1 格）；
2. 不设 `-Dunimute.mapsDir` 时承载面仍是 **395/395**（第 2 格）；
3. 1.21.1 的零模组引导链有证据（第 6 格④）；
4. `index.json` 只在那之后再动一行——它是唯一能改变「我们服务哪些版本」的动作（第 4、5 格）。

任何一格只有「我记得」而没有命令输出，按未验处理。
## 附录：1.21.1 运行面第一次实测（2026-12-19，零模组不可达，先量了「一真件」）

引导链（开窗客户端）**没有跑**，原因是产品按设计还不接 1.21.1；为了不让第 6 格停在「未验」，先跑了
**不需要开窗的那条产品路**：`LoaderMain`（convert + preflight + 静态计划），输入是真实的 1.21.1 客户端 jar、
1.21.1 的三列表、以及一件真实的 1.21.1 NeoForge 制品。

```bash
java -Dunimute.repoRoot=<repo> -cp <classes + runtime libs> dev.unimute.host.LoaderMain \
  --mappings libs/version-tables/maps-1.21.1/official-mojmap-intermediary-33d365d0.tiny \
  <1.21.1 客户端 jar（mojmap 名）> <jei-1.21.1-neoforge-19.76.1.484.jar>
```

判决（原文，中文按 ASCII 转写以免终端编码吞掉）：

```
host-index target-namespace intermediary namespaces=official,mojmap,intermediary pairs=6
host-index coverage=HOST_UNKNOWN libs=0 source=client-jar provenance=none indexed=8269
index-selfreport choices=0 hits=0 unjudged-members=0 projection=present
target-projection present=true source=host-index target-namespace=intermediary
REFUSED jei-1.21.1-neoforge-19.76.1.484.jar code=TARGET_VERSION_MISMATCH
refusal MOD_DEFECT/TARGET_VERSION_MISMATCH clause=CLS-006 subject=jei-…jar
tally CAPABILITY_GAP=0 LOADER_SELF_DEFECT=0 LOADER_DEFECT=0 MOD_DEFECT=1 MOD_CONFLICT=0 total=1
```

读数：**退出码 1（带码拒绝）、没有 `Exception in thread "main"`、不是 3（加载器崩溃）**；
预检在 1.21.1 的宿主 jar 上真的跑起来了（`indexed=8269`、`projection=present`）。
拒绝的理由是制品声明 `minecraft [[1.21, 1.21.1)]` 而我们答 1.20.1——**这是 1.20.1-only 产品该有的判决**，
不是缺陷；它也顺带证明了版本闸门在真实 1.21.1 语料上是活的。

论证「现在不该开引导链」的四条：

1. **没有 1.21.1 档案**：`profiles/index.json` 只有 1.20.1，`Versions.minecraft()` 答 1.20.1，
   引导侧要按 1.21.1 求档会落 `MISSING_PROFILE`；要开就得先把档案放进索引——而那是第 5 格明令禁止提前做的动作。
2. **没有 1.21.1 的启动别名 json**：`scripts/pcl2-alias.sh` 是参数化的（`--parent/--entry-jar/--id`），
   但仓里没有任何 1.21.1 别名产物，`hostJar` / `mappings` 在引导契约里由 `LaunchRequest` 传入，需要一条专门的装配。
3. **沙箱里没有 1.21.1 的库/资源/原生集**：`D:/Minecraft/meta` 有 1.21.1 的 natives 与 libraries 树，
   但从没按 1.21.1 解析过一次 `--version-json`（1.20.1 那次 `declared=141 resolved=99` 是跑出来的，1.21.1 没有对应读数）。
4. **产品的判决已经是拒**（上表）：在它拒的前提下起一个零模组的 1.21.1 客户端，验到的只是「原版 1.21.1 + 我们这层壳」，
   没有档案支撑——那不是可复盘的证据，是碰运气。

所以第 6 格④的判据从「未验」改成：**先决条件如上四条；四条都成立前，1.21.1 引导链的证据不存在**。
