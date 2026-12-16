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

## 修法要求（UNIM-187）

1. 由 `HostIndexJarBuilder` 重出一份，**按内容寻址**（文件名带 sha，或消费方核对 `generator.class.sha256`）。
2. 判据不能自己给自己作证：**逐包类数与真实 jar 相等**、`NativeImage` 4 条在内、
   **provenance 的 `source.classes` 等于真实 jar 的类数**。
3. 出完之后 `libs/minecraft-1.20.1-intermediary.jar` 的 `com/mojang/blaze3d/**` 应等于 142。

## 相关处置

`ScreenshotEvent` 的垫片源码挂在 `~/.capy/work/forge-shims/blocked/ScreenshotEvent.java`，
**等 187 落地再取回**；不给 `build.gradle` 加 `compileOnly` blaze3d 依赖（那会让「索引少收」变成「靠外部 jar 遮住」）。
