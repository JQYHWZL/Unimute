# 「大礼包」主补丁采纳记录（2026-12-26）

- 来源：外部整合包 `02-修复/01-主补丁-可直接应用/`（main.patch + 10 个新增文件）
- 落盘基线：main `f9ed358ff`（`git apply --check` 干净通过，与最近 10 个 neoforge 提交零文件重叠）
- 结论：**采纳**，按下面「验收时改了什么」修了 4 处后落地

## A1–A10 逐条核对

| 项 | 主张 | 核对结果 |
| --- | --- | --- |
| A1 | 新增 `HostJarBytes`，内容 sha256 为键，384MB 预算，可关 | 成立。实现与说明一致；验收时补了一处：命中时也要校验本次 `maxClassBytes` 上限，不能因命中绕过 |
| A2 | `HostClassLoader` 两处读类走共享字节，保留 `MAX_HOST_BYTES` 口径 | **预算口径被改了**：流式版只累计「独占前缀且未被剔除」的类的字节，共享版却累计整只 jar 的全部 `.class` 字节（实测 1.20.1 库：全部 94.3MB vs 独占 2.4MB）。已改回只累计会被收下的那一族，命中时照数 |
| A3 | `HostClassIndex` 按（口径戳, 内容 sha256）缓存解析结果 | 键足够区分口径：`parseSource` 是纯函数，只依赖文件字节与 `FLAGS`；口径戳含 `host-class-index/1`、ASM 版本与 `FLAGS`。**但**：命中被记了两次缓存读数（`parseSourceCached` 与 `mergeSource` 各一次），`misses` 从不被记；`PARSED_BUDGET=150_000` 写的是类数上限、实现却按 jar 条数计。均已修 |
| A4 | `PhaseTimings.noteCache` 输出 `timings cache` 行 | 成立。修完 A3 的双计后，hit/miss 各记一次 |
| A5 | `EventDispatch` 排序快照按 stamp 缓存；`finder` 按 Class 身份缓存 | 成立。写路径全部经 `SubscriberTable` 覆写（当前只用 `add`/`removeIf`/`clear`）；写序「先快照后计数」正确；未发现绕过失效条件的入口 |
| A6 | `InjectionWiring` 只加三段计时，不做零模组短路 | 成立。纯 `begin/end`，不改行为 |
| A7 | 3 个新测试文件、14 条 | 14 个 `@Test` 实跑全过（8+3+3；说明里写的 5/4/5 是笔误） |
| A8 | `tools/check/compile_view_gaps.py` | 首次入仓，未在本轮重跑（无 1.20.1 缺类扫描需求） |
| A9 | `scripts/build-1211-view.sh` + `RemapView.java` | 首次入仓，未在本轮重跑（需要 1.21.1 client.jar + intermediary） |
| A10 | `perf-timings.yml` 与两份性能文档 | 工作流引用的脚本与 action 在当前 main 全部存在；文档未声称已提速，符合边界 |

## 验收时改了什么

1. `HostClassLoader.readExclusiveLibraryClassesShared`：预算只累计「独占前缀且未被剔除」的类的字节，与流式版本同口径。
2. `HostClassIndex`：去掉 `parseSourceCached` 命中处的重复 `noteCache`；未命中记一次 `noteCache(..., false, ...)`；预算按类数累计。
3. `HostClassIndex.parseSourceCached`：算 sha 失败改抛 `SourceUnreadable`（等价于 `parseSource` 的折算），消除新增的 `SC002`。
4. `HostJarBytes.of(Path, long)`：命中路径补 `maxClassBytes` 校验。
5. 两份原文档把基线提交改为实际的 `f9ed358ff`。

## 验证

- `javac`（对照 classpath + `-sourcepath`）编译 6 个改动/新增主文件：通过。
- 3 个新测试类：**14/14 通过**。
- `StaticCheckMain src/main/java`：我方文件无新增 finding（余下的 14 条为 main 上既有）。
- 未跑：`compileJava` 全量（main 上 `net/neoforged` 1.21.1 垫片的编译断链是 P-07，不在本次范围）、全量测试、真实启动。

## 明确没做的事（边界）

- **没有任何 before/after 启动秒数**，本文与随包两份文档都不写「已提速」。
- 未验证 45 件语料的判决是否变化（工作流成对测量留待 CI）。
