"""上游索引缓存：**扫一次，之后查表**。

为什么要它：每族调用都重新解一遍 317 份 jar，单族 `plan` 在负载下要几百秒；而这件事的内容
（每份 jar 的每个类、每个成员的签名/标志/常量/码体特征）对所有调用是同一份数据。

设计要点：
* **按文件并行**（`ProcessPoolExecutor`，不用线程：GIL 会让解析白搭），每个 worker 只解自己拿到的几份 jar；
* 归并后按 `(owner, kind, name, descriptor)` **固定排序**，同一输入两次产出逐字节相同；
* 以「jar 集内容指纹」（每份 jar 的 sha256 排序后取 hash）为键复用；变了自动重建并打印 `INDEX rebuilt reason=…`；
* 缺索引时**报错**，不静默退回慢路径。
"""

from __future__ import annotations

import hashlib
import io
import json
import os
import zipfile

import classfile

HERE = os.path.dirname(os.path.abspath(__file__))
CACHE_DIR = os.path.join(os.path.dirname(HERE), "..", "shim-cache")
INDEX_FILE = "upstream-index.tsv"
CLASSES_FILE = "upstream-classes.tsv"
PROVENANCE = "provenance.json"
FORMAT = "shim-cache-v1"


def cache_dir() -> str:
    return os.path.abspath(CACHE_DIR)


def fingerprint(sources) -> str:
    digest = hashlib.sha256(FORMAT.encode())
    for item in sorted(sources, key=lambda entry: entry.coordinate):
        digest.update(item.coordinate.encode())
        digest.update(item.sha256.encode())
    return digest.hexdigest()


def _parse_jar(job) -> list[str]:
    """一个 worker：解一份 jar（含嵌套模块），返回可直接写盘的行。"""
    coordinate, path, sha256 = job
    rows: list[str] = []
    jar_label = os.path.basename(path)
    try:
        with zipfile.ZipFile(path) as outer:
            modules = [(outer, jar_label)]
            for info in outer.infolist():
                if info.filename.startswith("META-INF/jars/") and info.filename.endswith(".jar"):
                    try:
                        modules.append((zipfile.ZipFile(io.BytesIO(outer.read(info))),
                                        jar_label + "!/" + os.path.basename(info.filename)))
                    except zipfile.BadZipFile:
                        continue
            for jar, label in modules:
                for info in jar.infolist():
                    if not info.filename.endswith(".class") or info.filename.startswith("META-INF/"):
                        continue
                    try:
                        model = classfile.parse(jar.read(info))
                    except Exception:
                        continue
                    rows.append("\t".join([
                        "C", model.name, model.super_name or "-", ",".join(model.interfaces) or "-",
                        str(model.access), model.signature or "-", str(len(model.fields)),
                        str(len(model.methods)), str(len(model.inner_classes)), model.enclosing_method or "-",
                        coordinate, sha256, label]))
                    for kind, items in (("F", model.fields), ("M", model.methods)):
                        for item in items:
                            census = classfile.census(item.code) if item.code is not None else None
                            rows.append("\t".join([
                                kind, model.name, item.name, item.descriptor, str(item.access),
                                item.signature or "-", ",".join(item.exceptions) or "-",
                                "1" if item.code is not None else "0",
                                ("%d,%d,%d,%d,%d,%d,%d" % (census.instructions, census.invokes,
                                                           census.field_accesses, census.branches,
                                                           census.allocations,
                                                           1 if census.throws_explicitly else 0,
                                                           1 if census.malformed else 0)) if census else "-",
                                serialize_value(item.constant) if item.has_constant else "-",
                                serialize_value(item.annotation_default), coordinate, sha256, label]))
    except (zipfile.BadZipFile, OSError):
        return ["X\t%s\tbad-jar" % coordinate]
    return rows


def serialize_value(value) -> str:
    """常量/注解默认值 → 可逆的字符串（`None` 用 `-`，别和字符串 `null` 混）。"""
    if value is None:
        return "-"
    if isinstance(value, tuple):
        return json.dumps(["#tuple"] + list(value), ensure_ascii=False)
    if isinstance(value, (str, int, float, bool)):
        return json.dumps(value, ensure_ascii=False)
    return "-"


def deserialize_value(text: str):
    if text == "-":
        return None
    value = json.loads(text)
    if isinstance(value, list) and value and value[0] == "#tuple":
        return tuple(value[1:])
    return value


def build(sources, workers: int, out_dir: str | None = None) -> dict:
    root = out_dir or cache_dir()
    os.makedirs(root, exist_ok=True)
    jobs = [(item.coordinate, item.file, item.sha256) for item in sources]
    results: list[list[str]] = []
    if workers > 1 and len(jobs) > 1:
        from concurrent.futures import ProcessPoolExecutor
        with ProcessPoolExecutor(max_workers=workers) as pool:
            results = list(pool.map(_parse_jar, jobs))
    else:
        results = [_parse_jar(job) for job in jobs]
    class_rows: list[str] = []
    member_rows: list[str] = []
    broken: list[str] = []
    for chunk in results:
        for line in chunk:
            if line.startswith("X\t"):
                broken.append(line)
            elif line.startswith("C\t"):
                class_rows.append(line)
            else:
                member_rows.append(line)
    class_rows.sort(key=lambda line: line.split("\t")[1])
    member_rows.sort(key=lambda line: (line.split("\t")[1], line.split("\t")[0],
                                       line.split("\t")[2], line.split("\t")[3]))
    with open(os.path.join(root, CLASSES_FILE), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("kind\towner\tsuper\tinterfaces\taccess\tsignature\tfields\tmethods\tinner\t"
                     "enclosing\tcoordinate\tsha256\tjar\n")
        for line in class_rows:
            handle.write(line + "\n")
    with open(os.path.join(root, INDEX_FILE), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("kind\towner\tname\tdescriptor\taccess\tsignature\texceptions\thas_code\tcensus\t"
                     "constant\tannotation_default\tcoordinate\tsha256\tjar\n")
        for line in member_rows:
            handle.write(line + "\n")
    provenance = {
        "format": FORMAT,
        "fingerprint": fingerprint(sources),
        "jars": [{"coordinate": item.coordinate, "sha256": item.sha256,
                  "bytes": os.path.getsize(item.file)} for item in
                 sorted(sources, key=lambda entry: entry.coordinate)],
        "classes": len(class_rows),
        "members": len(member_rows),
        "broken": broken,
    }
    with open(os.path.join(root, PROVENANCE), "w", encoding="utf-8", newline="\n") as handle:
        json.dump(provenance, handle, ensure_ascii=False, indent=1, sort_keys=True)
        handle.write("\n")
    return {"classes": len(class_rows), "members": len(member_rows), "broken": len(broken)}


class _CachedSource:
    """`upstreams.Source` 的最小替身：从 provenance 读回来，只需要 coordinate/sha256/file。"""

    def __init__(self, coordinate: str, sha256: str, jar: str) -> None:
        self.coordinate = coordinate
        self.sha256 = sha256
        self.path = jar
        self.file = jar

    @property
    def label(self) -> str:
        return os.path.basename(self.path)


def read(out_dir: str | None = None):
    """从缓存重建 `upstreams.Index`（models / sources / jar_of），不碰 jar 字节。"""
    import upstreams
    root = out_dir or cache_dir()
    provenance_path = os.path.join(root, PROVENANCE)
    if not os.path.exists(provenance_path):
        raise FileNotFoundError("没有索引缓存：先跑 `python tools/shim-gen/shim_gen.py index`")
    with open(provenance_path, encoding="utf-8") as handle:
        provenance = json.load(handle)
    if provenance.get("format") != FORMAT:
        raise ValueError("索引缓存格式不符：%s" % provenance.get("format"))

    index = upstreams.Index()
    classes: dict[str, dict] = {}
    with open(os.path.join(root, CLASSES_FILE), encoding="utf-8") as handle:
        handle.readline()
        for line in handle:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 13:
                continue
            owner = parts[1]
            classes[owner] = {"super": None if parts[2] == "-" else parts[2],
                              "interfaces": [] if parts[3] == "-" else parts[3].split(","),
                              "access": int(parts[4]), "signature": None if parts[5] == "-" else parts[5],
                              "inner": {}, "enclosing": None if parts[9] == "-" else parts[9],
                              "coordinate": parts[10], "sha256": parts[11], "jar": parts[12]}
    with open(os.path.join(root, INDEX_FILE), encoding="utf-8") as handle:
        handle.readline()
        for line in handle:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 14:
                continue
            kind, owner, name, descriptor, access, signature, exceptions, has_code, census, \
                constant, default, coordinate, sha256, jar = parts[:14]
            record = classes.get(owner)
            if record is None:
                continue
            member = classfile.Member(
                access=int(access), name=name, descriptor=descriptor,
                signature=None if signature == "-" else signature,
                exceptions=tuple(exceptions.split(",")) if exceptions != "-" else (),
                code=(b"") if has_code == "1" else None,
                has_constant=constant != "-",
                constant=deserialize_value(constant),
                annotation_default=deserialize_value(default))
            if census != "-":
                instructions, invokes, fields, branches, allocations, throws, malformed = \
                    (int(item) for item in census.split(","))
                member.census = classfile.Census(instructions=instructions, invokes=invokes,
                                                 field_accesses=fields, branches=branches,
                                                 allocations=allocations,
                                                 throws_explicitly=bool(throws),
                                                 malformed=bool(malformed))
            (record.setdefault("fields" if kind == "F" else "methods", []).append(member))
    for owner, record in classes.items():
        model = classfile.ClassModel(name=owner, super_name=record["super"],
                                     interfaces=record["interfaces"], access=record["access"],
                                     signature=record["signature"],
                                     fields=record.get("fields", []), methods=record.get("methods", []),
                                     inner_classes=record["inner"],
                                     enclosing_method=record["enclosing"])
        index.models[owner] = model
        index.sources[owner] = _CachedSource(record["coordinate"], record["sha256"], record["jar"])
        index.jar_of[owner] = record["jar"]
    return index, provenance
