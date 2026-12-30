#!/usr/bin/env python3
"""Record real pack counts/hashes and exact missing slots; never write note text."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def save(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')


def main():
    taxonomy = json.loads((ROOT/'taxonomy.json').read_text(encoding='utf-8'))
    packs = []
    counts = Counter()
    ids = set()
    for path in sorted((ROOT/'packs/ru').glob('*.json')):
        raw = path.read_bytes()
        data = json.loads(raw)
        packs.append({'topic_id': data['topic_id'], 'path': path.relative_to(ROOT).as_posix(),
                      'count': len(data['notes']), 'bytes': len(raw), 'sha256': sha256(raw).hexdigest()})
        for note in data['notes']:
            counts[note['direction_id']] += 1
            ids.add(note['id'])
    directions = []
    for topic in taxonomy['topics']:
        for sub in topic['subtopics']:
            for d in sub['directions']:
                missing = [n for n in range(1,9) if f'{d["id"]}-note-{n:02}' not in ids]
                directions.append({'direction_id': d['id'], 'written': counts[d['id']], 'missing_slots': missing})
    count = sum(p['count'] for p in packs)
    complete = count == 3200 and len(packs) == 40 and all(d['written'] == 8 and not d['missing_slots'] for d in directions)
    save(ROOT/'manifest.json', {'schema_version': '1.0.0', 'library_version': '0.1.0-work-in-progress',
         'language': 'ru', 'status': 'complete' if complete else 'incomplete', 'note_count': count,
         'target_note_count': 3200, 'taxonomy_path': 'taxonomy.json', 'packs': packs})
    save(ROOT/'progress.json', {'status': 'complete' if complete else 'incomplete', 'written': count,
         'remaining': 3200-count, 'completed_directions': sum(d['written'] == 8 for d in directions),
         'next_note_id': next((f'{d["direction_id"]}-note-{n:02}' for d in directions for n in d['missing_slots']), None), 'directions': directions})
    print(f'checkpoint: {count}/3200 notes; {len(packs)}/40 packs; {sum(d["written"] == 8 for d in directions)}/400 filled directions')


if __name__ == '__main__': main()
