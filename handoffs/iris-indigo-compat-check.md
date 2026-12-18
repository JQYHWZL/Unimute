# iris / oculus 的 indigo 兼容 mixin：现在还差什么（2026-12-18，规则 15 口径）

对应 `tools/classgate/shims/fabric/renderer-api/iris-prediction.tsv` 里那两行 `mixin-target`。
它们在本轮之前是 `fails-at-injection / MIXIN_TARGET_CLASS_UNRESOLVED`；`AbstractBlockRenderContext` 进树后
**两条都变成 `resolvable-now`**，`fails-at-injection` 归零。

## 逐行事实（从制品里读出来的原文）

| 项 | iris-1.7.6+mc1.20.1 | oculus-mc1.20.1-1.8.0 |
| --- | --- | --- |
| mixin 配置 | `mixins.iris.compat.indigo.json`（`client:[MixinAbstractBlockRenderContext]`，`injectors.defaultRequire: 1`） | `mixins.oculus.compat.indigo.json`（同结构） |
| mixin 类 | `net/irisshaders/iris/compat/indigo/mixin/MixinAbstractBlockRenderContext` | 同名 |
| 注解 | `@Mixin(targets=["net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext"], remap=false)` + `@Pseudo` | 同 |
| 落点 | `@Redirect(method=["shadeQuad","shadeFlatQuad"], at=@At(value="INVOKE", target="Lnet/fabricmc/fabric/impl/client/indigo/renderer/helper/ColorHelper;multiplyRGB(IF)I"))` | 同 |
| handler | `private static int iris$multiplyRGB(int, float)` | 同 |

还有一份 `mixins.*.compat.indium.json` + `compat/indium/mixin/MixinAbstractBlockRenderContext`，注解内容相同
（indium 是另一个渲染后端，目标类同为我们的 `AbstractBlockRenderContext`）。

## 现在能解析到什么（逐条对着我们的字节）

| 要求 | 我们树里的实际 | 依据 |
| --- | --- | --- |
| 目标类存在 | `AbstractBlockRenderContext` 在树里 | `capability-split.tsv` 该行 `in_shim_tree=YES` |
| `shadeQuad` 这个名字（`remap=false`，字面匹配） | `private void shadeQuad(MutableQuadViewImpl, boolean, boolean, boolean)` | `javap -p build/classes/.../AbstractBlockRenderContext.class` |
| `shadeFlatQuad` 同名 | `private void shadeFlatQuad(MutableQuadViewImpl, boolean)` | 同上 |
| 两个方法里存在 `INVOKE ColorHelper.multiplyRGB(IF)I` | 两个方法里都有，合计 6 处调用点 | `javap -c` 命中（`shadeQuad hit` / `shadeFlatQuad hit`） |
| `ColorHelper.multiplyRGB(IF)I` 存在且可见 | `public static int multiplyRGB(int, float)` | `javap -p ColorHelper.class` |

**关键点**：`@Mixin(..., remap=false)` 意味着注解里的 `shadeQuad` / `shadeFlatQuad` **不做映射、按字面匹配**。
我们的类是 intermediary 命名的，但这两个名字是 **fabric 自己的方法名**（不是 MC 名），重映射不会改它们——
所以字面匹配得上，这也是为什么这两条从「类不存在」直接变成「可解析」，而不是停在「成员不存在」。

## 若仍失败，失败码应当是什么

按「先问能否编译并链接」的口径，本笔的结论是**链接期与注入点解析都不缺**。若在实际运行里仍然失败，
它不该再报 `MIXIN_TARGET_CLASS_UNRESOLVED`（那是「类不存在」的码，现在事实不符），而应落在：

1. `MIXIN_INJECTION_POINT_UNRESOLVED` —— 若 `@At` 的 `INVOKE` 指令在运行期被我们的实现改动（例如 `shadeQuad` 走了不同分支、`multiplyRGB` 被内联掉），
   即「方法在、但那一条 INVOKE 不在」；
2. `MIXIN_APPLY_FAILED` —— 若 mixin 应用到字节时抛错（`defaultRequire: 1` 下零匹配即硬失败）。

**这两条码目前都不是我们仓里已登记的拒绝码**，属于「邀请式」预期：真出现再登记，不预先造码（登记一个码就要有产出点）。

## 运行期状态：`UNVERIFIED`

以上全是字节级结论。`atlas=12` / `Preparing spawn area` 单调 / `injection applied` 这些运行期证据本文件不声明。

## 复现命令

```bash
python tools/classgate/shims/fabric/renderer-api/predict-iris.py \
  --artifact "C:/Users/Administrator/.capy/work/corpus1201/iris-1.7.6+mc1.20.1.jar" \
  --artifact "C:/Users/Administrator/.capy/work/corpus1201/oculus-mc1.20.1-1.8.0.jar"
# 生成器现在对「零输入」拒绝写盘（REFUSED artifacts=0），不会再把整张表覆盖成空表
```
