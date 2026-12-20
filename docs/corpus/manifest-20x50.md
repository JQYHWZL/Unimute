# 20×50 语料清单（依赖已闭、冲突已排）

判据见 [admission-criteria.md](admission-criteria.md)；机器可读清单 `corpus-20x50.json`；依赖层 `shared-deps.tsv`；剔除表 `excluded.tsv`。

## 结论先写

- **20 组**，共 **998 件**（每组 49–50 件；差 2 件是因为有 2 件的必需依赖在发布方已下架，按 C3 剔除，见 `excluded.tsv`）。
- **每组依赖都可解**：一件的每个必需依赖，要么在本组内，要么在共享依赖层（151 条，全部带 URL + 校验值）。`verify2.py` V2 逐件核过，**不可解 0 件**。
- **组内无同类冲突**：渲染器（Sodium / Embeddium / OptiFine / VulkanMod / Canvas / Nvidium）、光影加载器（Iris / Oculus）、光照引擎（Starlight / Phosphor）、API 实现（fabric-api 系）四类互斥，V3 核过 **0 违规**。
- **剔除 28 件**（C2 20 / C3 2 / C4 3 / C5 3），逐条带证据（含去重与补料重复的行）。
## 怎么分组的

1. 底表：仓里现成的 `scripts/corpus-1201-1000.tsv`（1000 行，含 URL / sha512 / 字节数），没有重新抓语料；
2. 逐行按 URL 里的 version id 取发布方元数据，拿**这个文件自己的** `loaders` 与 `game_versions`；
   **项目级 `loaders` 不可用**——956 个项目里 610 个同时标 fabric+forge+neoforge，那是「项目发过哪些版本」，不是「这个文件是什么格式」；
3. 过 C1/C2/C4/C5 → 去重（同 URL / 同名）→ 不足 1000 用 Modrinth 搜索补足（来源字段 `modrinth-search-topup`）；
4. 按装载格式分簇（forge > neoforge > fabric 的装载优先级），簇内按领域切组，**渲染类单独成组**（C6）；
5. 依赖闭包与冲突互斥最后收口：组内缺的依赖进「共享依赖层」，同类替换件调换到没有该类的组。

## 20 组

| 组 | 内容 | 件数 | 簇 | 领域 | 用到共享依赖 |
| --- | --- | --- | --- | --- | --- |
| `g01` | render-A（渲染/性能，单独成组） | 50 | F=39 G=11 | render=49 library=1 | 11 |
| `g02` | render-B（渲染/性能，单独成组） | 49 | F=1 G=48 | render=45 library=4 | 11 |
| `g03` | fabric（library） | 50 | F=50 | library=49 render=1 | 7 |
| `g04` | fabric（library/tech） | 50 | F=50 | tech=33 library=17 | 16 |
| `g05` | fabric（magic/tech/worldgen） | 50 | F=50 | worldgen=37 magic=9 tech=4 | 35 |
| `g06` | fabric（content/worldgen） | 50 | F=50 | content=29 worldgen=21 | 25 |
| `g07` | fabric（content/utility） | 50 | F=50 | utility=47 content=3 | 23 |
| `g08` | fabric（utility） | 50 | F=50 | utility=50 | 18 |
| `g09` | fabric（utility） | 50 | F=50 | utility=50 | 19 |
| `g10` | fabric（utility） | 50 | F=50 | utility=50 | 20 |
| `g11` | fabric（utility） | 50 | F=50 | utility=50 | 21 |
| `g12` | fabric（misc） | 49 | F=27 G=13 N=9 | misc=40 utility=5 library=2 worldgen=1 content=1 | 15 |
| `g13` | forge（library） | 50 | G=50 | library=50 | 4 |
| `g14` | forge（library/tech） | 50 | G=50 | tech=36 library=14 | 14 |
| `g15` | forge（magic/tech/worldgen） | 50 | G=50 | worldgen=32 magic=15 tech=3 | 31 |
| `g16` | forge（content/worldgen） | 50 | G=50 | worldgen=32 content=18 | 19 |
| `g17` | forge（content/utility） | 50 | G=50 | utility=30 content=20 | 20 |
| `g18` | forge（utility） | 50 | G=50 | utility=50 | 17 |
| `g19` | forge（utility） | 50 | G=50 | utility=50 | 21 |
| `g20` | forge（misc/utility） | 50 | G=50 | utility=30 misc=20 | 14 |

## 共享依赖层（151 条，随每组一起放进 mods/）

| 依赖 | 来源 | 装载 | 被几件需要 | 文件 |
| --- | --- | --- | --- | --- |
| `P7dR8mSH` fabric-api | 语料内 | fabric | 271 | fabric-api-0.92.13+1.20.1.jar |
| `9s6osm5g` cloth-config | 语料内 | forge | 63 | cloth-config-11.1.165-forge.jar |
| `ohNO6lps` forge-config-api-port | 语料内 | fabric | 43 | ForgeConfigAPIPort-v8.0.3-1.20.1-Fabric.jar |
| `lhGA9TYQ` architectury-api | Modrinth | forge | 36 | architectury-9.2.14-forge.jar |
| `QAGBst4M` puzzles-lib | 语料内 | fabric | 27 | PuzzlesLib-v8.1.36-1.20.1-Fabric.jar |
| `8BmcQJ2H` geckolib | Modrinth | forge | 18 | geckolib-forge-1.20.1-4.8.6.jar |
| `Ua7DFN59` yungs-api | 语料内 | fabric | 17 | YungsApi-1.20-Fabric-4.0.6.jar |
| `MdwFAVRL` cobblemon | 语料内 | fabric | 16 | Cobblemon-fabric-1.5.2+1.20.1.jar |
| `Ha28R6CL` fabric-language-kotlin | 语料内 | fabric | 14 | fabric-language-kotlin-1.14.4+kotlin.2.5.0.jar |
| `LNytGWDc` create | Modrinth | forge+neoforge | 12 | create-1.20.1-6.0.8.jar |
| `1eAoo2KR` yacl | 语料内 | forge | 11 | yet_another_config_lib_v3-3.6.6+1.20.1-forge.jar |
| `e0M1UDsY` collective | 语料内 | fabric+forge+neoforge | 10 | collective-1.20.1-9.3.jar |
| `Xbc0uyRg` create-fabric | Modrinth | fabric | 9 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar |
| `MBAkmtvl` balm | Modrinth | forge | 9 | balm-forge-1.20.1-7.3.44.jar |
| `vvuO3ImH` curios | Modrinth | forge+neoforge | 9 | curios-forge-5.14.1+1.20.1.jar |
| `R2OftAxM` farmers-delight | Modrinth | forge+neoforge | 9 | FarmersDelight-1.20.1-1.3.4.jar |
| `twkfQtEc` moonlight | 语料内 | forge+neoforge | 8 | moonlight-1.20-2.16.39-forge.jar |
| `5aaWibi9` trinkets | Modrinth | fabric | 8 | trinkets-3.7.2.jar |
| `ccKDOlHs` owo-lib | 语料内 | fabric | 8 | owo-lib-0.11.2+1.20.jar |
| `7vxePowz` farmers-delight-refabricated | 语料内 | fabric | 7 | FarmersDelight-1.20.1-2.5.8+refabricated.jar |
| `AANobbMI` sodium | Modrinth | fabric | 7 | sodium-fabric-0.5.13+mc1.20.1.jar |
| `vBbPDuOs` txnilib | 语料内 | forge | 7 | txnilib-2.1.0+1.20.1-forge.jar |
| `fRiHVvU7` emi | 语料内 | forge | 7 | emi-1.1.24+1.20.1+forge.jar |
| `G1hIVOrD` resourceful-lib | 语料内 | fabric | 7 | resourcefullib-fabric-1.20.1-2.1.29.jar |
| `ordsPcFz` kotlin-for-forge | 语料内 | forge+neoforge | 7 | kotlinforforge-4.13.0-all.jar |
| `sk9rgfiA` embeddium | Modrinth | forge+neoforge | 6 | embeddium-0.3.31+mc1.20.1.jar |
| `M1953qlQ` resourceful-config | 语料内 | forge | 6 | resourcefulconfig-forge-1.20.1-2.1.3.jar |
| `kkmrDlKT` terrablender | 语料内 | fabric | 6 | TerraBlender-fabric-1.20.1-3.0.1.11.jar |
| `codAaoxh` midnightlib | 语料内 | fabric | 5 | midnightlib-fabric-1.9.3+1.20.1.jar |
| `OsZiaDHq` creativecore | 语料内 | forge | 5 | CreativeCore_FORGE_v2.12.44_mc1.20.1.jar |
| `nU0bVIaL` patchouli | Modrinth | forge | 5 | Patchouli-1.20.1-85-FORGE.jar |
| `P1Kv5EAO` necronomicon | 语料内 | fabric | 5 | Necronomicon-Fabric-1.6.0+1.20.1.jar |
| `GcWjdA9I` malilib | 语料内 | fabric | 5 | malilib-fabric-1.20.1-0.16.3.jar |
| `hYykXjDp` fzzy-config | 语料内 | forge+neoforge | 4 | fzzy_config-0.7.7+1.20.1+forge.jar |
| `LrYZi08Q` structure-pool-api | 语料内 | forge+neoforge | 4 | structure_pool_api-forge-1.2.1+1.20.1.jar |
| `Y8uFrUil` ukulib | 语料内 | fabric | 4 | ukulib-0.7.0+1.20.jar |
| `5faXoLqX` iceberg | 语料内 | fabric | 4 | Iceberg-1.20.1-fabric-1.1.25.jar |
| `RH2KUdKJ` shatterbyte-lib | 语料内 | forge | 3 | OctoLib-FORGE-0.5.0.2+1.20.1.jar |
| `Aqlf1Shp` forgified-fabric-api | 语料内 | forge | 3 | fabric-api-0.92.6+1.11.15+1.20.1.jar |
| `u58R1TMW` connector | 语料内 | forge | 3 | Connector-1.0.0-beta.49+1.20.1.jar |
| `gedNE4y2` playeranimator | 语料内 | fabric | 3 | player-animation-lib-fabric-1.0.2-rc1+1.20.jar |
| `onz2NN2n` armor-model-api | Modrinth | fabric | 3 | armor_model_api-fabric-1.0.0+1.20.1.jar |
| `XvoWJaA2` spell-engine | 语料内 | fabric | 3 | spell_engine-fabric-1.10.10+1.20.1.jar |
| `LN9BxssP` supermartijn642s-config-lib | 语料内 | fabric | 3 | supermartijn642configlib-1.1.8a-fabric-mc1.20.ja |
| `HJetCzWo` lets-do-farm-charm | 语料内 | fabric | 3 | letsdo-farm_and_charm-fabric-1.0.14.jar |
| `SzzJttH8` timeless-and-classics-zero | 语料内 | forge | 3 | tacz-forge-1.20.1-1.2.0-hotfix2.jar |
| `jJfV67b1` citadel | 语料内 | forge+neoforge | 3 | citadel-2.6.3-1.20.1.jar |
| `J81TRJWm` konkrete | 语料内 | fabric | 3 | konkrete_fabric_1.8.1_MC_1.20.1.jar |
| `GchcoXML` oculus | Modrinth | forge+neoforge | 2 | oculus-mc1.20.1-1.8.0.jar |
| `7tEfOcA7` mezzconfig | 语料内 | forge | 2 | mezz_config-1.20.1-forge-0.7.5.jar |
| `8ooWzSQP` spell-power | 语料内 | forge+neoforge | 2 | spell_power-forge-1.6.1+1.20.1.jar |
| `IwCkru1D` cicada | 语料内 | fabric | 2 | cicada-lib-0.14.3+1.20.1.jar |
| `KJe6y9Eu` fabric-seasons | 语料内 | fabric | 2 | fabric-seasons-2.4.2-BETA+1.20.jar |
| `K01OU20C` cardinal-components-api | 语料内 | fabric | 2 | cardinal-components-api-5.2.3.jar |
| `uy4Cnpcm` bookshelf-lib | 语料内 | fabric | 2 | Bookshelf-Fabric-1.20.1-20.2.15.jar |
| `jtmvUHXj` accessories | 语料内 | fabric | 2 | accessories-fabric-1.0.0-beta.49+1.20.1.jar |
| `BgNRHReB` bclib | 语料内 | fabric | 2 | bclib-3.0.18.jar |
| `s3dmwKy5` glitchcore | 语料内 | fabric | 2 | GlitchCore-fabric-1.20.1-0.0.1.1.jar |
| `7zlUOZvb` azurelib | 语料内 | forge+neoforge | 2 | azurelib-neo-1.20.1-3.2.14.jar |
| `meZK2DCX` dawn | 语料内 | fabric | 2 | dawn-5.0.0.jar |
| `SNVQ2c0g` mru | 语料内 | forge | 2 | mru-1.0.41+1.20.1-forge.jar |
| `DhOXUfnP` villagerstradingplus | Modrinth | forge+neoforge | 2 | villagertradingplus-forge-mc1.20.1-1.1.1.jar |
| `i6fiqm5y` platform | 语料内 | fabric | 2 | Platform-fabric-1.20.1-1.4.2.jar |
| `rLLJ1OZM` coroutil | 语料内 | fabric | 2 | coroutil-fabric-1.20.1-1.3.7.jar |
| `AqaIIO6D` ranged-weapon-api | 语料内 | fabric | 2 | ranged_weapon_api-fabric-2.3.4+1.20.1.jar |
| `mOgUt4GM` modmenu | Modrinth | fabric | 2 | modmenu-7.2.2.jar |
| `p19vrgc2` fusion-connected-textures | 语料内 | fabric | 2 | fusion-1.3.18-fabric-mc1.20.1.jar |
| `rOUBggPv` supermartijn642s-core-lib | 语料内 | fabric | 2 | supermartijn642corelib-1.1.29-fabric-mc1.20.1.ja |
| `nvQzSEkH` jade | 语料内 | forge+neoforge | 2 | Jade-1.20.1-Forge-11.13.4.jar |
| `u6dRKJwZ` jei | 语料内 | fabric | 2 | jei-1.20.1-fabric-15.75.0.244.jar |
| `1OE8wbN0` prism-lib | 语料内 | forge | 2 | Prism-1.20.1-forge-1.0.5.jar |
| `1DWmBJVA` lets-do-vinery | 语料内 | forge | 2 | letsdo-vinery-forge-1.4.41.jar |
| `49C5QgTK` fragmentum | 语料内 | forge | 2 | fragmentum-5.6.0+1.20.1-forge.jar |
| `fgmhI8kH` ct-overhaul-village | 语料内 | fabric | 2 | [fabric]ctov-3.4.14.jar |
| `POQ2i9zu` friends-and-foes | 语料内 | fabric | 2 | friendsandfoes-fabric-5.0.8+mc1.20.1.jar |
| `VsM5EDoI` blueprint | 语料内 | forge+neoforge | 2 | blueprint-1.20.1-7.1.5.jar |
| `tPe4xnPd` formations | 语料内 | fabric | 2 | formations-1.0.4-fabric-mc1.20.2.jar |
| `GkIc6rRo` cerbons-api | 语料内 | forge+neoforge | 2 | CerbonsAPI-Forge-1.20.1-1.1.0.jar |
| `BVzZfTc1` entitytexturefeatures | 语料内 | forge | 2 | entity_texture_features-7.2.10-1.20.1-forge.jar |
| `CVT4pFB2` melody | 语料内 | fabric | 2 | melody_fabric_1.0.4_MC_1.20.1-1.20.4.jar |
| `ufdDoWPd` kiwi | 语料内 | forge+neoforge | 2 | Kiwi-1.20.1-Forge-11.10.3.jar |
| `R0bDWFAW` touhou-little-maid | Modrinth | forge | 2 | touhoulittlemaid-1.5.3-forge+mc1.20.1.jar |
| `Gi02250Z` almanac | 语料内 | fabric | 1 | almanac-fabric-1.20.1-1.26.11.1.jar |
| `CYQ7VYrM` toadlib | 语料内 | forge+neoforge | 1 | ToadLib-1.20.1-1.3.5S-3.jar |
| `dzb1a5WV` create-dragons-plus | 语料内 | fabric | 1 | create-dragons-plus-fabric-1.20.1-1.11.9.jar |
| `HIuqnQpi` common-network | 语料内 | forge | 1 | common-networking-forge-1.0.6-1.20.1.jar |
| `onSQdWhM` libipn | 语料内 | forge | 1 | libIPN-forge-1.20-4.0.2.jar |
| `9TbXlAut` thermoo | 语料内 | fabric | 1 | thermoo-2.3.3.jar |
| `y9clIFY4` shield-api | Modrinth | forge+neoforge | 1 | shield_api-forge-2.2.0+1.20.1.jar |
| `XaDC71GB` lithostitched | 语料内 | forge | 1 | lithostitched-forge-1.20.1-1.4.12.jar |
| `whpEuOPn` kyanite-portals | Modrinth | fabric | 1 | kyanite-portals-1.0.0+1.20.1.jar |
| `PuyPazRT` smartbrainlib | 语料内 | neoforge | 1 | SmartBrainLib-neoforge-1.20.1-1.15.jar |
| `ItmVb4zY` cobbreeding | 语料内 | forge | 1 | Cobbreeding-forge-1.7.4.jar |
| `yv9f5EAG` hybrid-api | Modrinth | forge | 1 | hapi-forge-1.20.1-1.2.1.jar |
| `LIqveQm1` perspective-api | Modrinth | forge | 1 | perspective_api-1.5.0-beta+forge-1.20.1.jar |
| `mEEGbEIu` pandalib | 语料内 | fabric | 1 | pandalib-fabric-1.20.1-0.6.2.jar |
| `1QV9wNCJ` cobblemontrainers | Modrinth | fabric | 1 | CobblemonTrainers-1.1.11+1.5.2-fabric.jar |
| `defK2XM3` adventurez | 语料内 | fabric | 1 | adventurez-1.4.20.jar |
| `BaR4ijFC` advanced-core-info | Modrinth | fabric | 1 | AdvancedCoreInfo-fabric-1.20.1-1.7.0.jar |
| `Eldc1g37` tcdcommons | 语料内 | fabric | 1 | tcdcommons-3.12.3.3+fabric-1.20.1.jar |
| `zfbCkvdZ` kambrik | 语料内 | forge | 1 | Kambrik-6.1.1+1.20.1-forge.jar |
| `b1ZV3DIJ` athena-ctm | 语料内 | fabric | 1 | athena-fabric-1.20.1-3.1.2.jar |
| `fuuu3xnx` searchables | 语料内 | fabric | 1 | Searchables-fabric-1.20.1-1.0.3.jar |
| `dQcfqGbl` cobweb | 语料内 | fabric | 1 | cobweb-fabric-1.20.1-1.0.1.jar |
| `I0UYcPa0` inmis | 语料内 | fabric | 1 | inmis-2.7.2-1.20.1.jar |
| `tr2Mv6ke` bento-box | Modrinth | fabric | 1 | sushi_bar-0.2.2+1.20.jar |
| `WKwQAwke` libjf | 语料内 | fabric | 1 | libjf-3.12.5.jar |
| `fFEIiSDQ` supplementaries | Modrinth | fabric | 1 | supplementaries-1.20-3.1.45-fabric.jar |
| `D5h9NKNI` lavender | Modrinth | fabric | 1 | lavender-0.1.9+1.20.jar |
| `Q8xUICr6` ash-api | 语料内 | fabric | 1 | ash_api-fabric-3.0.2+1.20.1.jar |
| `ZcR9weSm` dynamiccrosshair | 语料内 | forge | 1 | dynamiccrosshair-9.10+1.20.1-forge.jar |
| `REfW2AEX` invmove | 语料内 | fabric | 1 | InvMove-0.9.3+1.20.1-Fabric.jar |
| `nT86WUER` unilib | 语料内 | forge+neoforge | 1 | UniLib-1.2.1+1.20.1-forge.jar |
| `sk9knFPE` rhino | 语料内 | forge | 1 | rhino-forge-2001.2.3-build.10.jar |
| `Nn8Wasaq` craterlib | 语料内 | forge | 1 | CraterLib-Forge-1.20-3.1.3.jar |
| `Ck4E7v7R` guideme | 语料内 | forge | 1 | guideme-20.1.15.jar |
| `40FYwb4z` caelus | 语料内 | forge+neoforge | 1 | caelus-forge-3.2.0+1.20.1.jar |
| `rmDY6fYt` delight-lib | Modrinth | forge+neoforge | 1 | delightlib-26.05.18-1.20-forge.jar |
| `Cg6Uc79H` mantle | 语料内 | forge+neoforge | 1 | Mantle-1.20.1-1.11.128.jar |
| `1bokaNcj` xaeros-minimap | Modrinth | forge | 1 | xaerominimap-forge-1.20.1-26.6.0.jar |
| `6avVoBVB` simply-tooltips | Modrinth | neoforge | 1 | SimplyTooltips-neoforge-0.1.5-1.20.1.jar |
| `2u6LRnMa` botarium | 语料内 | fabric | 1 | botarium-fabric-1.20.1-2.3.4.jar |
| `DOB2l4oJ` library-ferret | 语料内 | forge | 1 | libraryferret-forge-1.20.1-4.0.0.jar |
| `DhSSvaxs` beautify-refabricated | 语料内 | fabric | 1 | beautify-3.7.5-fabric+1.20.1.jar |
| `YhmgMVyu` aether | 语料内 | fabric | 1 | aether-1.20.1-1.5.2-beta.9-fabric.jar |
| `HXF82T3G` biomes-o-plenty | 语料内 | fabric | 1 | BiomesOPlenty-fabric-1.20.1-19.0.0.96.jar |
| `qnQsVE2z` quark | 语料内 | forge | 1 | Quark-4.0-462.jar |
| `6YTvv3aI` elysium-api | Modrinth | forge | 1 | ElysiumAPI-1.20.1-1.1.3.jar |
| `ra7o6Sl7` lets-do-meadow | 语料内 | fabric | 1 | letsdo-meadow-fabric-1.3.25.jar |
| `g8NOG5OR` oh-the-trees-youll-grow | 语料内 | forge+neoforge | 1 | Oh-The-Trees-Youll-Grow-forge-1.20.1-1.7.4.jar |
| `ziOp6EO8` corgilib | 语料内 | forge+neoforge | 1 | Corgilib-Forge-1.20.1-4.0.3.6.jar |
| `cl223EMc` cristel-lib | 语料内 | forge | 1 | cristellib-1.1.6-forge.jar |
| `TKB6INcv` ars-nouveau | 语料内 | forge+neoforge | 1 | ars_nouveau-1.20.1-4.12.7-all.jar |
| `vu3NZ5Ma` epic-fight | 语料内 | forge | 1 | epic-fight-20.15.4-mc1.20.1-forge.jar |
| `cdaWrTra` epic-fight-invincible-lib | Modrinth | forge | 1 | epic-fight-invincible-lib-20.14.8.2-mc1.20.1-for |
| `4I1XuqiY` entity-model-features | 语料内 | forge | 1 | entity_model_features-3.3.16-1.20.1-forge.jar |
| `t4Ybtys2` mavapi | 语料内 | fabric+forge | 1 | mavapi-1.1.4-mc1.20.1.jar |
| `4KjqhPc9` surveyor | Modrinth | fabric+forge | 1 | surveyor-1.2.4+1.20.jar |
| `tNmWwdI2` mcqoy | Modrinth | forge+neoforge | 1 | mcqoy-0.4.1+forge-1.20.jar |
| `MPCX6s5C` not-enough-animations | 语料内 | forge | 1 | notenoughanimations-forge-1.12.8-mc1.20.1.jar |
| `ffLDUGbm` mossylib | 语料内 | forge | 1 | MossyLib-2.2.0+1.20.1+forge.jar |
| `r9RZvhiJ` kaleidoscopetavern | Modrinth | forge | 1 | kaleidoscopetavern-1.2.0-forge+mc1.20.1.jar |
| `4Vh3BQ3F` l2library | 语料内 | forge+neoforge | 1 | l2library-2.5.8.jar |
| `FoVacERa` lionfish-api | 语料内 | forge | 1 | lionfishapi-3.0.jar |
| `lOOpEntO` attributefix | 语料内 | fabric | 1 | AttributeFix-Fabric-1.20.1-21.0.5.jar |
| `zSoTsKbP` modder-name-lib | Modrinth | forge | 1 | modder_name_lib-1.20.1-forge-2026.08.31.jar |
| `IYY9Siz8` jamlib | 语料内 | forge | 1 | jamlib-forge-1.3.6+1.20.1-patch.1.jar |
| `DIIgdJzf` epherolib | 语料内 | neoforge | 1 | EpheroLib-1.21.1-NEO-FORGE-1.2.0.jar |
| `2zhQmVfn` mrqxs-slashblade-core | Modrinth | forge | 1 | mrqxs_Slashblade_Core-1.20.1-1.4.1-hotfix1.jar |
| `8T53F0sy` slashblade-resharped | Modrinth | forge+neoforge | 1 | SlashBladeResharped-1.20.1-1.9.68.jar |
| `E6t8m3zu` true-power | Modrinth | forge | 1 | True_POWER-1.20.1-1.2.1-hotfix1.jar |

每条的完整 URL 与 sha512/sha256 在 `shared-deps.tsv`。**这层少一条，对应那件就会缺依赖**——这也是我们不让「缺依赖」记成模组缺陷的原因。

## 逐组复核（`verify2.py` 原样读数）

```
V1 groups=20 sizes=[50, 49, 50, 50, 50, 50, 50, 50, 50, 50, 50, 49, 50, 50, 50, 50, 50, 50, 50, 50] total=998
V2 依赖不可解的件: 0
V3 同类冲突组: 0
V4 共享依赖缺 url/校验值: 0
RESULT OK
```

## 字段（`corpus-20x50.json`）

`name` `version` `loader` `cluster` `domain` `group` `sha256` `sha256_status` `url` `size` `requires` `source`

`requires` 是发布方声明的必需依赖 project id；`sha256_status` 为 `pending-download` 表示该件尚未下载，下载时回填并由 `sha512` 交叉核对（发布方 API 只给 sha1/sha512，不给 sha256）。
