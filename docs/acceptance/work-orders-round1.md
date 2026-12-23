# 第一轮阻断项工单（写给 UNIM-331）

> 依据：`docs/acceptance-definition.md` 的「真通过」判据；读数出自 `docs/artifacts-45.md`。
> HEAD `428f3397b`，loader-dist `4d81aede32a666e982acb6ca751bc3cb34927f475a1955a6930e1b676a43d595`。
> 每条含：根因 / 影响件数 / 最小复现命令 / 期望读数。**同一根因只开一条**，件数按实测日志的 `DEBT` 行聚合。

复现命令的统一前缀（下文 `RUN45` 指这一段）：

```bash
RUN45() { bash docs/acceptance/run-45.sh \
  --dist build/loader-dist --libraries ~/.capy/work/mcver/libraries \
  --host ~/.capy/work/acceptance-inputs/vanilla-1.20.1-client.jar \
  --mappings build/loader-dist/official-mojmap-intermediary-d725f882.tiny \
  --version-json ~/.capy/work/mcver/versions/1.20.1/1.20.1.json \
  --corpus ~/.capy/work/corpus1201 --mode group --timeout 2400 --out /tmp/run45 "$@"; }
```

日志里的缺口行形如 `DEBT 放弃：<码> 模组=<id> …`；拒绝行形如 `refusal <桶>/<码> …`。下文所有「期望读数」都是可 grep 的数。

---

## T-01 · SRG 成员名解析链缺失（`MIXIN_TARGET_MEMBER_UNRESOLVED`）

- **根因**：Forge 侧 refmap 的成员名是 SRG（`m_142593_`）。产品按 `-Dunimute.srgMapping` / `UNIMUTE_SRG_MAPPING` / `libs/` / Forge 缓存 四路取 SRG→官方名表，四路都取不到时 DEBT 原文自己写着「拿不到时这几条就是全部条目」——也就是**整批成员名解析从上线起就没接过**。仓里已有 `libs/maps/srg-intermediary-a11f5271.tiny`，但那条链读的不是它。
- **影响（按件归因实测）**：**17 件 / 105 条**——badoptimizations、FarmersDelight、Jade、Steam_Rails、真Power、c2me、create(forge/fabric)、curios、embeddium、entityculling、fabric-api、iris、modernfix、oculus、sodium、touhou_little_maid。
- **最小复现**：`RUN45 --group maid`；`grep -c 'MIXIN_TARGET_MEMBER_UNRESOLVED' logs/group-maid.stdout` → 4。
- **期望读数**：该计数归 0；`mod touhou_little_maid … gaps=0`；`artifact … file=touhoulittlemaid-1.5.3-forge+mc1.20.1.jar` 的 `gaps` 从 3 降到只剩非 SRG 成因。

## T-02 · MixinExtras 注解族未实现（`MIXIN_INJECTOR_UNSUPPORTED`）

- **根因**：`WrapOperation` / `ModifyExpressionValue` / `ModifyReturnValue` / `@Local` 这一族（MixinExtras）在 v1 里没有字节码实现，一律记债。
- **影响（按件归因实测）**：**16 件 / 357 条**——Steam_Rails 76、porting_lib_base 64、porting_lib_entity 36、create(fabric) 18、porting_lib_tool_actions 11、porting_lib_models 10、create(forge) 9、iris 7、以及 badoptimizations / Botania / FarmersDelight / 真Power / c2me / continuity / fabric-api / jei / krypton / lithium / modernfix / supplementaries。**单条码覆盖面与条数都最大**。
- **最小复现**：`RUN45 --group create-forge --jars create-1.20.1-6.0.8.jar,Steam_Rails-1.7.3+forge-mc1.20.1.jar`。
- **期望读数**：`grep -c 'MIXIN_INJECTOR_UNSUPPORTED'` 归 0；Steam_Rails 的 `gaps=113` 至少降到两位数以下；`injection applied=` 由 0 变正。

## T-03 · mixin 配置 `plugin` 未解释（`MIXIN_PLUGIN_UNSUPPORTED`）

- **根因**：配置声明 `plugin` 时整件被标 UNKNOWN，产品不调用 `IMixinConfigPlugin.shouldApplyMixin`。上游语义里 `getMixins()` 返回 null 是常态，`shouldApplyMixin` 默认 true。
- **影响（按件归因实测）**：**19 件 / 64 条**——覆盖面最广的一条（含 BadOptimizations、PuzzlesLib、Steam_Rails、c2me、create 两条线、embeddium、fabric-api、iris、krypton、lithium、modernfix、oculus、sodium、sodium-extra、supplementaries、touhou_little_maid、xaerominimap、yacl）。
- **最小复现**：`RUN45 --group maid`；`grep 'MIXIN_PLUGIN_UNSUPPORTED'`。
- **期望读数**：计数归 0；`mod touhou_little_maid … gaps=` 不再含 plugin 那条；整件状态从「UNKNOWN」回到「已量」。

## T-04 · `@Inject(require=N)` 计数语义未实现（`MIXIN_REQUIRE_COUNT_UNSUPPORTED`）

- **根因**：注解里的 `require` 没有转成「至少 N 处命中」的判据；缺省 0 的上游语义（fail soft）也没落地。
- **影响（按件归因实测）**：**14 件 / 94 条**——Botania、Placebo、Steam_Rails、c2me、create(forge/fabric)、entityculling、fabric-api、iris、journeymap、lithium、modernfix、oculus、sodium。
- **最小复现**：`RUN45 --group render`；`grep 'MIXIN_REQUIRE_COUNT_UNSUPPORTED'`。
- **期望读数**：计数归 0；`require=0` 的注入点零匹配时**不产生任何拒绝或缺口**（这是上游语义，不是放宽判据）。

## T-05 · `targets` 通配与选择器命名空间（`MIXIN_TARGET_WILDCARD_UNSUPPORTED`、`MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN`）

- **根因**：`@Mixin(targets={"a.*"})` 未按上游展开；选择器里的名字判不出命名空间时一律记债。
- **影响（按件归因实测）**：通配 **7 件 / 17 条**（c2me、create 两条线、fabric-api、indium、supplementaries、trinkets）；选择器命名空间 **6 件 / 16 条**（Steam_Rails、c2me、create-fabric、iris、modernfix、oculus）。
- **最小复现**：`RUN45 --group create-forge --jars create-1.20.1-6.0.8.jar,Steam_Rails-1.7.3+forge-mc1.20.1.jar`。
- **期望读数**：两类计数归 0；通配展开后逐条有 `APPLIED` 或明确的零匹配行。

## T-06 · 可选目标缺席被归成加载器缺陷（`LOADER_DEFECT/MIXIN_REQUIRED_TARGET_UNRESOLVED`）

- **根因**：目标类是**别的模组**的类（`xaero.map.gui.GuiMap`、`de.maxhenkel.voicechat…FreecamUtil`）而那个同伴不在集合里时，产品按 `LOADER_DEFECT` 拒整件。上游语义：`required=false` 的目标缺席 = 跳过并留痕；`required=true` 才是失败。归因反了——把「同伴没装」写成「加载器缺陷」。
- **影响（按件归因实测）**：**2 件 / 8 条**（Steam_Rails、create-forge）——把 `create-forge` 整组从「两件 PASS 带债」拉到 `REFUSED`。
- **最小复现**：`RUN45 --group create-forge --jars create-1.20.1-6.0.8.jar,Steam_Rails-1.7.3+forge-mc1.20.1.jar`；`grep 'LOADER_DEFECT/MIXIN_REQUIRED_TARGET_UNRESOLVED'` → 6。
- **期望读数**：该计数归 0；缺席目标按 `required` 分档（true→`MOD_DEFECT`，false→跳过留痕），组判决不再因此变 `REFUSED`。

## T-07 · Fabric 非标准入口点槽被记成缺口（`ENTRYPOINT_SLOT_UNKNOWN`）

- **根因**：`modmenu`、`rei_client`、`jade_plugin` 这类槽由第三方模组识别后才调用，我们不执行是对的；但记成 GAP 会让「我们没做」与「上游也不该我们做」混在一起，且直接压低了通过率。
- **影响（按件归因实测）**：**10 件 / 35 条**——Botania、appleskin、continuity、create-fabric、createaddition、iris、jei、modmenu、supplementaries、trinkets。
- **最小复现**：`RUN45 --group all`；`grep 'ENTRYPOINT_SLOT_UNKNOWN'`。
- **期望读数**：不再进 `DEBT`/`gaps`；改为一行可追溯的「未执行（第三方槽）」观测行，且 `artifact … gaps=` 相应下降。

## T-08 · mixin 配置键未承载（`METADATA_KEY_UNSUPPORTED`）

- **根因**：`injectors.maxShiftBy`、`minVersion` 这类键没有实现语义。其中有一部分**不影响注入语义**（如 `maxShiftBy` 只是期望值声明），记成缺口等于自己给自己记债。
- **影响（按件归因实测）**：**11 件 / 42 条**——Steam_Rails、appleskin、create-fabric、embeddium、fabric-api、iris、modernfix、modmenu、oculus、sodium、supplementaries。
- **最小复现**：`RUN45 --group render`；`grep 'METADATA_KEY_UNSUPPORTED'`。
- **期望读数**：真正影响语义的键（如 `injectors.defaultRequire`）实现后归 0；不影响语义的键改记 OBSERVATION（需附一句「为什么它不影响这次注入」）。

## T-09 · 终态行与逐件行两套记录（判据能被一行字洗白）

- **根因**：`verdict FULLY_EFFECTIVE gaps=0` 只读 `HostRunner.Report.gaps()`；计划期未完成项与注入期拒绝不在那张表。实测同一份日志里四个数并存：`artifact gaps=6`、`mod … gaps=5`、`injection refused=56`、`verdict FULLY_EFFECTIVE gaps=0`。另外 `ledger <modId> … injection APPLIED/LOCATED/REFUSED` 每一行印的都是**全体**计数，按模组无法归因。
- **影响**：全部 45 件——报表侧只要读终态行，就能把 56 条注入拒绝读成「零缺口」。
- **最小复现**：`grep -E '^(artifact |mod |injection applied=|verdict )' logs/BadOptimizations-3.0.1-1.20.1.stdout`。
- **期望读数**：终态行由逐件行求和；`injection refused>0` 时终态不得写 `FULLY_EFFECTIVE`；`ledger <modId>` 的注入三态必须按该 modId 归因（可以新增一列，但不许继续印全体数）。

## T-10 · 组内任一拒绝导致 `surface=skipped`（注入面整组不评估）

- **根因**：`--run` 下一件被拒就 `pipeline.injectionSurfaceEvaluated()=false`，同组通过件的 `gaps` 因此**不含注入未完成项**（偏松读数）。
- **影响**：本轮 `create`、`maid`、`create-fabric` 三组全部 `surface=skipped`；只有 `render` 组 `surface=evaluated`。
- **最小复现**：`grep -o 'surface=[a-z]*' logs/group-maid.stdout | sort | uniq -c`。
- **期望读数**：拒绝不阻断其余件的注入评估（与 `--assemble-only --keep-going` 对齐），或明写一个等价开关；`surface=skipped` 不应再出现在有通过件的组里。

## T-11 · 渲染组冲突裁决在无头模式下没有出口（`UI_LAUNCH_CHOICE_UNAVAILABLE`）

- **根因**：`render` 组四件都 `gaps>0` 且整体 `REFUSED code=UI_LAUNCH_CHOICE_UNAVAILABLE`——「有冲突需要玩家裁决，但当前没有可用的选择界面」。无头/装配面下没有任何默认裁决，于是整组没有可复算的结论。
- **影响**：`render` 全组（4 件，本轮 `gaps=6/30/59/6`）。
- **最小复现**：`RUN45 --group render`；`grep 'UI_LAUNCH_CHOICE_UNAVAILABLE'`。
- **期望读数**：无头模式给出**确定性的默认裁决**并留一行「按默认裁决取谁、为什么」，或提供 `--assume-choice <policy>`；禁止「整组拒绝且无裁决记录」。

## T-12 · mixin 配置继承未实现（`MIXIN_CONFIG_PARENT_UNSUPPORTED`）

- **根因**：mixin 配置的 `parent` 键（子配置继承父配置）没有解释，c2me 用它把 20 份子配置挂到一份父配置上。
- **影响**：**1 件 / 20 条**（c2me，它一件就展开出 27 个模组行）。
- **最小复现**：`RUN45 --group overall`；`grep -c MIXIN_CONFIG_PARENT_UNSUPPORTED`。
- **期望读数**：计数归 0；c2me 的 `gaps=84` 显著下降，且它的子配置逐条有「应用了多少 mixin」的台账行。

## T-13 · 语言适配器未实现（`LANGUAGE_ADAPTER_UNSUPPORTED`）

- **根因**：Fabric 的 `languageAdapter`（`fabric-language-kotlin` 提供 Kotlin 类的加载适配）没有实现入口点类解析。
- **影响**：**1 件 / 1 条**（fabric-language-kotlin），但它是很多 Kotlin 模组的前置——修它等于给一整类制品开门。
- **最小复现**：`RUN45 --group overall`；`grep LANGUAGE_ADAPTER_UNSUPPORTED`。
- **期望读数**：计数归 0；`fabric-language-kotlin` 的 `artifact … gaps=` 由 1 降为 0。

## T-14 · 能力数据不落盘（`CAPABILITY_DATA_NOT_PERSISTED`）

- **根因**：`serializeCaps` / `deserializeCaps` 没有调用点，挂在物品/方块实体上的能力在存档重载后消失。不崩、不报错，只是「静默少功能」。
- **影响**：基线里作为**共现码**出现（与 `MIXIN_*` 同件），不单独占第一阻断码。
- **最小复现**：`grep -c CAPABILITY_DATA_NOT_PERSISTED <run45 目录>/logs/*.stdout`。
- **期望读数**：计数归 0；物品能力在「存档 → 载入」后仍在（需要一条真机用例，属运行分）。

## T-15 · 事件表未映射（`EVENT_UNMAPPED`）

- **根因**：模组监听的事件类型在「Forge 事件 → 我们的规范化事件」表里没有条目，订阅被记成未映射。
- **影响（2026-12-23 基线，按第一阻断码）**：**3 件**——balm、geckolib-forge、Patchouli-forge。
- **最小复现**：`python docs/acceptance/blockers.py --runs <run45 目录> --manifest scripts/corpus-1201.tsv --out /tmp/b.tsv`；`awk -F'	' '$6=="EVENT_UNMAPPED"'`。
- **期望读数**：`EVENT_UNMAPPED` 计数归 0，且这三件出现 `subscribed … @<modId>` 证据行。

## T-16 · 垫片成员缺失（`MOD_SHIM_MEMBER_ABSENT`）

- **根因**：模组引用我们垫片上的成员，而垫片里没有该成员（上游有、我们没实现）。本轮「垫片全面补齐」正是修它。
- **影响**：至少 balm、geckolib-forge 两件（`MOD_SHIM_MEMBER_ABSENT` 与 `EVENT_UNMAPPED` 共现）。
- **期望读数**：计数归 0；`grep -c MOD_SHIM_MEMBER_ABSENT` = 0，且这些件的 `state` 从 `REFUSED` 前进到 `LOADED_WITH_GAPS` 或 `PASS`。

---

## 验证口径（2026-12-21 15:44 之后有效）

主导者令：统一构建之前本机不再起任何 Java。所以上面每条工单的「期望读数」都写成可 grep 的判据，
**由修复线在统一构建里跑一次 `docs/acceptance/run-45.sh` + `check-true-pass.py` 验收**，
本线程不再自起 JVM。判据本身已经是可机检的（`check-true-pass.py --self-test` 12 个夹具全绿）。

---

## 本轮不派给 331 的两条（量法侧，本线程自己修）

1. `create-fabric` 子组第一次跑时只装了 2 件，缺 `fabric-api`（`team_reborn_energy` 要 `fabric-transfer-api-v1`）→ 30 条结构性 `DEPENDENCY_MISSING`。这是**量法**缺件，不是产品结论，重跑前必须把闭包并进去。
2. 同一 modId 的两条加载器线不许同组（`create` Forge/Fabric 会触发 `MOD_ID_DUPLICATE`），已拆成 `create-forge` / `create-fabric`。
