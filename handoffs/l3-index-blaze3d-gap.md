# `com/mojang/blaze3d/**` 不是索引缺口，是我们的尺子错了

> **2026-12-17 更正：本文最初结论「我们的索引少收 116 类」是错的。**
> 正确结论是：**这些类都在，只是在 intermediary 命名空间里被混淆成了 `net/minecraft/class_*`；
> 我的统计量的是 mojmap 名，所以量出来是 0。** 这一条由 UNIM-187 用 tiny 表逐条对齐推翻。
> 留错的结论比不留更糟，所以本文整篇重写，原始数据全部保留。

## 错在哪（判据错，不是数据错）

我当时的判据是「在宿主 jar 里 `grep` 那个**mojmap 名**」，而宿主 jar 的命名空间是 **intermediary**：

```
$ unzip -l libs/minecraft-1.20.1-intermediary.jar | grep -c "NativeImage"
0                      ← 这个 0 是「没有叫这个名字的条目」，不是「没有这个类」

$ grep -P "^c	com/mojang/blaze3d/platform/NativeImage	" libs/maps/mojmap-intermediary-a577a487.tiny
c   com/mojang/blaze3d/platform/NativeImage   net/minecraft/class_1011      ← 它叫这个

$ unzip -l libs/minecraft-1.20.1-intermediary.jar | grep -c "class_1011.class"
4                      ← 本体 + 3 个嵌套（Format / InternalGlFormat / WriteCallback）
```

`official-mojmap-intermediary-d725f882.tiny` 同一行：

```
c   ehk   com/mojang/blaze3d/platform/NativeImage   net/minecraft/class_1011
c   ehk$a com/mojang/blaze3d/platform/NativeImage$Format   net/minecraft/class_1011$class_1012
```

**所以 142 与 26 的差是尺子差**：我一边数的是 mojmap 名下的条目（那条路在宿主 jar 里天然为 0），
另一边数的是真实 jar 的类。两个数不在同一个命名空间里，相减没有意义。

## 正确做法（垫片里怎么用 blaze3d 的类型）

**垫片按运行期命名空间写，不写 mojmap 名。** 例：`ScreenshotEvent` 的 `NativeImage` 参数写成
`net.minecraft.class_1011`，不是 `com.mojang.blaze3d.platform.NativeImage`。

查法一条命令：

```bash
grep -P "^c	<mojmap 全名>	" libs/maps/mojmap-intermediary-a577a487.tiny
```

## 同族的真正缺口：成员级（这一节仍然成立）

有两处**仍然是真的**，但性质要说清：不是「索引少收」，是**上游用的是 Forge 给 MC 补的成员，
vanilla-intermediary 面里没有**。

### 例一：`NetworkManager.channel()`

```
$ javap -p -s -cp libs/minecraft-1.20.1-intermediary.jar net.minecraft.class_2535 | grep -i channel
  private io.netty.channel.Channel field_11651;      ← private，没有访问器
$ javap -p -s -cp ... class_2535 | grep -A1 method_10753
  public static net.minecraft.class_2535 method_10753(java.net.InetSocketAddress, boolean);   ← connectToServer，不是 channel()
```

### 例二：`ServerPlayer.connection`

```
$ javap -p -cp libs/minecraft-1.20.1-intermediary.jar net.minecraft.class_3244 | grep class_2535
  private final net.minecraft.class_2535 field_14127;   ← private，上游靠 Forge 的 access transformer 放宽
```

这两条让 `TextComponentHelper` 与 `NetworkHooks.getConnectionType(Supplier)` 写不了，
处置是**抛并带码**（`CONNECTION_CHANNEL_ACCESSOR_ABSENT`），不返回 `VANILLA`。

## 三种「查不到」必须分开（这是我这一轮连犯四次的根因）

| 现象 | 真因 | 判据 |
| --- | --- | --- |
| `grep` mojmap 名得 0 | **命名空间不同**，类其实在 | 先查 mapping 再查 jar |
| 类在、成员是 `private` | 上游靠 **Forge AT / 补丁方法** 放宽 | `javap -p` 看 access |
| 类真不在真实 jar 里 | 索引整类少收 | 对齐真实 jar 的条目 |

**四次同形错**：按文件名数嵌套类、`grep` 数 SRG 名（把 javadoc 算成代码）、只扫描述符判依赖、
以及这一次「拿 mojmap 名去 intermediary jar 里 grep」。共同点是**把「我的尺子量不到」读成了「不存在」**。

## 保留的原始数据（供复核，不要按它下结论）

```
forge-1.20.1-47.4.28-universal.jar 里 com/mojang/blaze3d 条目: 23
client-1.20.1-…-srg.jar 里 com/mojang/blaze3d 条目: 142（含目录条目）
libs/minecraft-1.20.1-intermediary.jar 里 com/mojang/blaze3d 条目: 26（含目录条目）
libs/minecraft-1.20.1-intermediary.jar 里 class_1011*.class: 4   ← 真正的答案
```
