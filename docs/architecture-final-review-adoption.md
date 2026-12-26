# 架构终审包采纳记录（基线 62c096628，2026-12-27）

## 采纳内容

- 来源：外部整合包 `Unimute-合并修复包与架构终审-基于62c096628-20261227`，仅数据消费。
- 在干净基线 `62c096628cd373a8bcebddb158fead40a02be414` 上应用 `02-主补丁-非冻结文件/main-non-frozen.patch` **一次**（`git apply --check` rc=0，48 个文件：39 改 + 9 新增）。
- 未应用 `03-主AI专用-冻结文件补丁/build.gradle-ci-deps.patch`：`build.gradle` 在 `contracts/frozen-files.json` 的 `files` 冻结清单内，留给主走冻结契约重算流程。
- 冻结核对：48 个改动文件与 `contracts/frozen-files.json` 的 `files` 命中 0、`testMethods` 命中 0；`contracts/**`、`schema/**` 未改。

## 逐条核对（F1–F7）

| 条目 | 核对依据 | 结论 |
|---|---|---|
| F1 `ICapabilityProviderImpl` 非 public | `forge-interface-injection.tsv:77` 把该接口注入 `net/minecraft/class_2818`；包名跨 runtime package，JVMS 下非 public 接口跨包实现抛 `IllegalAccessError`；补丁改为 `public interface`，与上游 universal jar `0x0601` 对齐；06 证据 `p0-levelchunk-illegalaccess-before-vs-after.txt` 给出前/后 A/B | 成立 |
| F2 `IForgeFont.self()` abstract 自调 | 基线 `self()` 无 default 而 `ellipsize` 第一行调 `self()`；`InterfaceInjection` 不合成方法体，调用即 `AbstractMethodError`；补丁改为 `default` 强转 `this`，ASM 报告 84 条残余清单中已无 `IForgeFont` | 成立 |
| F3 MixinExtras 多补丁同点 | `ExtrasStage` 拆为预定位（保存指令节点引用）→ 分族执行 → 同落点 `@WrapOperation` 聚合成 `wrapOperationChain` 链式包裹（内层裸桥 + 外层逐层 `LambdaMetafactory`）→ 统一写台账；`ExtrasTransform` 落点循环改为先全量 `checkOperationShape` 预检再统一替换；多参桥改为外层只压一次数组引用 | 成立（ASM 生成细节按静态阅读，真字节码验证交 CI 用例） |
| F4 `@Slice` / `@At.desc` | `ExtrasParser` 只承载单数 `slice`（数组 `SLICE_ARRAY_UNSUPPORTED`），`ExtrasStage` 复用 `InstructionRange.resolve` 求闭区间并按失败类型映射 `SLICE_*` 码；`@Desc` 筛选 owner/value/args/ret，动态 `id`、min/max 带码拒绝 | 成立 |
| F5 接口签名债清零 | 8 处接口成员已落地（`OnlyIn._interface`、`DependencySide.isContained`、`StructureModifier.modify`、`ICustomHolderSet.serializationType`、`IFeatureTest` 两条、`Cache` 两参、`IModLoadingState` 三参、`IModStateTransition` 六参带码拒绝）；生成器 `render.py` 的 `EXTRA_INTERFACE_MEMBERS` 与 `sync-interface-extras.py` 同源；实跑 dry-run 输出 `DONE changed=0`（幂等）；报告 `abstract-missing=0`、`default-missing=0` | 成立 |
| F6 两处补全 | `IForgeEntity.serializeNBT` 按上游偏移实现（本地 `method_5653`/`method_10582`/`method_5647`）；`CommandHelper.mergeCommandNode` 在生成器侧实现并落到产物 | 成立 |
| F7 `shim-surface-gaps.tsv` 清理 | 净删 41 行 stale `MEMBER`（对照证据 8 绿 3 红 → 9 绿 2 红），删前已核对成员确已存在 | 成立 |

## 审查中我改的两处

1. `IForgeEntity.serializeNBT()`：第二次写入用了重复的 `self().method_5653()` 调用，与同方法 javadoc 所写的「`id` 非 null 则 `putString("id", id)`」不符；改为使用已取出的局部 `id`（等价且与上游逐指令一致）。
2. `ExtrasParser.parseSelfSlice` 上方注释仍写「没写 from/to 的 `@Slice` 上游抛冗余异常、这里同样带码拒绝」，与实现（缺省 `HEAD..TAIL`，和 01 文档口径一致）自相矛盾；把注释改为实际口径（单数 slice、缺省 HEAD/TAIL、未知元素/说明符/shift 带码拒绝）。

## 未验证项

- 本机未跑 `gradle` / `javac` / JVM 测试（用户要求编译交 CI）；`compileJava`、全量测试、`staticCheck` 与冻结契约相关门禁以推送后 CI 结论为准。
- `build.gradle` 的 CI `staticCheck` 隐式依赖补丁（03 目录）未应用，若 CI 在 `staticCheck` 上因 implicit dependency 变红，由主走冻结流程处理。
- 新 ASM 代码路径（链式 `@WrapOperation` 合成桥、`@Slice` 窗口换算、`@At.desc` 筛选）只做了静态审查，运行行为待 CI 的 `ExtrasChainAndMultiArgTest` / `ExtrasSliceAndDescTest` 验证。

## 两条红线（未解决）

- **R1**：接口注入中仍有 **84 个**去重 `(接口, 宿主类, 方法签名)` 的 `abstract` 成员绑定在宿主/超类/默认方法与 `ForgeVanillaPatchTable` 上都无兜底实现；模组一旦调用即可能抛 `AbstractMethodError`（含 `getPersistentData`、`IForgeKeyMapping` 按键、`ICapabilityProviderImpl.getCapability` 等高频 API）。须在 20×50 前按上游字节码补真实实现，禁止用 `return null/false/new CompoundTag()` 假装实现。
- **R5**：**20×50 模组校验（发布底线）未运行**；本采纳不等于通过发布底线，不可据此发布。
