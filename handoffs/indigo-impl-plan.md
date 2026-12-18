# Indigo impl 面：分阶段计划（**不写代码**，先定可判定目标）

口径：此前的「impl 面不建、遇调用带码拒绝」改为**要建**；但**不许一次摊开**，每阶段一个可判定目标。

## 0. 集合与计数（先对齐，后面所有数字都从这里来）

- `tools/classgate/shims/fabric/renderer-api/capability-split.tsv` 里 `verdict=host-lacks-capability` 共 **44 行**；
- 其中 **5 行不是 impl、也不是「要补」**——它们是 **fabric-loader 的类型、我们树里已经有**：
  `net/fabricmc/api/Environment`、`net/fabricmc/api/ClientModInitializer`、`net/fabricmc/loader/api/FabricLoader`、
  `net/fabricmc/loader/api/ModContainer`、`net/fabricmc/loader/api/metadata/ModMetadata`
  （依据：`handoffs/fabric-api-overlapping-shims.tsv` 与 `capability-split.tsv` 里这 5 行 `in_shim_tree=YES`，它们是闭包里被 Indigo 引用到的 loader 面，不是 Indigo 实现）。
- **所以要补的是 39 个类（= 44 − 5），不是 44。** 三阶段计数：**阶段① 12 / 阶段② 7 / 阶段③ 20 = 39**。

- 与 `indigo/closure.tsv` 的关系：`closure.tsv` 是**闭包全集 63 行**（从 `AbstractBlockRenderContext` 出发沿 `net/fabricmc/**` 引用扩出来的所有类，含已在树里的 `api/Environment`、`api/util/TriState` 等）；
  `capability-split.tsv` 的 44 行是其中 `host-lacks-capability` 的那一档；再扣掉 5 个「已有但当时被判成 capability」的 loader 类型，得到**要建的 39**。三个数不是同一个集合，别互相顶替。

## 阶段① 顶点/四边形发射（**12 类**）

`net/fabricmc/fabric/impl/client/indigo/renderer/`：

| 类 | 成员数 |
| --- | --- |
| `mesh/MutableQuadViewImpl` | 49 |
| `mesh/QuadViewImpl` | 39 |
| `mesh/EncodingFormat` | 5 |
| `mesh/MeshBuilderImpl` / `MeshBuilderImpl$Maker` / `MeshImpl` | 4 / 1 / 2 |
| `helper/GeometryHelper` / `GeometryHelper$1` | 13 / 0 |
| `helper/NormalHelper` | 10 |
| `helper/TextureHelper` / `TextureHelper$VertexModifier` | 1 / 1 |
| `render/BlockRenderInfo` | 8 |

**完成判据（全部可脚本化）**：
1. 上述 12 个名字 `HostClassLoader.shimBytes(...)` **取得到字节**（现在全空）；
2. `capability-split.tsv` 对应 12 行 `in_shim_tree` 由 `NO` 变 `YES`；
3. `ShimSurfaceCompletenessTest` 仍 `missing=0 / extra=0`（我们补的是上游真有的成员，不是自造面）；
4. `iris-prediction.tsv` 里 **`fails-at-*` 的条数不增加**（该文件只有三档 verdict：`resolvable-now` / `resolved-by-artifact-own-copy` / `fails-at-injection`，**没有 `fails-at-link`**——本阶段不动 `fails-at-injection` 那 2 条）。


**验收粒度（2026-12-17 定）**：阶段①的 12 类**互相咬合成一个编译单元**（`MeshImpl` 引用 `EncodingFormat.TOTAL_STRIDE`
与 `QuadViewImpl`/`MutableQuadViewImpl` 的 `data/baseIndex/load/emitDirectly/clear`），**任何一个先进树都会让 `compileJava` 红**。
所以 1a 的 8 类**一次成型、一次编译、一次交付**；中间态不进树、不推分支。

**边界挪动记录（2026-12-17）**：1a 按原表 8 类**无法单独编译**——`EncodingFormat`/`QuadViewImpl`/`MutableQuadViewImpl` 引到
`api/renderer/v1/model/ModelHelper`（11）与 `material/RenderMaterialImpl`（4）/`MaterialViewImpl`（29）/`MaterialFinderImpl`（10），
`MutableQuadViewImpl` 另引 `helper/ColorHelper`（5）。这 5 个都在那 39 类里，**总数不变**。
所以 1a 实际是 **13 类、分两笔**：

- **第一笔**：`ModelHelper` + 材质三件（纯 API + 材质，不碰顶点编码）；
- **第二笔**：原 8 类 + `ColorHelper`。

两笔各自 `compileJava` 绿、各自 PR。阶段②剩 `SpriteFinderImpl` 三件（`MaterialViewImpl/MaterialFinderImpl/RenderMaterialImpl/ColorHelper` 因编译依赖提前到 1a）。

**第二笔又发现两条引用边（2026-12-17 记）**：

- `MutableQuadViewImpl:63,148` 引 `IndigoRenderer.MATERIAL_STANDARD` → **阶段③的 `IndigoRenderer` 也是 1a 的编译依赖**，随第二笔进树（6 成员，只依赖 `MeshBuilderImpl`/`MaterialFinderImpl`/`Renderer`/`class_2960`，不含 AO 与渲染上下文）；
- `api/renderer/v1/render/RenderContext` 的 `hasTransform`/`isFaceCulled`/`itemTransformationMode` 上游是 **default**，我们此前写成 abstract → 模组调用即 `AbstractMethodError`；同批改回上游原文（`true`/`false`/`class_811.field_4315`），并把 `BakedModelConsumer.accept(model,state)` 从 default 改回 abstract。

判据工具：`tools/classgate/shims/fabric/check_modifiers.py`（abstract/default/static 与上游基准逐成员对照）。



**进度（2026-12-17）**：阶段① 12 类、阶段② 7 类**已全部进树并合入 main**（unimute#845/#847/#849/#852/#855）。
阶段③ 已进 13 个名字：`aocalc/AoConfig`、`AoFace`(+`$Vertex2Float`/`$WeightFunction`)、`AoFaceData`、`AoVertexClampFunction`、`VanillaAoHelper`(**未进，见下**)、`Indigo`(+`$1`)、`IndigoMixinConfigPlugin`、`render/AbstractRenderContext`、`RendererAccessImpl`、`VanillaModelEncoder`、`IndigoRenderer`。

**阶段③ 剩余类的可达性表（2026-12-17，常量池实扫 + 编译器实录）**

| 类 | 引到的 MC 类型（常量池实扫） | 要 AW | 真计算 | 结论 |
| --- | --- | --- | --- | --- |
| `aocalc/VanillaAoHelper` | `class_1920` `class_2338` `class_2350` `class_2680` `class_778` | **要**：`class_778.method_3364(...)` 索引里 private（编译器实录） | 否 | 等 AW 通道 |
| `aocalc/AoCalculator`(+`$1`) | `class_1920` `class_1944` `class_2338` `class_2338$class_2339` `class_2350` `class_2680` `class_3532` `class_761` `class_778` `class_778$class_780` | **要**：`class_778$class_780` 私有嵌套（编译器实录 70/94 行）+ 依赖 `VanillaAoHelper`（175 行） | 部分 | 与上一行同链，一起补 |
| `render/AbstractBlockRenderContext`(+`$1`/`$2`/`$BakedModelConsumerImpl`) | `class_1920` `class_1921` `class_2338` `class_2338$class_2339` `class_2350` `class_2680` `class_4588` `class_761` `class_811`（子类另有 `class_1087`） | 未验 | **是**（`class_4588` 顶点消费者 + 光照/变换模式） | 等运行期判据（iris `@Mixin(targets=…)` 目标） |

**扫描的能力边界**（写下来防止过度解读）：`tools/classgate/classfile.py` 的 `refs` 只给**类级**引用，看不到成员的 access，也看不到 `InnerClasses` 里声明的 private 嵌套——所以「要 AW」这一列的依据是**编译器原文**，不是扫描推断；扫描只用来证明「引到了哪个原版类」。

**承载状态（2026-12-18，规则 14 口径：不用「上游如何」结题）**

`capability-split.tsv` 的 **63 行全部 `in_shim_tree=YES`**——indigo 闭包整族已进树。阶段③ 20 类全部落地，含
`render/AbstractBlockRenderContext`(+`$1`/`$2`/`$BakedModelConsumerImpl`)。

**两类曾经的阻塞，按「我们还没承载 X，因为 Y，修法 Z」重写**（都已偿清，留档备查）：

| 曾经的说法 | 正确的写法 | 修法 | 状态 |
| --- | --- | --- | --- |
| 「上游 AW 放宽，我们没有」 | 我们还没承载**编译视图的放宽通道** | ①成员级：`AccessWidenerEngine` 吃上游 AW 原文（已收进 `tools/classgate/shims/fabric/aw/`，附 sha256）；②嵌套类级：放宽 `A$B` 时同时重写外层 `A` 的 `InnerClasses.inner_class_access_flags` | 已承载（`VanillaAoHelper`、`AoCalculator` 因此进树） |
| 「`AbstractBlockRenderContext` 要等运行期判据」 | 我们还没承载它的**编译位**，因为 imports 里有一处嵌套类导入被压成裸名（`import BakedModelConsumer;`） | 补全为 `RenderContext.BakedModelConsumer` | 已承载（编译即通过） |

**方法教训（写进这里防止复发）**：「真计算」与「能不能进树」是两个判据。前者决定运行期有效性，后者只看能否编译链接。
把它们混成一个判据，代价是阶段③ 最后 4 个类白等一轮。**先问「能否编译链接」，能就先落字节级；运行期有效性单列一栏。**

**扫描的能力边界**（写下来防止过度解读）：`tools/classgate/classfile.py` 的 `refs` 只给**类级**引用，看不到成员的 access，也看不到 `InnerClasses` 里声明的 private 嵌套——所以「要 AW」这一列的依据是**编译器原文**，不是扫描推断；扫描只用来证明「引到了哪个原版类」。

**仍欠两类**：

- `aocalc/VanillaAoHelper`：`class_778.method_3364(...)` 在索引 jar 里是 `private`，上游靠自带 AW 放宽。原文已收进 `tools/classgate/shims/fabric/aw/`，等编译视图放宽通道（`UNIM-187`）。
- `render/AbstractBlockRenderContext`(+`$1`/`$2`/`$BakedModelConsumerImpl`)、`aocalc/AoCalculator`(+`$1`)：真计算且前者是 iris 的 `@Mixin(targets=…)` 目标，**需要有运行期判据时才做**。

**同批修掉的既有缺陷**（均不是本次移植带来）：`QuadEmitter.sprite(int,int,class_241)` 与 `RenderContext.hasTransform/isFaceCulled/itemTransformationMode` 上游是 `default` 而我们写成 `abstract`（运行期 `AbstractMethodError`）；`BakedModelConsumer.accept(model,state)` 反向；`Indigo` 两处 `catch (IOException)` 只打日志（SC002）。判据工具 `tools/classgate/shims/fabric/check_modifiers.py`。

**离渲染生效还有多远**：本阶段只让「四边形能被编码成顶点数据」这件事有实现；**渲染仍不生效**——
`AbstractBlockRenderContext` 还不存在（阶段③），Indigo 的 `Renderer` 实例（`IndigoRenderer`）也还没有，所以此时任何 Fabric 模型仍然走不到我们的编码器。

**不做的边界**：不碰 GL/shader；不自造顶点格式（`EncodingFormat` 之外）；`QuadEmitter.square` 这类依赖 `Direction` 常量的成员仍走缺口码。

## 阶段② 材质与 sprite（**7 类**）

| 类 | 成员数 | 归属理由 |
| --- | --- | --- |
| `renderer/material/MaterialViewImpl` | 29 | 阶段①的 `QuadViewImpl.material()` 的返回类型 |
| `renderer/material/MaterialFinderImpl` | 10 | `Renderer#materialFinder` 的实现 |
| `renderer/material/RenderMaterialImpl` | 4 | 材质的不可变载体 |
| `renderer/helper/ColorHelper` | 5 | 顶点色 / `TriState` 折算 |
| `impl/renderer/SpriteFinderImpl` / `$Node` / `$SpriteFinderAccess` | 4 / 0 / 1 | **`api/renderer/v1/model/SpriteFinder.get` 的唯一实现**，且**它依赖原版图集索引**（`class_1059`）——**不是「因为它属于 indigo」**（它包名在 `impl/renderer/`，不在 `impl/client/indigo/renderer/`） |

**完成判据**：
1. 7 行 `in_shim_tree=YES`、`shimBytes` 可取；
2. `MaterialFinder.find()` 不再抛 `SHIM_MEMBER_UNIMPLEMENTED`；
3. **`SpriteFinder.get` 的判据要写成「真调用路径不抛」，并写明前置**：上游链路是
   `SpriteFinder.get(atlas)` → `SpriteFinderImpl.get` → `checkcast SpriteFinderImpl$SpriteFinderAccess`
   → `invokeinterface fabric_spriteFinder()`，而 `SpriteFinderAccess` 是 fabric 自己的
   `SpriteAtlasTextureMixin` **注入到原版 `class_1059`（SpriteAtlasTexture）** 上的（这是阶段②的**前置依赖**，归 L4 的 mixin 落地）。
   **只补 impl 会让「带码拒绝」变成 `checkcast` 处的 `ClassCastException`**——即从我们的缺口码变成别人家的运行期崩溃，**这比缺口更贵**。
   所以在 mixin 未落地前，本阶段只交**字节级**结论（7 行 `YES` + 字节可取），运行证据归 172。
4. `iris-prediction.tsv` 的 **`fails-at-*` 归零**；同时把 **`resolved-by-artifact-own-copy` 单列（17 条）**——
   那是 iris 自己 JiJ 打进来的 fabric-api 模块（本来就能解析），**制品自带 ≠ 我们提供**，不许算进「我们补齐了」。

**离渲染生效还有多远**：材质与 sprite 索引就位后，四边形能带正确材质与贴图坐标，但**仍没有上下文去驱动**（阶段③）；渲染依旧不生效。

**不做的边界**：不重建图集（重织由原版负责，我们只做索引）；不实现特殊材质（`Renderer#materialById` 的非标准材质）。

## 阶段③ 渲染上下文（**20 类**）

| 类 | 成员数 | 说明 |
| --- | --- | --- |
| `renderer/render/AbstractBlockRenderContext` / `$1` / `$2` / `$BakedModelConsumerImpl` | 14 / 1 / 1 / 3 | **Iris 那条 `@Mixin(targets=…)` 的目标类** |
| `renderer/render/AbstractRenderContext` | 9 | 上面的基类 |
| `renderer/aocalc/AoCalculator` / `$1`、`AoConfig`、`AoFace` / `$Vertex2Float` / `$WeightFunction`、`AoFaceData`、`AoVertexClampFunction`、`VanillaAoHelper` | 9/0、6、9/1/1、0、2、3 | AO 整族 |
| `renderer/IndigoRenderer` | 6 | `Renderer` 接口的实现 |
| `impl/client/indigo/Indigo` / `Indigo$1`、`IndigoMixinConfigPlugin` | 12/0、8 | 入口与 mixin 配置插件 |
| `impl/renderer/RendererAccessImpl`、`VanillaModelEncoder` | 4 / 3 | `RendererAccess.INSTANCE` 的实体；「原版模型 → 四边形」编码 |

**完成判据（两段，别混）**：
1. **字节/链接级（本计划能自证）**：20 行 `in_shim_tree=YES`、`shimBytes` 可取；`AbstractBlockRenderContext` 能被 define；
   `iris-prediction.tsv` 那 **2 条 `fails-at-injection`**（iris 与 oculus 各一条 `@Mixin(targets=…AbstractBlockRenderContext)`）
   从「目标类不存在」变为「目标类存在」；
2. **运行期（归 172 / 渲染组，不在本计划验收）**：`atlas=12` + `Preparing spawn area` 单调 + 无 `Exception in thread "main"`；Iris 侧出现 `injection applied`。

**不做的边界**：不建 39 之外的上下文（item 侧上下文若不在清单里就不建）；AO 先照上游算法用现成 helper、不做性能优化；不接 Iris 自己的 shader 管线。

## 附：这 39 类的来源与纪律

**39 个全部是上游真有的类，我们自封的 0 个**。依据：
1. 它们来自 `indigo/closure.tsv`——从真实 `fabric-api-0.92.12+1.20.1` jar 的引用图上求的闭包（本机语料只有 0.92.12 这一版），逐个是 jar 里的 `.class`；
2. 可复算的一句：**这 39 个在 `fabric-api-0.92.12+1.20.1.jar` 的 53 个嵌套模块（1307 个 `net/fabricmc/fabric/**` 类）里，0 缺**（178 已独立复算过）。

**因此不能破的线**：`net/**` 下只放上游真有的类与成员（CREW §7）。我们自己的辅助码（已存在的
`dev/unimute/host/shims/{IndigoCapabilities,RendererAccessSupport}`）**一律留 `dev/unimute/**`**，由垫片 default 调过去；
不许在 `net/fabricmc/**` 下多出任何 `EXTRA`，也不许靠「加一行登记」把它抹平。
