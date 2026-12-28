#!/usr/bin/env python3
"""Registration-date estimate: own table anchors, monotonic smoothing,
server-provided exact month priority, and upper-bound hooks."""
from pathlib import Path
import re
import datetime

root = Path(__file__).resolve().parents[1]
java = root / 'TMessagesProj/src/main/java/org/telegram'
reg = (java / 'messenger/PengramRegDate.java').read_text()
storage = (java / 'messenger/MessagesStorage.java').read_text()
controller = (java / 'messenger/MessagesController.java').read_text()

# 1. known id -> month anchors present in the raw table
for anchor, ymd in ((101260938, 1425168000), (148670295, 1451606400),
                    (222021233, 1464739200), (278941742, 1472688000)):
    assert f"{{{anchor}L," in reg and f"{ymd}L" in reg, anchor
    assert datetime.datetime.utcfromtimestamp(ymd).strftime('%Y-%m-%d') == {
        101260938: '2015-03-01', 148670295: '2016-01-01',
        222021233: '2016-06-01', 278941742: '2016-09-01'}[anchor]

# 2. table smoothed to non-decreasing dates; anchors are never moved
raw = reg.split('POINTS_RAW = {', 1)[1].split('};', 1)[0]
pts = [[int(a), int(b)] for a, b in re.findall(r'\{(\d+)L,\s*(\d+)L\}', raw)]
fixed = {101260938, 148670295, 222021233, 278941742}
assert 'private static final long[][] POINTS = smooth(POINTS_RAW);' in reg
p = [list(x) for x in pts]
for i in range(len(p) - 2, -1, -1):
    if p[i][0] not in fixed and p[i][1] > p[i + 1][1]:
        p[i][1] = p[i + 1][1]
for i in range(1, len(p)):
    if p[i][0] not in fixed and p[i][1] < p[i - 1][1]:
        p[i][1] = p[i - 1][1]
    if p[i][0] in fixed and p[i][1] < p[i - 1][1]:
        p[i - 1][1] = p[i][1]
assert all(p[i][1] <= p[i + 1][1] for i in range(len(p) - 1)), 'dates must not decrease with id'
orig = {a: b for a, b in pts}
for anchor in fixed:
    assert dict((x[0], x[1]) for x in p)[anchor] == orig[anchor], f'anchor moved: {anchor}'
assert '1664582400L' in reg.split('POINTS = smooth')[0]  # 5B point still in raw table

# 3. exact month from server wins over the table and reports a tight corridor
assert 'public static void noteExactMonth(long userId, String registrationMonth)' in reg
assert 'public static long exactMonthStart(long userId)' in reg
assert 'final long exact = exactMonthStart(userId);' in reg
assert 'if (exactMonthStart(userId) > 0)' in reg and 'return 16;' in reg
assert 'PengramRegDate.noteExactMonth(info.user != null ? info.user.id : info.id, info.settings.registration_month)' in storage

# 4. earliest profile photo is an upper bound (earliest message one already existed)
assert 'PengramRegDate.noteNotLaterThan(dialogId, photo.date)' in controller
assert 'public static void noteNotLaterThan(long userId, long unixtime)' in reg
assert 'exactMonths.size() > 8192' in reg and 'known.size() > 8192' in reg  # caches capped, not unbounded

print('Pengram registration date (anchors, monotonic table, exact server month, bounds): OK')
