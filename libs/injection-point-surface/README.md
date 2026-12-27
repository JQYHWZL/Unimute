# 注入点面（injection-point-surface）

第三类垫片：前两类分别是 API 面（加载器暴露的类型/成员）与补丁面（补丁给原版类新增的成员）；
本面记录**补丁插进原版方法体里的调用位置**（目标类 # 目标方法 + 位置 → 插入的调用 owner/name/desc）。

产物按 `loader/mc_version` 分开存，**不合并 Forge 与 NeoForge**：

| 文件 | 内容 |
| --- | --- |
| `forge/1.20.1.tsv` | Forge 47.4.28（MC 1.20.1）注入点面，字节码差异生成，带字节偏移与相邻调用锚点 |
| `forge/1.20.1.properties` | 输入 sha256、行数、生成器指纹 |
| `neoforge/1.20.1.tsv` | NeoForge 1.20.1（branch `1.20.1` @ `a3317fc07a2b`）注入点面，源码补丁生成 |
| `neoforge/1.20.1.unresolved.tsv` | 读到但没能归因的调用（原因：缺方法上下文 / 描述符有多重候选），不猜 |
| `neoforge/1.20.1.properties` | 行数、未归因计数、生成器指纹 |
| `forge/1.21.1.tsv` | Forge 52.1.20（MC 1.21.1）注入点面，字节码差异生成 |
| `neoforge/1.21.1.tsv` | NeoForge 1.21.1（branch `1.21.1` @ `2ffbdab6d4ef`）注入点面，源码补丁生成 |
| `forge/1.19.2.tsv` | Forge 43.5.2（MC 1.19.2）注入点面，**源码补丁归因**（`extract-from-patches.py`；没有 1.19.2 的 patched client jar，`byte_offset` 为空；560 行、280 未归因见 `.unresolved.tsv`） |
| `forge/1.16.5.tsv` | Forge 36.2.42（MC 1.16.5）注入点面，源码补丁归因（453 行、228 未归因；旧 SRG 名 `func_/field_`） |
| `forge/1.14.4.tsv` | Forge 28.2.26（MC 1.14.4）注入点面，源码补丁归因（395 行、201 未归因；旧 SRG 名） |
| `crossversion/forge-1.20.1-to-1.21.1.tsv` | Forge 跨版本映射（1.20.1 → 1.21.1，逐行带 loader） |
| `crossversion/neoforge-1.20.1-to-1.21.1.tsv` | NeoForge 跨版本映射（1.20.1 → 1.21.1，逐行带 loader） |

## 行怎么读

关键列：

- `loader` / `mc_version` / `loader_version`：逐行带，跨 loader 不合并。
- `target_class` / `target_method` / `target_descriptor`：原版目标（intermediary，与宿主索引同一套命名）；
  `target_class_official` / `target_method_official` 是同一目标的官方名，供人读。
- `position`：`HEAD` / `BEFORE_INVOKE` / `AFTER_INVOKE` / `BODY_LINE`；
  `anchor` 是相邻的原版调用（`owner#name+desc`），`anchor_ordinal` 是该调用在同名调用中的序号。
- `inserted_owner` / `inserted_name` / `inserted_descriptor`：插入调用（补丁侧命名，模组 Mixin 按它写）；
  `inserted_*_canonical` 是规范化后的身份（原版类型投到 intermediary，加载器类型原样）。
- `patch_evidence`：上游补丁文件:行号（可复算，与 UNIM-418 规范补丁证据同一行号基准）；
  `source_evidence`：字节差异的可复算位置（`byte-diff:<patched-sha8>:<class>#<method>@<offset>`）。
- `canonical_patch`：对齐 UNIM-418 的规范补丁功能 id（当前已填 `block.break.hook`、`living.damage.hook`、
  `entity.capability.attach` 能对上的行，其余为空）。

## Fabric 的这一面为空是设计如此

Fabric 不补丁原版类，注入点由模组自己的 Mixin 带来，不存在「加载器预插的钩子」。
查询 `dev.unimute.inject.surface.InjectionPointSurface#lookup("fabric", ...)` 返回带码
`INJECTION_POINT_LOADER_HAS_NO_SURFACE` 的拒绝，而不是「没找到」；这是设计如此，不是缺口。

## NeoForge 与 Forge 分家：制品自证

- NeoForge 1.20.1 的补丁树（`~/.capy/work/neoforge-src/NeoForge-1.20.1/patches`）里
  `net.minecraftforge` 出现 **1581** 次，`net.neoforged` **0** 次（1.20.1 仍用 `net.minecraftforge` 包）；
- NeoForge 1.21.1 的补丁树里 `net.neoforged` 出现 **1714** 次，`net.minecraftforge` **0** 次；
- 因此本表 `neoforge/1.20.1` 的插入调用 owner 也是 `net/minecraftforge/**`；分家证据记在这里供复核。

## 跨版本映射

`crossversion/<loader>-1.20.1-to-1.21.1.tsv` 的列是：
`mapping_id, loader, from_version, to_version, from_row_id, to_row_id, status, code, evidence`。

匹配规则：先按 `(target_class, target_method, target_descriptor, inserted_owner_canonical,
inserted_name_canonical, inserted_descriptor_canonical)` 精确匹配目标行；若源行与目标行都有 UNIM-418
的 `canonical_patch` 且目标坐标相同，则允许按功能 id 匹配（Forge 别名与 NeoForge 别名不同时靠这一档）。
两条都不成立就是 `UNMAPPED` + `INJECTION_POINT_CROSSVERSION_UNMAPPED`，不猜同名调用。

当前读数：Forge 1.20.1→1.21.1 10522 行中 1217 行 `MAPPED`、9305 行 `UNMAPPED`；
NeoForge 1.20.1→1.21.1 556 行中 2 行 `MAPPED`（`block.break.hook`、`living.damage.hook`，按规范补丁功能 id 对上）、
554 行 `UNMAPPED`。

## 生成

```bash
python tools/injection-point-surface/extract.py --only both
python tools/injection-point-surface/extract.py --only 1211
python tools/injection-point-surface/crossversion.py \
  --from-tsv libs/injection-point-surface/forge/1.20.1.tsv \
  --to-tsv libs/injection-point-surface/forge/1.21.1.tsv \
  --from-version 1.20.1 --to-version 1.21.1 \
  --out libs/injection-point-surface/crossversion/forge-1.20.1-to-1.21.1.tsv
```

输入：`libs/minecraft-1.20.1-intermediary.jar`、`libs/maps/{mojmap-srg-780bea7c,srg-intermediary-a11f5271,mojmap-intermediary-a577a487}.tiny`、
Forge 47.4.28 patched client jar、Forge 1.20.x 补丁树、NeoForge 1.20.1 补丁树（路径见 properties）。
生成是确定性的：所有行按固定键排序，`row_id` 由行内容派生，不含时间戳。
