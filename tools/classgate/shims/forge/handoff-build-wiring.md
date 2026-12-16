# 交接给 145：`build.gradle` 接线需求（供「生成器是真源」落法）

Captain 2026-12-16 选定落法：**生成器是真源，树只放与版本无关的核**。
`build.gradle` 不在 B 泳道路径内，所以这里只给**需求**，不给实现，也不改动任何构建文件。

## 已经落地的部分（B 泳道已完成，可复算）

- `tools/classgate/shims/forge/versions.tsv`：9 条 Forge 线（1.13.2 / 1.14.4 / 1.15.2 / 1.16.5 / 1.17.1 / 1.18.2 / 1.19.2 / 1.20.1 / 1.20.6），每行带 URL、jar 名、下载后回填的 sha256。
- `tools/classgate/shims/forge/surface_matrix.py` → `surface-<line>.tsv` / `cross-version.tsv` / `summary.tsv`。
- `tools/classgate/shims/forge/forge-1.20.1/`：`make_shims.py` 对该线的产物（279 个 `net/minecraftforge/**` 文件 + `provenance.tsv` + `manual-worklist.tsv`）。**目前只是生成物，未进编译。**

## 需要的四条接线

### 1. 一个选线的属性

```
-Punimute.forgeShimLine=<line>      # 例：forge-1.20.1；缺省从 contracts/version-identity.json 的 minecraft 版本推出
```

- 缺省推导规则：`identities[id=minecraft].version` → 在该线的 `versions.tsv` 里按 `mc` 精确匹配 `line`。
- **匹配不到必须让构建失败**，不许回退到「随便挑一条」。理由：`版本区间是 Maven 语法` 与 `两个方向的错都要认` 两条规则——答错版本会把正常模组判成不兼容，或把不兼容的放进来。

### 2. 一条 source dir

```groovy
sourceSets.main.java.srcDir("tools/classgate/shims/forge/${forgeShimLine}")
```

只加这一条。`src/main/java` 仍是主源根（放与版本无关的核）。

### 3. 一个必须存在的校验任务（我建议命名 `verifyShimLineLayout`）

四条断言，任一不满足就让构建红。**这是这个落法唯一的防错闸**——没有它，「改一版打断另一版」会以
`duplicate class` 或「悄悄少编了几个类」的形式回来：

1. `tools/classgate/shims/forge/<line>/net/minecraftforge` 这个目录存在。
2. **类名不相交**：`src/main/java/net/minecraftforge/**/*.java` 与 `<line>/net/minecraftforge/**/*.java`
   的二进制类名集合交集为空。（交集非空 = 同一个 FQN 两份定义，运行期行为取决于加载顺序。）
3. **核集合完整**：`cross-version.tsv` 里 `names_verdict=ALL_LINES_SAME` 的**每一项**都必须在 `src/main/java` 里
   有对应 `.java`。（本机实测该集合 **158 条**。）
4. **核集合纯净**：`names_verdict` 不是 `ALL_LINES_SAME` 的项**不许**出现在 `src/main/java` 里
   （它们必须来自 `<line>/`）。当前实测 `src/main/java` 里 445 个文件**全部不满足这条**——因为那是照 1.20.1 手写的旧树。
   **所以第 4 条必须按「先迁移、后开启」两步走**，见下。

## 迁移步骤（第 4 条为什么不能一上来就开）

现有 `src/main/java/net/minecraftforge/**` 的 445 个文件是**照 1.20.1 手写**的，不是「与版本无关的核」。
直接开第 4 条会让构建立刻红，而且红得没有信息量。建议：

1. **第一步（B 泳道做）**：把 158 条 `ALL_LINES_SAME` 从现有树里识别出来，剩下的按线归位到
   `tools/classgate/shims/forge/forge-1.20.1/`。这一步只搬文件、不改语义。
2. **第二步（145 做）**：接线三条（属性 / srcDir / 断言 1–3），第 4 条留在 `off`。
3. **第三步**：第一、二步合入且绿之后，再开第 4 条。

## 需要 145 明确回来的两件事

1. 第 1 条里「按契约的 minecraft 版本选线」要不要也覆盖 NeoForge / Fabric 两条泳道（它们各自有自己的 `versions.tsv` 形状）。B 泳道只管 `net/minecraftforge`。
2. 构建产物是**一个 jar 装一条线**，还是**一个 jar 装全部线**。前者需要同一台机器按线各出一份产物（CI 成本 ×N），后者与「同一 FQN 两份定义」直接冲突。**我建议前者**，但这决定 CI 矩阵的形状，属于你要拍的。
