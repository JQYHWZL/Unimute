# 冻结批的链条目次序（给下一个冻结笔）

2026-12-13 由 UNIM-161 在批 45 上踩出来，同一天因此重切了两次（#593 → #597 → #600）。
**这不是「门禁太严」，是做法错**：链条目要求「锚点提交上登记的清单 = 上一条链条目声明的版本」，
而我在同一分支内重算过账本，锚点提交里躺着的已经是本轮的新清单。

## 唯一正确的次序（三步，不许换顺序）

1. **内容提交**：把本批所有改动一次提交——产品代码、`src/test`、`handoffs/**`、生成表（如 `docs/refusal-codes.json`）。
   这个提交**不许碰三本账本**（`contracts/frozen-files{,.anchor}.json`、`contracts/frozen-chain.json`）。
2. **在该提交上跑一次 `freezeContract`**（`UNIMUTE_TASKS="freezeContract" bash ~/.capy/work/unimute-build.sh <wt> -P"contractChangeReason=$(cat <reason>)"`）。
   此时 `HEAD` 就是链条目的锚点 `commit`。
3. **只提交三本账本**，然后推。分支上从此不再有第二个「账本提交」。

### 理由栏：必须点名**完整相对路径**

`ContractFreezer.requireReasonMatchesDiff`（`:240`）会拦两类理由：**数字与 diff 不符**，或**一个变更路径都不提**。
它比对的是 `reason.contains(path)` ——`path` 取自 diff 的**完整相对路径**。所以：

- ✅ 写 `src/test/java/dev/unimute/host/XxxTest.java`；
- ❌ 只写 `host/XxxTest.java` 或 `XxxTest.java` ——**看起来更易读，但校验认不出，`freezeContract` 直接抛**
  （批 48b 第一次就死在这里：`IllegalArgumentException: 重算理由必须点名至少一个本次变动的完整相对路径`）。

数字那三栏也要照实际 diff 写「新增 N / 变更 N / 移除 N」（`records/**`、`contracts/**` 自身的改动**算进来**：新写的一条
`records/roundN/removal-*.json` 本身就是一次新增）。

## 自证（推之前跑，两条都要）

```bash
# ① 锚点提交上的清单必须与 origin/main 的同名 blob 相同（说明账本没在锚点之前被改过）
git rev-parse <anchor>:contracts/frozen-files.json
git rev-parse origin/main:contracts/frozen-files.json     # 两个输出必须一致

# ② 链里本批的 seq 只能出现一次
grep -c '"seq" : <本批 seq>' contracts/frozen-chain.json   # 必须是 1
```

## 发现要改内容时怎么办（同批内）

**不许**在已有账本提交的分支上继续加内容提交再重算——那样锚点提交又带着新清单。
正确做法：从 `origin/main` 重切一条分支，按上面三步重来（旧 PR 由项目经理按「已被取代」关闭）。
重切是允许的，改写已推历史不是。

## 顺带两条同族口径

- **`docs/refusal-codes.json` 一份源码只重算一次**：多份 PR 各自带的生成表必须丢弃、取 main 版本，等源码都进树后由冻结笔跑一次
  `RefusalCodesExport.json()`，判据是「条数 = main + 本批新增码数」，多了是重复码、少了是漏进一份源码。
- **平台/缺口判据不许按名字前缀猜**：45 件语料里 `forge-*` / `neoforge-*` 一条都没有，前缀判据从未触发过。
  按身份表作答（`DependencyGraph.PLATFORM_IDENTITIES`），新档口一律显式登记 id 并配「名字像平台、其实是普通模组」的反例。

## 三条「同族」口径（2026-12-13 晚，逐条都有真实事故）

### 1. 「依赖列全」的正确范围 = `compileOnly` ∪ MC `libraries` 里被签名引用到的

只按 `build.gradle` 的 `compileOnly` 列，会漏掉 **MC 自己的库**。活例：`com.google.guava:failureaccess:1.0.1` 不在我们任何一张依赖表里，
它由 guava 的 `Futures` 家族间接要，`InternalFutureFailureAccess` 也不在 `guava-31.1-jre.jar` 里；
游戏侧 `class_2246`（Blocks）初始化时就撞 `NoClassDefFoundError`。

判据：`libs/version-json/<mc>-<forge>.json` 的 `libraries` 段 + `compileOnly` 表，两边合起来才是全景；
加依赖前先问「我们有没有这个包的**自有垫片**」——有就**不许加真 jar**（同一个 FQN 两份定义，`maven-artifact` 就是这么被排除的）。

### 2. 产物 digest 清单的 `sources` 变了，必须**同一笔**重算

`contracts/compat.json` 的 `loader` 条目就是 `build.gradle` 的 digest。改了 `build.gradle` 而不重算，
`CompatContractTest#checkedInManifestMatchesTheTree` 会在 CI 里红（批 51 首切就这么红的）。

```bash
# 重算（需要 jackson 在 classpath 上）
jshell --class-path "build/classes/java/main;<jackson jars>" -q <<'JS'
import java.nio.file.*;
dev.unimute.compat.CompatContract.write(Path.of("<repo root>"));
System.out.println(dev.unimute.compat.CompatContract.verify(Path.of("<repo root>")));  // 必须是 []
/exit
JS
```

写成 CRLF 也不要紧：git 提交时会归一成 LF（`git show :<path> | grep -c $'\r'` = 0 即可）。

### 3. 选替换码只认「在枚举里、不在排除表」，并把判据写进断言的失败消息

删掉一个码、要拿另一个码顶替时，判据是机器可判的两条：**它在 `CapabilityGapCodes.Code` 里**、**它不在 `NOT_A_CAPABILITY_GAP` 里**。
不许按码名猜——「Forge 入口点缺失」听起来像我们的债，实际 `FORGE_ENTRYPOINT_ABSENT` 就在排除表里，选它会让断言恒假（我为此红过一次）。

更好的做法：**把这条判据写进断言的失败消息**。这样下次谁再换码，红的时候报错本身就是说明书：
`"…选替换码的判据是「在枚举里且不在 NOT_A_CAPABILITY_GAP」——FORGE_ENTRYPOINT_ABSENT 就在排除表里，选它会恒假"`。

## 推送与合并的结论只认回读

`gh pr merge` 返 502 时脚本仍可能打出「merged」。**任何「已合」都要用 `gh pr view --json state` 的回读确认（`state=MERGED`）**，
推送同理（`git ls-remote --heads origin <branch>` 回读 sha）。一次 502 就足以让「已合」变成假话。
