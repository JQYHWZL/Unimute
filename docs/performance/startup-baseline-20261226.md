# 启动基线：这次改动的对照口径与已验证范围

- 日期：2026-12-26
- 基线：main `f9ed358ff`（补丁基于此提交；作者原稿写的是 `242be5948`）
- 性质：**口径与验证范围说明**，不是新读数报告

---

## 1. 历史读数（优化前，已作废为基线但仍可参考）

`baseline-428f3397b.md`（2026-12-21，提交 `adbad7780`）给出的三场景中位数：

| 场景 | 墙钟中位 | 备注 |
| --- | --- | --- |
| 零模组 | 153,114 ms | 玩家抱怨的那次启动 |
| 1 件（sodium） | 176,764 ms | 渲染注入面最大的一件 |
| 45 件 | 138,351 ms | 停在预检 `MOD_ID_DUPLICATE`，是**正确判决**，不是缺陷 |

零模组里四段占九成：`hostload.bytes` 46.0s（30%）、`hostdefine` 27.9s、`preflight.index` 24.2s、
`inject` 20.6s。`hostload.bytes` 之所以贵，是因为**99 个宿主文件被读了两遍**
（索引 87.6 MB + 装配 162.7 MB）。

> 这份文档后来被「清掉 75 个过程文档」那次提交删掉了。数字留在提交 `adbad7780` 的说明里，
> 但**它描述的是优化前**，不许再当基线用。

## 2. 这次改了什么（对应上面两段固定成本）

| 改动 | 命中的段 | 机制 |
| --- | --- | --- |
| `HostJarBytes` 按内容 sha256 共用宿主/库 jar 字节 | `hostload.bytes` | 同一个 jar 只解压一次，索引段与装配段共用同一份 `byte[]` |
| `HostClassIndex` 解析结果按「内容 sha + 口径戳」复用 | `preflight.index` | 同一份内容不重复解 ASM |
| `PhaseTimings` 多一行 `timings cache` | 观测 | 命中/未命中/读盘字节/省下字节分开记 |

两条开关与判据见 `startup-cache-switches.md`。

## 3. 这次**验证到什么程度**（说清楚边界）

已做：

- 四个主文件（`HostJarBytes`、`HostClassLoader`、`HostClassIndex`、`PhaseTimings`）单独 `javac` 通过。
- 两个新测试类 11 条断言全过（`HostJarBytesTest` 8 条 + `HostClassIndexParseReuseTest` 3 条）。

**没做**（必须如实标注）：

- **没有跑出 before/after 的秒数**。本机没有 `1.20.1/client.jar`，也没有 45 件语料，
  `LoaderMain` 起不来，`perf-timings` 的三场景一发都没跑。
- **没有跑全量 `compileJava` 的成功结论**。基线 main 在这个环境里 `compileJava` 本身就是红的：
  100 条错误**全部**落在 `src/main/java/net/neoforged/**`（1.21.1 客户端垫片引用了 `PlayerSkin` 等
  1.21.1 类，而编译视图只有 `libs/minecraft-1.20.1-intermediary.jar`）。改动前后错误数都是 100、
  位置完全相同 —— 本包没有新增编译错误，但这不等于「树是绿的」。
- **没有跑全量测试**（同上：主源码编不出来，测试任务起不来）。

## 4. 拿到真实读数的方法

`perf-timings` 工作流（本包已恢复）在同一台 runner 上**成对**跑：

```
variant=before  -Dunimute.perf.shareHostBytes=0 -Dunimute.perf.shareParse=0
variant=after   默认（两个开关都开）
```

每场景 3 次取中位数，读数落 `PERF_MEDIAN` / `PERF_PHASE` 行；45 件那一档同时产出
`before`/`after` 两份 summary，用来证明**判决没变**（这一条比速度更重要）。

## 5. 一条必须接着说的事

基线里 `inject` 段在**零模组**场景要 20.6 秒——空载时注入引擎仍在扫 3.8 万个类的类表。
理论上「没有注入声明就该跳过」，但仓里存在**内置站点**（我们自己的垫片也要注入），
所以「零模组是否真的没有注入点」必须先有证据。这条没有在这次改动里做，理由写在任务卡
`04-批量任务卡/卡片/03-inject-zero-mod-skip.md`：静默跳过正是这套系统最忌讳的形态。
