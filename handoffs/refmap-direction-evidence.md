# refmap 方向：已确认的三条 + 未钉的那一步

> 与 UNIM-155 的 `handoffs/refmap-direction-evidence.md` 合并成一份（同一主题，两个来源）。

## 现象（UNIM-155 钉出来的）

```
模组原文：@Mixin(value = class_761)（intermediary）
我们报的目标：net.minecraft.client.render.WorldRenderer + method_3279()V
  WorldRenderer 是 YARN 名（1.20.1 的 mojmap 名是 net.minecraft.client.renderer.LevelRenderer）
真正来源：该制品的 refmap（yarn → intermediary）
  键（源侧）：Lnet/minecraft/client/MinecraftClient;crosshairTarget:Lnet/minecraft/util/hit/HitResult;
  值（靶侧）：Lnet/minecraft/class_310;field_1765:Lnet/minecraft/class_239;
```

形态是：**成员取了靶侧，类名却取了源侧**。

## 已确认的三条（带行号）

1. **`RefMap.parse` 的方向是「源 → 靶」，这一层没写反**：
   - `convert/RefMap.java:164-166` —— `Entry entry = split(value.asText());` 后 `entries.put(item.getKey(), refMap.projectSrg(entry))`；
     即**键 = 源选择器**，**值 = 靶侧 `L<class>;member`**；
   - `convert/RefMap.java:30` —— `private record Entry(String targetClass, String member)`：靶类名取自「值」。
2. **类改名表 `classRenames` 是键=源、值=靶**：`convert/RefMap.java:145-149`
   （`computeIfAbsent(dotted(mixin.getKey()))` + `.put(dotted(item.getKey()), renamed.get())`）。
3. **泄漏点在调用方混用**：`convert/TargetClassMapping.java:35` 与 `:51` 走
   `refMap.renameClass(mixinClass, rawTarget)`；成员侧另走 `renameMemberExact(...)`。
   两条路的「哪一侧」没有共同的判据，于是可以出现「类名来自源侧、成员来自靶侧」的组合。

## 未钉的那一步（下一轮第一件事）

拿该制品的 refmap，对 `class_761` 跑一遍探针，打印：

```
renameClass(mixinClass=<…>, rawTarget=<…>) -> <…>
renameMemberExact(mixin=<…>, member=<…>)   -> <…>
```

**输入 `mixinClass` 与 `rawTarget` 各是什么必须原样打出来**——这一条就能判定类名到底在哪一步换成了源侧拼写。

## 判据（决定修法）

- **若证实「类名取自源侧、成员取自靶侧」**：修法就是**「类名与成员必须来自同一侧」**——在
  `TargetClassMapping` 与成员改名之间加一条共同判据（同一份 refmap 条目、同一侧），不许两处各取一半。
- **若证伪**：把这件制品的实际形态（键、值、我们输出的三个名字）贴出来，再定修法，不许猜。
- 无论哪种：**refmap 的方向必须由表自身声明**（`data` 里的 `源:运行期` 键），读不出方向就带码拒绝并留痕。
