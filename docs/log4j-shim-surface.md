# log4j 垫片面：按上游 2.19.0 的定长签名补齐（UNIM-325）

判据只有一条：**预编译制品的调用点链接的是定长描述符**。{@code LOGGER.warn("x {}", a)} 编译出来是
{@code warn:(Ljava/lang/String;Ljava/lang/Object;)V}，而可变参那条的擦除描述符是
{@code (Ljava/lang/String;[Ljava/lang/Object;)V}——**两者不是一个成员**。只声明可变参时源码能编过，
链接期是 `NoSuchMethodError`，而那句报错读起来像模组写错了方法名。

先前这一族的注释里写着「同一个调用点在 varargs 形态下能编过且语义相同，所以不逐个声明」。那句话只在
「对着我们自己的类编译」时成立，对预编译制品不成立，已删除并改写进 `Logger` 的类注释。

## 1. 基线从哪来

| 事实 | 来源 | 数值 |
| --- | --- | --- |
| 上游 API 类数 | `javap`/字节扫描 `log4j-api-2.19.0.jar` | **189** 类（含 `package-info`） |
| 上游 `Logger` 成员 | 同上 | **383** 条公开成员 |
| 我们的 log4j 源文件 | `src/main/java/org/apache/logging/**` | 49 个（本轮 +10） |
| 双方都声明了的类 | 逐成员比对 | 31 个，合计上游 681 条成员，我们缺 **62** 条 |

语料面（45 件 1.20.1 制品，`~/.capy/work/corpus1201`）对 log4j 的引用：**93 条 distinct 引用**，
本轮前满足 80 条，本轮后满足 **82** 条；剩 11 条全在 `log4j-core`（见 §5）。

## 2. 本轮补了什么

### 2.1 `org.apache.logging.log4j.Logger`：383 / 383，一条不缺

每一族都按上游 2.19.0 的同名同描述符成员声明：六个级别 × 24 条（无 Marker）+ 六个级别 × 24 条（带
Marker）、`log(Level, …)` 48 条、`entry/exit/traceEntry/traceExit`、`printf`、`catching/throwing`、
`getMessageFactory/logMessage`、`atLevel/atX/always`、`isEnabled(Level[, Marker])`、
`isXEnabled([Marker])`。

语义只有**一处**落地：`logMessage(Level, Marker, String fqcn, StackTraceElement, Message, Throwable)`
（上游同签名）。其余成员都是「把实参变成一条 `Message` 再交给它」，与上游 `AbstractLogger` 同形：

| 形参 | 落地 | 依据 |
| --- | --- | --- |
| `(String, Object…)` / `(String, Object p0…p9)` | `MessageFactory#newMessage` → `ParameterizedMessage` | `{}` 替换、末位异常、转义、多余实参四条都用上游 jar 实跑对齐过（下表） |
| `(String, Throwable)` / `(Message, Throwable)` | 异常挂在记录上，不占 `{}` 槽位 | 同上 |
| `(Object)` / `(CharSequence)` | `String.valueOf` | 上游 `AbstractLogger` 同形 |
| `(Supplier)` / `(MessageSupplier)` | **先判级别门槛再求值** | 延迟求值就是它存在的理由；用例 `messageSuppliersAreOnlyEvaluatedWhenTheLevelWrites` 钉住 |
| `(String, Supplier<?>…)` | 逐个求值后按 `(String, Object…)` 走 | 同上 |
| `printf(Level, …)` | `String.format`，不做 `{}` 替换 | 上游用另一族消息工厂 |
| `entry/exit/traceEntry/traceExit` | 真写一行、真返回 `EntryMessage` | 见 §2.3 |
| Marker 族（48 条/级） | 与不带 Marker 完全相同的行 | `java.util.logging` 没有 marker 过滤；**不伪造过滤效果**，也不吞行 |

`ParameterizedMessage` 的语义用上游 `log4j-api-2.19.0.jar` 的同一组输入逐条对过（17 组，逐字一致）：

| 输入 | 上游 | 我们 |
| --- | --- | --- |
| `("a {}", [x])` | `a x` / throwable=null | 同 |
| `("a {}", [x, ex])` | `a x` / throwable=ex | 同 |
| `("a", [ex])` | `a` / throwable=ex | 同 |
| `("a {} b {}", [x, ex])` | `a x b java.lang.RuntimeException: boom` / throwable=null | 同 |
| `("a", [x, y])` | `a`（多余实参丢弃） | 同 |
| `("a " + `\` + `{} {}", [x])` | `a {} x` | 同 |
| `(null, [])` | `null`，`getFormat()==null` | 同 |
| `("a {}", [Object[]{x, y}])` | `a [x, y]` | 同 |

模组可观察的一处行为变化：**多余实参不再追加到正文末尾**。旧实现按 `[a, b]` 追加（当时理由是「少一行信息
更糟」），但那与上游不一致，且会让「实参个数写错」的模组看起来没问题。现在与上游一致：丢弃。

### 2.2 `org.apache.logging.log4j.LogManager`

新增 `getFormatterLogger()/(String)/(Class)/(Object)`、`getRootLogger()`、`getLogger(Object[+ MessageFactory])`、
`getLogger(MessageFactory)`、`exists(String)`、`FACTORY_PROPERTY_NAME`、`ROOT_LOGGER_NAME`。

`getFormatterLogger` 按上游做法实现：**换的是消息工厂**（`StringFormattedMessage`，`%s` 风格），
不是同一只日志器换个名字——所以 `logger.getMessageFactory()` 在两种日志器上答的不是同一个东西，
用例 `formatterLoggerUsesPercentStyleWhileTheDefaultLoggerUsesBraces` 钉住这一条。

同一名字配不同工厂在缓存里是**两只日志器**（工厂是日志器状态的一部分，合并会让 `getFormatterLogger("x")`
把 `getLogger("x")` 也变成 `%s` 风格）。

仍未声明（属上下文模型，不是签名债）：`getContext(...)` 6 条、`shutdown(boolean…)` 4 条、`getFactory/setFactory`、
三个 `protected getContext`。共 17 条，见 §5。

### 2.3 新增类型（全部是上游 2.19.0 已有的类型，不造上游没有的）

| 类型 | 上游成员 | 我们 | 说明 |
| --- | --- | --- | --- |
| `util.MessageSupplier` | 1 | 1 | `Logger` 的 `(MessageSupplier)` 族要用它 |
| `spi.ExtendedLogger` | 36 | 36 | `fqcn` 一族；全部默认实现落到唯一写出点 |
| `spi.LoggerRegistry` | 10 | 10 | 真的两级表（工厂类名 → 名字 → 日志器），不是空壳 |
| `message.EntryMessage` | 0（空接口） | 0 | `traceEntry` 的返回类型 |
| `message.FlowMessage` | 2 | 2 | `EntryMessage` 的父接口 |
| `message.ExitMessage` | 0（空接口） | 0 | 与 `EntryMessage` 成对 |
| `message.FlowMessageFactory` | 4 | 4 | 造流程消息的接口 |
| `message.DefaultFlowMessageFactory` | 7 | 7 | 真实现；**退出行不打耗时**（我们没有与记录绑定的时间戳链），差异写在类注释 |
| `message.ParameterizedMessageFactory` | 13 | 7 | `INSTANCE` + 三条 `MessageFactory` 方法 + 两条定长便捷；缺的是 `newMessage(String,Object…)` 的 3..10 参定长族 |
| `message.StringFormattedMessage` | 9 | 9 | `%s` 风格消息 |

`message.Message` 同时被对齐到上游：上游只有 `getFormattedMessage/getFormat/getParameters/getThrowable`，
旧实现多声明了一条 `String getMessage()`（上游没有）。删掉它是因为 `FlowMessage` 要求
`Message getMessage()`——两条一起声明是编译期的返回类型冲突。这条改动碰到两处既有测试的夹具
（`Log4jCoreMessageSurfaceTest` 的一条断言、`LogBuilderKindTest` 的一个 `Message` 哑实现），两处都改成
断言/实现上游真实成员，强度不变。

## 3. 「varargs 冒充定长」的清扫

### 3.1 判据

一个成员进清单，要同时满足三条：①上游有**定长**成员（asm `ACC_VARARGS` 未置位）；②我们只声明了同形的
**可变参**成员（`foo(A...)` 的擦除形态 `foo(A)` 与之相同）；③我们没有声明那条定长成员本身。

`foo(A...)` 擦除成 `foo(A[])`，所以它能满足引用 `foo([LA;)`，**不能满足** `foo(LA;)`。

### 3.2 闸门（本机可跑、报 `文件:行`）

```bash
python tools/lint/varargs-signature-debt.py --repo=.     --corpus-refs=<语料引用面 json> --prove
```

它读三样东西：上游基线 `libs/shim-upstream-surface-*.tsv.gz`（3932 类 / 19973 公开成员，带 sha256 provenance）、
我们**编译后的** `build/classes/java/main`（描述符是字节真值，不从源码猜）、`src/main/java/**`（只为把类名翻成
`文件:行`）。两个方向都查：

| 方向 | 形态 | 后果 |
| --- | --- | --- |
| 上游定长 / 我们只有可变参 | 上游 `foo(A)`，我们只声明 `foo(A...)` | 模组链接 `foo(LA;)` → `NoSuchMethodError` |
| 上游可变参 / 我们只有定长 | 上游 `foo(A...)`，我们只声明 `foo(A)` | 模组链接 `foo([LA;)` → `NoSuchMethodError` |

退出码：`0` 干净；`1` 有缺口（有语料引用的那一档一定要修，零引用的进待办清单）；`2` 输入有问题
（先跑 `compileJava`）。`--prove` 会**注入一条合成缺口**（删掉
`net/minecraftforge/common/ForgeConfigSpec$Builder#comment(String)`）并要求脚本恰好报出那一条——
「闸门能失败」是这条闸门自己的用例，不是嘴上的承诺。

### 3.3 本轮读数

```
varargs-signature-debt: baseline=shim-upstream-surface-fe28d5b9.tsv.gz
  classes=3471 members=19973 debt=0 corpus-referenced=0
PROVE rows=1 ('net/minecraftforge/common/ForgeConfigSpec$Builder', 'comment')
PROVE ok: the checker reports exactly the injected row
```

覆盖前缀：`net/minecraftforge/**`、`org/spongepowered/**`、`net/fabricmc/**`、`cpw/mods/**`、
`com/electronwill/**`、`org/apache/logging/**`（共 3471 个我们自己的类）。

语料侧独立复核（另一套判据，不共用上面的实现）：三个上游前缀下被语料引用的成员里，**774 条**由我们声明的
定长成员直接满足；另有 **8 条**引用命中的是两边都声明为可变参的成员（引用描述符末位本身就是数组），属正常。

**同类还有谁（逐条坐标）**：**0 条**——不是「没查」，是六前缀、两个方向、3471 个类都查过且为 0，且闸门能报出
注入的缺口。清零的原因是先前各轮已按 `libs/shim-surface/shim-surface-gaps.tsv` 的 `fill` 队列补齐了定长形态；
那份队列里还剩 992 条 `fill`，属「成员整个没声明」（另一个族），不是这一族。

## 4. 未按语料验证的部分（写明，不粉饰）

- **157 个上游 `log4j-api` 类我们没有**（`org.apache.logging.log4j.core.*` 之外的那些：`message.*` 的
  Reusable/Map/StructuredData 一族、`util.*` 的 StringBuilderFormattable/Timer 一族等）。它们**一条语料引用都没有**，
  本轮按「先补语料引用到的」排序，后续批次再补；补的时候同样要按上游签名，不许按「能编过」裁剪。
- **两类语义差距**（已写进类注释）：Marker 不参与过滤（JUL 无等价物）、`fqcn` 不参与输出（我们没有调用点定位）。
  两者都是「声明齐、语义不假装」，不是缺口。
- 本轮新增的 `ExtendedLogger`/`LoggerRegistry`/`FlowMessage` 一族在 45 件语料里**零引用**——它们的正确性
  只有形态与语义用例覆盖，没有真实制品验证。这条写在这里，就是不把「形态对」说成「跑过」。

## 5. 剩余债（有数、有归属）

1. **`log4j-core` 11 条被语料引用的成员**（每件各 1 次，来自 1~2 件制品）：

   | 成员 | 说明 |
   | --- | --- |
   | `PatternLayout#createLayout(String, PatternSelector, Configuration, RegexReplacement, Charset, boolean, boolean, String, String)` | `log4j-core` 声明，我们没有 |
   | `RandomAccessFileAppender#createAppender(…)`（11 参） | 同上 |
   | `RandomAccessFileAppender#start/isStarted/append` | **不在这两个类上声明**，属 `AbstractAppender`/`AbstractLifeCycle` 继承面 |
   | `core.Logger#addAppender(Appender)`、`#setLevel(Level)` | 没有 appender 体系，属能力缺口 |
   | `core.LoggerContext#getContext()`、`ConfigurationFactory#getInstance()`、`#getConfiguration(LoggerContext, ConfigurationSource)`、`ConfigurationSource#fromUri(URI)`、`Configurator#reconfigure(Configuration)` | 上下文/配置子系统 |

   这一组不是签名债，是**能力**债（`log4j-core` 的配置与 appender 体系），要做得先决定我们是否提供
   真的 appender/配置模型；在那之前它们应记为 `CAPABILITY_GAP` 而不是补齐假实现。
2. **`LogManager` 的上下文族 17 条**、**`ParameterizedMessage` 的 14 条**（`String[]` 构造器、递归标记常量等）、
   **`SimpleMessage` 6 条**、**`LoggerContext` 13 条**——都在 §1 的 62 条里，按批次做，全部要先过「上游签名」这一关。

## 6. 复现

```bash
# 上游成员面
java -cp log4j-api-2.19.0.jar …                       # javap 逐成员
# 语料引用面（45 件，本机语料根）
python <scratch>/scan.py corpus <corpus1201>
# varargs 债清扫（20 对 / 36 条上游定长成员 / 0 缺口）
python <scratch>/varargs_sweep.py
```

扫描脚本与中间产物（`upstream.json`/`ours.json`/`corpus.json`/`varargs-debt.tsv`）留在
`~/.capy/work/p1knad/log4j-scan/`；它们是**证据**，不是仓内产物，所以没有进仓。
