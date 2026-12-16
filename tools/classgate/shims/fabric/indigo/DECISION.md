# Indigo 族：补 `AbstractBlockRenderContext` 之前必须先看的东西

**结论先说**：`AbstractBlockRenderContext` 不能单独补。从真实 `fabric-api-0.92.2+1.20.1` 的引用图上数出来，
它一个类就牵着 **63 个类、其中 56 个我们树里没有**，最深 6 跳，主体是 `impl/client/indigo/**`（34 个）与
`api/renderer/**`（17 个）。**单独补它 = 给调用方一个「看起来有了、跑起来才炸」的半截实现**（CREW §5 明令禁止）。

## 数是怎么来的（可复算）

```bash
python tools/classgate/shims/fabric/indigo/closure.py \
  --fabric-api <fabric-api-0.92.2+1.20.1.jar> \
  --referrer <iris-1.7.6+mc1.20.1.jar> --referrer <oculus-mc1.20.1-1.8.0.jar> \
  --root net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext
```

工件与校验和：
- `net.fabricmc:fabric-api:0.92.2+1.20.1` → `sha256=4500f844c45573d039d68d3963c9885aa9de7712670216e0ad3e5df16c6770fc`（类在 52 只嵌套 jar 里）
- `iris-1.7.6+mc1.20.1.jar`、`oculus-mc1.20.1-1.8.0.jar`（modrinth CDN，见 `scripts/corpus-1201.tsv`）

## 数字

| 项 | 数 |
| --- | --- |
| 闭包类数 | **63** |
| 我们树里**没有**的 | **56** |
| 最深层数 | 6 |
| 按包：`impl/client/**` | 34 |
| 按包：`api/renderer/**` | 17 |
| 按包：`impl/renderer/**` | 5 |

## 「谁在踩它」——两种引用必须分开数

这条是本清单最要紧的一条，混起来会把结论算错一个数量级：

| 制品 | 类常量引用（链接期就要） | `@Mixin(targets=)` 字符串（注入期才解析） |
| --- | --- | --- |
| `iris-1.7.6+mc1.20.1.jar` | **27** 个 fabric 类 | 1 条（指向 `AbstractBlockRenderContext`） |
| `oculus-mc1.20.1-1.8.0.jar` | **0** | 1 条（同上） |

- **iris 的 27 个类常量**里，我们已垫上的是 `net/fabricmc/api/Environment`(8)、`api/util/TriState`(12)、
  `api/util/BooleanFunction`(4)、`loader/api/FabricLoader`(15)、`loader/api/ModContainer`(1)、
  `loader/api/metadata/ModMetadata`(1) —— 这些是**真·链接期依赖**，缺了就是 `NoClassDefFoundError`。
- **oculus 一个类常量都没有**，它对 `AbstractBlockRenderContext` 的唯一引用是
  `net/irisshaders/iris/compat/indigo/mixin/MixinAbstractBlockRenderContext.class` 里
  `@Mixin(targets = "net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext")`
  这条**字符串**（同一条注解里还有 `@At(target = "Lnet/fabricmc/fabric/impl/client/indigo/renderer/helper/Color…")`）。
  它的失败形态是「注入目标类不存在」，**不是**类加载失败。
- 所以 `tools/classgate/workorders/shims-to-fill.tsv` 把 oculus 与 iris 一起列在这条 P1 上**不算错**，
  但两者的**处置不同**：iris 缺的是链接期类型（垫片），oculus 缺的是注入目标（能力缺口，要么提供该类、要么带码拒绝并说明）。

> 这条也是我自己的一个纠错：第一版扫描只数了常量池，得出「oculus 引用 0 个 fabric 类 → 不用管」，
> 差点把一个真实注入目标当成不存在。`@Mixin(targets=)` 在 `classfile.py` 里落在 `declared_targets`，
> 不在 `refs` 里——两种引用必须分两个数。

## 建议（三选一，按代价排）

1. **整族补**（代价最大、后果最干净）：把 `impl/client/indigo/**` + `api/renderer/**` + `impl/renderer/**`
   按上游面补成一个可工作的 Indigo。这是「Iris 能进世界」那一栏真正需要的东西。
2. **只补 API 面、明确拒绝 impl 面**（中等）：`api/renderer/**`(17) 的公开面按上游签名补齐，方法体带码抛；
   `impl/client/indigo/**` 不建，遇到 `@Mixin(targets=…)` 指向它们时按现有注入链的
   `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT`（视野不完整）或 `MIXIN_REQUIRED_TARGET_UNRESOLVED` 带码拒绝。
3. **都不做**（最便宜、但要在启动摘要里说清）：保持今天的形态——iris 在链接期缺 56 个类中的一部分会当场失败。
   这条等于把渲染组交给运气，不建议。

**无论选哪条，都要先答一个问题**：这 56 个类里，哪些是「我们的宿主根本没有能力实现」的（例如需要
顶点缓冲/着色器管线的 Indigo 渲染上下文）？那不是垫片，是能力缺口，按仓库口径要进「本次加载我们放弃了什么」。

## 本清单不包含的东西（免得被当成已做）

- **没有写任何 Java 类**：这一份是补之前的代价评估。
- **没有动 `src/main/java`**：`closure.tsv` 只读 `src/main/java` 的目录列表来判 `in_shim_tree`。
- **46 件语料里只有 iris/oculus 两件**做了这一步；其余渲染件（sodium/embeddium/indium/continuity）未扫。
