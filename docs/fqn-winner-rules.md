# 同一个 FQN 两份定义时，谁赢由登记表决定

2026-12-19 起，`scripts/fqn-collision.py` 的胜者判据不再是「打包顺序 + 收尾那句我们赢」，
而是 `scripts/fqn-winners.tsv` 的**逐条登记**：每个与运行期库撞名的 FQN 声明胜者（`ours` / `upstream`）
与依据落点，闸门拿真实产物字节核对登记有没有兑现。没登记即红；登记了但产物里不是那一方，也红。

## 为什么必须这样

以前两条发行渠道靠**次序**取胜：入口 jar 先解库、后拷我们的类（我们覆盖上游），
loader-dist 的 `classpath.txt` 第一行是我们的 jar。次序正确时两边行为一致，但**没有一处声明过谁该赢**：

- 顺序被改回去（A3 那次事故）时，玩家跑的是上游那份，而仓内所有用例验的都是我们那份，两边全绿；
- 想验「我们的垫片语义真的生效」，只能去读两个 shell 脚本的行号，读不出结论。

现在顺序只是**兑现手段**，不是判据本身：判据是登记表，证据是产物字节。

## 判的是类 FQN，不是 `.java` 文件

`src/main/java/org/spongepowered/**` 今天有 72 个垫片文件，产出 **86 个 class 条目**：
内部类（`At$Shift`、`MixinEnvironment$Side`、`Injector$InjectorData` 这类）是独立 FQN，同样会与上游撞名。
其中 84 个与 `mixin-0.8.5` 撞名，另 2 个是我们自己的助手类（`InjectionPoint$InjectionPointDataHolder`、
`InjectionPoint$Specifier`）上游没有。只按文件登记会漏掉 14 个同样在跑的内部类，所以登记表按 FQN 写。

这几个数字会随垫片增减变化，**以闸门自己打印的 `registry=` / `colliding-fqns=` 为准**：
登记表头部的数字每次重新生成时重算，本文件这里只是让人先有个量级。

## 依据码只有四个（闸门会校验，写别的直接退出 2）

| 依据码 | 含义 | 今天用它的落点 |
| --- | --- | --- |
| `generated-abi` | 我们的注入引擎按内部名**生成字节码**（构造/调用），ABI 由我们这份定 | `CallbackInfo`、`CallbackInfoReturnable`（`dev/unimute/inject/injectAt/InjectTransform.java:55,58`） |
| `prod-import` | 产品代码（非垫片区）import 它，运行期由我们这份作答 | `Mixin`、`Inject`、`At`、`Shadow`（`host/builtin/*Hook.java`） |
| `prod-descriptor` | 产品按注解描述符 / 内部名字符串读它，类本身不加载 | 转换器与引擎的注解识别（`convert/MixinClassReader.java`、`convert/member/MemberAnnotations.java`、`inject/**`） |
| `shim-island` | 只有我们自己的垫片之间互相引用；上游引擎类在宿主里零实例化 | 引擎内部类型、SPI 接口（`InjectionInfo`、`Target`、`IMixinService`…） |

## 为什么全部判 `ours`

- **「必须上游赢」要求上游那份真的会被执行。** 上游 0.8.5 的引擎入口在产品代码里零实例化
  （`MixinBootstrap` / `MixinProcessor` / `MixinTransformer` / `MixinService` 在产品代码命中 0），
  宿主里 `org.spongepowered/**` 的执行者只有我们这一份。把某条判给 `upstream` 只会让我们互引的垫片岛
  挂到另一套成员范围上：今天零收益、纯风险。
- **「两边都不该有」要求双方都没有消费者。** 表里没有一条满足：上游 jar 内部对每一条至少 1 处引用，
  或产品/引擎引用它。这类类真出现时，删掉垫片同时删掉本行；闸门会把「删了但还撞」重新判红。

这两条判据也是这道闸门唯一允许表变化的方向：**判据变了要写进本文件的判据段，不是把红改成绿。**

## 两条渠道各自的证据形态

| 渠道 | 证据 | 判据 |
| --- | --- | --- |
| 入口 jar（`scripts/entry-jar.sh`） | 打包暂存树的字节 | 登记 `ours` 的 FQN 在暂存树里必须逐字节等于我们的类产物；登记 `upstream` 的必须等于上游那份 |
| loader-dist（`scripts/loader-dist.sh`） | `classpath.txt` 的次序 + 字节 | 登记 `ours` 的 FQN 必须在我们 jar 里且我们先被看见；登记 `upstream` 的必须反过来 |

loader-dist 的 `lib/*.jar` 是**上游原件**（`mixin-0.8.5.jar` 带 `MUMFREY.SF/RSA` 签名），
改写它会伪造第三方模组文件的完整性凭据，所以那条渠道不做内容去重，只做「次序 + 字节」核对。
入口 jar 没有这个顾虑：它是我们自己打的包，同一个 FQN 在暂存树里只有一份。

## 怎么加一行

1. 闸门会红并打印 `FQN_COLLISION unregistered name=<fqn> jar=<坐标>`；
2. 先回答「宿主里谁会执行这个类」：是产品代码、还是我们生成的字节码、还是只有垫片之间互引；
3. 按上面四个依据码挑一个，写清 `路径:行号` 落点（或 `上游内部引用 N 处` 这种可重算的计数）；
4. 加行，重跑 `bash scripts/tests/fqn-winners.sh` 与打包脚本。

给不出证据就停下：这道闸门存在的意义，就是不让「反正我们后写」这种假设过关。
