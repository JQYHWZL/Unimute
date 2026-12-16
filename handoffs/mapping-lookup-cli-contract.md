# `MappingLookupMain` 调用契约（给 `tools/**` 的消费方）

> 写于 2026-12-17。这份是**调用契约**，不是说明文：字段、退出码、以及「什么结局算失败」都在这里定死。
> 实现：`src/main/java/dev/unimute/preflight/host/MappingLookupMain.java`；它只调 `MappingLibrary` 的查询路径，
> **没有第二份映射逻辑**——所以这里写的每一个结论都等于库的结论。

## 1. 这是什么

把「成员名从一个命名空间折到另一个命名空间」暴露成命令行，给 Python 侧（`tools/classgate/make_shims.py` 一类）
当跨语言桥用。**只读**：不写任何文件、不改任何表。

它存在的理由：Python 那边如果自带一份映射读取，就与 Java 侧成了两套判据——一处按「名字 + 描述符」定位、
另一处按名字定位，两个工具会对同一张表给出不同答案。所以那边**只许调这个入口，不许自己读 tiny**。

## 2. 命令行

```bash
java -cp <loader-jar 或 classes 目录> dev.unimute.preflight.host.MappingLookupMain \
  --from <ns> --to <ns> \
  [--version <版本键>] \
  [--maps-dir <含 manifest.json 与 *.tiny 的目录>] \
  (--lookup-file <文件> | --owner <类> --member <成员> --descriptor <描述符>)
```

| 参数 | 必填 | 含义 |
| --- | --- | --- |
| `--from` | 是 | 入参名所在的命名空间（例如 `srg`） |
| `--to` | 是 | 要投到的命名空间（例如 `intermediary`） |
| `--version` | 否 | 版本键（例如 `1.20.1`）。**不给**时：清单里只有一版同时声明了 `--from`+`--to` 才认它，多版就拒绝（退出码 1，正文列出候选版本）——不猜 |
| `--maps-dir` | 否 | 表目录。等价于库唯一那个位置开关 `-Dunimute.mapsDir`；**不读用户目录缓存**（`~/.gradle/**` 已从产品里删掉） |
| `--lookup-file` | 二选一 | 批量查询文件（见 §3） |
| `--owner/--member/--descriptor` | 二选一 | 单条查询；`--owner` 可省（省了就按全表唯一匹配，见 §3 的两列形态） |

## 3. 入参与输出（逐行，制表符分隔）

### 3.1 入参行

- **三列**：`owner<TAB>name<TAB>descriptor` —— 精确查询，落点唯一。
- **两列**：`name<TAB>descriptor` —— 无 owner 查询，**全表唯一才回答**。
- 空行跳过，并在 **stderr** 记一行 `lookup skipped-blank=N`（不静默，但也不占 stdout 的行）。
- 其它列数 → 退出码 2（用法错），stderr 一行 `lookup-usage …`。

> **为什么要 owner**：同一个类里「名字 + 描述符」唯一，跨类则可能撞。三列形态命中的就是那一条；
> 两列形态查不到 owner，只能在全表里找唯一候选，多条一律给 `AMBIGUOUS` —— **不替调用方挑第一个**。

### 3.2 输出行（stdout，顺序与入参一致）

```
<入参各列原样>\t<结果>
```

`结果` 只有三种取值：

| 结果 | 含义 | 消费方该做什么 |
| --- | --- | --- |
| `<名>` | 目标命名空间的**斜杠形态**（`net/minecraft/class_310` 这种，不是点分） | 直接用 |
| `ABSENT` | **这张表里没有这一行**。它是判定，不是异常，也不是「这一行没跑」 | 记「表里没有」；见 §5 的覆盖警告 |
| `AMBIGUOUS:<n>:<候选1>;<候选2>;…` | 全表有 n 条同 `(名字, 描述符)`，候选**全部列出**（升序，不截断） | 停下问人；取第一个就是把注入挪到另一个成员上 |

**行数守恒**：每个非空入参行**恰好一行**输出。少了行就是「静默没答」，脚本会把它读成「没有这一条」。

## 4. 退出码（三态分明，不许合并）

| 码 | 含义 | stdout | stderr |
| --- | --- | --- | --- |
| `0` | 全部有答案——**包括全部 `ABSENT`** | 每个非空入参行一行结果 | 可能有 `lookup skipped-blank=N` |
| `1` | **表不可用** | 首行 `REFUSED <码>: <证据>`，**没有**结果行 | — |
| `2` | 用法错（缺参数、列数不对、入参文件读不出） | 可能已有若干结果行 | `lookup-usage <原因>` + 用法 |

`1` 里的 `<码>` 是登记过的拒绝码，目前会出现：

| 码 | 什么时候 |
| --- | --- |
| `MAPPING_TABLE_ABSENT` | 清单取不到；或清单里没有同时含 `--from`+`--to` 的条目；或该条目声明 `absent`（未随仓） |
| `MAPPING_TABLE_SHA_MISMATCH` | 表字节与清单声明的 sha256 不符；或表字节读不出来（坏包/权限） |

## 5. **判据默认值必须是失败**（这条是本契约的核心）

- **退出码 `1` 或 `2` 一律按失败处理**：生成器必须中止，**不许**把「表不可用」当成「没命中」继续产出。
  这是本仓记过最多次的那类错：把「我们这一次没看到表」写成「成员不存在」，最后指向模组。
- **只有 `ABSENT` 才是「表里没有这一行」。** 它仍然**不构成**「这个成员在上游不存在」的证据——
  要判这一点，前提是这张表**覆盖**了那个包前缀（`MappingLibrary.coverage(ns, prefix)` 的 `COVERED`）。
  本 CLI 目前**不输出**覆盖信息：涉及「不存在」的结论，另按覆盖判据走，别拿 `ABSENT` 顶。
- `AMBIGUOUS` 既不是「有」也不是「没有」：它是「不猜」。消费方不许自己择一。

## 6. 确定性与可重复

- 输出不含时间戳、不含绝对路径、不含哈希顺序；顺序**只看入参顺序**。
- **同一输入两次运行逐字节相同**（用例 `MappingLookupMainTest#theSameInputProducesByteIdenticalOutputTwice` 钉着）。
- 表来源由 `--maps-dir`/`--version` 决定，与环境变量无关；同样的表 + 同样的入参 → 任何机器同一个答案。

## 7. 现在还没有的（别当成有）

- **覆盖查询**（「这个前缀我们看过没有」）：不在本 CLI，见 `MappingLibrary.coverage`。
- **类级投影**：本 CLI 只答成员。类名请用库的 `project(from, to, className)`（或另开入口，别在这里加）。
- **ProGuard 文本**：只认 tiny v2。`--mojmap` 那类 ProGuard 表这一阶段没有后端。

## 8. 一个最小的调用示例

```bash
printf 'f_1_\t()V\nf_dup_\t()V\nf_404_\t()V\n' > /tmp/lookup.tsv
java -cp build/libs/unimute-loader.jar dev.unimute.preflight.host.MappingLookupMain \
  --from srg --to intermediary --version 1.20.1 --maps-dir libs/maps \
  --lookup-file /tmp/lookup.tsv
# stdout（3 行，顺序与入参一致）：
# f_1_\t()V\tmethod_1
# f_dup_\t()V\tAMBIGUOUS:2:method_1;method_9
# f_404_\t()V\tABSENT
# exit=0
```
