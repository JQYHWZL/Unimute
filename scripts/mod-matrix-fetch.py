#!/usr/bin/env python3
"""随机模组矩阵：按 (seed, group) 确定性抽样并取件。

抽样是**纯函数**：清单内容 + seed + group 决定取哪 20 件，没有 RNG、没有时钟、没有 pick 序。
排序键是 `sha256(f"{seed}\\t{group}\\t{filename}")`，所以同一份清单在任何机器、任何次运行都得同一组。

取件口径（与 scripts/fetch-mc-corpus.sh 同源）：
  * URL 只用清单里 pin 的 Modrinth 不可变版本地址；
  * 落盘后核 sha256 与字节数，**两条都核**；
  * 任何一件取不到就记 `failed`，**不顶替、不换件**——换一件会让「这 20 件」变成另一组 20 件，
    组号与结论就对不上了。

输出两样东西：
  * 模组目录里放成功的 jar（调用方决定目录，通常是 <sandbox>/run/mods）；
  * --report 的 JSON：抽样结果、逐件状态、每件的 mod id 与包前缀（供崩溃归因用）。

末行机器可读：`MATRIX_FETCH ok=1 count=20 failed=0 report=…`（有失败则 ok=0，退 4）。
"""
import argparse
import hashlib
import json
import os
import shutil
import sys
import urllib.error
import urllib.request
import time
import zipfile

UA = "unimute-mod-matrix/1 (github actions; corpus pin)"

# 上游包前缀：这些包里的类不是模组的（宿主索引、垫片、JDK 与常见第三方），崩溃归因时不算在模组头上。
NOT_MOD_PREFIXES = (
    "java/", "javax/", "jdk/", "sun/", "com/sun/",
    "net/minecraft/", "com/mojang/",
    "net/fabricmc/", "net/minecraftforge/", "cpw/mods/", "org/spongepowered/",
    "dev/unimute/", "org/apache/", "org/slf4j/", "com/google/", "org/objectweb/",
    "com/electronwill/", "it/unimi/", "io/netty/",
)


def deterministic_sample(rows, seed, group, count):
    keyed = []
    for row in rows:
        key = hashlib.sha256(f"{seed}\t{group}\t{row['filename']}".encode("utf-8")).hexdigest()
        keyed.append((key, row))
    keyed.sort(key=lambda pair: pair[0])
    return [row for _, row in keyed[:count]]


def read_manifest(path):
    rows = []
    with open(path, "r", encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        for line_no, line in enumerate(handle, start=2):
            line = line.rstrip("\n")
            if not line.strip():
                continue
            cells = line.split("\t")
            if len(cells) != len(header):
                raise SystemExit(f"MANIFEST_MALFORMED line={line_no} cells={len(cells)} want={len(header)}")
            record = dict(zip(header, cells))
            for required in ("filename", "url"):
                if not record.get(required):
                    raise SystemExit(f"MANIFEST_MISSING_FIELD line={line_no} field={required}")
            if not (record.get("sha256") or record.get("sha512")):
                raise SystemExit(f"MANIFEST_MISSING_CHECKSUM line={line_no}（sha256 与 sha512 至少要有一样）")
            rows.append(record)
    if not rows:
        raise SystemExit("MANIFEST_EMPTY")
    return rows


def discard(path, quarantine_dir, why):
    """把一个不该留在 mods 目录里的文件挪走；挪不动就带话失败，绝不留着让它被装进去。

    Windows 上刚读完/正在写的 jar 仍被句柄占着（实测 `WinError 32`），所以先 `os.replace` 到隔离目录，
    再退到 `os.remove`；两条都失败就明确失败——「跳过的件还躺在 mods 里」是最坏的形态：
    它会让这一组的实际装载集合与报表上的 20 件对不上。
    """
    os.makedirs(quarantine_dir, exist_ok=True)
    try:
        os.replace(path, os.path.join(quarantine_dir, os.path.basename(path)))
        return
    except OSError:
        pass
    try:
        os.remove(path)
        return
    except OSError as error:
        raise SystemExit(f"FILE_UNDISCARDABLE path={path} why={why} error={type(error).__name__}")


def expected_digest(row):
    """清单里登记的那一栏就是判据：有 sha256 核 sha256，没有就核 sha512。

    为什么允许只有 sha512：Modrinth 的版本接口只登记 sha1/sha512，千件级清单若都要 sha256 就得
    逐件下载一遍（小时级）。而校验和的作用是「同一 URL 的字节变了要被抓到」——sha512 同样做得到。
    """
    if row.get("sha256"):
        return "sha256", row["sha256"].lower()
    return "sha512", row["sha512"].lower()


def file_digest(path, algorithm):
    digest = hashlib.new(algorithm)
    with open(path, "rb") as handle:
        while True:
            chunk = handle.read(1 << 20)
            if not chunk:
                break
            digest.update(chunk)
    return digest.hexdigest()


def mod_identity(jar_path):
    """从制品自己的描述符里读 mod id；读不到就是空，不猜。"""
    ids = []
    try:
        with zipfile.ZipFile(jar_path) as jar:
            names = jar.namelist()
            for descriptor in ("fabric.mod.json", "META-INF/mods.toml", "META-INF/neoforge.mods.toml"):
                if descriptor not in names:
                    continue
                raw = jar.read(descriptor).decode("utf-8", "replace")
                if descriptor.endswith(".json"):
                    try:
                        parsed = json.loads(raw)
                        if isinstance(parsed, dict) and parsed.get("id"):
                            ids.append(str(parsed["id"]))
                    except json.JSONDecodeError:
                        pass
                else:
                    for line in raw.splitlines():
                        stripped = line.strip()
                        if stripped.startswith("modId"):
                            _, _, value = stripped.partition("=")
                            value = value.strip().strip('"').strip("'")
                            if value:
                                ids.append(value)
    except (zipfile.BadZipFile, OSError):
        return [], []
    packages = []
    try:
        with zipfile.ZipFile(jar_path) as jar:
            seen = set()
            for name in jar.namelist():
                if not name.endswith(".class") or name.startswith("META-INF/"):
                    continue
                if any(name.startswith(prefix) for prefix in NOT_MOD_PREFIXES):
                    continue
                parts = name.split("/")
                if len(parts) < 2:
                    continue
                prefix = "/".join(parts[:2])
                if prefix not in seen:
                    seen.add(prefix)
                    packages.append(prefix)
                if len(packages) >= 400:
                    break
    except (zipfile.BadZipFile, OSError):
        return ids, []
    return ids, packages


def download(row, target):
    # 每个文件一条总时限：urllib 的 timeout 只管单次 socket 操作，遇到「服务器一点点吐字节」
    # 它会一直活着——实测卡在最后两件上十分钟不动。总时限到就断，记 failed，不拖住整组。
    url = row["url"]
    size = row.get("size_bytes")
    deadline_seconds = 300
    for attempt in range(1, 4):
        started = time.monotonic()
        try:
            request = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(request, timeout=30) as response, open(target, "wb") as handle:
                while True:
                    if time.monotonic() - started > deadline_seconds:
                        raise TimeoutError(f"deadline {deadline_seconds}s")
                    chunk = response.read(1 << 20)
                    if not chunk:
                        break
                    handle.write(chunk)
            algorithm, wanted = expected_digest(row)
            digest = file_digest(target, algorithm)
            actual_size = os.path.getsize(target)
            if digest != wanted:
                return f"{algorithm}-mismatch:{digest[:12]}"
            if size and actual_size != int(size):
                return f"size-mismatch:{actual_size}!={size}"
            return None
        except urllib.error.HTTPError as error:
            if error.code in (404, 410):
                return f"http-{error.code}"
        except (urllib.error.URLError, OSError, TimeoutError) as error:
            if os.path.exists(target):
                os.remove(target)
            if attempt == 3:
                return f"transport:{type(error).__name__}"
            time.sleep(2 * attempt)
        except Exception as error:  # noqa: BLE001 - 任何别的形态都记下来，不吞成「成功」
            if os.path.exists(target):
                os.remove(target)
            return f"error:{type(error).__name__}"
    return "transport:retries-exhausted"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", required=True)
    parser.add_argument("--group", type=int, required=True)
    parser.add_argument("--seed", required=True)
    parser.add_argument("--count", type=int, default=20)
    parser.add_argument("--out", required=True, help="模组落盘目录（通常是 <sandbox>/run/mods）")
    parser.add_argument("--report", required=True)
    parser.add_argument("--cache", default=None, help="跨组共用的取件缓存目录（按 sha256 核对后才复用）")
    parser.add_argument("--mc-version", default="1.20.1",
                        help="本组样本所属的 MC 版本。**只记录、不过滤**：过滤发生在生成清单的那一步"
                             "（scripts/mod-matrix-manifest.py），这样同一组两次跑不会因为上游排序变了而换制品。")
    parser.add_argument("--distinct-mods", action="store_true",
                        help="同一个 mod id 只收一件：按排序键依次取件，已出现过的 id 跳过，直到取满 --count 件。"
                             "清单里有同一模组的多加载器版本（geckolib/architectury/Patchouli/create 各有 fabric+forge 两件），"
                             "不设这一条时一组里抽到两件就必然撞 MOD_ID_DUPLICATE——而那不是模组的问题，"
                             "是这一组的取样把同一个模组装了两次。")
    args = parser.parse_args()

    rows = read_manifest(args.manifest)
    if args.count > len(rows):
        raise SystemExit(f"COUNT_EXCEEDS_MANIFEST count={args.count} rows={len(rows)}")
    ordered = deterministic_sample(rows, args.seed, args.group, len(rows))
    picked = ordered[:args.count]

    os.makedirs(args.out, exist_ok=True)
    manifest_sha = hashlib.sha256(open(args.manifest, "rb").read()).hexdigest()

    mods = []
    skipped = []
    cache_dir = args.cache
    if cache_dir:
        os.makedirs(cache_dir, exist_ok=True)
    seen_ids = {}
    position = 0
    for row in (ordered if args.distinct_mods else picked):
        if len(mods) >= args.count:
            break
        target = os.path.join(args.out, row["filename"])
        cached = os.path.join(cache_dir, row["filename"]) if cache_dir else None
        state = "ok"
        detail = None
        algorithm, wanted = expected_digest(row)
        if cached and os.path.isfile(cached):
            digest = file_digest(cached, algorithm)
            if digest == wanted:
                shutil.copyfile(cached, target)
                detail = "cache"
            else:
                discard(cached, os.path.join(os.path.dirname(os.path.abspath(args.report)), "skipped"),
                        "cache-entry-checksum-mismatch")
        if os.path.isfile(target):
            digest = file_digest(target, algorithm)
            if digest != wanted:
                state, detail = "failed", f"cached-{algorithm}-mismatch:{digest[:12]}"
                discard(target, os.path.join(os.path.dirname(os.path.abspath(args.report)), "skipped"),
                        "leftover-checksum-mismatch")
        if state == "ok" and not os.path.isfile(target):
            detail = download(row, target)
            state = "ok" if detail is None else "failed"
        if state == "ok" and cached and detail != "cache":
            shutil.copyfile(target, cached)
        ids, packages = ([], [])
        if state == "ok":
            ids, packages = mod_identity(target)
        primary = ids[0] if ids else None
        if args.distinct_mods and primary and primary in seen_ids:
            skipped.append({"filename": row["filename"], "mod_id": primary,
                            "duplicate_of": seen_ids[primary],
                            "detail": "same-mod-id(both loader builds sampled; 只收一件，避免自己造出 MOD_ID_DUPLICATE)"})
            # 不让「跳过的那一件」留在 mods 目录里（那等于照旧装进去），也不能假定能删掉：
            # Windows 上刚读完的 jar 仍被句柄占着（实测 WinError 32），所以先挪到 report 同级的 skipped/。
            discard(target, os.path.join(os.path.dirname(os.path.abspath(args.report)), "skipped"),
                    "same-mod-id-skip")
            print(f"MATRIX_SKIP reason=same-mod-id id={primary} filename={row['filename']} kept={seen_ids[primary]}")
            continue
        position += 1
        if primary:
            seen_ids.setdefault(primary, row["filename"])
        print(f"MATRIX_SAMPLE i={position} group={args.group} filename={row['filename']} {algorithm}={wanted}")
        mods.append({
            "filename": row["filename"],
            "group": row.get("group", ""),
            "url": row["url"],
            "sha256": row.get("sha256") or "",
            "sha512": row.get("sha512") or "",
            "verified_with": algorithm,
            "size_bytes": int(row["size_bytes"]) if row.get("size_bytes") else None,
            "state": state,
            "detail": detail,
            "path": target if state == "ok" else None,
            "mod_ids": ids,
            "packages": packages,
        })
        print(f"MATRIX_ARTIFACT i={position} filename={row['filename']} state={state}"
              + (f" detail={detail}" if detail else "")
              + f" mod_id={(ids[0] if ids else 'none')}")

    report = {
        "group": args.group,
        "seed": args.seed,
        "count": args.count,
        "distinct_mods": bool(args.distinct_mods),
        "mc_version": args.mc_version,
        "manifest": os.path.abspath(args.manifest),
        "manifest_sha256": manifest_sha,
        "mods": mods,
        "skipped_same_mod_id": skipped,
        "failed": [mod["filename"] for mod in mods if mod["state"] != "ok"],
    }
    with open(args.report, "w", encoding="utf-8") as handle:
        json.dump(report, handle, ensure_ascii=False, indent=2)

    failed = len(report["failed"])
    print(f"MATRIX_FETCH ok={1 if failed == 0 else 0} count={len(mods)} failed={failed} report={args.report}")
    return 0 if failed == 0 else 4


if __name__ == "__main__":
    sys.exit(main())
