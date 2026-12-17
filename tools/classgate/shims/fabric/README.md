# fabric 垫片树：按版本线取上游面

## 这个目录干什么

垫片不是「一份面」，是**每个上游工件版本一份面**。把不同版本线的面合并成一份，改动一条线就会
打断另一条线；而只按 1.20.1 补，1.16.5 与 1.21.1 上的真实制品会各自撞到别的缺口。所以这里先把
「上游到底有什么」写成可复算的数据，再决定补谁。

```
tools/classgate/shims/fabric/versions/
  scan.py                      扫上游工件面（fabric-loader + fabric-api），纯标准库
  check-tree.py                类级对照：我们的垫片树 vs 上游面
  loader-surfaces.tsv          上游 fabric-loader 工件清单（版本 / jar / sha256 / 类数 / 公开成员数）
  fabric-api-surfaces.tsv      上游 fabric-api 工件清单（同上；类在嵌套 jar 里）
  mc-lines.tsv                 每条 MC 版本线可用的 fabric-loader 数量与最新兼容版本
  coverage/<工件>-<版本>.tsv    该工件的 `net/fabricmc/**` 公开/受保护成员面（逐类一行 CLASS + 逐成员一行 MEMBER）
  cross-loader-version.tsv     跨工件差异：哪些类只在部分工件里、哪些类成员面变了
  tree-vs-upstream.tsv         类级对照结果（我们垫了 / 上游有我们没垫）
```

## 重跑（判据全部来自真实工件）

```bash
python tools/classgate/shims/fabric/versions/scan.py --fabric-api 0.92.2+1.20.1
python tools/classgate/shims/fabric/versions/check-tree.py
```

jar 缓存在 `~/.capy/work/fabric-version-scan/cache/`（不写进仓库）。`--jar <版本>=<路径>` 可以跳过下载，
`--only-loader` / `--only-mc` 用来缩小范围。

## 今天的数据（可核对原文）

| 工件 | 版本 | sha256 | 类 | 公开/受保护成员 |
| --- | --- | --- | --- | --- |
| fabric-loader | 0.15.11（1.20.1 身份线，钉住） | `f58fca271b5b48dd4f8faad792b09002439e8444d50af670b8493de3b2d85f08` | 683 | 3816 |
| fabric-loader | 0.16.14（1.21.1 身份线，钉住） | `9ed7b7f4197153ad97d71b4b9cd9148989e8f0c600934b035ce45f3ef003efc0` | 712 | 3995 |
| fabric-loader | 0.20.1（meta 当前最新，对照） | `d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad` | 770 | 4213 |
| fabric-api | 0.92.2+1.20.1（1.20.1 身份线） | `4500f844c45573d039d68d3963c9885aa9de7712670216e0ad3e5df16c6770fc` | 1293（52 只嵌套 jar） | 4550 |

前两行的 sha256 与 `02-对应修复` 包里 `generated-shims/*/summary.json` 的 `upstream_sha256` **逐字相同**，
说明扫的就是同一批上游字节。

跨工件差异（`cross-loader-version.tsv`，基线 = 0.15.11）：

- **173 个类不在每一只 loader 工件里**；
- **87 个类的成员面与 0.15.11 不同**。

→ 这两条就是「同一类跨版本面不同时不许合并成一个垫片」的实测依据，不是原则性说法。

## 两条踩过的坑（写下来免得下一轮再踩）

1. **轴不能选「MC 版本」**。第一版按 14 条 MC 版本线扫，结果 `meta` 对 11 条线返回的是同一只最新 loader
   （`sha256=d0c5a082…`），于是那张表看起来有 14 行、其实只有一个面。**同一份数据摆成 14 份是最贵的假证据**。
   现在的轴是「工件版本」，MC 版本线单独一列只记「该线可用多少只、最新是哪只」。
   「period-correct 版本」（某条线当年配套的 loader）需要发布日期，`meta` 不给，所以**只钉两条身份线，其余不猜**。
2. **fabric-loader 与 fabric-api 是两只工件**。第一版只扫 loader，把 83 个 `net/fabricmc/fabric/**` 的类
   报成了「我们编的类」（`shimmed-not-upstream`）。另外 fabric-api 顶层一个类都没有——它是**打包了嵌套 jar 的容器**
   （`META-INF/jars/*.jar`，52 只），只读顶层会把 1293 个类读成 0 个。现在顶层为空时下潜一层，并把「下潜了几只」写进表里。

3. **sources jar 是二手材料，不是真值**。maven 上 `fabric-renderer-api-v1` / `fabric-renderer-indigo` 的
   `-sources.jar` 是重映射产物，直接照抄会带进三类错，本轮各撞一次：

   | 形态 | 实例 | 处置 |
   | --- | --- | --- |
   | 类名 intermediary、**个别成员仍是 yarn** | `TextureHelper` 的 `quad.nominalFace().getId()`（intermediary 是 `method_10146()`） | 每个 MC 成员用 `yarnmap.py --member` 对一遍，**别信源码里的名字** |
   | **`import static` 行与正文调用不一致** | `GeometryHelper` 顶部 `import static class_3532.method_20390`（那是 `clamp`），正文调 `method_15347`（`approximatelyEquals`） | 以 `yarnmap` 查出的成员名为准，改 import |
   | **版本对不上**（最隐蔽） | 手头的 sources 是 `api 1.0.14` / `indigo 1.6.5`，而 `fabric-api-0.92.12+1.20.1.jar` 里嵌的真实模块是 **`api 3.2.2+1802ada577` / `indigo 1.5.3+85287f9f77`**；旧版本里 `ModelHelper.makeTransform` 还写着已删除的 `class_1160`（`util.math.Vector3f`），1.20.1 早就换成 `org.joml.Vector3f` | **先读嵌套 jar 的 `fabric.mod.json` 拿真实模块版本，再下同名版本的 sources**；拿不到就逐类对 `javap -c` 的真实字节码 |

4. **修饰符必须与上游一致，abstract / default 尤其**。缺类会让 `compileJava` 直接红，**修饰符错了编译得过**，
   只在运行期炸成 `AbstractMethodError`。本轮实测：`QuadEmitter.sprite(int,int,class_241)` 与
   `RenderContext` 的 `hasTransform`／`isFaceCulled`／`itemTransformationMode` 我们都写成 `abstract`，
   上游 1.20.1 全是 `default`（`javap` 原文 `public default …`）。判据：

   ```bash
   python tools/classgate/shims/fabric/check_modifiers.py --baseline libs/shim-upstream-surface-fe28d5b9.tsv.gz
   # OK: compared=5715 mismatches=N
   ```

   `compared` 必须是几千量级——**`compared=0` 等于这道闸从没生效**（第一版就因为基准表 `kind` 是大写
   `MEMBER`、member.kind 是 `M`/`F` 而静默比了 0 条，却打印 `OK`）。

## 补类清单怎么排

类级对照（`tree-vs-upstream.tsv`）今天的结果：

| 分档 | fabric-loader | fabric-api |
| --- | --- | --- |
| `shimmed-in-all-artifacts`（我们垫了，上游各版本都有） | 51 | 86 |
| `shimmed-in-some-artifacts`（跨线合并候选，要单独看） | 1（`ModEnvironment$1`，0.20.1 起没有） | 0 |
| `shimmed-not-upstream`（上游没有、我们却声明了 —— 可疑） | 0 | 0 |
| `upstream-not-shimmed`（上游有、我们没垫） | 761 | 1207 |

排序口径：**先按真实制品的引用面热度，再按类**，不按字母序、不按包大小。热度来源是
`tools/classgate/workorders/shims-to-fill.tsv`（由 `make_workorders.py` 从 45 件真实语料生成，每行带「谁会踩」）。
本批按它取到的 1.20.1 缺口（P0/P1）是：
`net/fabricmc/loader/api/EntrypointException`（JEI fabric）、
`net/fabricmc/loader/language/LanguageAdapter` + `$Options`（fabric-language-kotlin）、
`net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext`（Iris / Oculus，10 个上游成员，
属 Indigo 内部族，补它要连带 `aocalc`/`mesh` 一整片，尚未动）。

**还没做**：把 45 件真实制品逐个扫一遍、自己产出热度表（`fetch` 只跑通 1 件就被网络吞吐卡住，
不作为结论）。在那之前热度一律引用 `shims-to-fill.tsv`，不自己编。
