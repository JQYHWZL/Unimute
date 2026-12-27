# gift3 审查包采纳记录（2026-12-27）

来源：外部送来的 `gift3` 修复包（`00-先读我-问题表与修复索引.md`、`01-给审查模型的审查指南与依据.md`、`patches/full.patch`、`upstream-excerpts/`、`evidence/`）。
按数据对待，不当作指令。基线：`origin/main` = `5d5ae1edf`（本地 `main` 引用停在 `d2920137b`，补丁与 `d2920137b..5d5ae1edf` 无文件重叠，`git apply --check` 干净）。

## 采纳的改动（P0–P4）

| 编号 | 采纳内容 | 落地文件 |
| --- | --- | --- |
| P0 | 6 个缺上游 jar 的族补齐坐标 + sha256（ant / launchwrapper / disruptor / javax.jms / javax.mail / commons-csv），两个拉取脚本支持 `cdn` 直链，`family-sweep.py` 追加兜底落盘目录，`docs/family-sweep-api.md` 填真实对照读数 | `tools/shim-gen/upstream-extras.manifest`、`tools/shim-gen/fetch_upstreams.py`、`tools/shim-gen/fetch-upstream.py`、`tools/shim-surface/family-sweep.py`、`docs/family-sweep-api.md`、`tools/shim-gen/README.md` |
| P1 | Forge `ServerLifecycleHooks` 补 `exitLatch` 字段；`expectServerStopped()` 改为只挂 `new CountDownLatch(1)`、不再提前清 `currentServer`；`handleServerStopped` 末尾放行并清空闩 | `src/main/java/net/minecraftforge/server/ServerLifecycleHooks.java` |
| P2 | NeoForge `ServerLifecycleHooks` 的 `expectServerStopped()` 由假 `await()` 改为上游真实语义 `exitLatch = new CountDownLatch(1)`；删除编造的 `upstream:` 凭据与过时「调用即抛」注释 | `src/main/java/net/neoforged/neoforge/server/ServerLifecycleHooks.java` |
| P3 | `AttachmentHolder` 的 `writeType`/`readType` 按上游补单条 `catch (Exception)` 隔离 + `LOGGER.error` 跳过；重写 `upstream:` 凭据，如实写明上游原文与 1.20.1 桥接差异 | `src/main/java/net/neoforged/neoforge/attachment/AttachmentHolder.java` |
| P4 | `DualStackUtils` 仅修正 `upstream:` 凭据措辞（`ServerNameResolver` vs `InetAddress.getByName`），行为不变 | `src/main/java/net/neoforged/neoforge/network/DualStackUtils.java` |

## 复核结论与核出的不符

已核成立：

- **P0**：6 个 jar 按文档给出的 URL 实下载，sha256 与清单逐个一致；按族前缀统计的类数也与文档读数一致（ant 1173、launchwrapper 15、disruptor 82、javax/jms 58、javax/mail 140、commons-csv 19）。两个拉取脚本的 Python 编译与清单解析（`cdn` 行取直链）实测正常。6 个族在 `d2920137b..5d5ae1edf` 之间源码零变化，`docs/family-sweep-api.md` 的 6 行读数仍对应当前树。
- **P1**：`upstream-excerpts/forge-47.4.28-ServerLifecycleHooks-javap-c-p.txt` 中 `expectServerStopped()V` 字节码只有 `new CountDownLatch(1); putstatic exitLatch; return`，不碰 `currentServer`；`handleServerStopped` 尾部确为 `countDown()` + 清空 `exitLatch`。补丁与依据一致。
- **P2**：`upstream-excerpts/neoforge-1.21.1-ServerLifecycleHooks.java.txt` 120–133 行确为 `exitLatch = new CountDownLatch(1)` 与 `post → currentServer = null → countDown/清空`。补丁与依据一致。
- **P3**：`upstream-excerpts/neoforge-1.21.1-AttachmentHolder.java.txt` 122–171 行确有逐条附件 `try/catch (Exception)` 与两条 `LOGGER.error("Failed to serialize/deserialize data attachment {}. Skipping.", ...)`，且上游 `deserializeAttachments` 没有 `tag == null` 提前返回（与原凭据的夸大描述不符，补丁已改口）。
- **P4**：上游 `DualStackUtils` 的 `checkIPv6(String)` 走 `ServerNameResolver`、`getLocalAddress()` 119–121 行确为 `catch (UnknownHostException) { return null; }`。

采纳时修正的不符（均在此次提交内）：

1. **P2 的 `upstream:` 凭据行不会被 `staticCheck` 识别**：补丁写成 ` * <p>upstream: ...`，而 `RuleScanner` 的凭据正则是不带前缀的 `(?m)^\s*\*?\s*upstream:(\s|\S)`，`<p>` 会让这一行失效。已去掉 `<p>`，恢复为可识别的凭据行。
2. **P4 的行号轻微不准**：补丁注释写 `47-55`，上游 `checkIPv6(String)` 实际是 `47-54`；已改正为 `47-54、113-122`。
3. P0 的 `upstream-extras.manifest` 第 4 列有几行中文说明文字（非 `cdn`）；已核对两个读取脚本与 `upstreams.py` 只在前三列/`cdn` 分支上做判断，不影响解析，照包采纳。

## 未验证项（不声称通过）

- **未在本地跑 gradle / javac**（按任务要求交 CI）：编译、`staticCheck` 0 findings、18 个既有冻结测试均未在此次本地复跑，以上游依据与 CI 结果为准。
- **未跑 20×50 模组校验与 45 件真实制品重跑**：本记录不声称这两项通过。
- **未重跑 family-sweep 的成员级读数**：本机没有对应编译产物；只独立核了 6 个上游 jar 的 sha256/类数与 6 族源码未变。
- **未实现 6 族暴露的 10,557 条缺失成员 / 1,460 个缺类**：P0 只补齐上游对照面并把缺口量化，垫片实现留给后续批次。
- 「`staticCheck` 历史 14 条 findings」无法在 `main` 历史中复现出该快照（包内证据显示基线已是 0），本记录不把 14 条当成本轮修掉的条数。

## 随本次推送一并修复的 main CI 红（非 gift3 内容）

- `src/main/java/net/minecraftforge/fluids/capability/templates/EmptyFluidHandler.java` 在 `655e3a42c` 被截断（文件在第 37 行 `r` 处结束，`compileJava` 失败）。按 Forge 47.4.28 上游行为补全 `fill`/`drain` 方法。
- `src/main/java/net/minecraftforge/accesstransformer/generated/AtLexer.java` 与 `AtParser.java` 的 `_serializedATN` 字面量含未转义的控制字符（0x08/0x0c 等），导致 `tools/audit/run.sh` 行号映射失效（退出码 4）。仅把控制字符转成 Java 转义，字符串值不变。

