#!/usr/bin/env python3
"""Validate a complete library, or honestly check an incomplete checkpoint."""
import argparse
from collections import Counter, defaultdict
from difflib import SequenceMatcher
from hashlib import sha256
from itertools import combinations
import json
from pathlib import Path
import re
import sys
import unicodedata

REQUIRED = ('id', 'language', 'topic_id', 'subtopic_id', 'direction_id', 'title', 'body', 'tags')
SIMILARITY = 0.65
SHINGLE_JACCARD = 0.32
SHINGLE_CONTAINMENT = 0.55
LONG_FRAGMENT_WORDS = 12


def normalize(value):
    return ' '.join(unicodedata.normalize('NFKC', value).casefold().split())


def words(value):
    return re.findall(r'[^\W_]+', normalize(value), flags=re.UNICODE)


def shingles(tokens, size):
    return {tuple(tokens[i:i+size]) for i in range(len(tokens)-size+1)}


def read_json(path):
    return json.loads(path.read_text(encoding='utf-8'))


def taxonomy_index(taxonomy, errors):
    index = {}
    ids = set()
    topics = taxonomy.get('topics', []) if isinstance(taxonomy, dict) else []
    if len(topics) != 40:
        errors.append('taxonomy: expected 40 topics')
    for topic in topics:
        if not isinstance(topic, dict):
            errors.append('taxonomy: invalid topic'); continue
        subtopics = topic.get('subtopics', [])
        if len(subtopics) != 5:
            errors.append(f"{topic.get('id')}: expected 5 subtopics")
        for node in [topic, *subtopics]:
            if not isinstance(node, dict):
                errors.append('taxonomy: invalid node'); continue
            nid = node.get('id')
            if not isinstance(nid, str) or not nid.strip() or nid in ids:
                errors.append(f'taxonomy: invalid/duplicate id {nid}')
            ids.add(nid if isinstance(nid, str) else repr(nid))
            if not isinstance(node.get('name'), str) or not node['name'].strip():
                errors.append('taxonomy: empty name')
        for sub in subtopics:
            if not isinstance(sub, dict): continue
            directions = sub.get('directions', [])
            if len(directions) != 2:
                errors.append(f"{sub.get('id')}: expected 2 directions")
            for direction in directions:
                if not isinstance(direction, dict):
                    errors.append('taxonomy: invalid direction'); continue
                did = direction.get('id')
                if not isinstance(did, str) or not did.strip() or did in ids:
                    errors.append(f'taxonomy: invalid/duplicate direction {did}'); continue
                ids.add(did)
                if not isinstance(direction.get('name'), str) or not direction['name'].strip():
                    errors.append(f'{did}: empty name')
                index[did] = (topic.get('id'), sub.get('id'))
    if len(index) != 400:
        errors.append('taxonomy: expected 400 directions')
    return index


def find_repeats(notes):
    exact = []
    normalized = []
    titles = []
    seen = [dict(), dict(), dict()]
    for note in notes:
        for table, key, output in zip(seen, [note['body'], normalize(note['body']), normalize(note['title'])], [exact, normalized, titles]):
            if key in table: output.append([table[key], note['id']])
            else: table[key] = note['id']
    tokenized = [words(n['body']) for n in notes]
    counters = [Counter(t) for t in tokenized]
    tri = [shingles(t, 3) for t in tokenized]
    fragments = defaultdict(set)
    starts = defaultdict(list)
    structures = defaultdict(list)
    for n, tokens in zip(notes, tokenized):
        for fragment in shingles(tokens, LONG_FRAGMENT_WORDS): fragments[fragment].add(n['id'])
        starts[' '.join(tokens[:4])].append(n['id'])
        lines = n['body'].splitlines()
        shape = []
        for line in lines:
            if not line.strip(): shape.append('blank')
            elif re.match(r'^\s*(?:[-•]|\d+[.)])\s', line): shape.append('item')
            else:
                sentences = len(re.findall(r'[.!?](?:\s|$)', line))
                shape.append(f'prose:{min(sentences, 8)}')
        structures['|'.join(shape)].append(n['id'])
    long_pairs = defaultdict(set)
    for fragment, owners in fragments.items():
        for pair in combinations(sorted(owners), 2): long_pairs[pair].add(' '.join(fragment))
    near = []
    # Multiset overlap is an upper bound on word-sequence similarity.
    # No pair is skipped when its SequenceMatcher score could reach 0.65.
    for i, j in combinations(range(len(notes)), 2):
        a, b = tokenized[i], tokenized[j]
        if not a or not b: continue
        total = len(a)+len(b)
        common = sum((counters[i] & counters[j]).values())
        shared = len(tri[i] & tri[j])
        union = len(tri[i] | tri[j])
        jac = shared / union if union else 0
        small = min(len(tri[i]), len(tri[j]))
        contain = shared / small if small else 0
        eligible = 2 * common / total >= SIMILARITY
        score = SequenceMatcher(None, a, b, autojunk=False).ratio() if eligible else 0
        if score >= SIMILARITY or jac >= SHINGLE_JACCARD or contain >= SHINGLE_CONTAINMENT:
            near.append({'ids': [notes[i]['id'], notes[j]['id']], 'sequence': round(score, 6), 'trigram_jaccard': round(jac, 6), 'trigram_containment': round(contain, 6)})
    return {'exact_bodies': exact, 'normalized_bodies': normalized, 'normalized_titles': titles,
            'near_pairs': near,
            'long_fragments': [{'ids': list(pair), 'examples': sorted(fs)[:3], 'fragment_count': len(fs)} for pair, fs in sorted(long_pairs.items())],
            'repeated_starts': [{'start': s, 'ids': ns} for s, ns in sorted(starts.items()) if len(ns) >= 12],
            'structural_series': [{'shape': s, 'ids': ns} for s, ns in sorted(structures.items()) if len(ns) >= 24]}


def validate(root, checkpoint=False):
    errors = []
    completeness = []
    notes = []
    try:
        taxonomy = read_json(root/'taxonomy.json')
        index = taxonomy_index(taxonomy, errors)
        manifest = read_json(root/'manifest.json')
    except (OSError, UnicodeError, ValueError, TypeError) as exc:
        return {'ok': False, 'errors': [f'JSON/read error: {exc}'], 'note_count': 0, 'completeness': [], 'repeats': {}}
    if not isinstance(manifest, dict):
        return {'ok': False, 'errors': ['manifest must be an object'], 'note_count': 0, 'completeness': [], 'repeats': {}}
    for field in ('schema_version', 'library_version', 'language', 'status'):
        if not isinstance(manifest.get(field), str) or not manifest[field].strip(): errors.append(f'manifest: invalid {field}')
    if manifest.get('schema_version') != '1.0.0' or manifest.get('language') != 'ru': errors.append('manifest: unsupported schema/language')
    packs = manifest.get('packs', [])
    if not isinstance(packs, list):
        errors.append('manifest: packs must be list'); packs = []
    pack_paths = set()
    topic_packs = Counter()
    all_ids = set()
    forbidden = re.compile(r'<\s*/?\s*[a-zA-Z][^>]*>|javascript\s*:|<script|```|\b(?:curl|wget|sudo|rm -rf)\s', re.I)
    for pack in packs:
        if not isinstance(pack, dict): errors.append('manifest: invalid pack'); continue
        rel = pack.get('path')
        if not isinstance(rel, str): errors.append('manifest: invalid path'); continue
        if not re.fullmatch(r'packs/ru/topic-\d{2}\.json', rel): errors.append(f'invalid pack path {rel}'); continue
        if rel in pack_paths: errors.append(f'duplicate pack path {rel}')
        pack_paths.add(rel)
        path = root/rel
        try:
            raw = path.read_bytes()
            data = json.loads(raw.decode('utf-8'))
        except (OSError, UnicodeError, ValueError) as exc:
            errors.append(f'{rel}: JSON/read error: {exc}'); continue
        if not isinstance(data, dict) or not isinstance(data.get('notes'), list): errors.append(f'{rel}: invalid pack object'); continue
        entries = data['notes']
        tid = data.get('topic_id')
        topic_packs[tid if isinstance(tid,str) else repr(tid)] += 1
        if data.get('schema_version') != '1.0.0' or data.get('language') != 'ru': errors.append(f'{rel}: invalid schema/language')
        if tid != path.stem or tid != pack.get('topic_id'): errors.append(f'{rel}: mismatched topic')
        for k, v in [('count', len(entries)), ('bytes', len(raw)), ('sha256', sha256(raw).hexdigest())]:
            if pack.get(k) != v or (k in ('count','bytes') and type(pack.get(k)) is not int): errors.append(f'{rel}: manifest {k} mismatch')
        if len(entries) != 80: completeness.append(f'{rel}: {len(entries)}/80 notes')
        for entry in entries:
            if not isinstance(entry, dict): errors.append(f'{rel}: note must be object'); continue
            good = True
            for field in REQUIRED[:-1]:
                if not isinstance(entry.get(field), str) or not entry[field].strip(): errors.append(f'{rel}: invalid {field}'); good = False
            tags = entry.get('tags')
            if not isinstance(tags, list) or not tags or any(not isinstance(t,str) or not t.strip() for t in tags): errors.append(f'{rel}: invalid tags'); good = False
            if not good: continue
            nid = entry['id']
            if nid in all_ids: errors.append(f'duplicate id: {nid}')
            all_ids.add(nid)
            if entry['language'] != 'ru': errors.append(f'{nid}: unsupported language')
            if entry['topic_id'] != tid: errors.append(f'{nid}: wrong pack topic')
            direction = entry['direction_id']
            if direction not in index: errors.append(f'{nid}: unknown direction {direction}')
            elif index[direction] != (entry['topic_id'], entry['subtopic_id']): errors.append(f'{nid}: taxonomy ancestry mismatch')
            if not re.fullmatch(re.escape(direction)+r'-note-0[1-8]', nid): errors.append(f'{nid}: invalid stable id')
            if forbidden.search(entry['title']+'\n'+entry['body']): errors.append(f'{nid}: executable content/markup')
            if not re.search(r'[А-Яа-яЁё]', entry['body']): errors.append(f'{nid}: body has no Russian text')
            if not 150 <= len(entry['body']) <= 1800: errors.append(f'{nid}: body length {len(entry["body"])} outside 150..1800')
            notes.append(entry)
    actual = {p.relative_to(root).as_posix() for p in (root/'packs/ru').glob('*.json')}
    if actual != pack_paths: errors.append('manifest/files mismatch')
    for t in taxonomy.get('topics', []):
        if topic_packs[t['id']] != 1: completeness.append(f'{t["id"]}: {topic_packs[t["id"]]}/1 packs')
    counts = Counter(n['direction_id'] for n in notes)
    for did in index:
        if counts[did] != 8: completeness.append(f'{did}: {counts[did]}/8 notes')
    if len(notes) != 3200: completeness.append(f'library: {len(notes)}/3200 notes')
    if type(manifest.get('note_count')) is not int or manifest['note_count'] != len(notes): errors.append('manifest: note_count mismatch')
    if manifest.get('target_note_count') != 3200: errors.append('manifest: target_note_count mismatch')
    if completeness and manifest.get('status') == 'complete': errors.append('manifest falsely claims complete')
    if not completeness and manifest.get('status') != 'complete': completeness.append('manifest: completion status not complete')
    repeats = find_repeats(notes)
    for key in ('exact_bodies', 'normalized_bodies', 'normalized_titles'):
        if repeats[key]: errors.append(f'{key}: {len(repeats[key])} duplicate pairs')
    # Every fuzzy/structural signal is unresolved until reviewed with current hashes.
    reviewed = {}
    review_path = root/'editorial/reviews.json'
    if review_path.exists():
        try:
            rows = read_json(review_path)
            if not isinstance(rows, list): raise ValueError('reviews must be list')
            for row in rows:
                if isinstance(row, dict) and isinstance(row.get('key'), str): reviewed[row['key']] = row
        except (OSError, ValueError, UnicodeError) as exc: errors.append(f'reviews: {exc}')
    hashes = {n['id']: sha256((n['title']+'\n'+n['body']).encode()).hexdigest() for n in notes}
    unresolved = []
    for kind in ('near_pairs', 'long_fragments', 'repeated_starts', 'structural_series'):
        for finding in repeats[kind]:
            ids = sorted(finding['ids'])
            key = kind+':'+','.join(ids)
            review = reviewed.get(key, {})
            accepted = review.get('decision') == 'distinct' and isinstance(review.get('reason'),str) and review['reason'].strip() and review.get('hashes') == {i: hashes[i] for i in ids}
            if not accepted: unresolved.append({'key': key, **finding})
    if unresolved: errors.append(f'unresolved similarity/structure signals: {len(unresolved)}')
    if not checkpoint: errors.extend(completeness)
    return {'ok': not errors, 'mode': 'checkpoint' if checkpoint else 'release', 'errors': errors,
            'note_count': len(notes), 'pack_count': len(packs), 'filled_directions': sum(counts[d] == 8 for d in index),
            'completeness': completeness, 'repeats': repeats, 'unresolved': unresolved}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument('--checkpoint', action='store_true', help='permit missing notes, never relax content or hash checks')
    parser.add_argument('--json-report', type=Path)
    args = parser.parse_args()
    result = validate(args.root, args.checkpoint)
    if args.json_report:
        args.json_report.parent.mkdir(parents=True, exist_ok=True)
        args.json_report.write_text(json.dumps(result, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
    print(f"{result.get('mode', 'validation')}: {'PASS' if result['ok'] else 'FAIL'}; notes={result['note_count']}; errors={len(result['errors'])}; completeness_issues={len(result['completeness'])}")
    for error in result['errors'][:20]: print(error)
    return 0 if result['ok'] else 1


if __name__ == '__main__': sys.exit(main())
