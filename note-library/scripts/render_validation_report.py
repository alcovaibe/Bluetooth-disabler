#!/usr/bin/env python3
"""Render a factual checkpoint report from the latest validation JSON files."""
import json
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]


def main():
    result=json.loads((ROOT/'reports/validation.json').read_text(encoding='utf-8'))
    progress=json.loads((ROOT/'progress.json').read_text(encoding='utf-8'))
    manifest=json.loads((ROOT/'manifest.json').read_text(encoding='utf-8'))
    notes=[n for p in manifest['packs'] for n in json.loads((ROOT/p['path']).read_text(encoding='utf-8'))['notes']]
    plans=[c for p in (ROOT/'editorial/plans').glob('*.json') for d in json.loads(p.read_text(encoding='utf-8'))['directions'] for c in d['concepts']]
    written={n['id'] for n in notes}
    planned={c['note_id'] for c in plans}
    review_path=ROOT/'editorial/reviews.json'
    reviews=json.loads(review_path.read_text(encoding='utf-8'))
    lengths=[len(n['body']) for n in notes]
    release_path=ROOT/'reports/release-validation.json'
    release=json.loads(release_path.read_text(encoding='utf-8')) if release_path.exists() else None
    release_current=release and release.get('note_count')==len(notes)
    test_path=ROOT/'reports/test-results.json'
    tests=json.loads(test_path.read_text(encoding='utf-8')) if test_path.exists() else None
    rep=result['repeats']
    rows='\n'.join(f'| {p["topic_id"]} | {p["count"]} | {p["bytes"]} |' for p in manifest['packs'])
    text=f'''# Проверка промежуточной библиотеки

Библиотека **не завершена**: {len(notes)} из 3200 заметок, осталось {progress['remaining']}. Заполнено {progress['completed_directions']} из 400 направлений, существующих наборов {len(manifest['packs'])} из 40. Следующая запись: `{progress['next_note_id']}`. Полная карта отсутствующих слотов — `progress.json`. Заглушек нет.

Библиотека перенесена из отдельного Internal-репозитория в отдельную ветку Draft PR основного репозитория. Изменения ограничены `note-library/`. Тексты не подключены к приложению; механизм доставки не реализован.

| Набор | Записей | Байт UTF-8 |
| --- | ---: | ---: |
{rows}

## Фактический автоматический результат

Команда из корня репозитория:

```text
python3 note-library/scripts/checkpoint.py
checkpoint: {len(notes)}/3200 notes; {len(manifest['packs'])}/40 packs; {progress['completed_directions']}/400 filled directions

python3 note-library/scripts/validate_library.py --checkpoint --json-report note-library/reports/validation.json
checkpoint: {'PASS' if result['ok'] else 'FAIL'}; notes={result['note_count']}; errors={len(result['errors'])}; completeness_issues={len(result['completeness'])}
exit {0 if result['ok'] else 1}
```

В промежуточном режиме допускаются только недостающие записи и наборы, прочие проверки остаются обязательными. JSON-отчёт содержит полный список замечаний.

- Дерево: 40 тем, по 5 подтем и по 2 направления, 400 конечных веток.
- Проверены типы, ссылки, принадлежность набору, постоянные идентификаторы и восемь слотов заполненных направлений.
- Манифест содержит реальные количества, байты и SHA-256; проверяется совпадение файлов и путей.
- Точных дублей тел: {len(rep['exact_bodies'])}; нормализованных: {len(rep['normalized_bodies'])}; совпадающих нормализованных заголовков: {len(rep['normalized_titles'])}.
- Близких пар: {len(rep['near_pairs'])}; общих фрагментов из 12 слов: {len(rep['long_fragments'])}; серий одинаковых начал: {len(rep['repeated_starts'])}.
- Структурных сигналов: {len(rep['structural_series'])}. Необработанных сигналов всех видов: {len(result['unresolved'])}.
- Диапазон длины тел: {min(lengths) if lengths else 0}–{max(lengths) if lengths else 0} символов.
- Планы: {len(plans)} замыслов; все написанные ID имеют план: {written <= planned}. Незаполненные планы не считаются готовыми заметками.
- Сохранённых содержательных решений по сигналам: {len(reviews)}. Их действительность валидатор проверяет по точному набору ID и хешам заголовков и тел.

Полный режим: {('PASS' if release['ok'] else 'FAIL') if release_current else 'актуальный запуск для этого количества отсутствует'}. {f"Ошибок: {len(release['errors'])}, замечаний неполноты: {len(release['completeness'])}." if release_current else ''} Успех промежуточного режима не означает наличие 3200 заметок.

## Тесты валидатора

{f"Последний зафиксированный запуск {tests['run_date']}: {tests['tests_run']} тестов, failures={tests['failures']}, errors={tests['errors']}, exit={tests['exit_code']}, {tests['result']}." if tests else 'Отдельный результат запуска тестов для этого продолжения пока не записан.'}

Команда: `python3 -m unittest discover -s note-library/tests -v`. Подробности — `reports/test-results.json`. Тесты структуры используют временную полную синтетическую фикстуру с изолированным сравнением текста; отдельные тесты проверяют реальный детектор дублей. Проверка фактической библиотеки использует настоящий детектор без подмен. Проверены также потеря силы решения после изменения текста и обязательность содержательного основания решения.

## Содержательная работа и ограничения

Замыслы записывались до текстов соответствующей темы. Тексты написаны отдельно, без автоматической перестановки слов, вставок и комбинаторного размножения. Сборка JSON добавляет только метаданные; checkpoint и этот отчёт не создают заметки.

При написании и редактуре рассматривались предмет, цель и ситуация. Это авторский просмотр, не независимая экспертиза. Подробности решений и изменения формы — `editorial/content-review.md` и `editorial/reviews.json`, если они созданы. Повторный набор текста ради другой пунктуации не является доказательством новой идеи. Совпадение количества предложений также не доказывает один замысел.

Низкое текстовое сходство не доказывает смысловую уникальность. Оригинальность относительно всех чужих текстов в интернете не проверялась поиском. Детектор авторства ИИ не используется; нераспознаваемость не заявляется. Стилевые эвристики могут пропустить шаблонную серию и могут отметить обычное совпадение формы.

Обязательный отдельный просмотр пар 6/7 (бюджет/покупки), 11/14 (путешествия/походы), 33/34 (рабочие дела/проекты), 20/21 (учёба/преподавание) пока не выполнен: этих наборов ещё нет. Содержательная проверка всех 3200 текстов невозможна до их создания.

## Продолжение

Начать с `{progress['next_note_id']}`, написать недостающие {progress['remaining']} текстов, проверять новые партии вместе со всеми предыдущими. После завершения выполнить полный режим, обновить финальные версии и отчёт в том же Draft PR. Не переводить PR в готовый к ревью и не сливать без отдельного согласования.
'''
    (ROOT/'reports/validation.md').write_text(text,encoding='utf-8')
    print('factual report rendered:',len(notes),'notes')


if __name__=='__main__':main()
