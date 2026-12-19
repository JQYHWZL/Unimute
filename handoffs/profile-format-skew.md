# `ProfileSpecs.all` 在跨代 classes + libs 下崩成 `[INTERNAL_DEFECT]`：复现、根因、修法

> 缺陷线索来源：研究线（UNIM-258）跑「真扫描器单件边际耗时」时，用 A 树的预编译 classes 配 B 代的
> `libs/version-json` 跑 `LoaderMain`，三次全部 `exit=3`，崩在 `ProfileSpecs.all(ProfileSpecs.java:66)`
> ← `MappingProf…`，性质 `[INTERNAL_DEFECT]`。本文件把这条线索收口：**能复现、有栈、判到根因、已修、有用例**。

## 1. 复现（本机，javac + `java -cp`，不跑 gradle）

驱动只有一句：`ProfileSpecs.all()`。两种跨代输入，两种结局：

```
$ java -cp out;<jars> -Dunimute.profiles.dir=profiles-skew  ProfileRepro
THREW java.lang.IllegalStateException: …\index.json: 档案信封 formatVersion=2，本构建只读得懂 1：
      这是**数据与二进制不是同一次产出的**（跨代 dist）…
  at dev.unimute.preflight.version.ProfileSpecs.checkFormatVersion(ProfileSpecs.java:352)
  at dev.unimute.preflight.version.ProfileSpecs.load(ProfileSpecs.java:239)
  at dev.unimute.preflight.version.ProfileSpecs.all(ProfileSpecs.java:64)

$ java -cp out;<jars> -Dunimute.profiles.dir=skew2  ProfileRepro        # 修前
THREW java.lang.IllegalArgumentException: …\newer.json: 档案里有不认识的头键 [clientMappingTables]
  at dev.unimute.preflight.host.MappingProfile.load(MappingProfile.java:732)
  at dev.unimute.preflight.version.ProfileSpecs.load(ProfileSpecs.java:232)
  at dev.unimute.preflight.version.ProfileSpecs.all(ProfileSpecs.java:64)
```

修前的第二条就是研究线看到的形态（`all` ← `MappingProfile`，裸 `IllegalArgumentException`）；`LoaderMain`
的顶层 `catch (RuntimeException | Error)`（`LoaderMain.java:150`）把它交给 `CrashDiagnostic.of`，
于是印成 `ERROR 加载器自身崩溃 … [INTERNAL_DEFECT] 制品=… 崩在=ProfileSpecs.all(…)`，`exit=3`。

## 2. 根因（两条，第一条是病根）

1. **信封版本没人读。** `profiles/index.json` 从第一份索引起就写着 `formatVersion`，但全仓只有
   `MappingLibrary` 读自己那份 manifest 的 `formatVersion`（`MappingLibrary.java:532`），`ProfileSpecs` 一次都没读过。
   于是「这份档案是给哪一代解析器写的」这个问题**没有答案**，跨代输入不会被任何一档拦住，
   而是穿到 `MappingProfile.load` 的键检查里，以「哪个键不认识」的形式抛出来——那句话看不出是哪一侧旧。
2. **抛出来的异常没人归类。** `ProfileSpecs.all()` 只把 `IOException` 折成 `UncheckedIOException`，
   `MappingProfile.load` 的 `IllegalArgumentException` 原样上抛；`all()` 与 `LoaderMain` 之间没有任何一层
   把「输入错配」与「我们自己写崩了」分开，于是**输入错配长成了 `[INTERNAL_DEFECT]`**。

第二条为什么危险：`INTERNAL_DEFECT` 在报表里是「我们的缺陷，请把报告交给我们」，而真实处置是「换一份配套的 dist」。
两种处置对应两条完全不同的动作，混在一个码里，运维会去查加载器的 bug。

## 3. 修法（只动 `ProfileSpecs`，不新增码、不动契约）

1. `SUPPORTED_FORMAT_VERSION = 1`，两条加载路径（classpath / 目录）都先校验索引信封的 `formatVersion`：
   不相等直接拒，一句话里同时给「数据声明的那一代」「本构建读得懂的那一代」「处置是换配套 dist」。
   **缺这个键也拒**——没有版本就只能靠「哪个键不认识」猜。
2. `MappingProfile.load` 的 `IllegalArgumentException` 折成 `ProfileSpecs.ProfileRejected`（`IllegalStateException`
   子类，既有用例断言的类型不变），消息带「版本键 + 资源 + 原始原因 + 世代错配提示」，cause 保留供 `stack()` 取。

为什么不在 `entries()` 里顺带判：那一档回答的是「字段对不对」（改一份档案就够），信封版本回答的是
「这份数据是哪一代写的」（要换二进制）。混成一句话，人会去改档案，而真正错位的是那两个二进制。

## 4. 用例

`src/test/java/dev/unimute/preflight/version/ProfileFormatSkewTest.java`（新文件，未动任何既有冻结用例），四条：

| 用例 | 钉住的判据 |
| --- | --- |
| `shippedProfileStillLoads` | 正常档案一条都不许多疑（防过度拒绝） |
| `newerEnvelopeIsRefusedWithBothVersionsInTheMessage` | 信封版本比本构建新 → 拒，且消息里两个版本号都在 |
| `missingEnvelopeVersionIsRefused` | 缺 `formatVersion` → 拒，并点名这个键 |
| `newerProfileBodyNamesTheVersionAndTheSkew` | 档案体多出本构建不认识的键 → 拒，且点名版本键、资源、原始键名、世代错配 |

## 5. 验证（原样输出）

```
$ java -cp out;<jars> -Dunimute.profiles.dir=profiles-skew ProfileRepro
THREW java.lang.IllegalStateException: …index.json: 档案信封 formatVersion=2，本构建只读得懂 1：这是**数据与二进制不是同一次产出的**…

$ java -cp out;<jars> -Dunimute.profiles.dir=skew2 ProfileRepro
THREW dev.unimute.preflight.version.ProfileSpecs$ProfileRejected: 档案「1.20.1」（…newer.json）读不成： …不认识的头键 [clientMappingTables]
      ——本轮构建读得懂的档案信封是 formatVersion=1；出现「不认识的键」时先怀疑 classes 与档案不是同一次产出…

$ java -cp out;<resources>;<jars> ProfileRepro          # 不带 -D，走真实 classpath
OK profiles=[1.20.1]
```

## 6. 遗留（不在本线范围）

- 报错行里的文本走 Windows 控制台代码页时会花（本机 `GBK`），UTF-8 下正常；这与本次修法无关。
- 真正让跨代 dist 不出现，是「classes / libs / version-json 同一次 `make-dist.sh` 产出」这条流程约束；
  本次修的是「出现了就必须一句话说清是哪两代拼在一起」，不替流程兜底。
