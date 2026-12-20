# 提案：把 1.21.1 从「数据就位」翻成「可服务」

> 状态：**提案，未实施**。任何一步落地都要先满足 §2 的全部前置；§1 的开关一动，「我们服务哪些版本」就变了，
> 那是本仓唯一一个「对外承诺」级别的改动。

## 1. 开关是什么，以及三件的先后

**只有一个开关**：往 `src/main/resources/dev/unimute/version/profiles/index.json` 加一行
（`{"version": "1.21.1", "resource": "1.21.1.json"}`）。

「两处必须同批」这个前提要按代码更正：`supportedVersions()` 是**派生**的——
`ProfileSpecs.supportedVersions()` 就是 `all().keySet()`（`ProfileSpecs.java:193`），而 `all()` 读的就是索引。
所以改索引那一下，`supportedVersions()` 同时变，**不需要第二处代码改动**。真正需要按顺序做的是下面三件：

| 顺序 | 动作 | 为什么必须在前面 |
| --- | --- | --- |
| ① | `contracts/version-identity.json` 的桶能答 1.21.1（`minecraft` / `forge` / `fabricloader`；183 的 VersionBucket） | `Versions.minecraft()` 现答 1.20.1 → `AccessTransformerEngine.versionKey()` 永远是 `1.20.1-forge-47.4.28`，所以已入库的 `1.21.1-forge-52.1.20` 这一组**不会被选中**；版本区间求值也拿它当目标版本 |
| ② | 档案本体进 classpath：`libs/version-tables/profiles/1.21.1.json` → `src/main/resources/dev/unimute/version/profiles/1.21.1.json`，且 `MappingProfile.load` 的十条不变量在它上面通过 | 索引指向一个不在 classpath 上的文件，是 `ProfileSpecs` 三种拒绝里的第三种（「登记了却读不到」）；另外它现在**零读者**，从没被任何用例加载过 |
| ③ | 才轮到 `index.json` 那一行 | 这是唯一改变「服务哪些版本」的动作；前两件没成立时加它，等于让 1.21.1 以半配置状态对外可见 |

一条容易顺手改错的地方：`MappingProfile.minecraft1201()` 里的 `ProfileSpecs.require("1.20.1")`（`MappingProfile.java:579`）
是「**没给版本时用哪一版**」的默认目标，与「支持哪些版本」是两个问题。翻 1.21.1 **不要**把它改成 1.21.1——
默认目标该在玩家/AI 显式给版本后才变，而且它是既有对拍用例的基准。

## 2. 翻之前必须同时成立的前置

| # | 前置 | 判据（可复算） |
| --- | --- | --- |
| 1 | 映射表成套（三张）且产品**按版本目录**装配 | `at-surface` 默认路径打出 `assemble.note projection-set primary=official-mojmap-intermediary-33d365d0.tiny sha8=33d365d0` |
| 2 | AT 承载情况 395/395（默认路径，不设 `-Dunimute.mapsDir`） | `count CARRIED/-/VANILLA_PRESENT=395`，且 `TABLE_GAP/ABSENT_EVERYWHERE/SPELLING_UNRESOLVED` 三项为 0 |
| 3 | 宿主索引两命名空间各一条 | `libs/version-tables/host-jars.json` 里 1.21.1 有 `namespace=mojmap` 与 `namespace=intermediary` 两条，且 `HostJarManifestTest` 三条判据绿 |
| 4 | 库/资源/原生集按 1.21.1 解析跑过一次 | `--version-json 1.21.1-52.1.20.json` → `coverage=COMPLETE libs=96 source=client-jar+libraries provenance=present indexed=36658`（**口径**：本机这份 json 是 Forge profile，计数含 Forge 侧条目） |
| 5 | **零模组引导链至少成功一次** | 我们自己的入口 jar（当次 CI 的 `loader-dist`，核过 `SHA256SUMS`）在沙箱里起 1.21.1：`atlas=12`、`Preparing spawn area` 单调、`main_exceptions=0`、退出码 0、`host-patch none targets=0` 与 `static-member-patch skipped reason=no-mods` 两条成立 |
| 6 | 1.20.1 行为逐字不变 | §6 的两条命令翻前后逐字相同 |

前 4 条**已成立**（见 `docs/service-readiness-1.21.1.md` 附录一/二）；**第 5 条未成立**（入口 jar 要当次构建产物）；
第 6 条是翻之前要现场跑的那一次。

## 3. 翻之后要改写的守卫（点名文件:行）

三条守卫里**两条要改、一条不用改**：

| 位置 | 现在断言什么 | 翻之后改成什么 |
| --- | --- | --- |
| `src/test/java/dev/unimute/preflight/version/SecondVersionLineProfileTest.java:113`（方法 `onlyServableVersionsAreListedInTheShippedIndex`） | `assertEquals(Set.of("1.20.1"), ProfileSpecs.supportedVersions())`（`:114`）与 `assertEquals(Set.of("1.20.1"), ProfileSpecs.profiles().keySet())`（`:116`） | 两处都改成 `Set.of("1.20.1", "1.21.1")`；注释里「1.21.1 还端到端服务不了」要改成「两版都服务，各自的前置见就绪清单」——**规则测的对象是「索引里只有索引声明的那些版本」，不是「只有 1.20.1」**，所以改字面量不算放宽 |
| `src/test/java/dev/unimute/preflight/host/HostJarManifestTest.java:106`（方法 `oneTwoOneOneHasBothNamespacesButStillIsNotServed`） | 前半：1.21.1 两个命名空间都要有条目；后半：`supportedVersions()` 只有 1.20.1（`:117`） | **前半原样保留**（两条索引仍然必须有）；后半改成「包含 1.21.1」；方法名也建议改（`…ButStillIsNotServed` 到那时是错的） |
| `src/test/java/dev/unimute/preflight/version/ProfileSpecsLoaderLinesTest.java:105` | `assertEquals(ProfileSpecs.supportedVersions(), Set.copyOf(profiles.keySet()))` | **不用改**——这是「两处口径一致」的关系断言，不是字面量清单 |

这三条都在 `src/test`（**冻结根**）里，所以改动必须由 `主` 在同一批 `freezeContract` 重算，冻结理由里写明
「变更 N / 新增 0 / 移除 0 + 逐条完整路径」。

## 4. 回滚

**撤回 `index.json` 那一行就够了**——`supportedVersions()` 立即跟着回到 `{1.20.1}`，没有第二处状态。

**但有三种东西不会自动失效**，回滚时要一起想：

1. **进程内缓存**：`Versions.snapshot()` 是静态 double-checked 缓存（`Versions.java:123` 起），长跑进程要重启才看得见契约变化；档案侧 `ProfileSpecs.all()` 每调用重读，没有缓存。
2. **已发布的 dist**：入口 jar 把 `resources/.../profiles/index.json` 打进包里，撤回仓里的文件不会改已发布的包——回滚必须**重发**，否则老包继续对外宣称两版。
3. **产物清单不必动**：`libs/version-tables/host-jars.json` 与 `libs/version-tables/maps-1.21.1/manifest.json` 是**输入清单**，与「服务」无关；回滚时保留，下次再开不用重做。同理 `src/main/resources/dev/unimute/host/at/index.txt` 里 `1.21.1-forge-52.1.20` 那一行也**不用删**——它在版本键对不上时不会被选中，是惰性数据。

## 5. 风险：1.21.1 上还没承载的 API 范围会以什么形态出现

分三层，前两层**带码**（玩家看得到理由），第三层**是崩溃**（没有码）：

| 层 | 形态 | 码 | 1.21.1 的已知实例 |
| --- | --- | --- | --- |
| 转换 / 预检期（不进游戏） | 整件拒绝，退出码 1 | `UNMAPPED_DECLARATIONS`（`Refusals.java:47`，clause CLS-006） | round 4 六件真实 1.21.1 模组文件里 4 件是这个码：Jade 22 条、curios 28 条、jei 4 条、appleskin 1 条（`docs/neo-forge-capabilities.md`）；另有 1 件 `NEOFORGE_ENTRYPOINT_AMBIGUOUS`（balm 两个 `@Mod` 类） |
| 装载期（进了加载流程，类/成员解析不到） | 带码拒绝或带码缺口 | `MOD_CLASS_UNRESOLVED`、`MEMBER_NOT_MAPPED`、`MEMBER_NOT_IN_CLASS` | 我们垫片覆盖范围缺 1.21.x 成员时走这一层 |
| **运行期**（模组字节按 1.21.1 的签名调我们的垫片） | **`NoSuchMethodError` / `NoClassDefFoundError`，崩溃** | **无码** | registry 组件化（`Registry` / `DeferredRegister` / `RegisterEvent` 的形状）、`Identifier` ↔ `ResourceLocation` 语义变化 |

**这条风险的关键**：第三层没有码，所以翻版本之前该把垫片覆盖范围缺口**前移**成第二层（装载期 `MEMBER_NOT_MAPPED`），
而不是让它以运行期 `NoSuchMethodError` 的形式出现——后者只能靠玩家崩了才知道，而且报错指向我们。
就绪清单第 6 格③「高版本 API 未实现项」记的就是这件事，清空判据是「这批未实现项要么有垫片，要么有码」。

## 6. 判据：翻之前/之后各跑一次什么，证明 1.20.1 逐字不变

**A. 同一份 1.20.1 输入、同一条命令，判决行逐字比对**（模组文件固定、映射固定）：

```bash
java -Dunimute.repoRoot=<repo> -cp <classes + runtime libs> dev.unimute.host.LoaderMain \
  --mappings libs/maps/official-mojmap-intermediary-d725f882.tiny \
  D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar <一件固定的 1.20.1 模组文件>
```

看三行：`REFUSED`/`PASS` 首行、逐条 `refusal …code=… clause=…`、`tally …total=`。翻前后必须**逐字相同**。

**B. 三处守卫同一次 CI 全绿**：`SecondVersionLineProfileTest`、`HostJarManifestTest`、`ProfileSpecsLoaderLinesTest`。

**C. 1.20.1 的 AT 承载情况读数不变**：同一份 `forge-47.4.28.cfg` + `libs/maps/mojmap-intermediary-a577a487.tiny`，
`at-surface` 的 `count CARRIED/…` 各行翻前后相同。

**D. 1.21.1 的读数不退化**：默认路径仍是 395/395，且 `assemble.note projection-set … sha8=33d365d0` 仍在。

四条都过，才允许把 §1 的第 ③ 步（`index.json`）落进批次。
