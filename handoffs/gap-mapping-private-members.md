# 缺口：映射表不覆盖 private 成员 → 注入按「成员不存在」被拒

**结论先说**：`fabric-api` 的 `FireBlockMixin` 要注入 `class_2358#getBurnChance` / `#getSpreadChance`，
而 `official → mojmap → intermediary` 表里 `class_2358` **没有这两条成员行**，于是投影没有素材，
注入侧只能按 `TARGET_MEMBER_UNRESOLVED owner=HOST` 拒绝。**我们的索引没错**（字节里方法就在），
错的是「表没有这一行」——这不是 host 路径能修的。

## ① mixin 注解原文（`fabric-content-registries-v0` 内 `FireBlockMixin.class`，`javap -v` 常量池）

```
value=[class Lnet/minecraft/class_2358;]
method=["<init>"]          ← 这条 APPLIED（map 里有 <init> 行）
method=["getBurnChance"]   ← 被拒
method=["getSpreadChance"] ← 被拒
```

## ② 映射表里 `class_2358`（official `csj`）只有一行成员

`libs/maps/official-mojmap-intermediary-d725f882.tiny`（sha256 `d725f882fa627d7353354fe208ba577b11edb6dd306a3f5c1f9c22b96f010176`）：

```
c	csj	net/minecraft/world/level/block/FireBlock	net/minecraft/class_2358
	m	()V	a	bootStrap	method_10199
```

没有 `getBurnChance`，也没有 `getSpreadChance`。

## ③ 真实字节里这两个方法存在（patched 1.20.1 客户端 jar）

```
javap -p -cp D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar csj
  private int n(dcb)     ← getBurnChance(BlockState)
  private int o(dcb)     ← getSpreadChance(BlockState)   （dcb = BlockState）
```

## ④ 结论

**表无行 → 投影无素材 → 注入按 `TARGET_MEMBER_UNRESOLVED` 拒**。三选一里定死在第 ① 档（映射/版本线），
既不是「我们索引缺」（索引只按表投影，表里没有它就没有可投影的键），也不是「注入判据缺陷」。

## ⑤ 待办（版本 / 映射线）

1. 在 `official → mojmap → intermediary` 表里补 `class_2358#getBurnChance`（`csj#n(dcb)`）与
   `#getSpreadChance`（`csj#o(dcb)`）两行；**或**
2. 明确写下「该表按构造不覆盖 private 成员」这一口径，并让消费方据此归因。

> **附一条判据（请一并加进口径）**：`private` 方法不进 mojmap 表是**上游数据形态**，不是我们漏了；
> 但「模组注入私有方法」在 Mixin 生态是合法的。所以遇到「表里没有该成员行」时，必须明确说
> **「映射表未覆盖」**，而不是记成 **「成员不存在」**——两者对玩家的含义完全相反。
