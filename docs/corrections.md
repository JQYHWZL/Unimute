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

## 教训速查（合并重复；逐条原文见下文）

多节说的是同一件事，按模式合在这里，避免同一教训反复出现：

| 模式 | 一句话 | 合并了哪几节 |
| --- | --- | --- |
| 查不到 ≠ 不存在 | 先证明「我们的视野是完整的」再下「它不存在」的结论；索引未打补丁、来源表缺行、翻译层丢描述符，都只会得出「我们没看到」 | 1、2、3、6、12 |
| 声明 ≠ 链接 | 少一个定长签名、多一个 `final`、多一条接口 shape，编译不报错而在链接/继承时炸；公开面按上游逐项比，不按「测试模组调没调」裁 | 4、5 |
| 自报结论必须由判据算出 | `OK:`/`PASS`/退出码不能是常量，要由逐件结果算出；`refs=0` 不等于没人用；「没跑起来」不许记成「被拒绝」 | 7、8a、8b、10 |
| 分母与口径先摆清 | 换了判据、换了分组、换了树就别相减当趋势；每个数带 run id + sha + 取法 | 9、10、11 |
| 端到端打通才算「接上」 | 某一段「加上了回送」但链上没转发，等于没接；要有唯一变量用例证明它真的分过一次类 | 13 |
| 历史不可改写 | 冻结链只追加边界条目；本地看起来绿不等于 main 上绿 | 14 |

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

## 9. 两个对外分母（34 与 45）没说清是分组关系

**当时怎么说的。** `RELEASE.md` 开头写「当前 **34 件**真实制品的实测数」，11 行写「`cloth-config-11.1.136-forge.jar`
仍是**唯一** `gaps=0` 的干净件」；`README.md` 写的是 **45 件**、计划面干净 **4** 件、装载面零缺口 **0** 件。
两份对外文档并排放着，读者看到的是两个分母与两个干净件数，而**没有一处说明它们是分组关系**。

**实际是什么。** 34 是 45 件里 `overall` 那一组。分组是 `overall` 34 + `create` 4 + `maid` 3 + `render` 4 = 45。

**【凭据】** 2026-12-21 复算：

```bash
awk -F'	' 'NR>1{g[$1]++} END{for(k in g) print k, g[k]; print "total", NR-1}' scripts/corpus-1201.tsv
# create 4 / maid 3 / overall 34 / render 4 / total 45
```

「唯一干净件」那句是**更早一次 `single` 模式自检**（45 件里 `PLAN_OK=1`）的读数，不是今天计划面的 4 件，
也不是装载面的 0 件——三组数各自的口径不同，原文没写。

**现在怎么改的。** `RELEASE.md` 标题下补一栏：分组与 45 的关系、两栏干净件数（计划面 4 件 / run `50679421664` / head `2851425e2`；
装载面 0 件 / run `50669174444` / head `bb8b6813c`），并写明「34 件」的分母只在 `overall` 组、
与 README 的 45 件不许相减也不许并成一个通过率；「唯一干净件」那句标注为更早的 `single` 自检读数、原文保留不改写。

**位置与提交。** `RELEASE.md:1-20`；提交 `25f5127c6`（2026-12-21）。

---

## 10. 「45 件里 44 件转换零缺口」与今天的「真通过 0/45」不是同一把尺

**当时怎么说的。** `KNOWN-ISSUES.md` 曾有一句：

> - **45 件真实语料里 44 件转换零缺口**；剩 1 件（`touhoulittlemaid-1.5.3-forge+mc1.20.1.jar`）有 10 条缺口：
>   1 条 `MIXIN_PLUGIN_UNSUPPORTED` + 9 条 SRG 命名空间的成员选择器。按本项目口径，缺口件记 **REFUSED**（加载器自身的债），不算通过。

今天的对外读数是**真通过 0 / 45**。两句并排时，任何人都会读成「从 44 件能用掉到 0 件能用」。

**实际是什么。判据换了，不是质量倒退。**

| | 旧句（`44/45`） | 今天（`0/45`） |
| --- | --- | --- |
| 量的是哪一面 | **转换阶段**（转换 + 预检，不装载） | **装载阶段**（`--run` 跑到装载完成点） |
| 判据 | `artifact … gaps=0` 就算干净 | `docs/acceptance-definition.md` §1.1 的 **A–L 十二条**：`--run` 到装载完成点、判决 `PASS`、本件与逐模组 `gaps=0`、退出码 0、无崩溃、**且日志里有与该件 modId 绑定的证据行** |
| 分母 | 45（但只覆盖转换面） | 45（全部分母） |
| 留没留读数抬头 | **没留**（无 run id、无日期） | 留了：树 `428f3397b…`、加载器 jar sha256、语料清单 sha256，且 `ci` run `50816869825` 的 `build` = `failure` 也一并写明 |

也就是说：旧句说的「44 件」是**算得干净**；今天的「0 件」是**装上了、跑到装载完成点、且留下该件证据**。
两者之间差的正是「跑了没有、有没有证据」，不是四十四件制品一起坏掉了。

**原始出处。** `KNOWN-ISSUES.md` 第 64 行（该行原文见上），由提交 `b50703884`
（「docs: 按主导者给的源文件落盘发行 README 与 KNOWN-ISSUES」，2026-11-29）引入；
由提交 `aa7343436`（2026-12-20）**撤掉单面表述**，撤的理由写在同笔提交的正文里：
「`KNOWN-ISSUES` 与 `docs/known-gaps` G-07 撤掉『44 件转换零缺口』的单面表述，改成两种判定并列」。
今天这把尺的正文在 `docs/acceptance-definition.md`，由 `9f9747881`（2026-12-21）引入；
`0/45` 的逐件读数在 `docs/artifacts-45.md`（同一笔提交引入），抬头是树 `428f3397b…`。

**现在怎么改的。** 本条把两次判据并列写清；对外只引用 `docs/gap-summary.md` 那一栏（带树号 + 闸门结论），
不再单独引用「44 件」或「0 件」中的任何一个。

**位置与提交。** `KNOWN-ISSUES.md:64-70`（撤掉处）、`docs/acceptance-definition.md` §1.1、`docs/artifacts-45.md` 读数抬头；
提交 `b50703884`、`aa7343436`、`9f9747881`、本条 `docs/corrections.md` 自身。

---

## 11. 英文 README 自称过期，而它最后一笔提交的标题写着「按 2026-12-21 的实际状态重写」

**当时怎么说的。** `README.en.md` 第三行写着 **This English edition is stale**，而
`git log --oneline -3 -- README.en.md` 的头一笔是「docs(readme): 按 2026-12-21 的实际状态重写」。
两条放在一起，读起来像「文件说自己旧、提交说它是新的」，也就是互相否认。

**实际是什么。文件与提交**标题**矛盾成立，但「文件被忘了更新」不成立。** 同一笔提交 `c5637176f` 的**正文**末尾写着：

> 词表补四个词：输入形态、复合包、垫片定长签名、冻结链；`libs/maps` 五张→六张、符号表类数按 provenance 重算；
> **README.en.md 加旧版声明**。

「加旧版声明」正是那笔提交有意做的事；标题里的「按实际状态重写」覆盖的是中文版 `README.md`。
所以外观上的自相矛盾来自**标题写得比正文宽**，不是英文版被漏掉。

**【自述】** 以上两句原文取自 `git show c5637176f --stat` 与 `git show c5637176f -s --format=%B`，2026-12-21。

**现在怎么改的。** 英文版头部补一行更硬的话：**本文件为历史版本，以中文版为准**
（This file is a historical edition; the Chinese `README.md` is authoritative），保留原有 stale 声明不动；
本条把「标题覆盖范围与正文不一致」这个事实记下来，免得下次又被读成「文件没更新」。

**位置与提交。** `README.en.md:3-7`；提交 `c5637176f`（原状）、`b3ef163da`（本条改法，2026-12-21）。

---

## 12. 「AT 规则缺描述符」——缺的不是资产，是翻译那一层

**当时怎么说的。** 问题总表 P16 的原文是「AT 规则不精确：**只有名字没有描述符**」，处置写的是
「逐条补描述符，机械但量大」。按这句话，债在三份 `*.cfg` 数据资产里。

**实际是什么。三份资产里方法规则一条不缺地带着描述符（514 条，「方法:无描述符」= 0）；丢描述符的是翻译那一步：**
`host/AccessTransformers.ruleOf` 用 `new Rule(name, "", …)` 造规则，把原文里的 `(…)V` 整段扔掉。
真机 `ItemOverrides <init>` 被两条一起收窄，是因为 `class_806` 里 `<init>()V` 与
`<init>(Lclass_7775;Lclass_793;Ljava/util/List;)V` 同名，而规则表里只剩名字。

**【凭据】** 2026-12-22，分支 `fix/at-descriptors-1222`（起点 `4deb19383`）：

```
$ python tools/at-descriptors/fill_at_descriptors.py --tally
forge-47.4.28.cfg            {'方法:带描述符': 251, '方法:无描述符': 0, '字段/其它成员': 161, '类级': 45}
forge-52.1.20-ca17680a.cfg   {'方法:带描述符': 222, '方法:无描述符': 0, '字段/其它成员': 116, '类级': 57}
upstream-only-47.4.28.cfg    {'方法:带描述符': 41,  '方法:无描述符': 0, '字段/其它成员': 5,   '类级': 15}
合计                          {'方法:带描述符': 514, '方法:无描述符': 0}
```

核对（上游映射表 + 真实字节两侧都要对上）用同一工具：1.20.1 的两份 `ALREADY=244+4`、`UNRESOLVED=7+37`、
`AMBIGUOUS=0`；1.21.1 的那份标 `VERSION_UNVERIFIED=395`（仓里没有 1.21.1 的字节可核）。
改前那一行的原文：`git show 4deb19383:src/main/java/dev/unimute/host/AccessTransformers.java`
里 `return java.util.Optional.of(new Rule(translated, "", method, …));`。

**现在怎么改的。** 保留描述符并把 `L…;` 逐段投影到 intermediary（表里没有的类型沿用原名，原版类型投影不到才记缺口）；
没写描述符又命中多个同名成员的记歧义缺口（不替人挑一个，落地仍按上游语义）；描述符与字节对不上的退回按名字并记账。
数据侧剩下的 44 条 `UNRESOLVED` 分三类：7 条成员声明在父类（本来就落不了地）、25 条 `upstream-only` 的描述符与
1.20.1 不同、12 条类/成员名在 1.20.1 里不存在——后两类要由 `tools/upstream-patches/derive_at_extra.py` 的产出方重出，
本批没有手改数据。

**位置与提交。** 分支 `fix/at-descriptors-1222` 的 `b4d6b1caf`…`dce324cc1`（11 笔，未 push）。

## 13. 新加的回送在链上没转发（「接上也会静默少做」）

**当时怎么说的。** `e4c2440f2` 的提交正文写着「运行期那条路上也记账」。

**实际是什么。** 运行期唯一的监听者包装 `WideningChain.dispatch` 只转发 `started/matched/skipped/unmatched`，
新加的两个回送落到接口 default 空实现，运行期一次都不触发；而当时所有新用例都直接调 `WideningPlan` /
`AccessTransformers.apply`，恰好绕过这一层。形态正是「接上也会静默少做」：退化照旧发生，台账里什么都没有。

**【凭据】** 改前 `git show 48bff7318:src/main/java/dev/unimute/inject/widen/WideningChain.java` 的
`dispatch(...)` 只覆写四条；`grep -c ambiguous` 在该文件上为 0（改后为 2）。

**现在怎么改的。** `c68f7249a` 把两个回送转发到前端监听者，并新增
`src/test/java/dev/unimute/inject/widen/WideningChainForwardsEveryFactTest.java`——用例只走产品那条路
（`WideningChain.install` + `WideningChain.apply`）。教训一并写进该用例的 javadoc：
**「核心 → 分发 → 监听者」三段式，用例至少要有条从产品入口进。**

**位置与提交。** `WideningChain.java`、`WideningChainForwardsEveryFactTest.java`；`c68f7249a`。

## 14. 以为「合进 main 就绿」，实际那两条链条目锚在一条已被改写掉的历史上

**当时怎么说的。** 2026-12-22 清理 ci run `51088096705`（`review/arch-audit`，tip `87d871af9`）那六条真红时，
`ChainRewriteBoundaryTest#realChainHasNoProblemsLeftAfterTheBoundary` 与
`ContractIntegrityTest#chainIsAnchoredToGitHistory` 报「链条目第 425 条的 commit 2c764486… 不在 HEAD 的祖先链里」
「第 426 条 4faaccb4…」。当时按「链要求锚点是主干祖先，集成分支上必然不成立」判成**预期红**，
并写下一句「这两条若是 `main` 的祖先，等合进 main 就绿」。

**实际是什么。那句「等合进 main 就绿」是错的。** 两条 commit 不是 `main`（`118b80c7d`）的祖先，
也不在集成分支 tip（`87d871af9`）的祖先链上——它们只活在两条**未合并**的分支里。

**【凭据】** 2026-12-22 在本机复算（`git cat-file -t` 先确认两者都是真提交，不是编出来的 sha）：

```bash
git merge-base --is-ancestor 2c7644868 118b80c7d ; echo $?   # 1 ＝ 不是祖先
git merge-base --is-ancestor 4faaccb45 118b80c7d ; echo $?   # 1
git branch -a --contains 2c7644868
#   fix/staticcheck-silent-branches-2026-12-22
#   fix/takeover-1222
git rev-list --count main..fix/takeover-1222                          # 6452，tip 4faaccb4559fb55d8283d744a233accc2b8f0125
git rev-list --count main..fix/staticcheck-silent-branches-2026-12-22 # 6453，tip 0f04a3d5699393ecca4ab12d6e28f70e75dab0f5
```

六千多个「不在 main 的提交」只能说明这两条分支建在 **2026-12-22 两次 `git filter-repo` 改写之前的那条历史**上
（一次抹掉内部文档、一次清掉 `Co-authored-by` 尾注）。那条历史已经不存在，所以 425/426 不是「还没合」，
是**锚在了一条被改写掉的历史上**——这正是 `historyRewrite` 边界要声明的事，不是门禁该放宽的地方。

同一个读数还纠正了边界的落点：`seq 427`（`50b3386e6`）、`428`（`6b403a5fb`）、`429`（`47907fe9e`）、`430`（`38ad3c6db`）
只锚在**集成分支的上游**，在 `main` 上同样解析不到。所以边界若只挪到 426 之后，`main` 上还会接着红四条；
必须落在 `seq 431`（把 425–430 一并纳入豁免段），而这要求链里至少还有 `seq 432` 一条可解析条目——
`ChainRewriteBoundaryTest` 的 `boundary < entries.size()` 这条判据就是防「边界把整条链都划进去」。

**现在怎么改的。** 按「冻结链只许 append 边界」的规矩：在 `contracts/frozen-chain.json` 的 `historyRewrite`
上追加一条新边界（`atEntrySeq` 从 425 挪到 431，旧边界原文整段收进 `previousBoundary`，理由点名两条 commit、
各自所在分支与 tip、`merge-base --is-ancestor` 的两个非 0、两次 `filter-repo`、以及「seq 431 之后每条仍必须可解析
且 `previousEntrySha256` 连续」）。**旧条目一条未删，任何 `previousEntrySha256` 未重算**，`CLS-024` 没有放宽。
边界之后的两条链条目由 `freezeContract` 产出（先出一条把边界锚进历史，再出一条使 `boundary < 条数` 成立）。

**位置与提交。** `contracts/frozen-chain.json`（`historyRewrite.atEntrySeq = 431`）、本条（本章编号取 14，因为 §12/§13 由 `fix/at-descriptors-1222` 占用——两章来自另一条分支，编号先让出去，合并顺序就不影响读法）。
提交 `097d79a91`（边界与本节）、`5ab196ed0`（重算 1.2.458：`seq 431` 锚定）、
`74dd9447e`（重算 1.2.459：`seq 432` 补在边界之后，使 `atEntrySeq < entries.size()` 成立）。

两发重算的理由都是「新增 0 项、变更 0 项、移除 0 项」，两发的日志原样都是这一行——
冻结面的内容哈希确实一处没动（`historyRewrite` 与 `docs/corrections.md` 都不在内容哈希面里）。
旁证：两发之前先用同一套 sha256 复算过清单里 234 条路径，`changed=0 / removed=0`。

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
| 9 | 两个对外分母（34 与 45）没说清是分组关系 | `RELEASE.md:1-20` | `25f5127c6` | 已改 |
| 10 | 「44/45 零缺口」与「0/45」不是同一把尺 | `KNOWN-ISSUES.md:64-70`、`docs/acceptance-definition.md` §1.1、`docs/artifacts-45.md` | `b50703884`、`aa7343436`、`9f9747881` | 已记清 |
| 11 | 英文 README 自称过期 vs 提交标题「按实际状态重写」 | `README.en.md:3-7` | `c5637176f`、`b3ef163da` | 已改 |
| 12 | 「AT 规则缺描述符」：缺的不是资产，是翻译那一层 | `host/AccessTransformers.java`（`ruleOf`）、`tools/at-descriptors/` | `b4d6b1caf`…`dce324cc1` | 已改（未 push） |
| 13 | 新加的回送在链上没转发（运行期两条账是死的） | `inject/widen/WideningChain.java` | `c68f7249a` | 已改（未 push） |
| 14 | 「合进 main 就绿」的链条目 425/426 其实锚在已改写的历史上 | `contracts/frozen-chain.json`（`historyRewrite` 边界 431）、`docs/corrections.md` §14 | `097d79a91`（边界）、`5ab196ed0`（重算 1.2.458）、`74dd9447e`（重算 1.2.459） | 已改 |

表里凡带数字的读数，凭据都在对应条目的【凭据】/【自述】里：能当场复算的给了命令与输入 sha256，
复算不了的标明出自哪一笔提交或哪一份记录，并给出复现命令。

同一天还有一条同族的口径变更，一并记在这里：**「查不到来源」不再是判「模组缺陷」的依据**。
归因给模组需要正面证据说明我们的视野是完整的；给不出正面证据时，一律记加载器自己的未实现项。

## 更正（2026-12-23）：覆盖相关的码不再记「模组缺陷」

**此前**：`AttributionTable.debtOfCode` 假设「`…_UNRESOLVED` 这一类原码只可能在视野完整时产出」，
凭码就答 `MOD_DEFECT`。与用户 2026-12-21 的最高优先令冲突——只有「模组↔模组冲突 / 同 modid 重复件 /
制品物理损坏」三种算模组的问题，其余一律我方。

**现在**：覆盖相关的两条（`MIXIN_TARGET_MEMBER_UNRESOLVED`、`MIXIN_TARGET_CLASS_UNRESOLVED`）凭码
**恒答 `OUR_DEBT`**；要判模组必须走 `AttributionTable.of(code, coverageComplete = true)` 并把覆盖证据带进来。
证据形态举例：`目标类在索引里、索引完整，而这个成员名在该类上不存在`——索引完整、类在、成员名不在
⇒ 我们的投影没覆盖到，不是模组写错。

**连带**：`ReportAttributionFieldTest` 三条期望值 `mod_defect → our_debt`；
`PlayerFacingCopyVoiceTest#everyEntryFieldEqualsTheSourceThatOwnsIt` 的「来源」由 `Code.values()`
改为 `CapabilityGapCodes.all()`，与生成器同源（逻辑审计 D-05）。
