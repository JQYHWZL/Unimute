# 写出宿主字节的规矩（成员名 / 描述符 / 出口断言）

> 这一页是**常设规矩**，不是某一轮的说明。凡是「我们自己拼出宿主类的成员」的代码都按它执行。
> 判据只有一处定义：`src/main/java/dev/unimute/inject/MemberNameSyntax.java`。

## 一、「名字位」只能放名字，不许放键

**规矩：凡是「宿主已经有这个成员」的分支，名字位与描述符位必须显式分开传，不许把一个复合键当名字。**

成员在清单、计划、处理器表里都用**键**表示：`name + descriptor`，例如

```
onLoadBlockEntity(Lnet/minecraft/class_2586;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;Lnet/minecraft/class_2338;Lnet/minecraft/class_2586;)V
```

而 `ClassVisitor#visitMethod(access, name, descriptor, …)` 的第一个字符串位只要**名字**
（`onLoadBlockEntity`）。把键塞进去，JVM 的非限定名校验直接拒绝：

```
java.lang.ClassFormatError: Illegal method name "onLoadBlockEntity(L…;)V" in class net/minecraft/class_2818
```

**为什么「已存在」分支最危险**（2026-12-16 真实事故）：两个混入类声明**同签名**处理器是常态——fabric-api 的
`event.lifecycle.client.WorldChunkMixin` 与 `event.lifecycle.server.WorldChunkMixin` 各有一个
`onLoadBlockEntity(BlockEntity, CallbackInfo, BlockPos, BlockEntity)V`。第一个搬进宿主后，宿主就有了这个**键**；
第二个走到「宿主已有该键」那条分支，而那条分支写的是「用键本身当名字」。于是第二个处理器把整串键写进了
`visitMethod`，宿主 `net/minecraft/class_2818` 连装都装不上，整发启动 `GAME_MAIN_THREW`。

做法：宿主已有该键时走**与撞名相同的加前缀规则**（`unimute$<混入类简单名>$<类名哈希>$<原名>`），
名字位永远只出现名字。字段同理。

## 二、两个出口都断言，判据只有一份

| 出口 | 位置 | 覆盖什么 |
| --- | --- | --- |
| 注入改写之后 | `inject/injectAt/OutputBytecodeVerifier#verify` | 合入 / 实参族 / 生成式成员 / 补丁写出来的宿主字节 |
| `defineClass` 之前 | `host/WrittenBytecodeVerification#requireValid` 与 `host/HostClassLoader#findClass` | **每一份**交给我们加载器的字节，包括不经注入改写直接写出的类 |

两处调同一个函数（`MemberNameSyntax.illegalMember`），**不各写一遍**：出口不止一个，规则只能有一份。

拒绝码：

- 注入改写之后：`OUTPUT_MEMBER_NAME_ILLEGAL`（`TransformRejectionCode`，清单码，已登记 `LedgerCodes`）→
  该宿主这一批注入记 `REFUSED`，字节不交给加载器，游戏继续。
- `defineClass` 之前：`WRITTEN_BYTECODE_INVALID`（`Refusals`，归 `LOADER_DEFECT`）→ 与既有的写回校验同一个码，
  证据行里带类名、成员与非法名本身。

**归因都在我们**：名字是我们自己拼的，模组的声明里不可能出现这种字符。

## 三、判据的形状

非法字符集：`( ) ; [ / . < >` 与空白。`<init>` / `<clinit>` 是唯二例外（它们本来就带尖括号）。

两条方向都要有用例，不然判据等于常量：

1. **该拒的拒**：喂一个 `name(descriptor)` 形态的成员名 ⇒ 两个出口都带码拒绝，证据里出现那个非法名。
2. **该放的放**：普通名字（`tick`、`unimute$Xxx$abcd1234$onReload`）必须放行——这道闸门不许变成误杀源。

用例：`src/test/java/dev/unimute/inject/injectAt/MixinMemberNameSyntaxTest.java`（改写之后那一侧）、
`src/test/java/dev/unimute/host/WrittenMemberNameAtDefineTest.java`（`defineClass` 之前那一侧）。

## 四、为什么不「等 JVM 报」

`ClassFormatError` 发生在 `defineClass` 里，栈上只剩加载器：看不出是哪个混入类、哪条改写路径写的。
玩家看到的是「游戏崩了」，我们拿到的是「装不上」，两边都指不回真正写错名字的那一行。所以这一类必须在
写出去之前说出来，并且带码——码是报表能聚合的唯一入口。
