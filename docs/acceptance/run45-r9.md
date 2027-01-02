# 45 件真实制品重跑读数（run45-r9，2027-01-02 本机复跑，classpath 多版本库污染修复后）

- **基线**：`main` @ `0b7ac5a40`（r8 报告所在提交）。
- **语料**：45 件真实下载模组（`scripts/corpus-1201.tsv` 登记；目录 `C:/Users/Administrator/.capy/work/corpus1201`）。
- **发行件**：与 r8 **同一份 dist**（未重建）——
  `unimute-loader.jar` sha256 `5a3482aecde4817faf9f3213324cce210a3065ef79636518829105d98529e676`，
  `official-mojmap-intermediary-d725f882.tiny` sha256 `d725f882fa627d7353354fe208ba577b11edb6dd306a3f5c1f9c22b96f010176`。
- **本次改动**（只动 `docs/acceptance/**`，未碰 `contracts/**`、`schema/**`）：
  1. 新增 `docs/acceptance/version-libraries.py`：按 `--version-json` 的 `libraries` 清单解析 classpath，
     按官方启动器语义对 `rules` 做当前 OS/架构过滤，按 `group:artifact[:classifier]` 去重取**单一版本**
     （同键出现第二个不同版本时打 `DUPLICATE_LIB`），classifier 条目（natives-*）各自成键保留（与官方启动器一致）。
  2. `docs/acceptance/run-45.sh`：不再 `find "$LIBRARIES" -name '*.jar' | sort` 全目录 glob，改读上面的解析结果。
  3. 顺带修 `verdict_of()` 的读数 bug：它把 MSYS 形态（`/c/…`）的日志路径直接交给原生 python，
     `verdict-of.py` 抛 `FileNotFoundError` 被 `2>/dev/null` 吞掉 → r8 的 `runs.tsv` 有 20 件明明有判决行却记为
     `did_not_run`（r8 报告的 15/5/25 是对着日志另算的）。日志路径现在与脚本路径一样先 `cygpath -m`。
- **命令**：`bash docs/acceptance/run-45.sh --dist <M>/build/loader-dist --libraries D:/Minecraft/meta/libraries
  --host <M>/build/mojang-inputs/artifacts/1.20.1/client.jar --mappings <M>/build/loader-dist/official-mojmap-intermediary-d725f882.tiny
  --version-json <M>/build/mojang-inputs/artifacts/1.20.1/version.json --corpus C:/Users/Administrator/.capy/work/corpus1201
  --closure docs/acceptance/companions-45.tsv --out C:/Users/Administrator/.capy/work/run45-r9 --timeout 240`
- **实证口径**：逐件一个 JVM，串行；45 件用时合计约 3277 秒；跑完 `Get-Process java` 读数 = 0（本次未起 gradle）。
- **classpath 实证**：`run45-r9/logs/libraries.txt` = **64** 条（version.json 88 条经 OS rules 过滤 + 去重后），
  Guava 只有 `com/google/guava/guava/31.1-jre/guava-31.1-jre.jar` 一条（r8 为整目录 417 个 jar、四份 Guava）。
  运行日志里 `bootstrapRegistries` 的 `NoSuchMethodError: ImmutableMap$Builder.buildOrThrow` 已消失。

## 一、总览（真实下载模组，45 件）

| 判决 | 件数 | r8 | 说明 |
| --- | --- | --- | --- |
| `pass`（state=PASS） | **30** | 15 | 其中**真通过**（`check-true-pass.py` 逐件机检）= **2**：`embeddium-0.3.31+mc1.20.1`、`cloth-config-11.1.136-forge`；其余 28 件判决 PASS 但带 DEBT / 注入拒绝，机检不算真通过 |
| 有缺口（gaps，LOADED_WITH_GAPS） | **8** | 5 | 见第三节 |
| 被拒（refused） | **7** | 25 | 见第二节 |
| 崩溃（crashed） | **0** | 0 | 无 exit=3、无 `Exception in thread "main"` |

**真通过仍为 2 件**：判决面大幅变宽（pass 15 → 30），但机检下干净通过的仍是那 2 件——新增的 15 件 pass 都带着
注入拒绝或 DEBT，按「缺口不算通过」口径它们记 REFUSED（我方债），不进分子。

## 二、被拒件按首码聚类（7 件）

| 首码 | 归因 | 件数 | 制品 |
| --- | --- | --- | --- |
| `REGISTRY_NOT_BOOTSTRAPPED` | LOADER_DEFECT | 4 | create-fabric、createaddition-fabric、lithium-fabric、modernfix-forge |
| `MOD_CLASS_LINK_FAILED` | MOD_DEFECT | 2 | create-1.20.1-6.0.8、Steam_Rails-1.7.3 |
| `ENTRYPOINT_INVOCATION_FAILED` | MOD_DEFECT | 1 | supplementaries-fabric（伴随件 moonlight 也报同码） |

4 件 `REGISTRY_NOT_BOOTSTRAPPED` 现在**不再是 Guava 旧版**，detail 分别是原版引导类 `class_2966#method_12851()V`
处的 `VerifyError: Inconsistent stackmap frames`（create-fabric / createaddition-fabric）、
`ExceptionInInitializerError ← NullPointerException`（lithium）、`IllegalAccessError: Update to non-static final field`（modernfix）
——属我方宿主引导/类改写问题（L4/L5/L6），不是环境口径。
`MOD_CLASS_LINK_FAILED` 两件是 create 族的 `NoSuchMethodError: net.minecraft.class_1755.<init>(Supplier, class_1792$class_1793)`
（构造器签名缺口），`ENTRYPOINT_INVOCATION_FAILED` 一件是 supplementaries 的 `Duplicate registration for null`。

## 三、有缺口件（8 件，首组债务码）

| 制品 | 首组债务码 |
| --- | --- |
| oculus-mc1.20.1-1.8.0 | `MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN`（named 选择器无 refmap）、`MIXIN_TARGET_MEMBER_NOT_PROVEN` |
| architectury-9.2.14-fabric | `MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN`（45 条 DEBT）、`CLIENT_UNMAPPED` |
| c2me-fabric-mc1.20.1-0.2.0+alpha.11.18 | `MIXIN_CONFIG_PARENT_UNSUPPORTED`（24 条）、`MIXIN_TARGET_MEMBER_NOT_PROVEN` |
| continuity-3.0.0+1.20.1.forge | `MOD_METADATA_DESCRIPTOR_SUPERSEDED`、`CLIENT_UNMAPPED`（`END_WORLD_TICK` 无派发点） |
| journeymap-forge-1.20.1-6.0.8 | `MOD_METADATA_DESCRIPTOR_SUPERSEDED`、`EVENT_UNMAPPED`（Forge 事件类型不在规范事件表） |
| BadOptimizations-3.0.1-1.20.1 | `MOD_METADATA_DESCRIPTOR_SUPERSEDED` |
| fabric-language-kotlin-1.14.2+kotlin.2.4.21 | `LANGUAGE_ADAPTER_UNSUPPORTED` |
| krypton-0.2.3 | `MIXIN_INJECTOR_UNSUPPORTED`（`@Implements`） |

## 四、与 r8 逐件对比

45 件中：**变好 18、变差 0、同判决码变 3、不变 24**。
r8 的 25 件 `REGISTRY_NOT_BOOTSTRAPPED` 里 18 件转好（15 件转 pass + 3 件转 gaps：oculus、architectury-fabric、continuity），
3 件仍拒但首码换成上表那三条（create、Steam_Rails、supplementaries），
4 件仍是 `REGISTRY_NOT_BOOTSTRAPPED` 但 detail 已换成非 Guava 的引导异常（见第二节）。

| 件 | r8 | r9 | 判定 |
| --- | --- | --- | --- |
| iris-1.7.6+mc1.20.1 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| sodium-fabric-0.5.13+mc1.20.1 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| appleskin-fabric-mc1.20.1-2.5.2 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| balm-forge-1.20.1-7.3.44 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| Botania-1.20.1-456-FABRIC | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| fabric-api-0.92.12+1.20.1 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| geckolib-fabric-1.20.1-4.8.6 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| indium-1.0.36+mc1.20.1 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| jei-1.20.1-fabric-15.75.0.243 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| modmenu-7.2.2 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| Patchouli-1.20.1-85-FABRIC | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| sodium-extra-0.5.9+mc1.20.1 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| trinkets-3.7.2 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| waystones-forge-1.20.1-14.1.21 | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| yet_another_config_lib_v3-3.6.6+1.20.1-fabric | refused(REGISTRY_NOT_BOOTSTRAPPED) | pass(-) | 变好 |
| oculus-mc1.20.1-1.8.0 | refused(REGISTRY_NOT_BOOTSTRAPPED) | gaps(-) | 变好 |
| architectury-9.2.14-fabric | refused(REGISTRY_NOT_BOOTSTRAPPED) | gaps(-) | 变好 |
| continuity-3.0.0+1.20.1.forge | refused(REGISTRY_NOT_BOOTSTRAPPED) | gaps(-) | 变好 |
| create-1.20.1-6.0.8 | refused(REGISTRY_NOT_BOOTSTRAPPED) | refused(MOD_CLASS_LINK_FAILED) | 码变 |
| Steam_Rails-1.7.3+forge-mc1.20.1 | refused(REGISTRY_NOT_BOOTSTRAPPED) | refused(MOD_CLASS_LINK_FAILED) | 码变 |
| supplementaries-1.20-3.1.45-fabric | refused(REGISTRY_NOT_BOOTSTRAPPED) | refused(ENTRYPOINT_INVOCATION_FAILED) | 码变 |

其余 24 件判决与首码不变（含 `create-fabric`、`createaddition-fabric`、`lithium-fabric`、`modernfix-forge`
这 4 件仍报 `REGISTRY_NOT_BOOTSTRAPPED`，但 detail 已不是 Guava；以及 r8 的 5 件 gaps 与 15 件 pass 中未被上面列出的部分）。

## 五、结论

1. **环境口径已修**：classpath 只含 `version.json` 清单里、经 OS rules 过滤、单一版本的 64 条库，
   r8 的 25 件 `REGISTRY_NOT_BOOTSTRAPPED` 中 21 件消除（18 转好 + 3 码变），**0 件变差**。
2. **无崩溃**：45 件全部带判决结束，0 件 exit=3 / `Exception in thread "main"`。
3. **真通过 2 件**（embeddium、cloth-config-forge），与 r8 持平：判决面变宽只说明不再被环境误拒，
   新增的 pass 仍带注入拒绝/DEBT，按口径不算通过。
4. **剩余 7 件被拒**：4 件 LOADER_DEFECT（启动引导阶段的 `VerifyError`/`ExceptionInInitializerError`/
   `IllegalAccessError`，归 L4/L5/L6）+ 3 件 MOD_DEFECT（create 族构造器签名缺口、supplementaries 重复注册）。
   8 件 gaps 的债务码集中在 mixin 选择器/配置（`MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN`、
   `MIXIN_CONFIG_PARENT_UNSUPPORTED`、`MIXIN_INJECTOR_UNSUPPORTED`）、Forge 事件表与描述符归档（L2/L4/L5）。
5. **读数口径修复**：`verdict_of()` 的路径转换修完后，`runs.tsv` 的 `verdict` 列与日志判决首次一致
   （30 pass / 8 gaps / 7 refused，无 `did_not_run`）。
