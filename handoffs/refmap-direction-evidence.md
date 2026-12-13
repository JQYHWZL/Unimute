# refmap 方向取证：yarn 名被当成 mojmap 名（1 条 `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT` 的真因）

**给 L2（`convert/RefMap` / `convert/MixinClassReader`）。** 本文只给证据与判读，不给修法实现——方向选择由 L2 定。

## 结论一句话

`fabric-api-0.92.12+1.20.1.jar` 的 `fabric-rendering-v1` 有一条 `@Inject` 目标被我们报成
`net.minecraft.client.render.WorldRenderer#method_3279()V`（内层码 `MIXIN_TARGET_CLASS_UNRESOLVED`，
因 `coverage=INCOMPLETE` 降级成 `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT`）。
**`net.minecraft.client.render.WorldRenderer` 是 yarn 名**，1.20.1 的 mojmap 名是
`net.minecraft.client.renderer.LevelRenderer`，两者对应同一个 intermediary 类 `class_761`。

## 证据（都可复核）

1. **模组原文是 intermediary**（脱 jar + `javap -v`）：
   ```
   RuntimeInvisibleAnnotations:
     0: #6(#7=[c#8])
       #8 = Utf8   Lnet/minecraft/class_761;
   ```
2. **映射表里没有 `WorldRenderer`**：
   - `grep -c WorldRenderer libs/maps/official-mojmap-intermediary-d725f882.tiny` → `0`
   - `grep -c WorldRenderer libs/maps/mojmap-intermediary-a577a487.tiny` → `0`
   - 而 `c fjv net/minecraft/client/renderer/LevelRenderer net/minecraft/class_761` 存在。
3. **我们的投影不会产出 yarn 名**（离线探针）：
   ```
   namespaceSpellings(net/minecraft/class_761) = {official=fjv,
        intermediary=net.minecraft.class_761,
        mojmap=net.minecraft.client.renderer.LevelRenderer}
   ```
4. **yarn 名出现在该制品的 refmap 的「源」侧**。`META-INF/jars/fabric-rendering-v1-0.92.12.jar` 里
   `client-fabric-rendering-v1-refmap.json` 的键是混合类，值形如：
   ```
   "Lnet/minecraft/client/MinecraftClient;crosshairTarget:Lnet/minecraft/util/hit/HitResult;"
     → "Lnet/minecraft/class_310;field_1765:Lnet/minecraft/class_239;"
   ```
   左边是 **yarn** 拼写、右边是 **intermediary** 拼写。也就是说这张 refmap 声明的是
   **yarn → intermediary**，不是 `mojmap → intermediary`。

## 判读

我们报出的目标把**类名取成了 refmap 源侧的 yarn 名**，而**成员取的是靶侧的 intermediary 名**
（`method_3279()V`）——两个命名空间各取了一半。产物里既没有 `WorldRenderer` 这个名字的映射行，
也没有任何表能把它翻成 `class_761`，于是只能答「类不存在」。

## 建议的判据边界（供 L2 取舍）

1. **refmap 的方向必须由表本身声明**（源命名空间 → 靶命名空间），不许默认成 mojmap；
2. 声明不出方向时**拒绝并留痕**（记我方债），不许猜一个方向；
3. 消费 refmap 时，类名与成员名必须**同源**（要么都用源侧换算后的结果，要么都用靶侧），
   不许一边取源侧、一边取靶侧；
4. 反例守卫：造一件「refmap 是 yarn→intermediary、注解是 intermediary」的夹具，当前会报
   `MIXIN_TARGET_CLASS_UNRESOLVED`，修好后必须解析成功；再造一件源侧名字在 1.20.1 确实不存在的，
   必须仍是「不存在」。

## 与本线程另一笔（`preflight/host/**` 的 `HostClassIndex` 三表分属）的关系

那一笔关掉的是**别名表**层面的跨表命中（yarn 名不再能回答 mojmap 查询），
**不会**让这一条消失——因为这一条根本没有走到别名表（该次运行的索引 `alias none`）。
两笔互补，读数必须分开报。

## 补：别名表那次尝试的读数（**结论：A 作废，别再试**）

有人（本线程）试过「把 mojmap / yarn 两张旧表从默认别名表里拿掉，只认生成式名字表」——理由是
`class_761` 的 yarn 名 `WorldRenderer` 不该回答 mojmap 查询。**实测它把读数打回原形**：

| | 修前（`dist-vw` `02dc3152…`） | 拿掉 yarn/mojmap 别名（`dist-ns2` `9af3d92d…`） |
| --- | --- | --- |
| 32 件合计 gaps | **427** | **542** |
| `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT` | 1 | **116** |
| fabric-api | gaps 28 / 该码 1 | gaps **135** / 该码 **108** |
| modmenu | 4 / 0 | 9 / **5** |
| trinkets | 4 / 0 | 7 / **3** |

**读法**：`yarn 别名是承重的`。Fabric 侧制品的目标常写 yarn 名，索引是 intermediary，
`yarn → intermediary` 的别名正是接通它们的通道；拿掉它 = 把这 116 条从「能解析」推回「看不见」。
所以这条线的修法**不是拆通道**，而是让 refmap 的方向由表自身声明（本文上半部分），
以及在命中时留痕（`via=yarn-alias`）以便区分「别名通道」与「投影表」。

**还有一条同源证据**：那 1 条之所以在拿掉别名之前就失败，是因为**那次运行的索引没有任何别名**
（原样一行：`host-index alias none`）——同一个 yarn 名有时解析得到、有时解析不到，
取决于当次索引有没有带上别名表。这进一步说明问题在「yarn 名进入目标的通道」，不在别名表设计本身。
