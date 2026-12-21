# Unimute

[中文版 README](README.md)

> **This file is a historical edition; the Chinese [README.md](README.md) is authoritative.**
> 本文件为历史版本，以中文版为准。
>
> **This English edition is stale.** It has not been brought up to the 2026-12-21 readings; the numbers below (45-artifact corpus, CI run ids, shim surface counts) are those of an earlier tree. Read [README.md](README.md) for the current state and for the source of every number. The project has no playable build yet and does not claim stability.

Unimute is an independent Minecraft mod loader. It does not launch Fabric, Forge or NeoForge. It reads **mod files from those three ecosystems as input formats**, translates them into a single intermediate representation (UMIR), and executes the result with its own host class loader.

Three consequences follow. They are definitions, not implementation details:

- **The three upstream loaders are input formats only.** Unimute reads their descriptors (`fabric.mod.json`, `META-INF/mods.toml`, `META-INF/neoforge.mods.toml`); their jars are reference data only (descriptors, API signatures, mapping tables). **No upstream loader jar is on the runtime classpath**, and the launch entry point is not theirs either: selecting Forge's `BootstrapLauncher` or Fabric's `KnotClient` is refused with `BOOT_LOADER_PROFILE_REFUSED`.
- **The user-visible surface is Unimute's.** Splash screen, window title, mod list and log branding are all Unimute's. Forge's loading animation, Forge's mod screen or Fabric's knot launcher would be treated as defects.
- **Loader-identity queries are answered by Unimute.** Calls such as `Platform.isForge()`, `FabricLoader.getModContainer()` and `Loader.isModLoaded()` are answered according to the **source format of the mod file** (a Forge-format file gets a Forge answer, a Fabric-format file a Fabric answer), because mods branch on those answers. This is a compatibility shim Unimute provides; it does not hand the decision back to the upstream loader.

Types defined by the upstream loaders (`net.fabricmc.api.ModInitializer`, `net.minecraftforge.eventbus.api.Event`, `org.spongepowered.asm.mixin.injection.callback.CallbackInfo`, …) are implemented here, under `src/main/java/net/fabricmc/**`, `net/minecraftforge/**`, `org/spongepowered/**` and `org/apache/logging/**`, because mod bytecode carries them in descriptors. The shims follow upstream semantics, not "it loads, therefore it is fine".

This document describes **what exists today**. Where there is no evidence it says "unverified" instead of "should work". Every number's derivation is recorded in [`docs/current-state-sources.md`](docs/current-state-sources.md) (Chinese); a number without a command behind it does not belong here.

## Two readings, kept apart: plan face and load face

The same 45 real mod jars (the test corpus) are reported on two faces. **Quoting either one alone turns it into a "works rate"**, which is why neither appears alone.

| Face | Denominator | Criterion | Reading (date) | Source |
| --- | --- | --- | --- | --- |
| Plan face (conversion + preflight, **no assembly**; `gaps` include unfinished injection and patch work) | 45 | `gaps==0` counts as `PLAN_OK` | clean 4 / with gaps 25 / refused by us 1 / refused 15 (CI splits the latter into "dependency missing 8 + mod defect 7"; those 7 labels are **known to be wrong** — per-artifact decoding gives dependency-missing for all of them) (2026-12-20) | CI run `50597380559` / head `19c9b230`, classification line printed by the `batch acceptance (plan face)` job |
| Load face (real assembly, no game start) | 45 | fully effective with zero gaps / reached runtime but with non-effective details / refused at assembly | fully effective **0** / reached runtime with non-effective details **30** / refused at assembly **15** (2026-12-20) | same CI run `50597380559` / head `19c9b230`, printed by the `load-side acceptance` job (`loader-dist` sha256 `f965f885…`, corpus manifest `65a19912…`) |

Read them together:

1. **The two verdicts are never combined into one pass rate.** "Plan face clean 4/45" says the plan was computed cleanly; "load face fully effective 0/45" says the mod was assembled with zero gaps. Either one on its own is read by a human as "most of this batch works".
2. **Each face is paired with its own tree; never subtract across trees.** An earlier load-face reading (run `49551657526` / head `e4fe5c49`, 2026-12-15) was 1 / 28 / 16 — a different corpus manifest (`67d2c544…`) and a different `loader-dist` (`a8b091…`).
3. **Anything with gaps does not count as passing**, on either face. Unfinished work is our debt and never enters the numerator of any rate.

**A `mods=none` launch only proves the launch chain; no mod is installed.** The sandbox run (`49551685264` / head `e4fe5c49`, 2026-12-15) reported `artifacts:[]` and `clientDeclarations.mods:[]`. It proves that 1.20.1 boots in an isolated directory and reaches the main loop (`verdict=RAN_HANDOVER`, `main_exceptions=0`, `atlas=12`, `spawn=35`) from the entry jar that CI built (`UNIMUTE_BUILD … source=entry-jar`). It says nothing about mods running.

## The three supported input formats

Which format a mod file is loaded as is decided by the descriptor it carries; one jar can carry several (4 of the 45 test jars do), and after the primary descriptor is decided the others are read as corroboration only.

| Input format | Descriptor | Loader identity Unimute answers with |
| --- | --- | --- |
| Fabric | `fabric.mod.json` | `fabricloader` 0.15.11 (0.15.x line); Fabric API 0.92.2+1.20.1 (0.92.x line) |
| Forge | `META-INF/mods.toml` | `forge` 47.4.28 (47.x line) |
| NeoForge | `META-INF/neoforge.mods.toml` | `neoforge` 47.1.0 (47.1.x line) |

**These numbers have exactly one source: [`contracts/version-identity.json`](contracts/version-identity.json).** Version-range evaluation reads it, and so do the `Platform#getVersion()` / `Loader#getVersion()` shims — two copies of a version number eventually disagree.

Two honest caveats: `neoforge` 47.1.0 denotes the 1.20.1-generation NeoForge (published as `net.neoforged:forge` back then, still on Forge numbering), and it has **not** been verified against a real 1.20.1 NeoForge client jar. These are identity answers, not API promises — especially the `fabric` row: when a mod actually calls a Fabric API class, what is missing is the shim, not the version number.

## Version lines: one line is served, the rest are tables and numbers

**The product serves Minecraft 1.20.1 only.** This is not a judgement call — the index has one row: `src/main/resources/dev/unimute/version/profiles/index.json` registers only `1.20.1`, and `MappingProfile.forVersion` refuses with a code rather than falling back to 1.20.1.

| Version | Symbol table | Mapping tables | Host index | Real artifacts | Tier |
| --- | --- | --- | --- | --- | --- |
| 1.20.1 | yes (mojmap, 32979 classes / 96612 members) | five tables under `libs/maps/` | not shipped; built at assembly time from the real client jar | target version of the 45 test jars; the sandbox launch (`mods=none`) also checks only this version | **implemented** |
| 1.21.1 | yes (mojmap, 34633 / 111338) | three tables under `libs/version-tables/1.21.1/maps/` | two entries, `index.kind=SKELETON` (signatures and member tables only, no method bodies) | nothing has been run | **tables and numbers only** |
| 26.1, 26.4 | none | none | none | none | **planned** |
| 26.3-snapshot-2 | yes (the only one shipped, 41999 / 145697) | none | none | none | **table only** |

Cross-version support is designed as "the version is data, not a branch": a **version profile** describes one MC version with a fixed set of keys (mod-file namespace, runtime namespace, whether remapping is `required` or `identity`, whether client mappings exist, loader-number → MC-version mapping). `libs/version-tables/profiles/` already contains two profiles (`1.21.1.json`, `26.4.json`) that are written but **cannot serve**, are not on the classpath and have zero readers in the product.

Table bookkeeping: `libs/version-tables/manifest.json` lists 54 entries but only 3 tables exist on disk (`1.20.1`, `1.21.1`, `26.3-snapshot-2`, all mojmap); the other 51 carry an `absent` key stating they are not shipped. Seven early versions (1.13–1.14.3) have obfuscated names only and `member.judgeable=false` — Mojang's official mappings start at 1.14.4, so this is not missing work, that generation simply has no comparable names.

## Judgement by host shape and evidence, never by mod identity

This is a hard rule in this project, registered as contract clause `CLS-033` in `contracts/clauses.json` and enforced by build-time rule **SC011**:

- If product matching code contains a mod id or mod name from the test corpus and changes a decision based on it, **the build fails**. Matching positions include `==`/`!=`, the `equals`/`contains`/`get` family, `Set`/`Map` allow-lists and `switch` case labels. Naming a mod in a message, log line or javadoc is not a defect.
- The reason is written into the clause: once a criterion becomes "we recognise this name", it slides from "what the bytes show" to "which mods the author remembers", and there is no auditable boundary between the remembered and the unremembered.
- **The only legal form for an identity branch** is an entry in a provenance-stamped data table, `dev/unimute/plan/ModIdentityBranch`: each entry needs the `sha256` of the published mod file plus independently checkable byte evidence. There are 5 entries today (sodium, iris, embeddium, rubidium, oculus) — all "replaced the render pipeline" facts with no host shape to judge.
- **There is no second exemption channel**: `@ExplicitAbstain` does not work for SC011.

The cost, stated plainly: that table is `coverage=known-only`, and the summary always carries that line. Render-pipeline replacers outside the list are not recognised; their injections are resolved by ordinary host shape, and what cannot be resolved is recorded as a gap.

## Capability, in three tiers

- **Implemented** — the code exists and at least one test or reading points at real input;
- **Honestly degraded** — the part that cannot be done is not faked as passing; a summary or list states "not judged this time" without changing the verdict;
- **Unverified / planned** — no code, or code that has never seen real input.

### Implemented highlights

- **Event delivery.** `ForgeEventFactory` has 101 delivery methods (`public static`, and the body really calls `post`), 24 of which have callers in other files; 92 event types are delivered, 19 of which have at least one reachable delivery path. Two tables are kept in `host/PostedForgeEvents`: 15 rows "we do post this" (each with `file:line`) and 1 row "we deliberately do not", with the reason in the row.
- **Access-widening (AW) tier produces numbers.** `JarInjectionTargetRegistry#accessOf` decides "was this member widened by this mod file" via `AccessWidenerView.of`; `WIDENED` is no longer a computed-but-unread tier. At the sha recorded in `docs/known-gaps.md` G-19: lithium's 30 declarations yield 12 `WIDENED`, architectury's 366 yield 128, against a control that declares nothing and yields 0.
- **Resource-pack listeners (client half).** Listeners registered by mods are collected by `ReloadListeners` and `ReloadListenerFanout` (an implementation of vanilla `class_3302`) is **joined into vanilla's reload list**; the registration event is posted at the HEAD of the first reload, with a dispatch line `resource-reload kind=client …`. The server half is a different reload pipeline; `ForgeEventFactory#onResourceReload` has 0 callers in the repository, so **no server listener can be registered yet**.
- **Registration-duplicate verdict path**, load-order tier 1 facts, injection return-value conversion (`inject/injectAt/ReturnConversion`), shipped mapping tables with content-addressed verification, and Forge-line identity are implemented; the per-item codes and readings live in [`docs/known-gaps.md`](docs/known-gaps.md).

### Unverified

- **No end-to-end in-game verification exists.** [`KNOWN-ISSUES.md`](KNOWN-ISSUES.md), items 1 and 2: one end-to-end launch reached world generation, save loading and player join, then crashed in render init (`AbstractMethodError`, an interface name that did not propagate to the implementation class); that log was not recorded, and **who launched the game is unknown**, so it is not evidence that our host reached the world. There is also an older block-registration `NoSuchMethodError` on the integration branch. **This repository has no playable build and claims no stability.**
- **Mod entrypoint execution is unproven.** Release logs contain only `entrypoints deferred pending=1`, never `entrypoint reached`.
- **Injection effectiveness has no runtime evidence.** Parsing and target generation for the five vanilla annotation families (`@Inject`, `@Redirect`, `@ModifyArg`, `@ModifyVariable`, `@Overwrite`) exist in `inject/**`; "the bytecode was actually rewritten and took effect in game" has not been measured. `@ModifyArgs` and the MixinExtras injection family are still registered as unimplemented.
- **The render group (Sodium / Iris / Embeddium / Oculus), Create and the maid mod have never been run in game individually.** They only have plan-face and load-face verdicts — "computed" and "assembled" are both different from "does not crash when run".
- **Three known injection wiring gaps** (cross-mod targets; Mixin plugin negative decisions; the three priority forms). All three used to end in the same bad shape: **the ledger recorded "applied" while the bytes were not installed**. Until they are fixed, injection readings must not be cited as effectiveness evidence.
- **Shim coverage is far from complete.** Of 4615 upstream API classes, 1098 exist here (3517 missing); 1480 member-level gaps (930 pending), plus 246 public members upstream does not have (89 unhandled). The runtime summary can print `shim.face.classes=… state=present` and `shim.coverage covered=P/T`.

### Planned

- Select a profile from the runtime-detected client version (the product path has one profile today: 1.20.1); 1.21.1 first needs the Fabric intermediary tables and its own AT/patch stage.
- Obtain `uniqueness.facts=<n> state=collected` from a real launch with real mod files. The verdict path already exists; the reading is what is missing.

**No dates are promised.** Each item's resolution condition is written in its `docs/known-gaps.md` entry.

## Reading the 45-real-mod judgement (plan face in detail)

Criterion is a single number: **`artifact … gaps=0`** for that mod file. Unfinished conversion, injection and patch work is folded into that number per artifact.

Latest reading (run `50597380559` / head `19c9b230`, 2026-12-20), verbatim from the `batch acceptance (plan face)` job:

```
PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 DID_NOT_RUN=0 NOT_MEASURED=0 other=0
```

The same five numbers appeared on an earlier fully green `main` (commit `ecfa81fdf0`, run `50488326870`, 2026-12-19): `ACCEPTANCE_BATCH group=all total=45 PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 DID_NOT_RUN=0 NOT_MEASURED=0`.

| Verdict | Count | Meaning |
| --- | --- | --- |
| Clean (`PLAN_OK`) | 4 | `gaps=0`; enters the numerator. Nothing was assembled, so this is not "works" |
| With gaps (`PLAN_PARTIAL`) | 25 | The plan was computed but `gaps>0`. Counted as **REFUSED (our own unfinished work)**, never in the numerator |
| Refused (CI class: dependency missing) | 8 | Per-item code is `DEPENDENCY_MISSING`: a required dependency is not in the same load set |
| Refused (CI class: "mod defect") | 7 | **This label is wrong**: per-item decoding gives `DEPENDENCY_MISSING` for all seven. The judge script falls back to "mod defect" when there is no code. Until the script is fixed, those seven labels must not be cited |
| Refused (loader side) | 1 | oculus: an injection target member "cannot be resolved and we cannot prove it is absent" — our unfinished work |

**No ratio is given here.** The 15 refused artifacts are split into two CI classes and those classes are not the same property; on top of that, the seven labels are wrong. An honest numerator and denominator require re-classifying those seven first.

## Attribution: three buckets and the anti-flattery rules

Every batch artifact carries an attribution value; `LoaderMain` prints `attrib=` per artifact and a final `attrib-summary … our_debt_ratio=`. The folding is written in one place (`failure/DashboardBucket`):

| Bucket | Dashboard bucket |
| --- | --- |
| Unfinished feature / loader defect (got it wrong) / loader defect (invariant broken) / environment | **our own unfinished work** |
| Mod defect | mod defect |
| Mod conflict | conflict |

**The main gauge is "the refusal rate of our own unfinished work"; it is read as a trend against a harder corpus, not as "lower is better".** Three rules close the ways it could be gamed: evidence-free attributions default to us; a gap always counts as ours even if the artifact is also refused for a mod defect; disagreements between a code's producer and its table bucket count as ours and increment `disagreements`.

Counting is **per artifact** (not per refusal), the denominator is **all decided artifacts**, and artifacts without a verdict line are in no bucket — "did not run" is neither a pass nor a bucket. When the denominator is 0 the report says "not obtained", never 0.0.

```bash
python tools/batchload/buckets.py <artifact-file>          # human
python tools/batchload/buckets.py --json <artifact-file>   # machine
```

The script counts, it does not re-attribute: missing `attrib=` exits 3, a refused-or-gapped artifact claiming `attrib=none` exits 4, a self-description that disagrees with the recomputation exits 5. None of them guesses 0.

## Coverage: unconditional denominator, stated threshold

Every ratio here has the same shape: **numerator = hits, denominator = all references in this batch (unconditional)**, with the threshold written next to it. Failed resolutions count on the unresolved side — never as a hit, and never as "the target does not exist".

Mapping hits (member projection at the injection stage; no assembly, no launch), today's reading:

| Item | Value |
| --- | --- |
| Member references hit | 6696 |
| References with a comparable host mapping | 6842 (hit rate **97.87%**) |
| Artifacts with a full hit | 23 of the 42 artifacts that carry refmap references |
| Total refmap references | 7604 |
| Artifacts with no refmap | 4 (the rest are inside nested jars) |

The two "artifact counts" above use different denominators (artifacts with refmap references vs artifacts containing a refmap file), so they are not summed and do not validate each other. The denominator of the hit rate only takes references that have a comparable host mapping; references without a table are listed separately as unresolved. **The reading date for this row is not recorded**, and 97.87% describes injection-stage member projection only — not the load face, not usability.

On upper bounds this document says one thing: **no unresolvable reference was found in the current sample.** Not "everything is resolvable" — three forms are not covered by the detector yet: `invokedynamic` bootstrap arguments, `lambda`/anonymous-class synthetic methods, and generic bridge methods.

## Robustness: 45 player-accident scenarios

One criterion: **must not crash, must produce a verdict line, must be explainable.** Paths containing CJK characters and emoji, a download cut mid-way, a renamed jar, a 16 MB heap, a system clock stuck at 1970, a kill mid-run — all first-class scenarios (`docs/robustness-scenarios.md`, reproducible via `scripts/robustness/run-all.sh`).

Latest full reading (commit `da843491c`, 2026-12-19; reading file `~/.capy/artifacts/captain-p1knad/logs/robustness-final-merged/results.tsv`):

| Outcome | Count |
| --- | --- |
| Refused with a code | 18 |
| Pass (`PASS`; all 15 are "pass with gaps", none has `gaps=0`) | 15 |
| Argument error (exit code 2, one plain line) | 6 |
| Interrupted (`KILLED`, excluded from refusal/crash statistics) | 2 |
| Not constructible on this machine (recorded as "not obtained") | 3 |
| Did not run (jar deleted during load, exit 3, no verdict line — not counted as refusal) | 1 |
| **Crash** | **0** |

In one sentence: across 45 accident scenarios the loader never crashed on its own; every scenario that ran produced either a verdict line or a plain argument-error line, and the one that did not run is recorded as such.

## Build and verification

**CI is the only build.** [`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs on GitHub runners (`ubuntu-latest`, Temurin JDK 21). The developer machine does not build: with 16 GB of RAM and a ~4.3 GB page file, concurrent gradle runs end in `Native memory allocation (malloc) failed … Chunk::new`, `daemon disappeared unexpectedly` or `os::commit_memory … DOS error 1455` — commit charge and handle exhaustion, not a code failure. So **compilation, static checks, tests and judgement all come from CI**; a green claim needs a run id, a sha and a job conclusion.

CI is split by face: **pull requests run a light face only** (compile + staticCheck + the test packages touched by the diff, target ≤ 3 minutes, and it prints `PR_LIGHT scope=… full=NO` so a light green is never read as a full green); the **full face runs on `main`** (full test suite, 45-artifact judgement, load face, host index). Batch branches are validated by `workflow_dispatch`.

The full face runs exactly these two commands:

```bash
./gradlew --no-daemon --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx1500m -XX:MaxMetaspaceSize=512m" \
  compileJava compileTestJava staticCheck
```

```bash
./gradlew --no-daemon --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx1500m -XX:MaxMetaspaceSize=512m" \
  test --continue
```

The second carries `if: always()` so a failed static check still produces test results — otherwise the signal is "did not run" instead of "ran red". Judgement runs in separate jobs: `batch acceptance (plan face)` over all 45 at once, `judge-shards` in four shards, and `load-side acceptance` (slow, ~20 min, `main` and manual dispatch only).

**Contract freezing happens only in CI.** Recomputing `contracts/frozen-*.json` belongs to the `freeze` job (`workflow_dispatch` with a reason). There is no local path that produces a freeze manifest — editing it by hand is forging the very chain that exists to detect tampering.

**Current state: `main`'s `build` job is red, and it is red in `:test`, not in compilation or static checks.** In the latest completed `ci` run (`50597380559` / head `19c9b230`, 2026-12-20) `compileJava compileTestJava staticCheck` passed and `test` reported **3853 tests / 5 failed / 20 skipped**: three `ShimSurfaceCompletenessTest` cases and two `PatchProvenanceTest` cases. Those are shim-coverage ratchet and patch-provenance problems, not a broken compile. Per this repository's rules, `skipped` does not count as `passed`.

Packaging notes: `./gradlew jar` produces a thin jar that will not start on its own; the release entry jar is built by `bash scripts/entry-jar.sh` (`dist/unimute-boot-0.1.0.jar`), which first calls `scripts/build-gate.sh` and refuses with exit code 5 if the tree has no successful build. Three libraries ship inside: **jackson, asm, night-config** (night-config is bundled because the Forge config shim family references 13 night-config types and vanilla 1.20.1's library list contains no `*night*` entry).

## Architecture

One chain, split by stage:

| Stage | Path | What it does |
| --- | --- | --- |
| Intermediate representation | [`src/main/java/dev/unimute/ir/UmIr.java`](src/main/java/dev/unimute/ir/UmIr.java) | The single shape all three formats translate into: metadata, dependencies, entrypoints, injection declarations, unfinished items. |
| convert | [`src/main/java/dev/unimute/convert/**`](src/main/java/dev/unimute/convert) | Fabric / Forge / NeoForge mod files → UMIR. Member namespace and refmap resolution happen here. |
| depend / plan | [`src/main/java/dev/unimute/depend/**`](src/main/java/dev/unimute/depend), [`src/main/java/dev/unimute/plan/**`](src/main/java/dev/unimute/plan) | Dependency evaluation (Maven ranges, loader version lines), plan-time uniqueness and load order. |
| preflight | [`src/main/java/dev/unimute/preflight/**`](src/main/java/dev/unimute/preflight) | Host index and injection target resolution. |
| inject | [`src/main/java/dev/unimute/inject/**`](src/main/java/dev/unimute/inject) | Mixin-equivalent bytecode transformation: annotation parsing, injection-point location, rewrite and verification. |
| host | [`src/main/java/dev/unimute/host/**`](src/main/java/dev/unimute/host) | Class loading (`HostClassLoader`), registries, events, entrypoint execution, and `InjectionWiring`. |
| boot | [`src/main/java/dev/unimute/boot/**`](src/main/java/dev/unimute/boot) | Launch chain: `UnimuteEntry`, `LaunchPlan`, launcher, splash UI, watchdog. |

## Running it

```bash
java -Dunimute.mappings=<official→intermediary Tiny v2 mapping file> \
     -Dunimute.srgMapping=<TSRG2 table, or a mojmap→srg Tiny v2 table> \
     -jar dist/unimute-boot-0.1.0.jar [vanilla launch arguments]
```

- `-Dunimute.mappings` is required; without it the loader refuses with `MAPPINGS_ABSENT`.
- `-Dunimute.srgMapping` is the namespace projection table for mod bytes (Forge jars carry mojmap class names + SRG member names; the host understands intermediary). It takes two forms and falls back in a fixed order, ending with the shipped two-table composition under `libs/maps/`. A user-home gradle cache is deliberately not a candidate — that would make conclusions machine-dependent. When no table is found, artifacts referencing official names get per-item `MOD_MAPPINGS_ABSENT` gaps and loading continues by default (aborting under `--strict`); a table that exists but cannot be read is a `LOADER_DEFECT`, not "no table".
- The client jar and library list are provided by an **external launcher** as vanilla launch arguments (they are not inside the entry jar); mods go into the game directory's `mods/`. The game is always started by Unimute's own entry class, never by an upstream loader.
- Contract files (`contracts/clauses.json`, `contracts/version-identity.json`) ship inside the jar and are read classpath-first; the log line `loader-identity source=classpath:…` is the evidence that this is happening, while `source=repo:` means a developer checkout is still being used.

Exit codes: `0` plan produced, `1` refused, `2` argument error, `3` loader crash, `5` packaging gate refusal, `90` watchdog shutdown. Verdict lines go to **stdout** (`PASS` / `REFUSED` plus per-line `refusal` entries); **"no verdict line" means it did not run, not that it was refused**. `exit=1` is both "refused" and the JVM's default for an uncaught crash, so a verdict always needs three things together: exit code, verdict line, and whether `Exception in thread "main"` appears.

A watchdog (`src/main/java/dev/unimute/boot/watchdog/`) turns "it hung" into a readable scene: `<gameDir>/unimute-watchdog.log` records stage heartbeats, and on timeout or heap above 85% for 10 s it writes `unimute-watchdog-dump-<epoch>.txt` (thread dump + stage + log tail) and exits 90.

## Known boundaries

The threat model covers two things only: malicious/malformed mod input must be explicitly refused with a code and without crashing; normal mods must not be misjudged. Anything that requires modifying the loader's local jar or forging the build environment is out of scope and merely recorded as a boundary.

Reporting rules: a verdict always needs the three readings above; every refusal statistic must give both **count** and **nature** (unfinished feature / mod defect / loader defect / conflict / false refusal) — a count that drops while the nature worsens is a regression.

## Documentation

- [`KNOWN-ISSUES.md`](KNOWN-ISSUES.md) — the release artifacts' real boundaries, per item with impact and evidence.
- [`docs/current-state-sources.md`](docs/current-state-sources.md) — how each number in this document is derived.
- [`docs/known-gaps.md`](docs/known-gaps.md) — unfinished features by code, with resolution conditions.
- [`docs/ir-spec-v1.md`](docs/ir-spec-v1.md) — the shape of UMIR.
- [`docs/host-index.md`](docs/host-index.md), [`docs/preflight-resolution.md`](docs/preflight-resolution.md) — host index and injection target resolution criteria.
- [`docs/real-mod-corpus.md`](docs/real-mod-corpus.md), [`docs/robustness-scenarios.md`](docs/robustness-scenarios.md) — the 45 test artifacts and the 45 accident scenarios.
- [`docs/refusal-tally-rules.md`](docs/refusal-tally-rules.md) — refusal and tally rules.
- [`docs/static-check-rules.md`](docs/static-check-rules.md) — what each static-check rule prevents, including SC011.
- [`tools/batchload/README.md`](tools/batchload/README.md) — batch assembly without launching a game and the three-bucket artifact format.
- [`AGENTS.md`](AGENTS.md) — engineering discipline (write boundaries, criterion first, what counts as a regression). Chinese only.

## License

Apache-2.0, see [`LICENSE`](LICENSE).
