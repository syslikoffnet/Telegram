#!/usr/bin/env python3
"""Жидкий курсор: красивый хвост пружиной-якорем + мгновенный отклик на тап.

1) Хвост: длина перемычки раньше считалась от мгновенной скорости головки
   с крошечным коэффициентом — на обычном наборе это пара пикселей, хвоста
   не было видно. Теперь якорь второй мягкой пружины гонится за головкой:
   отставание само пропорционально скорости, на реверсе перемычка
   переворачивается следом, в покое хвост сходится в ноль. Длина хвоста
   ограничена ползунком «жидкость»; при телепорте якорь садится в головку.
2) Тап: цикл кадров мог спать на отложенном «дыхании» каретки, а schedule()
   из draw() упирался в уже висящий пост — курсор полз к новому месту с
   задержкой до полусекунды. wake() отменяет отложенный кадр и постит
   немедленный VSync; draw() будит цикл им, когда курсор в движении.
"""

from pathlib import Path

root = Path(__file__).resolve().parent.parent
fx = (root / 'TMessagesProj/src/main/java/org/telegram/ui/Components/PengramTypingEffects.java').read_text()

# --- 1. хвост пружиной-якорем --------------------------------------------------
assert 'float tailX, tailY;' in fx
assert 'float tailVelX, tailVelY;' in fx
assert 'omegaTail * omegaTail * (tailX - cursorX)' in fx
assert 'Math.max(10f, Math.min(30f, 9f + liquidScaleNow * 0.5f))' in fx
assert 'final float maxSpanNow = dp(5f + liquidScaleNow * 1.4f);' in fx
assert 'snapTailToHead();' in fx and fx.count('snapTailToHead();') >= 3
assert 'private void snapTailToHead()' in fx
# старая формула длины от скорости убрана из отрисовки
assert 'velSpeed * 0.012f' not in fx
assert 'final float tx = tailX;' in fx
assert 'final float tyCenter = tailY;' in fx
# цикл кадров живёт, пока хвост не догнал головку
assert 'Math.hypot(tailX - cursorX, tailY - headCY) > 0.6f' in fx

# --- 2. тап будит цикл немедленно ------------------------------------------------
assert 'void wake()' in fx
assert 'edit.removeCallbacks(this);' in fx
wake_at = fx.index('void wake()')
draw_at = fx.index('isCursorMoving() || !glyphs.isEmpty()')
assert draw_at > wake_at  # draw() пользуется wake()
assert 'wake();' in fx[draw_at:draw_at + 400]

print('cursor-tail: OK')
