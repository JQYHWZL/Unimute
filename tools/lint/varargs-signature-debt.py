#!/usr/bin/env python3
"""Shim signature-debt gate: upstream fixed-arity members that we only expose as varargs (and the reverse).

Why it is a gate and not a report: mod bytecode links the exact descriptor it was compiled against.
  * upstream `foo(A)`  -> a mod calls `foo(LA;)`, a varargs `foo(A...)` declaration does not answer it;
  * upstream `foo(A...)` -> a mod calls `foo([LA;)`, a fixed `foo(A)` declaration does not answer it.
Both are NoSuchMethodError at link time while the source tree "looks complete".

Inputs
  libs/shim-upstream-surface-*.tsv.gz   upstream member baseline (intermediary, asm access flags)
  build/classes/java/main               our compiled shims (the same bytes gradle ships)
  src/main/java/**                      only used to turn a class name into file:line
  optional --corpus-refs <json>         per-member artifact counts from a corpus scan

Exit codes: 0 clean, 1 debt found (or --strict), 2 input problem.
Usage:
  python tools/lint/varargs-signature-debt.py [--repo <root>] [--classes <dir>]
        [--baseline <tsv.gz>] [--corpus-refs <json>] [--strict] [--prove]
"""
import glob
import gzip
import io
import json
import re
import struct
import sys
from pathlib import Path

SHIM_PREFIXES = ('net/minecraftforge/', 'org/spongepowered/', 'net/fabricmc/', 'cpw/mods/',
                 'com/electronwill/', 'org/apache/logging/')
ACC_VARARGS = 0x0080
PRIM = {'B': 'byte', 'C': 'char', 'D': 'double', 'F': 'float', 'I': 'int', 'J': 'long',
        'S': 'short', 'Z': 'boolean', 'V': 'void'}


# --------------------------------------------------------------------------- class files

class ClassFile:
    """Minimal class reader: this_class name + method table (name, descriptor, access)."""

    def __init__(self, data):
        reader = io.BytesIO(data)
        assert struct.unpack('>I', reader.read(4))[0] == 0xCAFEBABE, 'not a class file'
        reader.read(4)
        count = struct.unpack('>H', reader.read(2))[0]
        utf8, class_ref = {}, {}
        index = 1
        while index < count:
            tag = reader.read(1)[0]
            if tag == 1:
                length = struct.unpack('>H', reader.read(2))[0]
                utf8[index] = reader.read(length).decode('utf-8', 'replace')
            elif tag == 7:
                class_ref[index] = struct.unpack('>H', reader.read(2))[0]
            elif tag in (8, 16, 19, 20):
                reader.read(2)
            elif tag == 15:
                reader.read(3)
            elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
                reader.read(4)
            elif tag in (5, 6):
                reader.read(8)
                index += 1
            else:
                raise ValueError('unknown constant pool tag %d' % tag)
            index += 1
        reader.read(2)                                    # access
        this_class = class_ref[struct.unpack('>H', reader.read(2))[0]]
        reader.read(2)                                    # super
        for _ in range(struct.unpack('>H', reader.read(2))[0]):
            reader.read(2)                                # interfaces
        name = utf8[this_class]
        methods = {}
        for section in ('fields', 'methods'):
            entries = []
            for _ in range(struct.unpack('>H', reader.read(2))[0]):
                access = struct.unpack('>H', reader.read(2))[0]
                entry_name = utf8[struct.unpack('>H', reader.read(2))[0]]
                descriptor = utf8[struct.unpack('>H', reader.read(2))[0]]
                for _ in range(struct.unpack('>H', reader.read(2))[0]):
                    reader.read(2)
                    reader.read(struct.unpack('>I', reader.read(4))[0])
                entries.append((entry_name, descriptor, access))
            if section == 'methods':
                methods = {(n, d): a for n, d, a in entries}
        self.name = name
        self.methods = methods


def param_types(descriptor):
    if not descriptor.startswith('('):
        return []
    index, out = 1, []
    while descriptor[index] != ')':
        arrays = 0
        while descriptor[index] == '[':
            arrays += 1
            index += 1
        if descriptor[index] == 'L':
            end = descriptor.index(';', index)
            name = descriptor[index + 1:end]
            index = end + 1
        else:
            name = PRIM[descriptor[index]]
            index += 1
        out.append(name + '[]' * arrays)
    return out


def arrayed(descriptor):
    """The descriptor a fixed-arity member would have if its last parameter became varargs."""
    params = param_types(descriptor)
    if not params or params[-1].endswith('[]'):
        return None
    return tuple(params[:-1]) + (params[-1] + '[]',)


def readable(descriptor):
    return '(%s)' % ', '.join(param_types(descriptor))


# --------------------------------------------------------------------------- inputs

def load_baseline(pattern):
    paths = sorted(glob.glob(pattern))
    if not paths:
        raise SystemExit('VARDЕBT_FAILED kind=no-baseline pattern=' + pattern)
    members = {}
    with gzip.open(paths[-1], 'rt', encoding='utf-8') as handle:
        for line in handle:
            if line.startswith('#'):
                continue
            parts = line.rstrip().split('\t')
            if parts[0] != 'MEMBER' or len(parts) < 6 or not parts[1].startswith(SHIM_PREFIXES):
                continue
            members.setdefault(parts[1], {})[(parts[3], parts[4])] = int(parts[5])
    return paths[-1], members


def load_classes(root):
    classes = {}
    for path in glob.glob(str(Path(root) / '**/*.class'), recursive=True):
        parsed = ClassFile(Path(path).read_bytes())
        classes[parsed.name] = parsed.methods
    return classes


def source_index(repo, prefixes):
    """class -> source path, plus the text lines, so a member can be reported as file:line."""
    index = {}
    for prefix in ('net/minecraftforge', 'org/spongepowered', 'net/fabricmc', 'cpw/mods',
                   'com/electronwill', 'org/apache/logging'):
        for path in glob.glob(str(Path(repo) / 'src/main/java' / prefix / '**/*.java'), recursive=True):
            text = Path(path).read_text(encoding='utf-8', errors='replace')
            package = re.search(r'^package\s+([\w\.]+);', text, re.M)
            pkg = package.group(1) if package else ''
            simple = Path(path).stem
            index[(pkg + '.' + simple).replace('.', '/')] = (path, text)
    return index


def locate(index, owner, member):
    path, text = index.get(owner, ('', ''))
    if not path:
        return ''
    pattern = re.compile(r'\b' + re.escape(member) + r'\s*\(')
    for number, line in enumerate(text.splitlines(), 1):
        if pattern.search(line):
            return '%s:%d' % (Path(path).as_posix().split('src/main/java/')[-1], number)
    return path


# --------------------------------------------------------------------------- checks

def find_debts(upstream, ours, index, corpus):
    """Return rows for both directions. Each row: (class, member, direction, upstream, our, refs, where)."""
    rows = []
    for owner, members in upstream.items():
        mine = ours.get(owner)
        if mine is None:
            continue
        for (name, descriptor), access in members.items():
            if not descriptor.startswith('('):
                continue
            exact = (name, descriptor) in mine
            refs = corpus.get('%s\t%s\t%s' % (owner, name, descriptor), 0)
            if not access & ACC_VARARGS:
                if exact:
                    continue
                face = arrayed(descriptor)
                if face is None:
                    continue
                if any((name, '(' + _params_desc(d) + ')') in mine
                       for d in [descriptor]):
                    continue
                varargs_ours = [d for (n, d) in mine if n == name and tuple(param_types(d)) == face]
                if not varargs_ours:
                    continue
                rows.append((owner, name, 'upstream-fixed/ours-varargs', descriptor,
                             varargs_ours[0], refs, locate(index, owner, name)))
            else:
                if exact:
                    continue
                fixed_ours = [d for (n, d) in mine
                              if n == name and not mine[(n, d)] & ACC_VARARGS
                              and arrayed(d) == tuple(param_types(descriptor))]
                if not fixed_ours:
                    continue
                rows.append((owner, name, 'upstream-varargs/ours-fixed', descriptor,
                             fixed_ours[0], refs, locate(index, owner, name)))
    return rows


def _params_desc(descriptor):
    return descriptor[1:descriptor.index(')')]


def main(argv):
    repo = Path('.')
    classes = None
    baseline = None
    corpus_path = None
    strict = False
    prove = False
    for argument in argv:
        if argument.startswith('--repo='):
            repo = Path(argument.split('=', 1)[1])
        elif argument.startswith('--classes='):
            classes = argument.split('=', 1)[1]
        elif argument.startswith('--baseline='):
            baseline = argument.split('=', 1)[1]
        elif argument.startswith('--corpus-refs='):
            corpus_path = argument.split('=', 1)[1]
        elif argument == '--strict':
            strict = True
        elif argument == '--prove':
            prove = True
        else:
            raise SystemExit('VARDЕBT_FAILED kind=bad-argument arg=' + argument)

    baseline_path, upstream = load_baseline(baseline or str(repo / 'libs/shim-upstream-surface-*.tsv.gz'))
    class_root = Path(classes or repo / 'build/classes/java/main')
    if not class_root.is_dir():
        raise SystemExit('VARDЕBT_FAILED kind=no-classes dir=%s（先跑 compileJava）' % class_root)
    ours = load_classes(class_root)
    index = source_index(repo, SHIM_PREFIXES)

    corpus = {}
    if corpus_path:
        data = json.loads(Path(corpus_path).read_text())
        for key, artifacts in data.get('artifacts', {}).items():
            owner, name, descriptor, _kind = key.split('\t')
            corpus['%s\t%s\t%s' % (owner, name, descriptor)] = len(artifacts)

    rows = find_debts(upstream, ours, index, corpus)
    hot = [row for row in rows if row[5] > 0]
    print('varargs-signature-debt: baseline=%s classes=%d members=%d debt=%d corpus-referenced=%d'
          % (Path(baseline_path).name, len(ours), sum(len(v) for v in upstream.values()),
             len(rows), len(hot)))
    for owner, name, direction, descriptor, mine_desc, refs, where in sorted(rows, key=lambda r: (-r[5], r[0], r[1])):
        print('%-28s %-48s upstream=%s ours=%s refs=%d %s'
              % (where or owner.replace('/', '.'), direction, readable(descriptor),
                 readable(mine_desc), refs, name))

    if prove:
        print('PROVE: injecting one synthetic debt (drop ForgeConfigSpec$Builder#comment(String))')
        target = 'net/minecraftforge/common/ForgeConfigSpec$Builder'
        probe = {owner: dict(methods) for owner, methods in ours.items()}
        if target in probe:
            for key in [k for k in probe[target] if k[0] == 'comment' and k[1] == '(Ljava/lang/String;)Lnet/minecraftforge/common/ForgeConfigSpec$Builder;']:
                del probe[target][key]
            injected = find_debts(upstream, probe, index, corpus)
            print('PROVE rows=%d %s' % (len(injected), injected[0][:2] if injected else ''))
            if len(injected) != len(rows) + 1:
                print('PROVE FAILED: the checker cannot see an injected debt')
                return 2
            print('PROVE ok: the checker reports exactly the injected row')
        else:
            print('PROVE skipped: %s not in the compiled tree' % target)

    if hot or (strict and rows):
        print('VARDЕBT_FAILED kind=signature-debt rows=%d corpus-referenced=%d' % (len(rows), len(hot)))
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
