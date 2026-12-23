# shim-gate：垫片生成物守门

对 `tools/shim-gen` 的产物做**独立**检查：不复用生成器自己的 `--check`，改用一份自己的
class 字节解析（`uindex.py`）与 Java 声明扫描（`javasrc.py`）重建事实，再和生成物对照。
纯 Python 标准库，**不起 JVM、不跑 gradle**。

## 用法

```bash
# 20 条缺陷类检查（只读被审树）
python check.py --root <worktree 绝对路径>
python check.py --root <worktree> --idempotency     # 额外跑生成器两次量幂等性（G21）

# 自证：每条检查「喂必然命中的输入必须命中 / 喂合规输入必须不命中」
python check.py --self-test        # → SELFTEST_OK 42/42
```

末行固定格式：

```
GATE defects=20 fired=<N> verdict=PASS|FAIL（另有 G21 幂等性 fired=<M>）
```

`fired>0` 即 FAIL。没有「轻微」「可接受」，也不用排除名单抹命中。

## 输入

| 输入 | 缺省来源 | 缺了会怎样 |
| --- | --- | --- |
| 被审树 `src/main/java` | `--root` | 必填 |
| 上游 jar 清单 | `<root>/tools/shim-surface/upstream-src.manifest` + `tools/shim-gen/upstream-extras.manifest` | 索引为空，相关检查记 `unverified` |
| 上游 jar 字节 | `~/.capy/work/shim-libs`、`~/.capy/work/libs1201` | 缺席记 `unverified`，不记「没有缺陷」 |
| 原版 jar | `<root>/libs/minecraft-1.20.1-intermediary.jar` | C3/C5 记 `unverified` |
| 编译面 libs | `<root>/libs/*.jar` | C4 会把「编译面有的库」也报成缺 |
| 计划表 | `<root>/libs/shim-surface/plan.tsv`，否则 artifacts 里的 `UNIM-386/plan.tsv` | B4/B6 记 `unverified` |
| B1 期望表 | `expect/b1-fabric-api.json`（`make_expect.py` 钉 sha256） | B1 记 `unverified` |

## 20 条检查 ↔ 缺陷编号

| # | 缺陷 | 检查内容 |
| --- | --- | --- |
| G01 | A1 | 上游嵌套枚举被引用、树里没有声明 |
| G02 | A2 | 上游嵌套类型（`$`）被引用、树里没有声明 |
| G03 | A3 | 生成为空枚举 / 常量漏构造实参 |
| G04 | A4 | 上游 record 没按 `record` 声明 |
| G05 | A5 | 上游 `public static` 非 ConstantValue 字段没写 |
| G06 | A6 | 该 abstract 没 abstract；无体方法缺 `abstract` |
| G07 | B1 | 固定前缀（`net/fabricmc/fabric/api/networking/v1`）全部公开方法必须在 |
| G08 | B2 | 本仓父类构造器面与 `super(...)` 对不上；JDK 父类被误跳 |
| G09 | B3 | 凭空造类型 / 非法类名；互相引用的计划类型只生成了一边 |
| G10 | B4 | 以「类型解析不到」记人工，实际查得到 |
| G11 | B5 | **擦除后同签名**重复声明（含手写区；构造器单独一档） |
| G12 | B6 | 族 × 计划成员：计划可生成的有多少真落地 |
| G13 | C1 | 四个族各出 ≥1 类；清单里有对应 jar |
| G14 | C2 | 生成物里出现 SRG 名（`m_\d+_` / `func_\d+`…） |
| G15 | C3 | 原版父类（`class_*`）的构造器面与 `super()` 对不上 |
| G16 | C4 | 父/接口不在上游索引、原版 jar、编译面 libs、树里任何一处 |
| G17 | C5 | 引用原版 private/protected 嵌套类型但没声明 |
| G18 | C7/C8 | 输入缺件（jar 缺席 / 族 0 行 / 前缀 0 行）被静默跳过 |
| G19 | D2/D3/D6/D7 | `$`→`.` 指错、重复声明、把 bridge 写成普通成员、擦除桥缺失 |
| G20 | E1/E2/E3 | 生成物头里坐标+sha256 对不上、`@ExplicitAbstain`、四个子命令、两份生成器、本地 exclude |
| G21 | B5' | **幂等性**：同输入连续两次生成，第二次 0 新增/0 改/0 删 |

## 纪律

- 只读被审树；不写 `src/main/**`、不改 `contracts/**`、`schema/**`。
- `unverified` 是「没读到」，不是「没问题」，也不是「有问题」——报告里单列，不进 fired。
- 每条检查都必须能在 `--self-test` 里被正例打中、被反例放过；只会在一边响的检查等于没上线。
