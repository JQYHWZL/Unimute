# api/renderer 垫片面：补了什么、按什么分两栏

## 两个文件

| 文件 | 内容 |
| --- | --- |
| `gen_stubs.py` | 从上游面基准（`libs/shim-upstream-surface-*.tsv.gz`）读成员表的小工具；本批用它核对「签名是否抄全」，产物由人复核后才进仓库 |
| `capability-split.tsv` | 把 Indigo 闭包的 63 个类分成 **only-not-written（只是没写，可以补）** 与 **host-lacks-capability（宿主没有这个能力）** 两栏，逐类给了理由 |

## 分栏口径（这一栏决定 impl 面是否永远不建）

- **`only-not-written`（19 个）**：`net/fabricmc/fabric/api/renderer/**` 与 `api/util/**` 的纯接口/纯转发类。
  **这一栏已清空**：18 个在树里（其中 `RenderContext$BakedModelConsumer`、`$QuadTransform` 是声明在
  `RenderContext.java` 里的嵌套接口，编译产物为 `RenderContext$BakedModelConsumer.class` 等）；
  唯一没建的 `ModelHelper` 是**故意不建**（6 个 `public static final` 是原版对象常量，没有真值只能是 `null` = 假值），
  另有 `QuadEmitter$1` 是编译器生成的匿名类。
- **`host-lacks-capability`（44 个）**：`impl/client/indigo/**` 与 `impl/renderer/**`。
  它们要**真的画四边形**（顶点编码、AO 计算、图集索引、网格构建）。补它们不是「写一批类」，
  是建一个渲染器——所以按裁定 2 一律不建，遇到就以 `SHIM_MEMBER_UNIMPLEMENTED`（能力：Indigo 渲染管线）拒绝。

**以后有人问「为什么 Iris 用不了」，答案指这里**：`capability-split.tsv` 的 `host-lacks-capability` 那 44 行。

## 本批的 15 个类

`Renderer`、`RendererAccess`、`MaterialView`、`RenderMaterial`、`MaterialFinder`、`BlendMode`、
`Mesh`、`MeshBuilder`、`MutableQuadView`、`QuadEmitter`、`QuadView`、`SpriteFinder`、`RenderContext`、
`FabricBakedModel`、`WrapperBakedModel`、`ForwardingBakedModel`。

未建：`model/ModelHelper`（6 个 `public static final` 是原版对象常量，没有真值只能是 `null` = 假值）、
`QuadEmitter$1`（编译器生成的匿名类）。
