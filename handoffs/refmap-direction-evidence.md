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

## 补：别名表那次尝试的读数（**该实验已作废：它被「少一笔修复」混淆了**）

有人（本线程）试过「把 mojmap / yarn 两张旧表从默认别名表里拿掉，只认生成式名字表」，理由是想关掉
「yarn 名回答 mojmap 查询」这个跨表命中面。当时的读数是 **427 → 542**：

| | 当时标成「修前」（`dist-vw` `02dc3152…`） | 当时标成「拿掉 yarn/mojmap 别名」（`dist-ns2` `9af3d92d…`） |
| --- | --- | --- |
| 32 件合计 gaps | 427 | 542 |
| `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT` | 1 | 116 |
| fabric-api / modmenu / trinkets | 1 / 0 / 0 | **108 / 5 / 3** |

**这张表不能这样读。** 事后核对：`dist-ns2` 所在的分支是从 `origin/main` 在 `ffd0d6dce` 切的，
`git merge-base --is-ancestor 9af822d7c origin/fix/yarn-alias-namespace` 判为 **false**——
也就是说那棵树里**根本没有 #541 的「成员候选各走一遍继承链」修复**，而「修前」那棵树有。
所以 427 → 542 的主体是 **「少了 #541」** 造成的（#541 的读数本身就是 542 → 427），
**不能归因给「拆 yarn 别名」**。

**因此「yarn 别名承重」这个结论作废（未验证）。** 而且还有一条独立事实：`judge-corpus.sh` 那条路的索引
**根本不带别名表**（原样一行 `host-index alias none`），别名在那条路上既不参与收益也不参与损害——
「别名是否承重」只能在**带别名表的索引**（`host-index.sh` 的产物那条路）上单独验证，今天没有这个读数。

**给下一个接手的人**：不要再拿这两组数当趋势（跨输入不可比）；若还想试「拆别名」这条方向，
请先在同一棵含 #541 的树上做同输入对照，并在带别名表的索引上量。

**原有结论不变**：本文上半部分（refmap 方向）与那 1 条的取证不受影响——它与 #541 是两件事。

## 真实制品锚（UNIM-159 在 CI 抓到，比合成夹具硬）

```
DEBT MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT clause=CLS-005 subject=fabric-rendering-v1
  detail=目标 net.minecraft.client.render.WorldRenderer#method_3279()V，
    来自 META-INF/jars/fabric-rendering-v1-0.92.12.jar!/net/fabricmc/fabric/mixin/client/rendering/WorldRendererMixin.class
```

- `WorldRenderer` 是 **Yarn 给 `class_761` 的名字**（mojmap 是 `net.minecraft.client.renderer.LevelRenderer`）；
  两份映射表里 `grep -c WorldRenderer` 都是 **0**。
- 因此形态判定与 `class_761` 那次同形：**模组的 refmap 是 `yarn → intermediary`，我们读时把源侧的 yarn 类名当成了目标类名**，
  而成员却取了靶侧 —— 正是本文「类名与成员必须来自同一侧」那条判据的又一个实例。
- 用途：修 refmap 方向时，用这件做「修前记成 `NOT_PROVEN_ABSENT` / 修后能解析」的对照。

## L2 侧的收口（`convert/RefMap`，2026-12-13）

**根因一句话**：这份 refmap **没有裸类名条目**，类与类的对应只写在**成员条目**里（键里 owner 是 yarn、值里 owner 是 intermediary）。
而 `classRenames` 只从裸类名条目建，于是**类名从来没被换过**（不是「被换错」）：类停在 yarn 的 `WorldRenderer`、成员却取了靶侧的
`method_3279`，合起来就是本文开头那个「两边各取一半」的目标。

**代码事实（带行号，改前）**
- `convert/RefMap.java:164-166` —— 成员条目：键 = 源选择器、值 = 靶侧 `L<class>;member`；
- `convert/RefMap.java:30` —— `record Entry(String targetClass, String member)`：靶类名取自「值」；
- `convert/RefMap.java:145-149` —— `classRenames` 只由**裸类名条目**填充（本份 refmap 一条也没有）；
- `convert/TargetClassMapping.java:35` / `:51` —— 类改名走 `renameClass(...)`，成员改名另走一条，**两条路没有共同的「哪一侧」判据**。

**已落地的修法（unimute#570）**：成员条目解析成功且带 `targetClass` 时，把「键里的源侧 owner → 值里的靶侧 owner」
补进类改名表（`putIfAbsent`，显式裸类名条目优先、无兜底）。

**同行读数（`fabric-api-0.92.12+1.20.1`，同一套输入，只换 `RefMap.class`）**
- 修前：`NOT_PROVEN_ABSENT` 3、`MIXIN_TARGET_CLASS_UNRESOLVED` 3、含 yarn `WorldRenderer` 的行 1；
- 修后：`NOT_PROVEN_ABSENT` 2、`MIXIN_TARGET_CLASS_UNRESOLVED` 2、含 yarn `WorldRenderer` 的行 **0**；判决两轮都是 `PASS`。
