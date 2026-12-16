# classgate — 类级闸门（缺类垫片 / 缺跨版本对应类）

纯 Python 标准库实现（无第三方依赖，Python ≥ 3.10），用来在**装载前**回答两个问题：

1. **缺类垫片**：这件制品的字节里点了一个垫片包里的类型，而我们没实现它 → 链接期 `NoClassDefFoundError`。
2. **缺跨版本对应类**：模组按 A 版名字写，目标档案里那个名字没有对应类 → `NoSuchMethodError` / 注入静默失效。

它只判**类级链接事实**，不判成员、不判行为、不判映射表本身的正确性。这个边界是刻意的：判错了会让人关掉闸门，那等于没有闸门。

---

## 一、判据：顺序即结论

`classify()` 是一条阶梯，**先命中先返回**。改顺序等于改结论，所以顺序本身是契约。

| 序 | 命中条件 | 分档 | 级别 |
| --: | --- | --- | --- |
| 1 | 在制品自己的类里 | `OK_SELF` | ok |
| 2 | `java/` `javax/` `jdk/` `sun/` `com/sun/` | `OK_JDK` | ok |
| 3 | 宿主 jar 里就有这个名字 | `OK_HOST` | ok |
| 4 | 同批装载的另一件制品提供 | `OK_SIBLING` | ok |
| 5 | 在给定的 `--libs` classpath 上 | `OK_LIB` | ok |
| 6 | `externals.tsv` 点名的前缀（构建声明的外部依赖） | `OK_EXTERNAL` | ok |
| 7 | 命中库命名空间（`library-namespaces.tsv`） | `LIB_ABSENT` | warn |
| 8 | 命中垫片前缀，且垫片树里有 | `OK_SHIM` | ok |
| 9 | 命中垫片前缀，垫片树里没有 | `SHIM_CLASS_ABSENT` | **error** |
| 10 | 映射表有行且目标在宿主 jar 里 | `OK_XVER` | ok |
| 11 | 映射表有行但目标不在宿主 jar | `XVER_TARGET_ABSENT` | **error** |
| 12 | 无行、`net/minecraft/` 顶层类 | `XVER_CLASS_ABSENT` | **error** |
| 13 | 无行、`net/minecraft/` **内部类** | `XVER_UNCOVERED` | warn |
| 14 | 制品自有命名空间（前三段、≥3 个自有类）里缺 | `SELF_SCOPE_ABSENT` | warn |
| 15 | 其余 | `UNKNOWN` | warn |

三档"我们没看过"（`XVER_UNCOVERED` / `LIB_ABSENT` / `UNKNOWN`）**既不并进通过，也不并进缺席**——三种结局在报表上是三个数。

### 为什么内部类不判红

同一个内部类，yarn 与 mojmap 在**包层就分叉**：

```
yarn      net/minecraft/client/world/ClientWorld$ClientEntityHandler
mojmap    net/minecraft/client/multiplayer/ClientLevel$ClientEntityHandler
```

而映射表对每一层嵌套不保证有行（`mojmap-intermediary-a577a487.tiny`：7423 行里内部类 2649 条）。两种解释——命名空间不对 / 表缺行——都指向"我们没看过"，没有一条指向"类不存在"。所以只有**顶层类**才允许判缺席。

### `@Mixin(targets=…)` 单独一条阶梯

targets 字符串通常是**源命名空间**（yarn）名，运行期靠 refmap 重映射，拿 mojmap 表硬判会一次造出几十条假发现。判据五步，只有最后一步叫缺席：

1. 目标命名空间里解析得动 → 正常分档；
2. `Outer/Inner` 斜杠写法换 `$` 再试（`SkyLightSectionStorage/SkyDataLayerStorageMap`）；
3. 外层在、内层没有行 → `XVER_UNCOVERED`（表的债）；
4. 简称在映射表里存在（只是包不同）→ `XVER_UNCOVERED`（yarn 名，没有 refmap 不下判决）；
5. 连简称都找不到 → `XVER_CLASS_ABSENT`（这条注入在目标版本上不会生效）。

---

## 二、退出码

| 码 | 含义 |
| --: | --- |
| 0 | 没有 error 级发现（warn 可以存在） |
| 1 | 有 error 级发现 |
| 2 | 有 warn，但被 `--strict` 升级成 error 后不通过 |
| 3 | **输入不可用**：缺 jar / 表读不了 / 豁免表理由空 → **中止，不产出任何结论** |

退出码 3 的设计理由：输入不齐时给出的"0 个问题"是假结论，比报错更危险。

---

## 三、用法

```bash
# 1) 判据自检（先跑这个：判据本身没被验证过，后面的数都不算数）
python3 classgate/selfcheck.py \
  --host unimute-src/libs/minecraft-1.20.1-intermediary.jar \
  --mappings unimute-src/libs/maps/mojmap-intermediary-a577a487.tiny \
  --shims unimute-src/src/main/java

# 2) 判一整批制品（目录里的 *.jar）
python3 classgate/classgate.py \
  --corpus /path/to/corpus \
  --host unimute-src/libs/minecraft-1.20.1-intermediary.jar \
  --mappings unimute-src/libs/maps/mojmap-intermediary-a577a487.tiny \
  --shims unimute-src/src/main/java \
  --libs unimute-src/libs/*.jar \
  --out reports/run \
  --baseline classgate/baseline.json      # 棘轮：只拦涨

# 3) 首次建立基线
python3 classgate/classgate.py ... --baseline classgate/baseline.json --update-baseline
```

常用参数：

| 参数 | 作用 |
| --- | --- |
| `--artifact A --artifact B` | 单件/多件制品（与 `--corpus` 可同时用） |
| `--namespace auto\|mojmap\|intermediary\|official` | 命名空间；`auto` 按制品投票（Fabric 制品多是 intermediary，Forge 制品多是 mojmap） |
| `--no-mixin-targets` | 不把 `@Mixin(targets=)` 当引用（默认开） |
| `--allow FILE` | 豁免表，`code<TAB>类名<TAB>理由`；**理由为空拒绝加载** |
| `--library-namespaces FILE` | 库命名空间前缀表（默认同目录 `library-namespaces.tsv`） |
| `--externals FILE` | 外部依赖前缀表（默认同目录 `externals.tsv`），这些缺席是设计 |
| `--linkage` | 额外判"抽象方法有没有被实现"（只判 jar 内声明的接口） |
| `--strict` | warn 也算失败 |
| `--emit-verdicts FILE` | 把**每一条**引用连同分档写成 TSV（默认不写；平时只需要发现） |

---

## 四、输入契约

| 输入 | 要求 | 不满足时 |
| --- | --- | --- |
| `--host` | MC 宿主 jar（intermediary 名） | 退出码 3 |
| `--mappings` | tiny v2 或 v1，表头必须含 `--from/--to` 两个命名空间 | 退出码 3 |
| `--shims` | 垫片源码根（`.java`）。**也接受整个 `src/main/java`**：顺带把产品代码的断链一起判 | 目录不存在 → 退出码 3 |
| `--libs` | 随包库 jar | 少给只会让结论偏保守（落到 `LIB_ABSENT`），不报错 |
| `externals.tsv` | `前缀<TAB>理由`，理由空拒绝加载 | 退出码 3 |
| `library-namespaces.tsv` | 同上 | 退出码 3 |

`externals.tsv` 是这套判据的必要输入，不是补丁：`build.gradle` 里 `compileOnly` / `implementation` 声明的依赖，缺席是设计。**第一版没有它的时候，在 Unimute 自家仓库上就误杀了 7 条**（night-config 5 条 + tiny-remapper 2 条）。

---

## 五、报表

- `classgate-report.json`：`format=classgate-v1`，含 `universe`（宿/表/垫片/库的 sha256 与计数）、每件制品的 `sha256/classes/refs/targets/unreadable`、`counts`、`counts.ok`、`buckets`（每条发现带 `detail` 与 `artifacts`）；
- `classgate-report.md`：同样内容的表格版，给人看；
- `verdicts.tsv`（可选）：全量分档，一行一条引用。

**报表里"没有判决行"≠"被拒绝"**：没进 `buckets` 的引用要么是 `OK_*`（在 `counts.ok` 里），要么根本没扫到（在 `universe` 的计数里能看出差）。

---

## 六、五条设计规矩（每条都有一次真实的翻车在后面）

1. **误杀比漏报贵**。判红的门槛必须比判黄高，否则闸门会被关掉。→ 内部类只报未覆盖；自有命名空间根取前三段（不是两段，否则 `com/github/` 把别的 GitHub 项目算成"你自己少打了"）。
2. **"我们没看过"不许并进"通过"，也不许并进"缺席"**。→ 三档警告独立成数。
3. **证据要分层**：`import` 是链接期需要，正文里的 `A.B.C` 可能只是静态字段 owner。→ 垫片断链只认 `import`。
4. **外部依赖必须当输入**，不能靠猜。→ `externals.tsv` 每行带 build.gradle 行号。
5. **判据自己要被判**。→ `selfcheck.py` 12 条用例，正反两向，红了就不许出报表。

### 六·补 `make_shims.py` 的方法论：按擦除描述符补上层抽象方法必漏三类

`make_shims.py` 生成的垫片桩只镜像「上游这个类自己声明的成员」，而抽象方法常挂在父类/接口链上，需要
在子类里补一条覆盖（否则「不是抽象的，并且未覆盖抽象方法」）。**按擦除后的描述符判/补这三类必错**（2026-12-16，7 条成员级 `compileJava` 冲突的根因）：

1. **上层已有实现体**（非合成、`code=True`，含 `final`）仍被当抽象补出 → 覆盖 `final` 报错，或返回型不兼容。
   实例：`class_2438.method_10321`（FINAL 具体）、`class_4080.method_25931`（FINAL 具体）。
2. **泛型抽象方法被擦成 `Object`，认不出子类已用实参覆盖** → 重复补一条同擦除方法，名称冲突。
   实例：`SimpleTicket<T>.matches(T)` 擦成 `matches(Object)`，而子类已声明 `matches(class_243)`。
3. **补出的签名用擦除类型而非代入后的类型** → 覆盖失败。实例：`class_4080.method_18788` 的 `TT;` 应为 `Map<…>`。

判据（只向保守方向收，绝不多写成员）：
- 上层任何 `code=True` 且**非合成**的同擦除键方法 → 不补；
- 沿继承路径把类签名的类型实参代入后，本类已声明覆盖 → 不补；
- 其余用**代入后的源码签名**补；代入后仍残留未绑定类型变量 → **整类跳过并点名宿主成员**（`inherited-abstract-unsubstitutable:owner#member`），不产出编不过的源码。

**合成桥 ≠ 具体实现**：javac 不认 `Object` 返回的合成桥实现了返回 `T`（T=`Map`）的抽象方法——把合成方法当「已实现」会漏补。`--selfcheck` 为此配了「泛型代入」与「代入不出」两条正反例。

---

## 七、自检做了什么

`selfcheck.py` 用 `classwriter.py` **手工造类文件**（不下载任何东西），造出 12 条用例：

| 用例 | 期望 |
| --- | --- |
| 引用一个存在的垫片类 | `OK_SHIM` |
| 引用垫片包里不存在的类 | `SHIM_CLASS_ABSENT` |
| 引用另一件制品提供的类 | `OK_SIBLING` |
| 引用宿主 jar 里就有的名字（identity） | `OK_HOST` |
| 引用映射表有行、目标存在的类 | `OK_XVER` |
| 引用目标版本不存在的顶层类 | `XVER_CLASS_ABSENT` |
| 引用 JDK 类 | `OK_JDK` |
| 引用上游库但没给库 | `LIB_ABSENT` |
| 引用自己命名空间里缺的类 | `SELF_SCOPE_ABSENT` |
| 引用 `externals.tsv` 点名的外部依赖 | `OK_EXTERNAL` |
| 垫片源码 `import` 一个不存在的同族类 | `SHIM_SELF_ABSENT` |
| **反方向**：只引用 JDK 与自己类的干净制品 | **零发现、退出码 0** |

最后一条是全套里最要紧的一条：只做正方向的判据，从来没在"误杀"上响过。
