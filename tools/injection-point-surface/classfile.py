import struct


class CF:
    def __init__(self, data):
        self.d = data
        self.pos = 8
        n = struct.unpack('>H', self.d[self.pos:self.pos + 2])[0]
        self.pos += 2
        self.cp = [None] * n
        i = 1
        while i < n:
            tag = self.d[self.pos]
            self.pos += 1
            if tag == 1:
                l = struct.unpack('>H', self.d[self.pos:self.pos + 2])[0]
                self.pos += 2
                self.cp[i] = ('Utf8', self.d[self.pos:self.pos + l].decode('utf-8', 'replace'))
                self.pos += l
            elif tag in (3, 4):
                self.cp[i] = ('Num', self.d[self.pos:self.pos + 4])
                self.pos += 4
            elif tag in (5, 6):
                self.cp[i] = ('LongDouble', self.d[self.pos:self.pos + 8])
                self.pos += 8
                i += 1
            elif tag == 7:
                self.cp[i] = ('Class', struct.unpack('>H', self.d[self.pos:self.pos + 2])[0])
                self.pos += 2
            elif tag == 8:
                self.cp[i] = ('String', struct.unpack('>H', self.d[self.pos:self.pos + 2])[0])
                self.pos += 2
            elif tag in (9, 10, 11):
                a, b = struct.unpack('>HH', self.d[self.pos:self.pos + 4])
                self.pos += 4
                self.cp[i] = ({9: 'Field', 10: 'Method', 11: 'IMethod'}[tag], a, b)
            elif tag == 12:
                a, b = struct.unpack('>HH', self.d[self.pos:self.pos + 4])
                self.pos += 4
                self.cp[i] = ('NT', a, b)
            elif tag == 15:
                self.pos += 3
            elif tag == 16:
                self.pos += 2
            elif tag in (17, 18):
                a, b = struct.unpack('>HH', self.d[self.pos:self.pos + 4])
                self.pos += 4
                self.cp[i] = ('Dyn', a, b)
            elif tag in (19, 20):
                self.pos += 2
            else:
                raise ValueError('cp tag %d at %d' % (tag, i))
            i += 1
        self.access, self.this, self.super = struct.unpack('>HHH', self.d[self.pos:self.pos + 6])
        self.pos += 6
        ic = struct.unpack('>H', self.d[self.pos:self.pos + 2])[0]
        self.pos += 2
        self.interfaces = list(struct.unpack('>%dH' % ic, self.d[self.pos:self.pos + 2 * ic]))
        self.pos += 2 * ic
        self.fields = self.read_members()
        self.methods = self.read_members()

    def utf(self, i):
        e = self.cp[i]
        if e and e[0] == 'Utf8':
            return e[1]
        if e and e[0] == 'Class':
            return self.utf(e[1])
        return None

    def read_members(self):
        cnt = struct.unpack('>H', self.d[self.pos:self.pos + 2])[0]
        self.pos += 2
        out = []
        for _ in range(cnt):
            acc, ni, di = struct.unpack('>HHH', self.d[self.pos:self.pos + 6])
            self.pos += 6
            attrs = self.read_attrs()
            out.append({'access': acc, 'name': self.utf(ni), 'desc': self.utf(di), 'attrs': attrs})
        return out

    def read_attrs(self):
        cnt = struct.unpack('>H', self.d[self.pos:self.pos + 2])[0]
        self.pos += 2
        attrs = {}
        for _ in range(cnt):
            ni = struct.unpack('>H', self.d[self.pos:self.pos + 2])[0]
            self.pos += 2
            ln = struct.unpack('>I', self.d[self.pos:self.pos + 4])[0]
            self.pos += 4
            attrs[self.utf(ni)] = self.d[self.pos:self.pos + ln]
            self.pos += ln
        return attrs

    def invokes(self):
        out = []
        for m in self.methods:
            code = m['attrs'].get('Code')
            res = []
            lines = []
            if code:
                clen = struct.unpack('>I', code[4:8])[0]
                bytecode = code[8:8 + clen]
                res = decode_invokes(bytecode, self)
                p = 8 + clen
                ec = struct.unpack('>H', code[p:p + 2])[0]
                p += 2 + 8 * ec
                ac = struct.unpack('>H', code[p:p + 2])[0]
                p += 2
                for _ in range(ac):
                    ani = struct.unpack('>H', code[p:p + 2])[0]
                    p += 2
                    aln = struct.unpack('>I', code[p:p + 4])[0]
                    p += 4
                    adata = code[p:p + aln]
                    p += aln
                    if self.utf(ani) == 'LineNumberTable':
                        n = struct.unpack('>H', adata[:2])[0]
                        for k in range(n):
                            off, line = struct.unpack('>HH', adata[2 + 4 * k:6 + 4 * k])
                            lines.append((off, line))
            out.append({'name': m['name'], 'desc': m['desc'], 'access': m['access'],
                        'invokes': res, 'lines': lines})
        return out


OP_STATIC = {
    0: 1, 1: 1, 2: 1, 3: 1, 4: 1, 5: 1, 6: 1, 7: 1, 8: 1, 9: 1, 10: 1, 11: 1, 12: 1, 13: 1, 14: 1, 15: 1,
    16: 2, 17: 3, 18: 2, 19: 3, 20: 3, 21: 2, 22: 2, 23: 2, 24: 2, 25: 2, 26: 1, 27: 1, 28: 1, 29: 1,
    30: 1, 31: 1, 32: 1, 33: 1, 34: 1, 35: 1, 36: 1, 37: 1, 38: 1, 39: 1, 40: 1, 41: 1, 42: 1, 43: 1,
    44: 1, 45: 1, 46: 1, 47: 1, 48: 1, 49: 1, 50: 1, 51: 1, 52: 1, 53: 1, 54: 2, 55: 2, 56: 2, 57: 2,
    58: 2, 59: 1, 60: 1, 61: 1, 62: 1, 63: 1, 64: 1, 65: 1, 66: 1, 67: 1, 68: 1, 69: 1, 70: 1, 71: 1,
    72: 1, 73: 1, 74: 1, 75: 1, 76: 1, 77: 1, 78: 1, 79: 1, 80: 1, 81: 1, 82: 1, 83: 1, 84: 1, 85: 1,
    86: 1, 87: 1, 88: 1, 89: 1, 90: 1, 91: 1, 92: 1, 93: 1, 94: 1, 95: 1, 96: 1, 97: 1, 98: 1,
    99: 1, 100: 1, 101: 1, 102: 1, 103: 1, 104: 1, 105: 1, 106: 1, 107: 1, 108: 1, 109: 1, 110: 1,
    111: 1, 112: 1, 113: 1, 114: 1, 115: 1, 116: 1, 117: 1, 118: 1, 119: 1, 120: 1, 121: 1, 122: 1,
    123: 1, 124: 1, 125: 1, 126: 1, 127: 1, 128: 1, 129: 1, 130: 1, 131: 1, 132: 3, 133: 1, 134: 1,
    135: 1, 136: 1, 137: 1, 138: 1, 139: 1, 140: 1, 141: 1, 142: 1, 143: 1, 144: 1, 145: 1, 146: 1,
    147: 1, 148: 1, 149: 1, 150: 1, 151: 1, 152: 1, 153: 3, 154: 3, 155: 3, 156: 3, 157: 3, 158: 3,
    159: 3, 160: 3, 161: 3, 162: 3, 163: 3, 164: 3, 165: 3, 166: 3, 167: 3, 168: 3, 169: 2,
    170: -1, 171: -1, 172: 1, 173: 1, 174: 1, 175: 1, 176: 1, 177: 1, 178: 3,
    179: 3, 180: 3, 181: 3, 182: 3, 183: 3, 184: 3, 185: 5, 186: 5, 187: 3, 188: 2, 189: 3, 190: 1,
    191: 1, 192: 3, 193: 3, 194: 1, 195: 1, 196: -1, 197: 4, 198: 3, 199: 3, 200: 5, 201: 5,
}


def decode_invokes(bc, cf):
    res = []
    i = 0
    n = len(bc)
    while i < n:
        op = bc[i]
        if op == 170:
            pad = (4 - ((i + 1) % 4)) % 4
            p = i + 1 + pad
            low, high = struct.unpack('>ii', bc[p + 4:p + 12])
            i = p + 12 + 4 * (high - low + 1)
            continue
        if op == 171:
            pad = (4 - ((i + 1) % 4)) % 4
            p = i + 1 + pad
            npairs = struct.unpack('>i', bc[p + 4:p + 8])[0]
            i = p + 8 + 8 * npairs
            continue
        if op == 196:
            if i + 1 < n and bc[i + 1] == 132:
                i += 6
            else:
                i += 4
            continue
        if op in (182, 183, 184, 185, 186):
            idx = struct.unpack('>H', bc[i + 1:i + 3])[0]
            e = cf.cp[idx]
            if op in (182, 183, 184):
                owner = cf.utf(cf.cp[e[1]][1])
                nt = cf.cp[e[2]]
                res.append((i, op, owner, cf.utf(nt[1]), cf.utf(nt[2])))
                i += 3
            elif op == 185:
                owner = cf.utf(cf.cp[e[1]][1])
                nt = cf.cp[e[2]]
                res.append((i, op, owner, cf.utf(nt[1]), cf.utf(nt[2])))
                i += 5
            else:
                nt = cf.cp[e[2]]
                res.append((i, op, '<dyn>', cf.utf(nt[1]), cf.utf(nt[2])))
                i += 5
            continue
        ln = OP_STATIC.get(op)
        if ln is None or ln <= 0:
            raise ValueError('bad opcode %d at offset %d' % (op, i))
        i += ln
    return res
