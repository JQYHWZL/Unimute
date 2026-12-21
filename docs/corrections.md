# 更正清单

**下面每一条都是我们的错：判断错了，或者说得不准。已经改完的写清改在哪个提交，没改完的写清还在哪一步。**

这份清单只写一件事：当时怎么说的、实际是什么、现在怎么改的、哪个提交改的。原判断的原文不删、不改写
（例如 [`docs/tlm-accessor-mod-defect.md`](tlm-accessor-mod-defect.md) 保留原文，更正写在顶部）——
留着原文才能看出错在哪一步下的，删掉它就只剩一句「以前搞错了」。

坐标是仓库内的文件与行号，提交号是 `git log --oneline` 里那一个。凡未改完的条目，末尾给出登记号。

**读数也有两条规矩，和正文一样不许含糊：**

- 能当场复算的，写**【凭据】**：命令（可直接粘）、输入文件的 sha256、输出原文片段、日期；
- 复算不了（要一次 CI、一次装配跑，或读数出自某次提交正文）的，写**【自述】**：标明出自哪次提交或哪份记录，
  并在同一段给出复现命令。**两样都没有的数字不写进本文。**

---

## 1. 把补丁加出来的成员判成模组缺陷（`@Accessor("openSound")`）

**当时怎么说的。** [`docs/tlm-accessor-mod-defect.md`](tlm-accessor-mod-defect.md) 的原文结论是：
`touhoulittlemaid-1.5.3-forge+mc1.20.1.jar` 的 `FenceGateBlockAccessor` 声明了
`@Accessor("openSound")` / `("closeSound")`，而 1.20.1 的 `FenceGateBlock` 里没有这两个字段，
因此判 `MOD_DEFECT / MIXIN_REQUIRED_TARGET_UNRESOLVED`（`CLS-005`）是「证据完整」的那一侧、不是误杀；
并且把这条当成「判据正确」的正例写进文档（`e238db745`，2026-12-21）。

**实际是什么。** Forge 1.20.1 的补丁**确实**给 `FenceGateBlock` 加了这两个字段。

**【凭据】** 2026-12-21 在本机复算，输入 `forge-1.20.1-47.4.28-client.jar`（sha256
`fcf268af27185c20922944615131a60bb31d5dc4dd08db31e5c19f75d8c81c83`）：

```bash
python -c "
import zipfile
z=zipfile.ZipFile('D:/Minecraft/meta/libraries/net/minecraftforge/forge/1.20.1-47.4.28/forge-1.20.1-47.4.28-client.jar')
b=z.read('net/minecraft/world/level/block/FenceGateBlock.class')
print('openSound' in str(b), 'closeSound' in str(b))"
# True True
```

加载器索引的是未打补丁的原版客户端，于是「索引里查不到」被写成了「模组声明了一个不存在的成员」——方向正好是反的。

**现在怎么改的。** 三条判据一起改：

- 「补丁面见过这个坐标、但说不出它从哪来」不再被折成「三处都没有」，归「不知道」；
- 宿主形状判定除了 `ForgeVanillaPatchTable` 里逐行核过的那一组，也读三来源表里上面那一档，落 `MIXIN_TARGET_HOST_SHAPE_ABSENT`（归加载器自己）。
  那一组的条数会随表增减：提交正文写的是 19 条，2026-12-21 按 `grep -o "new Entry(" src/main/java/dev/unimute/inject/patch/ForgeVanillaPatchTable.java | wc -l` 数是 **14**——
  引用这个数字时连命令一起给，别把 19 当常青数；
- `@Accessor(remap = false)` 按上游语义处理：成员名原样进查找，不再先过映射表。

**【自述】** 当时的读数出自提交正文，不是本文复算的（`git show -s --format=%b 53f285e41` 可读原文）：

```
tally CAPABILITY_GAP=0 LOADER_SELF_DEFECT=0 LOADER_DEFECT=0 MOD_DEFECT=0 MOD_CONFLICT=0 total=0
```

同一段正文里记着那一件的 sha256：`8c341567e57aa3c006f9fa85c7a5e3bc36a53b1cca4e3538c3db705eeeea1bbc`
（`docs/tlm-accessor-mod-defect.md` 的结果行里也是这个值；本文没有重算它）。复现要一次 `--assemble-only` 装配跑
（`LoaderMain --assemble-only`，与 CI 的 `load-side acceptance` 作业同一条路），本机不跑装配，所以这一行今天没有新读数。

**位置与提交。** `src/main/java/dev/unimute/preflight/host/PatchProvenance.java:329-340`（`factOf`）、
`src/main/java/dev/unimute/preflight/MixinPreflight.java:807-843`（宿主形状第二条证据路）、
`src/main/java/dev/unimute/failure/CapabilityGapCodes.java:142`（`MIXIN_TARGET_HOST_SHAPE_ABSENT`）；
提交 `53f285e41`（2026-12-21）。

## 2. 用未打补丁的原版字节当「不存在」的证据

**当时怎么说的。** 同一篇文档列了「四份互相独立、任何一份都能单独推翻结论」的证据，第 4 份是
「宿主 jar 全扫」：扫的是本机 `versions/1.20.1-47.4.28/1.20.1-47.4.28.jar`，
结论写的是「含 `openSound`/`closeSound` 字样的类 0 个，Forge 补丁另加了字段这一支也被排除了」。

**实际是什么。** 那份字节就是**未打补丁的原版客户端**。

**【凭据】** 2026-12-21 在本机复算（与 [`docs/host-index.md`](host-index.md) 第一节记的值一致）：

```bash
sha1sum "D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar"
# 0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838   (23028853 字节)
```

它证明不了「补丁没加过」——
用「原版里没有」去否定「补丁加了」，等于用一个来源去回答另一个来源的问题。
前三份证据（四张映射表里没有这个名字）恰恰是「补丁加的成员」的正常形态：补丁加的名字不进映射表。

**现在怎么改的。** 「三处都没有」这一档现在要求正面证据：这个类被覆盖，**并且**补丁面读过这一类
（`patchSurfaceCovered`）。只读过原版字节时归「不知道」，理由写进拒绝行：
「只有原版快照的行，没有补丁面的行：判不了补丁有没有加这个成员，不许拿未打补丁的字节当『不存在』的证据」。
另外，「这份输入是未打补丁的」这件事本身有读数：只给未打补丁客户端时打 `UNPATCHED_INPUT`，并说明
该档读数只能当上界，不许当结论。

**位置与提交。** `src/main/java/dev/unimute/preflight/host/PatchProvenance.java:341-353`、
`scripts/at-surface-run.sh:64-65`（`UNPATCHED_INPUT`）、`docs/tlm-accessor-mod-defect.md:1-17`（顶部更正块）；
提交 `c31a6b621`（2026-12-19）、`53f285e41`（2026-12-21）。

## 3. 把「不知道来源」写成「不存在」（`PatchProvenance.factOf` 的 `Absent`）

**当时怎么说的。** 三来源表里 `MEMBER_UNRESOLVED` 那一档——补丁面见过这个坐标、但说不出它从哪来——
在 `factOf` 里被折成 `Fact.Absent`，含义是「三个来源都没有」。下游据此出 `MOD_DEFECT / CLS-005`。

**实际是什么。** 这两句话断言的是不同的东西：「不知道它从哪儿来」是关于我们视野的话，
「三处都没有」是关于世界的话。把前者写成后者，结论就会指向模组，而模组是对的。

**现在怎么改的。** 这一档单独成 `Unknown`，带行内码与原因；`Absent` 只在
「类被覆盖 + 补丁面读过这一类 + 没有任何一行说它存在」三条同时成立时才出现。
配套用例 `PatchProvenanceUnlabeledTest` 三条（`grep -c "@Test" src/test/java/dev/unimute/preflight/host/PatchProvenanceUnlabeledTest.java` → `3`，2026-12-21），唯一变量是「有没有正面证据」。

**位置与提交。** `src/main/java/dev/unimute/preflight/host/PatchProvenance.java:323-358`；
提交 `53f285e41`（2026-12-21）。

## 4. 用 varargs 冒充定长

**当时怎么说的。** `org/apache/logging/log4j/Logger` 只声明了可变参族（`log(Level, String, Object...)`），
垫片清单按「这个方法有」记一行，差额没有单独计。

**实际是什么。** 模组字节码里 `logger.log(Level.WARN, "…", a, b)` 编译成
`invokeinterface log(Level,String,Object,Object)`——**定长那条**，不是可变参那条。少一条就是链接期
`NoSuchMethodError`，而那句报错读起来像模组写错了。可变参声明不能顶替定长声明：两者在常量池里是两个成员。

**现在怎么改的。** 按上游 2.19.0 补齐 `Logger` 的 383 条成员（含 `p0`…`p9` 十个定长重载），
语义与可变参族落到同一个写出点。新增闸门 `tools/lint/varargs-signature-debt.py`：上游基线 × 编译后的字节码
两个方向都比，报文件与行号，`--prove` 会注入一条合成缺口并要求脚本恰好报出那一条。

**【自述】** 读数为 `debt=0`（`classes=3471 members=19973`），出自提交 `7a0ffa32b` 与 README 里记的 2026-12-21 那一次本机跑；
**本文没有重跑**——这道检查规则要读编译后的 `build/classes/java/main`，本机不构建。复现命令（先有一次成功的构建）：

```bash
python tools/lint/varargs-signature-debt.py --repo . --classes build/classes/java/main   --baseline libs/shim-upstream-surface-fe28d5b9.tsv.gz --prove
```

基线文件本身按内容寻址（`…-fe28d5b9.tsv.gz`）。明确不声明的那一族（`log(Level,String,Object…)` 的定长重载）
按未实现的功能登记，不假装有。

**位置与提交。** `src/main/java/org/apache/logging/log4j/Logger.java`、`tools/lint/varargs-signature-debt.py`、
[`docs/log4j-shim-surface.md`](log4j-shim-surface.md)；提交 `7a0ffa32b`（2026-12-21）。

## 5. 「多写了一个 `final`」让模组继承即 `VerifyError`

**当时怎么说的。** 垫片面按「同名同签名」逐成员比，比的只有成员；类头（`extends` / `implements` /
`final` / `abstract`）不在任何闸门里。20 个垫片类被写成了 `final`，而上游不是。

**实际是什么。** 模组写 `extends ForgeRegistries` 这类继承时，链接期直接
`VerifyError: Cannot inherit from final class`。成员面一条不缺，所以按成员比的闸门看不见它——
「成员都对齐了」与「这个类能被继承」是两件事。

**现在怎么改的。** 类形状成为独立一维并进主表（`kind=CLASS-SHAPE`，含 `interface` / `final` /
`abstract` / `super` / `implements`），按上游 jar 的 `ACC_FINAL` 位逐类核过并去掉多余的 `final`。
那 20 个类是：`ForgeRegistries`、`DeferredRegister`、`ItemHandlerHelper`、`MinecraftForge`、`NetworkHooks`、
`ForgeConfigSpec`、`Tags`、`CraftingHelper`、`ServerLifecycleHooks`、`IndexedMessageCodec`、`GameData`、
`ObjectHolderRegistry`、`ResourcePackLoader`、`EventNetworkChannel`、`ExistingFileHelper`、`FluidUtil`、
`ForgeHooksClient`、`ForgeMod`、`SignaturePrinter`、`LogManager`。

**【凭据】** 2026-12-21，输入 `libs/shim-surface/shim-surface-shapes.tsv`（sha256
`009700c0fa0eb9bf9feffe74265a885d828689b8e5f33a0cb8eda28dd681e5a5`）：

```bash
awk -F'	' '!/^#/ && NF>5 {print $9}' libs/shim-surface/shim-surface-shapes.tsv | sort | uniq -c
#      26 fill
#      20 intentional
grep -rnE "final +class +(ForgeRegistries|DeferredRegister|ItemHandlerHelper|MinecraftForge|NetworkHooks|ForgeConfigSpec|Tags|CraftingHelper|ServerLifecycleHooks|IndexedMessageCodec|GameData|ObjectHolderRegistry|ResourcePackLoader|EventNetworkChannel|ExistingFileHelper|FluidUtil|ForgeHooksClient|ForgeMod|SignaturePrinter|LogManager)" src/main/java
# 0 行 —— 那 20 个类今天一个都不带多余的 final
```

表里 46 行的分档是 26 行待补、20 行「主动不做」（理由逐条写在
[`docs/gaps/deferred-shapes.md`](gaps/deferred-shapes.md)），与上面两行输出一致。

**位置与提交。** `libs/shim-surface/shim-surface-shapes.tsv`（由 `tools/shim-surface/shim-surface.py --classes`
产出）、`src/test/java/dev/unimute/host/ShimSurfaceGapTable.java:110`（`CLASS-SHAPE` 读口）、
`src/test/java/dev/unimute/host/ShimClassShapeAlignedTest.java`（逐类断言）；
提交 `a36777984`（2026-12-21），同一天续做 `578235d5b`、`9588433ab`、`c218d12b0`。

## 6. 索引从没打补丁的客户端建

**当时怎么说的。** 宿主索引由 `versions/1.20.1-47.4.28/1.20.1-47.4.28.jar` 投影而来
（[`docs/host-index.md`](host-index.md) 第一节写明它与 Mojang 官方 client.jar 逐字节相同），
索引里没有的成员就按「不存在」处理。

**实际是什么。** Forge 补丁往原版类上加的成员只存在于**补丁后**的客户端字节里，索引读不到它们是索引的边界，
不是模组的问题。把索引的边界当成世界的边界，得到的就是第 1 条那次误判。

**现在怎么改的（修复中）。** 已经改掉的是归因：这一档单列成 `MIXIN_TARGET_HOST_SHAPE_ABSENT`（归加载器自己），
`Absent` 要正面证据，只给未打补丁输入时会打 `UNPATCHED_INPUT`。**还没改完的是索引本身**：
产物今天仍由未打补丁的客户端生成，补丁面成员靠三来源表另路供应，`HostIndexJarMain` 的 `--extra`
并没有把补丁后的字节接进索引。索引侧要补的部分登记在 XKX-112。

**位置与提交。** `docs/host-index.md` 第一节、`scripts/host-index.sh`、
`src/main/java/dev/unimute/preflight/host/HostIndexJarMain.java:60-85`；
已改部分见 `c31a6b621`（2026-12-19）、`53f285e41`（2026-12-21），索引侧见 XKX-112。

## 7. `PASS` 先于拒绝落地

**当时怎么说的。** 结果行由 `printPlanned` 先无条件打 `PASS`，随后再逐件打 `REFUSED`。报表的第一行因此是
`PASS`，任何脚本读首行都会把带未完成项的模组文件记成通过。

**实际是什么。** 判定在拒绝落地之前就写死了。

**【凭据】** 改之前的代码在历史里，能直接读：

```bash
git show 3d00d6749 -- src/main/java/dev/unimute/host/LoaderMain.java
# - printPlanned 里先无条件 out.println("PASS")，再逐件 out.println("REFUSED")
# + 判决改成由逐件结果算：全部干净才 PASS，否则首行 REFUSED
```

**【自述】** 「15 件」这个数出自同一笔提交的正文（`git show -s --format=%b 3d00d6749`），是当时那次跑的结果；
那次跑的制品清单与 sha 没有随提交留下，今天复现不出来——按本文规矩，它只能当历史描述，不能当今天的读数。

这是「自述与事实不一致」里最贵的一种：数字好看，性质相反。

**现在怎么改的。** 结果行只打一次，内容由逐件结果算：全部干净才 `PASS`，否则首行 `REFUSED`。
明细行改成 `mod <id> …`，不再以 `PASS` / `REFUSED` 开头，避免被读成判定结果；有未实现项的明细带标记。
`--keep-going` 那条路径同样只在结束时印一次 `keep-going verdict=…`。

**位置与提交。** `src/main/java/dev/unimute/host/LoaderMain.java:3083-3094`（当场注释里记着这次事故）、
`:1223`（`--keep-going` 的判定点）；提交 `3d00d6749`（2026-11-29）。

## 8. 判据行与退出码说的不是一件事

这一条有两半，都是「检查脚本自己怎么报」与「它实际怎么退出」不一致。

### 8a. 自报 `OK:` 却退出 1

**当时怎么说的。** `tools/classgate/shims/fabric/check_modifiers.py` 的汇总行以常量 `OK:` 开头，
后面才跟数字；`mismatches` 非 0 时函数返回 1。

**【自述】** 原文发自 run `50395785397`（2026-12-18，head `912b6865`，作业 `build`、步骤 `Modifier parity`），
记录在一次内部审计报告里：

```
OK: compared=5827 mismatches=55 missing=11 excess=44 excepted=11 stale-exceptions=0 …
##[error]Process completed with exit code 1.
```

复核命令（需 `gh` 与仓库权限，本文没有重取）：`gh run view 50395785397 --log --job <job-id> | grep -n "Modifier parity"`。
同一行今天已经变成 `mismatches=0`（读数为 run `50675480654` / head `e238db745`，2026-12-21，见 README「垫片」一节）。

**实际是什么。** 汇总行的首词不是由结果算出来的，读日志的人先看到 `OK:`，就会把这一步判成通过。
判据行与退出码不一致，比没有判据更贵——它让「红」读起来像「绿」。

**现在怎么改的。** 同族的另一处已经修好：`tools/lint/scan.py` 在只有提示时退出 0 却打 `FAIL:`
（2026-12-14 那次让人据此以为静态面红着，把一次越界改动排进了队列），现在首词由结果算，
通过时是 `OK (hints only)`，注释里写明「判据行与退出码不一致，比没有判据更贵」。
`check_modifiers.py` 这一处**还没改完**：修饰符面今天已是 `mismatches=0`（`c218d12b0`），
所以不再造成假绿，但汇总行仍以 `OK:` 开头，登记在 XKX-113。

**位置与提交。** `tools/lint/scan.py:3048-3072`（已改）、
`tools/classgate/shims/fabric/check_modifiers.py:457-460`（未改）；提交 `d67e29594`（2026-12-15）。

### 8b. `refs=0` 冒充「测试模组没人用」

**当时怎么说的。** 垫片面读 `refs.<模组文件>.tsv` 判断「这个成员有没有被用」，`refs=0` 就当作没人用。

**实际是什么。** 当时的扫描只取「被引用的成员」这一处。某个类只在参数类型位置出现时（例：
`PlayMessages$SpawnEntity` 只作为 `PackageEntity#spawn` 的参数类型出现），那一件就是 `refs=0`——
它有人用，只是我们只看了其中一个位置。`refs=0` 于是被读成「没人用」，进了裁剪。

**现在怎么改的。** 产出方 `tools/refmatrix/refmatrix.py` 同时扫「被引用的成员」与「模组自己声明的成员」
两处，并单独产出类级证据 `classrefs.<group>.tsv`（六个 kind）；零引用也照写文件，
消费方按文件数与表头 `(N artifacts)` 判形态是否对齐（45 件），不足即红。
同一天还定下一条口径：引用次数只用来排实现顺序，不用来定公开面。

**【自述】** 改前后的形态在提交 `171c45cfd` 的正文里（`git show -s --format=%b 171c45cfd`），
`refs=0` 那个例子（`PlayMessages$SpawnEntity` 只作 `PackageEntity#spawn` 的参数类型出现）没有留下制品名与 sha256。
复现命令（需先有 45 个测试模组解包后的目录）：

```bash
python tools/refmatrix/refmatrix.py --emit-refs-tsv build/shim-refs --refs-only
ls build/shim-refs/refs.*.tsv | wc -l          # 期望 45，不足即形态没对齐
head -3 build/shim-refs/classrefs.<group>.tsv   # 类级证据：只在参数位置出现的类会在这里，不在 refs.*.tsv 里
```

**位置与提交。** `tools/refmatrix/refmatrix.py:669-716`、`tools/refmatrix/README.md:34-56`；
提交 `171c45cfd`（2026-12-14）。

---

## 附：位置与提交一览

| # | 条目 | 主要位置 | 提交 | 状态 |
| --- | --- | --- | --- | --- |
| 1 | 补丁加出来的成员被判成模组缺陷 | `PatchProvenance.java:329-340`、`MixinPreflight.java:807-843` | `53f285e41` | 已改 |
| 2 | 用未打补丁的字节当「不存在」的证据 | `PatchProvenance.java:341-353`、`at-surface-run.sh:64` | `c31a6b621`、`53f285e41` | 已改 |
| 3 | 「不知道来源」被写成「不存在」 | `PatchProvenance.java:323-358` | `53f285e41` | 已改 |
| 4 | varargs 冒充定长 | `Logger.java`、`tools/lint/varargs-signature-debt.py` | `7a0ffa32b` | 已改 |
| 5 | 多写的 `final` 让继承即 `VerifyError`（20 类） | `libs/shim-surface/shim-surface-shapes.tsv`、`ShimSurfaceGapTable.java` | `a36777984` 等 | 已改 |
| 6 | 索引从没打补丁的客户端建 | `docs/host-index.md`、`HostIndexJarMain.java:60-85` | `c31a6b621`、`53f285e41` | 归因已改，索引侧修复中（XKX-112） |
| 7 | `PASS` 先于拒绝落地 | `LoaderMain.java:3083-3094` | `3d00d6749` | 已改 |
| 8a | 自报 `OK:` 却退出 1 | `scan.py:3048-3072`、`check_modifiers.py:457-460` | `d67e29594` | 一处已改，一处修复中（XKX-113） |
| 8b | `refs=0` 冒充没人用 | `tools/refmatrix/refmatrix.py:669-716` | `171c45cfd` | 已改 |

表里凡带数字的读数，凭据都在对应条目的【凭据】/【自述】里：能当场复算的给了命令与输入 sha256，
复算不了的标明出自哪一笔提交或哪一份记录，并给出复现命令。

同一天还有一条同族的口径变更，一并记在这里：**「查不到来源」不再是判「模组缺陷」的依据**。
归因给模组需要正面证据说明我们的视野是完整的；给不出正面证据时，一律记加载器自己的未实现项。
