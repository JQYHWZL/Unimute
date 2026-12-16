# 我们的索引少收 116 类：`com/mojang/blaze3d/**` 四处实测原文

> **产出方 `HostIndexJarBuilder`（`preflight/host/**`），修法见 UNIM-187。**
>
> 这些原文由 B 泳道（垫片补全 B：`net/minecraftforge`）在 2026-12-16 为 `ScreenshotEvent` 编译失败取证时抄下，
> 经 UNIM-145 与 172 各自复核一致。放在这里是为了让 187 与后来的人不用再来问一遍。

## 起因

写 `net/minecraftforge/client/event/ScreenshotEvent` 时编译报 4 条 `找不到符号`，全部落在
`com.mojang.blaze3d.platform.NativeImage` 出现的位置（第 3 / 28 / 34 / 40 行）。
本文件是「它到底该从哪儿来」的取证。

## 四处实测

**① 加载器实际用的宿主 jar（`libs/minecraft-1.20.1-intermediary.jar`）**

```
$ unzip -l libs/minecraft-1.20.1-intermediary.jar | grep -c "NativeImage"
0
$ unzip -l libs/minecraft-1.20.1-intermediary.jar | grep -c "com/mojang/blaze3d"
26
$ unzip -l libs/minecraft-1.20.1-intermediary.jar | grep "blaze3d" | awk '{print $4}' | grep -v '\$'
com/mojang/blaze3d/
com/mojang/blaze3d/platform/
com/mojang/blaze3d/platform/TextureUtil.class
com/mojang/blaze3d/platform/GlStateManager.class
com/mojang/blaze3d/platform/GlConst.class
com/mojang/blaze3d/platform/GLX.class
com/mojang/blaze3d/systems/RenderSystem.class
```

其余 20 条全是 `GlStateManager$class_xxxx` / `RenderSystem$class_xxxx` 嵌套。

**② Forge 补丁后的 version jar（`D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar`）**

```
NativeImage: 0
com/mojang/blaze3d 总数: 23
```

`1.20.1-47.4.10` 那只同样是 `0 / 23`。

**③ `client-extra` 与 `-slim`（`D:/Minecraft/meta/libraries/net/minecraft/client/1.20.1-20230612.114412/`）**

```
client-1.20.1-20230612.114412-extra.jar : NativeImage 0
client-1.20.1-20230612.114412-slim.jar  : NativeImage 0
```

**④ `client-1.20.1-20230612.114412-srg.jar` —— 真实来源在这里**

```
$ unzip -l ".../client-1.20.1-20230612.114412-srg.jar" | grep -c "NativeImage"
4
com/mojang/blaze3d/platform/NativeImage$Format.class
com/mojang/blaze3d/platform/NativeImage$InternalGlFormat.class
com/mojang/blaze3d/platform/NativeImage$WriteCallback.class
（第四条是 NativeImage.class 本体）

$ unzip -l ".../client-1.20.1-20230612.114412-srg.jar" | grep -c "com/mojang/blaze3d"
142
```

**⑤ 库面**：`D:/Minecraft/meta/libraries` 里名字含 `blaze|client|minecraft` 的 20 只 jar 逐个 `grep -c NativeImage`，
**全部为 0**。

## 结论：三条里第一条

| 候选解释 | 是否成立 | 依据 |
| --- | --- | --- |
| 它本来就不在这只 jar | **不成立** | SRG 客户端 jar 里有 4 条 |
| 它由库提供 | **不成立** | 库面 20 只 jar 零命中 |
| **我们的索引少收了** | **成立** | 见下表 |

| | `com/mojang/blaze3d/**` | `NativeImage` |
| --- | --- | --- |
| `client-1.20.1-…-srg.jar`（真实来源） | **142** | 4 |
| `libs/minecraft-1.20.1-intermediary.jar`（我们在用的） | **26** | 0 |

**少 116 个类。** 剩下 26 个只是 `GlStateManager` / `RenderSystem` / `TextureUtil` / `GlConst` / `GLX` 几族的壳，
所以这只 jar **不是「完整客户端 + 改名」，而是某个子集**。

## 为什么这条比一个编不过的类严重

它是**假缺口**的经典形态：我们会把「我们没收到」记成「上游没有」。影响面是所有碰 `blaze3d` 的客户端垫片
（`PoseStack` / `MatrixStack`、`NativeImage`、`RenderSystem` 的其余成员）——编译期一律看不见目标，
而 `ScreenshotEvent` 只是第一个撞上的。


## 复现（四条命令，任一台有这几只 jar 的机器都能重跑）

```bash
# ① 我们在用的宿主 jar
unzip -l libs/minecraft-1.20.1-intermediary.jar | grep -c "com/mojang/blaze3d"   # 期望 26（应为 142）
unzip -l libs/minecraft-1.20.1-intermediary.jar | grep -c "NativeImage"          # 期望 0（应为 4）

# ② 真实来源
unzip -l "D:/Minecraft/meta/libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar"   | grep -c "com/mojang/blaze3d"                                                  # 142
unzip -l "D:/Minecraft/meta/libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar"   | grep -c "NativeImage"                                                          # 4

# ③ Forge 补丁后的 version jar（不含 blaze3d 全量，别拿它当来源）
unzip -l "D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar" | grep -c "com/mojang/blaze3d"  # 23

# ④ 库面排除
for j in $(find "D:/Minecraft/meta/libraries" -name "*.jar" | grep -i "blaze\|client\|minecraft"); do
  n=$(unzip -l "$j" 2>/dev/null | grep -c "NativeImage"); [ "$n" -gt 0 ] && echo "$n $j"
done                                                                             # 无输出
```

> `D:/Minecraft/meta/**` 只读引用，`D:/Minecraft/profiles/**` 一字节不读写。

## 一句话

**我们不是「上游没有」,是「我们没收」——`libs/minecraft-1.20.1-intermediary.jar` 的 `com/mojang/blaze3d/**` 是 26，
真实来源是 142。** 在修好之前，任何「这个类上游不存在」的结论在 blaze3d 命名空间里都不成立。

## 同族第二种形态：类在、成员不在

`blaze3d` 那条是**整类**没收到。同一次补类里还撞到**成员级**的同族缺口，两例，原文如下。

### 例一：`NetworkManager.channel()` 不存在

垫片 `NetworkHooks.getConnectionType(Supplier<Connection>)` 上游走 `connection.get().channel()`：

```
$ javap -p -s -cp libs/minecraft-1.20.1-intermediary.jar net.minecraft.class_2535 | grep -i channel
  private io.netty.channel.Channel field_11651;
    descriptor: Lio/netty/channel/Channel;

$ javap -p -s -cp libs/minecraft-1.20.1-intermediary.jar net.minecraft.class_2535 | grep -A1 method_10753
  public static net.minecraft.class_2535 method_10753(java.net.InetSocketAddress, boolean);
    descriptor: (Ljava/net/InetSocketAddress;Z)Lnet/minecraft/class_2535;    ← 这是 connectToServer，不是 channel()
```

`channel` 在 intermediary 里是 **private 字段**，没有任何访问器；上游用的是 **Forge 给 `NetworkManager` 打的补丁方法**。
处置：该重载抛 `CONNECTION_CHANNEL_ACCESSOR_ABSENT`，**不返回 `VANILLA`** ——
装了 Forge 的对端会被当成原版，症状出现在离这里很远的地方。

### 例二：`ServerPlayer.connection` 是 private

垫片 `TextComponentHelper.isVanillaClient` 上游取 `ServerPlayer.connection`（SRG `f_8906_`）再交给上面那个重载：

```
$ javap -p -cp libs/minecraft-1.20.1-intermediary.jar net.minecraft.class_3244 | grep -E "class_2535"
  private final net.minecraft.class_2535 field_14127;
```

同样是 **private**，上游靠 Forge 的 access transformer 放宽。**两层都缺**（字段不可读 → 拿不到连接 → 通道也没访问器），
所以 `TextComponentHelper` **没有写**：写一个「非玩家源能用、玩家源必抛」的类，等于给调用方一个
「看起来有了、跑起来才炸」的假象，比 `NoClassDefFoundError` 更难查。

## 两种形态的区分（写 handoff 的固定维度）

| 形态 | 例子 | 判据 | 修法 |
| --- | --- | --- | --- |
| **整类未收到** | `com/mojang/blaze3d/**` 26 vs 142 | 类名在真实 jar 里、不在我们的索引里 | 索引补全（UNIM-187） |
| **类在、成员不在** | `class_2535` 的 `channel()`；`class_3244` 的 `field_14127` | 类在、上游用的那个成员是 private 或由 Forge AT 放宽 | 同上，且要能说清「是 vanilla 面本来没有」还是「我们收漏了」 |
| **第三方库没进编译面** | `org.jline.reader.*` 没 `compileOnly` | 类不在任何 MC jar 里 | `build.gradle`，见 `jline-not-on-compile-classpath.md` |
| **依赖顺序没轮到** | `ForgeCommand` 要 7 个子命令 | 类在同泳道但还没写 | 先写被依赖的 |

**四种债主不同，不许混写**——混了就会有人用一个动作去盖另一个（例如给 `build.gradle` 加 `compileOnly blaze3d` 会把索引缺陷遮成假绿）。

## 修法要求（UNIM-187）

1. 由 `HostIndexJarBuilder` 重出一份，**按内容寻址**（文件名带 sha，或消费方核对 `generator.class.sha256`）。
2. 判据不能自己给自己作证：**逐包类数与真实 jar 相等**、`NativeImage` 4 条在内、
   **provenance 的 `source.classes` 等于真实 jar 的类数**。
3. 出完之后 `libs/minecraft-1.20.1-intermediary.jar` 的 `com/mojang/blaze3d/**` 应等于 142。

## 相关处置

`ScreenshotEvent` 的垫片源码挂在 `~/.capy/work/forge-shims/blocked/ScreenshotEvent.java`，
**等 187 落地再取回**；不给 `build.gradle` 加 `compileOnly` blaze3d 依赖（那会让「索引少收」变成「靠外部 jar 遮住」）。
