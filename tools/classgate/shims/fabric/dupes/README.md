# 同名多份副本：等价判据与三档判定

## 为什么要有它

iris / oculus 会把自己用到的 fabric-api 模块打进制品里（`META-INF/jars/fabric-api-base-*.jar` 等）。
于是**同一个 fully-qualified 类名在不同制品里各有一份**，而现在没有任何判据：两份不同的副本谁胜出是随机的。
仓库的规矩是——**代码一样 → 只加载一份 + API 双持；代码不一样 → 真冲突，带两个来源交给玩家选**。

## 等价判据（「一样」的定义，别改口）

不逐字节比。归一化后比 sha256：

| 丢掉 | 保留 |
| --- | --- |
| `LineNumberTable`、`LocalVariableTable`、`LocalVariableTypeTable`、`SourceFile`、`SourceDebugExtension`、`StackMapTable`、`Synthetic`、`Deprecated`、`MethodParameters` | 类/字段/方法的 access、名字、描述符、签名、注解、异常表类型、每条指令的 opcode 与操作数 |
| 常量池**索引顺序**（指令里的 `#3` 换成它指向的内容） | 常量池**内容** |
| 字节偏移（分支目标写成「第几条指令」；`tableswitch`/`lookupswitch` 的跳转表按键排序） | 跳转**结构** |

栈映射帧是**推导结果**、偏移随重编号变化，所以丢；异常表的类型必须留（它决定运行期行为）。

## 三档

| 档 | 含义 | 处置 |
| --- | --- | --- |
| `ONLY_ONE` | 只有一份 | 无需处理 |
| `SAME_CODE` | 多份、指纹相同 | 只加载一份 + API 双持 |
| `DIFF_CODE` | 多份、指纹不同 | 真冲突：带两个来源，交给玩家选 |
| `UNVERIFIED` | 解析不出（未知 opcode/属性、越界） | **不给数**；先修解析器 |

## 三件真实制品的现状

（逐类明细表 2026-12-20 移出源码树，存档在 `~/.capy/drive/project-unimute/handoffs-archive/handoffs/nested-duplicate-classes.tsv`，
检索方式见 `handoffs/README.md`；下表就是它的结论。）

`iris-1.7.6+mc1.20.1`、`oculus-mc1.20.1-1.8.0`、`fabric-api-0.92.2+1.20.1`，**3222 个类全部解析成功**（`UNVERIFIED 0`）：

| 来源分组 | SAME_CODE | DIFF_CODE |
| --- | --- | --- |
| `fabric-api-module`（`net/fabricmc/fabric/**`） | **20** | **0** |
| `iris-itself` | 398 | 419 |
| `third-party-embedded` | 162 | 375 |
| 合计（含 ONLY_ONE 1848） | 580 | 794 |

**结论**：fabric-api 模块的 20 组同名副本**代码相同**（`Event`、`AutoInvokingEvent`、`BooleanFunction`、`NbtType`、
`NodeSorting$NodeScc`、`EventPhaseData`、`GameOptionsMixin`、`KeyBindingAccessor`…）→ 按规矩「只加载一份 + API 双持」，
**宿主侧不需要玩家选择**。iris 自身与内嵌第三方库的 DIFF（419 / 375）是 fabric 版与 forge 版两个不同构建，不是合并对象。

## 解析器修了什么（`UNVERIFIED` 1549 → 0）

| 修的地方 | 症状 |
| --- | --- |
| `invokeinterface`/`invokedynamic`/`multianewarray` 的操作数 | 整段按大端读 → 天文数字的常量池索引（1077 类） |
| `CONSTANT_Class` 解包 | 类名输出成常量池元组 |
| `finally` 的 `catch_type == 0` | 按 0 查常量池 → 「索引 0 是空的」（55 类） |

`SAME_CODE` / `DIFF_CODE` 随之从 **358 / 226** 变成 **580 / 794**——**只报降了 `UNVERIFIED` 而不报这两个数变了，等于把「以前没解析」当成「以前一样」。**

