"""Cross-version injection-point mapping for one loader.

Maps rows of the source-version surface to rows of the target-version surface by the
canonical identity (target class/method/descriptor + inserted call owner/name/descriptor).
If no unique row exists the mapping is written as UNMAPPED with a code -- it never
guesses by name only.
"""
import argparse
import hashlib
import os

UNMAPPED = 'INJECTION_POINT_CROSSVERSION_UNMAPPED'
AM_KEY = ('target_class', 'target_method', 'target_descriptor', 'inserted_owner',
          'inserted_name', 'inserted_descriptor')
CANON_KEY = ('target_class', 'target_method', 'target_descriptor', 'inserted_owner_canonical',
             'inserted_name_canonical', 'inserted_descriptor_canonical')


def read_tsv(path):
    with open(path, encoding='utf-8') as f:
        lines = [l.rstrip('\n') for l in f if l.rstrip('\n')]
    header = lines[0].split('\t')
    rows = []
    for line in lines[1:]:
        cells = line.split('\t')
        if len(cells) != len(header):
            raise ValueError(f'{path}: column count mismatch')
        rows.append(dict(zip(header, cells)))
    return rows


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--from-tsv', required=True)
    ap.add_argument('--to-tsv', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--from-version', required=True)
    ap.add_argument('--to-version', required=True)
    args = ap.parse_args()
    src = read_tsv(args.from_tsv)
    dst = read_tsv(args.to_tsv)
    if not src or not dst:
        raise SystemExit('source and target surfaces must be non-empty')
    loader = src[0]['loader']
    if any(r['loader'] != loader for r in src) or any(r['loader'] != loader for r in dst):
        raise SystemExit('loader must match and not be mixed in one cross-version file')
    by_canon = {}
    by_name = {}
    by_function = {}
    for r in dst:
        by_canon.setdefault(tuple(r[k] for k in CANON_KEY), []).append(r)
        by_name.setdefault(tuple(r[k] for k in AM_KEY), []).append(r)
        if r.get('canonical_patch'):
            by_function.setdefault((r['target_class'], r['target_method'], r['target_descriptor'],
                                    r['canonical_patch']), []).append(r)
    out_rows = []
    for r in src:
        key = tuple(r[k] for k in CANON_KEY)
        candidates = by_canon.get(key, [])
        status, code, to_row, evidence = 'UNMAPPED', UNMAPPED, '', 'target version has no identical canonical insertion'
        if len(candidates) == 1:
            status, code, to_row, evidence = 'MAPPED', '', candidates[0]['row_id'], f'canonical match {candidates[0]["source_evidence"]}'
        elif len(candidates) > 1:
            evidence = f'ambiguous: {len(candidates)} target rows share the same canonical identity'
        else:
            if r.get('canonical_patch'):
                fcands = by_function.get((r['target_class'], r['target_method'], r['target_descriptor'],
                                          r['canonical_patch']), [])
                if len(fcands) == 1:
                    status, code, to_row, evidence = 'MAPPED', '', fcands[0]['row_id'], f'canonical_patch {r["canonical_patch"]}'
                elif len(fcands) > 1:
                    evidence = f'ambiguous: {len(fcands)} target rows share canonical_patch {r["canonical_patch"]}'
            if status != 'MAPPED':
                name_cands = by_name.get(tuple(r[k] for k in AM_KEY), [])
                if name_cands and not r.get('canonical_patch'):
                    evidence = 'same call name/descriptor but different canonical target/method; refused rather than guessed'
        mapping_id = 'IPX-' + hashlib.sha1(
            f'{loader}|{args.from_version}|{args.to_version}|{r["row_id"]}'.encode('utf-8')).hexdigest()[:16]
        out_rows.append({
            'mapping_id': mapping_id,
            'loader': loader,
            'from_version': args.from_version,
            'to_version': args.to_version,
            'from_row_id': r['row_id'],
            'to_row_id': to_row,
            'status': status,
            'code': code,
            'evidence': evidence,
        })
    out_rows.sort(key=lambda x: x['mapping_id'])
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    cols = ['mapping_id', 'loader', 'from_version', 'to_version', 'from_row_id', 'to_row_id',
            'status', 'code', 'evidence']
    with open(args.out, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\t'.join(cols) + '\n')
        for row in out_rows:
            f.write('\t'.join(row[c] for c in cols) + '\n')
    mapped = sum(1 for r in out_rows if r['status'] == 'MAPPED')
    print(f'{loader} {args.from_version}->{args.to_version}: total={len(out_rows)} mapped={mapped} unmapped={len(out_rows)-mapped}')


if __name__ == '__main__':
    main()
