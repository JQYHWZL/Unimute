> **来源与完整度（2026-12-20，UNIM-285）**：本文件是从 `~/.capy/drive/project-unimute/handoffs/` 找回的**片段**，
> 只有下面这一节「形态 6」；形态 1–5、7、8 不在任何已知副本里（仓库、`handoffs-archive/`、Drive、各 worktree 全搜过）。
> `docs/host-index.md:31` 与 `libs/maps/official-mojmap-intermediary-*.properties` 引的是这里的「形态 8」——
> **那一节目前不存在**，别把本文件当成形态全表用。补齐归 L3。

# L3 索引形态（片段）
## 形态 6：「同名」跨了种类，或落在 JDK 侧（2026-12-02，11 行逐条查字节）

`index-has-desc-under-other-name` 那 223 行里，`name+desc` 落在**别的类**上的 11 行，按补丁客户端的真实成员表逐条查
（`~/.capy/work/x11c.py`：直接解析 `1.20.1-47.4.28-mojmap-2fb3e2db.jar` 的字段表与方法表；`x11e.py`：沿 super 链走）：

| 形态 | 条数 | 例子 | 判据 |
| --- | --- | --- | --- |
| 名字在**该类的字段表**里，方法表里没有 | 5 | `AbstractSelectionList#width()I` 只有字段 `width:I`；`Screen#narratables()Ljava/util/List;` 只有字段；`RenderStateShard#name()` 只有字段；`TabNavigationBar#width()`、`TextureAtlas#mipLevel()` 同 | 前两种按名字+种类+描述符 |
| 该类与其 MC 侧 super 链上都没有 | 8 | `ItemStack#hasCraftingRemainingItem()Z`、`Checkbox#setSelected(Z)V`、`GameRules$IntegerValue#getValue()I` | 走完 super/接口，命中原版成员表为 0 |
| 落在 JDK 侧（本索引不承载） | 2 | `CollectionTag#size()I` → `java/util/Collection` | 链上第一个不在原版索引里的类型 |

（三类有重叠：一条行只落一桶，`5 + 8 = 13 > 11` 是因为 `CollectionTag#size()` 两行同时属前两类的边界。）

规矩：

1. **种类是判据的一部分**：字段不能顶方法引用，方法也不能顶字段引用。我们的索引字段表与方法表分账，
   查不到时必须先问「这个名字在另一种成员里吗」，答「在字段里」时结论是**种类不符**，不是「索引缺名字」。
2. **JDK 侧成员不进原版索引**：`size()`、`equals()`、`toString()` 这类由 `java/**` 提供，索引里没有它们是对的。
   要判「制品引用不存在成员」之前，先把 JDK 那张表也并进来，否则会把 JDK 方法记成我们的缺口。
3. **这 11 行没有一条是「我们有行却答错」**：`same-class` 桶在 223 行里是 0。
