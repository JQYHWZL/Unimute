# `net/minecraftforge/**` 480 个类的 A/B/C 分档（按「谁消费它」）

> 表：`handoffs/forge-consumer-tiers.tsv`（480 行）　日期：2026-12-17

## 判据（按 Captain 裁定写死）

| 档 | 判据 | javadoc 该怎么改 |
| --- | --- | --- |
| **C** | 接口 / 注解 / 抽象类：**无实现**，不涉及「谁是主实现」 | **不改** |
| **B** | **产品代码**（`src/main/java/dev/unimute/**`）引用了它 → 仍在主路径 | 不改，或只加一句「模组可覆盖」 |
| **A** | 只有模组字节消费 → 真兜底候选 | 加「兜底」前提句 |

**硬要求（Captain 定的）**：判 B 时**只算产品代码**。**垫片之间互相调用不算**——
那只是堆内部依赖，不能证明它在主路径上。本表按此执行。

## 读数

```
总类 480
  A（仅模组消费）      331
  B（产品代码在调）     14
  C（接口/注解/抽象）   135
```

### B 档全部 14 条（产品代码确实在调，**改 javadoc 时不能一起改**）

```
net.minecraftforge.client.ItemDecoratorHandler             refs=1
net.minecraftforge.client.gui.overlay.ForgeGui             refs=2
net.minecraftforge.client.gui.overlay.GuiOverlayManager    refs=1
net.minecraftforge.client.gui.overlay.NamedGuiOverlay      refs=1
net.minecraftforge.client.settings.KeyModifier             refs=1
net.minecraftforge.event.ForgeEventFactory                 refs=1
net.minecraftforge.event.entity.player.PlayerInteractEvent refs=1
net.minecraftforge.eventbus.api.Event                      refs=1
net.minecraftforge.eventbus.api.EventPriority              refs=2
net.minecraftforge.eventbus.api.GenericEvent               refs=1
net.minecraftforge.fml.ModLoadingStage                     refs=1
net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent refs=2
net.minecraftforge.registries.ForgeRegistry                refs=1
net.minecraftforge.registries.RegisterEvent                 refs=1
```

## 这个数可信到什么程度（可复核）

1. **产品代码侧没有通配 import**：`grep -rhn "^import net\.minecraftforge\..*\*;" src/main/java/dev/unimute/` → **空**。
   （若有通配，A 档会被误判成 B 的**反向**：引用了却不带全名 ⇒ 漏算。已排除。）
2. **抽查三条 A 档，产品代码确实没引用**：
   ```
   Tags                 → 空
   ForgeConfigSpec      → 空
   TierSortingRegistry  → 空
   ```
3. **已知边界**：`product.refs` 数的是产品代码里出现该**全限定名**的次数（import 与正文各算一次），
   **不区分「真的调用了」与「只在 javadoc 里提到」**。所以 B 档个别条目可能是「只在注释里出现」——
   那 14 条我建议逐条人工过一眼再改 javadoc（14 条，量很小）。

## 建议的使用方式

**不要按包名一刀切。** `common/**` 里既有 A 也有 B 也有 C；按包改会把 B 档的主实现说成兜底，那是**反过来**的错误。
拿 `forge-consumer-tiers.tsv` 逐条对，A 档加前提句、B 档不动、C 档不动。
