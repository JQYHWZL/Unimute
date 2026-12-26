# Unimute —— 仓库约定

把 Fabric / Forge / NeoForge 三类模组转换到**同一种中间表示**（UMIR），再由我们自己的宿主加载器执行。
转换器读 jar、读声明、产出静态计划；宿主按插槽执行。插槽与中间表示由我们定义。

**第一次进仓库**：先读 `docs/design-overview.md`（这套东西怎么搭起来的）、`docs/glossary.md`（行话的大白话解释）、
`docs/architecture-map.md`（图）。术语一律以 `docs/glossary.md` 为准。

## 不可协商的规则

1. **契约必须可执行**。任何条款都要挂接测试、静态检查规则或 schema 指针，登记在 `contracts/clauses.json`。
   引用不到执行器的条款由 `ClauseCoverageTest` 判失败。禁止用自然语言当交付物。
2. **不允许隐藏错误**。禁止空 catch、仅记录日志的 catch、`if (x == null) return;` 式静默降级。
   由 `./gradlew staticCheck`（SC001–SC006）拦截，无排除名单。唯一豁免是 `@ExplicitAbstain`，且必须带条款与理由。
3. **不确定时默认拒绝**。证据不足的失败归 `LOADER_DEFECT` 并拒绝加载，绝不放行后运行期再看。
4. **失败的三类原因**。`LOADER_DEFECT` / `MOD_DEFECT` / `MOD_CONFLICT` 由证据形态判定，规则在
   `dev.unimute.failure.FailureClassifier`：冲突必须有可重算的最小见证，否则降级为加载器缺陷。
5. **两类缺口，两种结局**（2026-12-21 主导者改，代码政策以本条为准）。
   - **转换不完整**（同一件里有一半声明没翻译过来，`unmappedDeclarations` 里出现「语言层面没实现」的形态）：
     按 `CLS-006` 拒绝加载，不得部分加载。
   - **未实现的功能**（声明翻译得了，但对应的宿主能力还没实现；或写法我们还不支持）：
     **记缺口 + 默认继续加载**（判定结果 `REFUSED（加载器自己的问题）`、报表里不算通过、启动摘要逐条写「本次放弃了什么」），
     `--strict` 下才中止。依据：2026-11-29「缺口不算通过」那条裁定。
   - 判别必须由代码里的判据决定（`LoaderPipeline` 的口径 + `DependencyMappingResult` 的按条分类），
     **不许凭感觉**。这条与旧的「非空即拒绝」是替换关系，不是补充。
6. **确定性**。转换输出不含时间戳、绝对路径；所有列表按固定排序键排序，结果与线程调度无关。
7. **契约冻结**。`contracts/frozen-files.json` 登记契约本体与既有测试的内容哈希，
   `ContractIntegrityTest` 比对；改动冻结文件会直接让构建失败。子 AI 不得修改契约来让自己的产出通过，
   主 AI 修改必须同时更新清单并留下决策记录。

8. **每轮必须提交**。本轮结束前必须把产出提交到指定分支；未提交视为本轮未完成（第一轮教训：
   交付文件无跟踪状态，下一轮开工才发现）。提交在验收清单里与测试同等地位。
9. **监测记录可追溯**。命名固定为 `records/roundN/monitoring-NNNN.json`（NNNN = 轮次 × 1000 + 序号），
   记录内 `artifactsReviewed` 必须覆盖所有被评审产出，违规项必须引用对应的 REJ/REG 记录编号。

10. **统计表不得伪装成实测**。没有真实模组文件的统计表，标题不得使用「拒绝率」或「实测」字样，
    必须在表格紧邻处标注「非真实模组（自己构造的测试 jar）」；用了真实下载模组文件的统计表必须写明模组文件名、校验和与下载来源。
    交付清单模板见 `docs/delivery-template.md`，规则由 `dev.unimute.contract.DeliveryDocLabelTest` 执行。

11. **源码里的 MC 类型名只用对应版本编译视图的命名口径（P-08）**。`src/main/java` 下（含 `net/neoforged/**`
    与全部垫片源码）**禁止裸写 mojmap 短名或 mojmap 全名**（`LayeredDraw`、`PlayerSkin`、`DeltaTracker`、
    `net.minecraft.client.gui.LayeredDraw` 这类）——本仓编译视图是 intermediary（`net.minecraft.class_NNNN`），
    mojmap 名在任何视图下都编不过，编译期「像缺类」其实是映射口径错误。要写就写对应版本的 intermediary 全名
    （嵌套类用 `Outer.Inner`，如 `net.minecraft.class_9080.class_9081`），或显式 import 该 intermediary 类。
    **查不到名字时先查 `docs/name-purpose-crosswalk.md` / `tools/name-purpose/name_lookup.py`，不要赌一个名字**；
    校验用 `python tools/check/name_flavor_check.py --root .`（`intermediary-*` / `mojmap-fqn` 为 0 才算过；
    `bare-mojmap` 是 P-08 存量清单，加进 `--fail-on` 后为 0 才允许当严格闸）。规则细节见 `docs/name-flavor-rules.md`。

## 常用命令

```bash
./gradlew check        # 静态检查 + 全部契约测试（提交前必跑）
./gradlew staticCheck  # 只跑静态检查
./gradlew test         # 只跑测试
./gradlew freezeContract  # 主 AI 修改契约后运行：重算冻结清单与锚文件
python tools/check/name_flavor_check.py --root .   # 名称口径校验（P-08：intermediary 存在性 + 裸 mojmap 名）
python tools/name-purpose/gen_name_purpose.py --check   # 按用途查名字的生成物是否最新
```

## 目录

| 路径 | 内容 |
| --- | --- |
| `contracts/clauses.json` | 契约条款登记表（每条必须挂接执行器） |
| `contracts/verification-commands.json` | 可为拒绝记录引用的验证命令目录 |
| `contracts/frozen-files.json` | 契约冻结清单（内容哈希，主 AI 维护） |
| `schema/umir-v1.schema.json` | 中间表示规范（唯一权威载体） |
| `schema/decision/` | 三类决策记录 schema + 固定监测清单 |
| `src/main/java/dev/unimute/failure` | 三类失败原因与拒绝记录 |
| `src/main/java/dev/unimute/convert` | 源加载器 → UMIR 转换器（能力白名单） |
| `src/main/java/dev/unimute/preflight` | 插槽解析与冲突预检 |
| `src/main/java/dev/unimute/check` | 静态检查规则 |
| `src/main/java/dev/unimute/decision` | 决策记录校验器 |
| `src/main/java/dev/unimute/depend` | 依赖声明映射（Fabric / NeoForge → 加载器无关声明） |
| `src/main/java/dev/unimute/preflight/host` | 宿主类结构索引与注入目标解析 |
| `src/main/java/dev/unimute/host` | 启动阶段装配：转换 → 预检 → 静态计划 |
| `libs/name-purpose/` | 按用途查名字的派生元数据（版本 × 用途 × 规范名 → 三种命名层/外层链/存在性） |
| `tools/name-purpose/` | 上面那张表的生成器与查询库（`gen_name_purpose.py` / `name_lookup.py`） |
| `tools/check/name_flavor_check.py` | 名称口径校验（P-08：源码引用的 intermediary 名要在视图里存在、不许裸写 mojmap 名） |
| `records/` | 真实的决策记录（按轮次分目录） |
| `docs/` | 规范、规则说明、每轮交付清单 |
