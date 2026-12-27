import copy
from hashlib import sha256
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

SCRIPT = Path(__file__).resolve().parents[1]/'scripts/validate_library.py'
spec = importlib.util.spec_from_file_location('validator', SCRIPT)
v = importlib.util.module_from_spec(spec)
spec.loader.exec_module(v)


def dump(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')


def empty_repeats(notes):
    return {k: [] for k in ('exact_bodies', 'normalized_bodies', 'normalized_titles', 'near_pairs', 'long_fragments', 'repeated_starts', 'structural_series')}


class FileValidationTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.taxonomy = json.loads((SCRIPT.parents[1]/'taxonomy.json').read_text(encoding='utf-8'))
        dump(self.root/'taxonomy.json', self.taxonomy)
        # Synthetic fixtures are only for tests, never deliverable notes.
        for topic in self.taxonomy['topics']:
            notes = []
            for sub in topic['subtopics']:
                for direction in sub['directions']:
                    for slot in range(1, 9):
                        nid = f'{direction["id"]}-note-{slot:02}'
                        notes.append(dict(id=nid, language='ru', topic_id=topic['id'], subtopic_id=sub['id'], direction_id=direction['id'], title=f'Тест {nid}', body='Синтетический текст для проверки формата. '+sha256(nid.encode()).hexdigest()*3, tags=['тест']))
            dump(self.root/f'packs/ru/{topic["id"]}.json', dict(schema_version='1.0.0', language='ru', topic_id=topic['id'], notes=notes))
        self.sync_manifest()
        # Isolate file/schema/count checks from O(n²) text analysis. Real detector
        # checks are below; checkpoint validation runs the real detector on texts.
        self.detector = patch.object(v, 'find_repeats', empty_repeats)
        self.detector.start()

    def tearDown(self):
        self.detector.stop()
        self.temp.cleanup()

    def sync_manifest(self):
        packs = []
        for path in sorted((self.root/'packs/ru').glob('*.json')):
            raw = path.read_bytes()
            data = json.loads(raw)
            packs.append(dict(path=path.relative_to(self.root).as_posix(), topic_id=data['topic_id'], count=len(data['notes']), bytes=len(raw), sha256=sha256(raw).hexdigest()))
        dump(self.root/'manifest.json', dict(schema_version='1.0.0', library_version='test', language='ru', status='complete', note_count=sum(p['count'] for p in packs), target_note_count=3200, packs=packs))

    def mutate(self, fn):
        path = self.root/'packs/ru/topic-01.json'
        data = json.loads(path.read_text())
        fn(data['notes'])
        dump(path, data)
        self.sync_manifest()

    def assert_error(self, fragment):
        result = v.validate(self.root)
        self.assertFalse(result['ok'])
        self.assertTrue(any(fragment in e for e in result['errors']), result['errors'][:5])

    def test_correct_complete_set(self):
        self.assertTrue(v.validate(self.root)['ok'])

    def test_duplicate_id(self):
        self.mutate(lambda n: n[1].update(id=n[0]['id']))
        self.assert_error('duplicate id')

    def test_unknown_direction(self):
        self.mutate(lambda n: n[0].update(direction_id='missing'))
        self.assert_error('unknown direction')

    def test_wrong_quantity(self):
        self.mutate(lambda n: n.pop())
        self.assert_error('/3200')

    def test_corrupted_json(self):
        (self.root/'packs/ru/topic-01.json').write_text('{broken', encoding='utf-8')
        self.assert_error('JSON/read error')

    def test_wrong_manifest_hash(self):
        path = self.root/'packs/ru/topic-01.json'
        path.write_bytes(path.read_bytes()+b' ')
        self.assert_error('sha256 mismatch')

    def test_invalid_field_type(self):
        self.mutate(lambda n: n[0].update(tags='bad'))
        self.assert_error('invalid tags')

    def test_checkpoint_does_not_claim_completion(self):
        self.mutate(lambda n: n.pop())
        manifest = json.loads((self.root/'manifest.json').read_text())
        manifest['status'] = 'incomplete'
        dump(self.root/'manifest.json', manifest)
        result = v.validate(self.root, checkpoint=True)
        self.assertTrue(result['ok'])
        self.assertTrue(result['completeness'])

    def test_review_is_bound_to_current_text_hashes(self):
        entries = json.loads((self.root/'packs/ru/topic-01.json').read_text())['notes'][:2]
        ids = sorted(n['id'] for n in entries)
        finding = dict(ids=ids, sequence=0.7, trigram_jaccard=0.1, trigram_containment=0.2)
        signals = empty_repeats([])
        signals['near_pairs'] = [finding]
        review = dict(key='near_pairs:'+','.join(ids), decision='distinct',
                      reason='Controlled fixture: different content confirmed for these exact bytes.',
                      hashes={n['id']:sha256((n['title']+'\n'+n['body']).encode()).hexdigest() for n in entries})
        dump(self.root/'editorial/reviews.json', [review])
        with patch.object(v, 'find_repeats', return_value=signals):
            self.assertTrue(v.validate(self.root)['ok'])
            self.mutate(lambda notes: notes[0].update(body=notes[0]['body']+' Изменено.'))
            result = v.validate(self.root)
            self.assertFalse(result['ok'])
            self.assertEqual(len(result['unresolved']), 1)

    def test_review_needs_a_reason(self):
        entries = json.loads((self.root/'packs/ru/topic-01.json').read_text())['notes'][:2]
        ids = sorted(n['id'] for n in entries)
        signals = empty_repeats([])
        signals['near_pairs'] = [dict(ids=ids)]
        dump(self.root/'editorial/reviews.json', [dict(key='near_pairs:'+','.join(ids), decision='distinct',
             hashes={n['id']:sha256((n['title']+'\n'+n['body']).encode()).hexdigest() for n in entries})])
        with patch.object(v, 'find_repeats', return_value=signals):
            self.assertFalse(v.validate(self.root)['ok'])


class RepeatTests(unittest.TestCase):
    def test_exact_and_normalized_body(self):
        notes = [dict(id='a', title='Первая запись', body='Ёлка около окна'), dict(id='b', title='Другая запись', body='Ёлка около окна'), dict(id='c', title='Третья запись', body='ЁЛКА\n около   окна')]
        r = v.find_repeats(notes)
        self.assertEqual(len(r['exact_bodies']), 1)
        self.assertEqual(len(r['normalized_bodies']), 2)

    def test_unicode_and_title_normalization(self):
        r = v.find_repeats([dict(id='a', title='Короткии\u0306 план', body='абв'), dict(id='b', title='КОРОТКИЙ  ПЛАН', body='где')])
        self.assertEqual(r['normalized_titles'], [['a','b']])

    def test_small_word_replacement(self):
        base = 'На верхней полке лежат две коробки с открытками и старый альбом в синей обложке'
        r = v.find_repeats([dict(id='a',title='Полка',body=base),dict(id='b',title='Альбом',body=base.replace('две','три').replace('синей','красной'))])
        self.assertEqual(len(r['near_pairs']), 1)

    def test_long_fragment(self):
        fragment = 'один два три четыре пять шесть семь восемь девять десять одиннадцать двенадцать'
        r = v.find_repeats([dict(id='a',title='А',body='Начало '+fragment),dict(id='b',title='Б',body=fragment+' конец')])
        self.assertEqual(len(r['long_fragments']), 1)

    def test_unrelated_bodies(self):
        r = v.find_repeats([dict(id='a',title='Мост',body='Скамейка мокрая после дождя, у реки прохладно.'),dict(id='b',title='Пирог',body='Начинку завернуть в тесто. Противень занял всю духовку.')])
        self.assertFalse(r['near_pairs'])


if __name__ == '__main__': unittest.main()
