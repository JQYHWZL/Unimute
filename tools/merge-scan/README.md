# merge-scan：合层面的语料扫描与规则自检

只读 jar、只用标准库、**不起 JVM**。规则与 [`docs/merge-layer.md`](../../docs/merge-layer.md) 一一对应；
Java 侧实现是 `src/main/java/dev/unimute/merge/`。

## 跑法

```bash
# 规则自检（不读 jar）：四类各一条「真冲突必须报」+ 一条「不冲突必须放行」+ 一条「给不出见证降级」
python tools/merge-scan/selftest.py

# 45 件真实制品
python tools/merge-scan/scan45.py ~/.capy/work/corpus1201 tools/merge-scan/out
```

产物：

| 文件 | 内容 |
| --- | --- |
| `out/counts.json` | 四类的命中数 / 放行数 / 未判数 |
| `out/conflicts.tsv` | 每条冲突：类别、种类、双方制品、对象、见证 |
| `out/unresolved.tsv` | 每条「判不了」——那是我方债，不是模组的 |

## 判据要点（细节见文档）

- **AT**：可见性取宽；`final` 方向相反才冲突；没写描述符的行在上游是字段规则，不是方法。
- **Mixin**：`@Inject` 类可叠加（放行 + 留痕）；`@Redirect`/`@ModifyConstant` 类一处只能一条（冲突）；
  `@Overwrite` 只在**顶格优先级并列**时冲突，优先级不同按上游「高者生效、低者让位」记账。
- **资源**：标签 / 语言 / 约定 ns 是并集；`assets/**` 其余是覆盖；`data/**` 其余是同 id 覆盖；
  每件制品自己的 `pack.mcmeta` 不参与合并；**同 modId 的两件制品**归「重复模组」，不算合并冲突。
- **依赖**：两个区间**没有公共版本**才是冲突；区间相交而本次装的版本不合适，记安装侧事实。

## 已知边界

- 跨加载器家族的名称不同形（intermediary vs SRG/官方），本脚本只做相等比较，不做命名投影，
  所以「Fabric 制品与 Forge 制品撞同一成员」不会被判出来——那是投影层的缺口。
- `ordinal=-1`（上游含义「全部匹配」）与具体 ordinal 一律按重叠处理（保守方向）。
- 通配区间（`1.20.x`）判不出粒度，一律按「可能相交」。
