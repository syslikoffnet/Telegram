#!/usr/bin/env python3
"""Docs guardian: code and documentation must not drift apart.

Checks:
- README mentions the key markers of recent features (link assistant platforms,
  seekbar styles, quotes with track title, AI, inline tools, WPM typing stats,
  delete-for-peer default, menu order, island trash in DMs).
- Every Pengram*.java file in the tree is named in the README "Исходники"
  section — new files must be documented in the same commit.
- Settings-search inventory counts in docs/pengram-search-coverage.md and
  docs/pengram-visual-editor-coverage.md match the generated
  PengramSearchIndex (regenerate: python3 scripts/gen-search-index.py).
- docs/ROADMAP.md and docs/EXTERA-MATRIX.md record the December 2026 batches.
"""
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[1]
FAILED = []


def read(*parts):
    return (ROOT.joinpath(*parts)).read_text(encoding="utf-8")


def check(name, ok, detail=""):
    if ok:
        print(f"PASS {name}")
    else:
        FAILED.append(name)
        print(f"FAIL {name} {detail}")


readme = read("README.md")
for marker in [
    "r2be.ru", "Rutube", "Reddit", "Яндекс Музыка", "60 минут",
    "Помощник ссылок", "Цитаты-картинки", "Исполнитель — Название",
    "Сегменты", "Градиент", "Пилюля", "пузырь",
    "Нейросети", "переводчик", "калькулятор", "валют",
    "скорость печати", "у собеседника» по умолчанию",
    "«Удалить» всегда выше", "автoудалением",
    "Уголок» аккаунтов", "147cb9331",
    "Диктовка и текст голосовых", "пакет 3 (одноразовые медиа",
    "подпись копии именем автора", "цепочку версий", "ответ на удалённое сообщение",
    "не накладываются на кнопки по краям", "возвращает к обычному списку",
]:
    check(f"readme marker: {marker}", marker in readme)

# every Pengram*.java stem must be documented in Исходники
missing = []
for java in sorted((ROOT / "TMessagesProj/src/main/java").rglob("Pengram*.java")):
    if java.stem not in readme:
        missing.append(java.stem)
check("all Pengram*.java documented in README", not missing,
      f"missing: {missing}")

# search inventory count must match the generated index
index = read("TMessagesProj/src/main/java/org/telegram/ui/PengramSearchIndex.java")
rows = len(re.findall(r"\{R\.string\.\w+,\s*PengramSettingsActivity\.SECTION_\w+", index))
check("search index rows counted", rows > 0, f"rows={rows}")
for doc in ["docs/pengram-search-coverage.md", "docs/pengram-visual-editor-coverage.md"]:
    check(f"{doc} count in sync ({rows})", str(rows) in read(doc))

roadmap = read("docs/ROADMAP.md")
check("roadmap records batch 2", "147cb9331" in roadmap)
extera = read("docs/EXTERA-MATRIX.md")
check("extera matrix records own fixes", "Собственные правки поверх матрицы" in extera)
contributing = read("CONTRIBUTING.md")
check("contributing reminds to update docs", "test-pengram-docs.py" in contributing)

if FAILED:
    print(f"\n{len(FAILED)} FAILED: {FAILED}")
    raise SystemExit(1)
print("\nALL DOCS CHECKS PASSED")
