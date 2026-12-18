# 版本档案（profile）：先进数据，后进索引

`src/main/resources/dev/unimute/version/profiles/` 里的是**产品真能服务**的版本档案，`index.json` 只列它们
（`ProfileSpecs.supportedVersions()` 会拿来答「我们不支持这一版」）。这个目录里放的是**还没能服务**的档案：
数据照真实值写好、形状按同一套键，但**不进 classpath、不进索引**，因为把还不能服务的版本列进索引等于对玩家撒谎。

加一版的顺序固定：**写这里 → 补齐下面的缺口 → 把文件挪进 `resources/.../profiles/` 并在 `index.json` 加一行**。
第三步是唯一会改变「我们支持哪些版本」的动作。

## 现有

| 档案 | 状态 | 进索引还缺什么 |
| --- | --- | --- |
| `1.21.1.json` | 数据完整、形状可加载（`MappingProfile.load` 的全部不变量通过） | 见下 |
| `26.4.json` | 占位（去混淆版本，无客户端映射） | 该版本还没有符号表；`sources`/`formats` 为空是如实的，不是没填 |

### `1.21.1.json` 的缺口（照实写，不许含糊）

1. **Fabric 那一路缺 intermediary 表**：档案现在只声明 `forge` / `neoforge` 两种制品格式（都是 `mojmap`）。
   Fabric 制品的类名是 intermediary（`class_xxxx`），没有 `official->intermediary` 这张表，任何 Fabric 模组
   到 1.21.1 都会投影到空。缺的是：1.21.1 的 intermediary tiny 表，以及把它接进 `sources`。
2. **宿主索引面**：1.20.1 的宿主索引 jar 是按 1.20.1 客户端 jar 建的，1.21.1 还没有对应的一份
   （`preflight/host` 的产出按内容寻址，需要按 1.21.1 客户端 jar 重跑一遍）。
3. **补丁面**：AT / 内联补丁目前是按 1.20.1 的类名写的，1.21.1 需要自己的一份。
4. **语料**：还没有一件 1.21.1 的真实制品跑通过，`xver` 的覆盖行在 1.21.1 上全是未验。

## 数据依据（写档案时用的原文）

- Forge 编号线：`libs/version-tables/loader-versions.json`（Forge 官方 Maven `maven-metadata.xml` 派生，
  每行带 `range` 与 `observed.min/max`）。例：`1.21.1` 的 `range=[52.0.0,53.0.0)`、`observed.min=52.0.0`。
- 1.21.1 的符号表与来源指纹：`libs/version-tables/1.21.1-mojmap-058c9c6a.properties`
  （`source.client.jar.url`、`source.mappings.url`、两者的 sha1/sha256、26364 个库 jar 的旁表）。
- NeoForge 编号线：同一份谱系里 `21.1 → 1.21.1`（`47.1` 是 1.20.1 那条 Forge 分叉线）。
