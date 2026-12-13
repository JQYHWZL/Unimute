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
