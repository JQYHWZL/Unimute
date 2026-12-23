"""Minimal Java class-file reader: constant pool + class/method annotations.

Only what the merge scanner needs: annotation type + element names + values
(strings, ints, enums, class literals, nested annotations, arrays).
Untrusted input (mod jars): every length is bounds-checked, malformed input raises ParseError.
"""
import struct

class ParseError(Exception):
    pass

class Reader:
    __slots__ = ('b', 'i')

    def __init__(self, b):
        self.b = b
        self.i = 0

    def u1(self):
        v = self.b[self.i]
        self.i += 1
        return v

    def u2(self):
        b, i = self.b, self.i
        if i + 2 > len(b):
            raise ParseError('truncated u2 at %d' % i)
        v = struct.unpack_from('>H', b, i)[0]
        self.i = i + 2
        return v

    def u4(self):
        b, i = self.b, self.i
        if i + 4 > len(b):
            raise ParseError('truncated u4 at %d' % i)
        v = struct.unpack_from('>I', b, i)[0]
        self.i = i + 4
        return v

    def skip(self, n):
        if self.i + n > len(self.b):
            raise ParseError('truncated skip at %d' % self.i)
        self.i += n

    def bytes(self, n):
        if self.i + n > len(self.b):
            raise ParseError('truncated bytes at %d' % self.i)
        v = self.b[self.i:self.i + n]
        self.i += n
        return v


def parse_constant_pool(r):
    count = r.u2()
    cp = [None] * count
    i = 1
    while i < count:
        tag = r.u1()
        if tag == 1:
            ln = r.u2()
            cp[i] = ('utf8', r.bytes(ln).decode('utf-8', 'replace'))
        elif tag in (3, 4):
            cp[i] = ('num', r.u4())
        elif tag in (5, 6):
            cp[i] = ('num8', r.bytes(8))
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            cp[i] = ('ref1', r.u2())
        elif tag in (9, 10, 11, 12, 17, 18):
            cp[i] = ('ref2', (r.u2(), r.u2()))
        elif tag == 15:
            cp[i] = ('mh', (r.u1(), r.u2()))
        else:
            raise ParseError('unknown constant pool tag %d at index %d' % (tag, i))
        i += 1
    return cp


def utf8(cp, idx):
    if idx <= 0 or idx >= len(cp) or cp[idx] is None:
        return ''
    return cp[idx][1] if cp[idx][0] == 'utf8' else ''


def class_name(cp, idx):
    if idx <= 0 or idx >= len(cp) or cp[idx] is None or cp[idx][0] != 'ref1':
        return ''
    return utf8(cp, cp[idx][1][0] if isinstance(cp[idx][1], tuple) else cp[idx][1])


def element_value(r, cp):
    tag = chr(r.u1())
    if tag in 'BCDFIJSZ':
        return ('const', tag, r.u2())
    if tag == 's':
        return ('string', utf8(cp, r.u2()))
    if tag == 'e':
        return ('enum', utf8(cp, r.u2()), utf8(cp, r.u2()))
    if tag == 'c':
        return ('class', utf8(cp, r.u2()))
    if tag == '@':
        return ('annotation', parse_annotation(r, cp))
    if tag == '[':
        n = r.u2()
        if n > 65535:
            raise ParseError('annotation array too long')
        return ('array', [element_value(r, cp) for _ in range(n)])
    raise ParseError('unknown element_value tag %r' % tag)


def parse_annotation(r, cp):
    type_desc = utf8(cp, r.u2())
    pairs = {}
    n = r.u2()
    for _ in range(n):
        name = utf8(cp, r.u2())
        pairs[name] = element_value(r, cp)
    return {'type': type_desc, 'values': pairs}


def parse_annotations_blob(blob, cp):
    r = Reader(blob)
    n = r.u2()
    out = []
    for _ in range(n):
        out.append(parse_annotation(r, cp))
    return out


def read_attributes(r, cp):
    """Returns list of (name, bytes)."""
    n = r.u2()
    out = []
    for _ in range(n):
        name = utf8(cp, r.u2())
        ln = r.u4()
        out.append((name, r.bytes(ln)))
    return out


class ClassFile:
    def __init__(self, data):
        r = Reader(data)
        if r.u4() != 0xCAFEBABE:
            raise ParseError('not a class file')
        r.u2()
        r.u2()
        self.cp = parse_constant_pool(r)
        self.access = r.u2()
        self.this_class = class_name(self.cp, r.u2())
        self.super_class = class_name(self.cp, r.u2())
        self.interfaces = [class_name(self.cp, r.u2()) for _ in range(r.u2())]
        self.fields = []
        for _ in range(r.u2()):
            acc = r.u2()
            name = utf8(self.cp, r.u2())
            desc = utf8(self.cp, r.u2())
            read_attributes(r, self.cp)
            self.fields.append((name, desc, acc))
        self.methods = []
        for _ in range(r.u2()):
            acc = r.u2()
            name = utf8(self.cp, r.u2())
            desc = utf8(self.cp, r.u2())
            anns = []
            for aname, blob in read_attributes(r, self.cp):
                if aname in ('RuntimeVisibleAnnotations', 'RuntimeInvisibleAnnotations'):
                    anns.extend(parse_annotations_blob(blob, self.cp))
            self.methods.append({'name': name, 'desc': desc, 'access': acc, 'annotations': anns})
        self.annotations = []
        for aname, blob in read_attributes(r, self.cp):
            if aname in ('RuntimeVisibleAnnotations', 'RuntimeInvisibleAnnotations'):
                self.annotations.extend(parse_annotations_blob(blob, self.cp))
