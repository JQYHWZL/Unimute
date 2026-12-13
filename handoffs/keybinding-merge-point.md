# 键位合并点（`KeyBindingHelper#registerKeyBinding`）：greenfield，不是接线断了

## ① 修前证据：垫片自己拒绝，理由就是「我们没有那条注入」

`net/fabricmc/fabric/api/client/keybinding/v1/KeyBindingHelper.java:33-38`（原文摘）：

> `registerKeyBinding(class_304)` —— **按缺口码拒绝**，但把上游的两条前置判据先做完：
> `requireNonNull(keyBinding, "key binding cannot be null")`，以及「`GameOptions` 已经初始化就抛
> `IllegalStateException`」。缺的是**合并点**：上游把键位收进
> `KeyBindingRegistryImpl.MODDED_KEY_BINDINGS`，再由打进 `GameOptions` 的 mixin 在构造时并进按键表；
> **我们没有那条注入**，收下键位也永远不会出现在控制设置里。所以不返回、不静默登记。

改完之后**同一处文案必须同步**（从「不收下、不静默登记」改成「已收下并合并进按键表」），
否则代码与说明互相打脸。

## ② 现状判断：greenfield

全仓 `class_315`（`GameOptions`）**零引用**（`grep -rn 'class_315' src/main/java/dev/unimute` 0 命中）。
也就是说：**我们现在没有「按键表合并」这条线**，不是「接线断了」。
两种描述在报告里会被读成完全不同的两件事——前者要新建，后者只要接上。

## ③ 两条实现口径（Captain 定的，直接照做）

1. **注入点选在 `class_315` 的按键表初始化处**（不是构造里任意位置）；PR 正文要写清
   「合并发生在哪个阶段、在玩家打开控制设置之前还是之后」——顺序决定按键是否可见。
2. **并进去的必须是同一个 `KeyBinding` 实例**（不是复制一个同名的）：玩家改键要落到模组那个对象上。

## 下一步第一件事

照 `src/main/java/dev/unimute/host/builtin/ClientTickHook.java` 的形状建：
`@Mixin(targets = "net.minecraft.class_315")` 的钩子 → 「把垫片收下的键位并进按键表」的派发 →
把 `KeyBindingHelper#registerKeyBinding` 改成真的收下（并按口径同步文案）→
两方向用例（登记过的键在表里查得到 / 没登记的不在表里）+ 一条负向（同一实例）→
`fabric-api` / `modmenu` 两族的 `CLIENT_UNMAPPED` 读数（三栏 + 两棵树 jar sha，第 0 步先核两棵树同源）。
