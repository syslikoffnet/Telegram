package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Приблизительная дата регистрации аккаунта по его ID.
 * ID в Telegram выдаются последовательно, поэтому по опорным точкам
 * (id -> дата) можно интерполировать момент регистрации. Результат всегда
 * приблизительный, поэтому в UI показывается со знаком «≈».
 */
public class PengramRegDate {

    /**
     * Опорные точки {id, unixtime} — сырые. Реальная таблица {@link #POINTS}
     * получается из них сглаживанием в монотонную по id (см. {@link #smooth}).
     * Отмеченные «известная пара» точки — проверенные соответствия id→месяц,
     * их сглаживание не двигает. Точность подсказывает не таблица, а месяц от
     * самого Telegram (см. {@link #noteExactMonth}): он всегда главнее оценки.
     */
    private static final long[][] POINTS_RAW = {
            {1L,            1376438400L}, // 2013-08-14
            {1000000L,      1383264000L}, // 2013-11-01
            {2000000L,      1385856000L}, // 2013-12-01
            {5000000L,      1388534400L}, // 2014-01-01
            {10000000L,     1393632000L}, // 2014-03-01
            {20000000L,     1401580800L}, // 2014-06-01
            {30000000L,     1409529600L}, // 2014-09-01
            {50000000L,     1417392000L}, // 2014-12-01
            {70000000L,     1430438400L}, // 2015-05-01
            {90000000L,     1443657600L}, // 2015-10-01
            {100000000L,    1451606400L}, // 2016-01-01
            {101260938L,    1425168000L}, // 2015-03-01 (известная пара)
            {120000000L,    1464739200L}, // 2016-06-01
            {140000000L,    1477958400L}, // 2016-11-01
            {148670295L,    1451606400L}, // 2016-01-01 (известная пара)
            {150000000L,    1485907200L}, // 2017-02-01
            {180000000L,    1493596800L}, // 2017-05-01
            {200000000L,    1498867200L}, // 2017-07-01
            {222021233L,    1464739200L}, // 2016-06-01 (известная пара)
            {230000000L,    1504224000L}, // 2017-09-01
            {250000000L,    1506816000L}, // 2017-10-01
            {278941742L,    1472688000L}, // 2016-09-01 (известная пара)
            {280000000L,    1512086400L}, // 2017-12-01
            {300000000L,    1514764800L}, // 2018-01-01
            {350000000L,    1522540800L}, // 2018-04-01
            {400000000L,    1530403200L}, // 2018-07-01
            {450000000L,    1538352000L}, // 2018-10-01
            {500000000L,    1546300800L}, // 2019-01-01
            {550000000L,    1554076800L}, // 2019-04-01
            {600000000L,    1561939200L}, // 2019-07-01
            {650000000L,    1569888000L}, // 2019-10-01
            {700000000L,    1577836800L}, // 2020-01-01
            {750000000L,    1585699200L}, // 2020-04-01
            {800000000L,    1593561600L}, // 2020-07-01
            {850000000L,    1601510400L}, // 2020-10-01
            {900000000L,    1606780800L}, // 2020-12-01
            {1000000000L,   1614556800L}, // 2021-03-01
            {1100000000L,   1622505600L}, // 2021-06-01
            {1200000000L,   1630454400L}, // 2021-09-01
            {1300000000L,   1638316800L}, // 2021-12-01
            {1400000000L,   1643673600L}, // 2022-02-01
            {1500000000L,   1651363200L}, // 2022-05-01
            {1600000000L,   1659312000L}, // 2022-08-01
            {1700000000L,   1667260800L}, // 2022-11-01
            {1800000000L,   1672531200L}, // 2023-01-01
            {1900000000L,   1680307200L}, // 2023-04-01
            {2000000000L,   1688169600L}, // 2023-07-01
            // ---- новое 64-битное пространство ----
            // Telegram перешёл на 64-битные user ID осенью 2021-го, а не в
            // 2022-м: id 5 015 082 244 — это ноябрь 2021-го (ayuGram показывает
            // 30 ноября 2021, datereg — декабрь 2021 как регистрацию и
            // 29.10.2023 как первое появление). Старая шкала давала для него
            // октябрь 2022-го. Ниже — плотные опорные точки по публичным
            // таблицам (ayuGram/datereg): старт шкалы в октябре 2021-го, якорь
            // 5 015 082 244 -> 2021-11-30 закреплён в FIXED_POINTS, дальше
            // шкала ровнее — но коридор неопределенности по-прежнему учит
            // показывать месяц только там, где точки близко.
            {5000000000L,   1633046400L}, // 2021-10-01
            {5015082244L,   1638230400L}, // 2021-11-30 (известная пара: ayuGram/datereg)
            {5050000000L,   1646179200L}, // 2022-03-01
            {5100000000L,   1654041600L}, // 2022-06-01
            {5200000000L,   1664582400L}, // 2022-10-01
            {5300000000L,   1672531200L}, // 2023-01-01
            {5400000000L,   1680307200L}, // 2023-04-01
            {5500000000L,   1688169600L}, // 2023-07-01
            {5600000000L,   1696118400L}, // 2023-10-01
            {5750000000L,   1709251200L}, // 2024-03-01
            {5900000000L,   1719792000L}, // 2024-07-01
            {6000000000L,   1730419200L}, // 2024-11-01
            {6200000000L,   1740787200L}, // 2025-03-01
            {6400000000L,   1748736000L}, // 2025-06-01
            {6600000000L,   1756684800L}, // 2025-09-01
            {6800000000L,   1767225600L}, // 2026-01-01
            {7000000000L,   1775001600L}, // 2026-04-01
            {7200000000L,   1782864000L}, // 2026-07-01
            {7400000000L,   1790812800L}, // 2026-10-01
            {7600000000L,   1798761600L}, // 2027-01-01
            {8000000000L,   1814486400L}, // 2027-07-01
            {8500000000L,   1835443200L}, // 2028-03-01
            {9000000000L,   1856995200L}, // 2028-11-01
            {9500000000L,   1878547200L}, // 2029-07-01
            {10000000000L,  1901232000L}, // 2030-04-01
    };


    /**
     * Таблица обязана быть монотонной по id: более новый id не может оказаться
     * зарегистрированным раньше старого. Известные пары (якоря) не двигаем —
     * под них подтягиваются только соседние табличные точки: сначала обратным
     * проходом более ранние не могут оказаться позже следующей точки, затем
     * прямым — более поздние не могут оказаться раньше предыдущей.
     */
    private static final long[] FIXED_POINTS = {101260938L, 148670295L, 222021233L, 278941742L, 5015082244L};

    private static final long[][] POINTS = smooth(POINTS_RAW);

    private static long[][] smooth(long[][] src) {
        final java.util.HashSet<Long> fixed = new java.util.HashSet<>();
        for (long id : FIXED_POINTS) {
            fixed.add(id);
        }
        return smoothWithFixed(src, fixed);
    }

    private static long[][] smoothWithFixed(long[][] src, java.util.HashSet<Long> fixed) {
        final long[][] pts = new long[src.length][];
        for (int i = 0; i < src.length; i++) {
            pts[i] = new long[]{src[i][0], src[i][1]};
        }
        for (int i = pts.length - 2; i >= 0; i--) {
            if (!fixed.contains(pts[i][0]) && pts[i][1] > pts[i + 1][1]) {
                pts[i][1] = pts[i + 1][1];
            }
        }
        for (int i = 1; i < pts.length; i++) {
            if (!fixed.contains(pts[i][0]) && pts[i][1] < pts[i - 1][1]) {
                pts[i][1] = pts[i - 1][1];
            }
            if (fixed.contains(pts[i][0]) && pts[i][1] < pts[i - 1][1]) {
                // якорь не двигаем; предыдущая точка уже ограничена обратным проходом,
                // сюда попадаем только из-за цепочки подъёмов — опускаем её до якоря
                pts[i - 1][1] = pts[i][1];
            }
        }
        return pts;
    }

    /** граница, с которой начинается «новая» шкала id */
    private static final long NEW_SPACE = 5000000000L;

    /** внешние уточнения: реальные пары id -> дата, если мы их где-то узнали */
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> known = new java.util.concurrent.ConcurrentHashMap<>();


    // ---- точный месяц регистрации от самого Telegram (TL_userFull.registration_month) ----

    /** месяц первого числа в локальной зоне; 0 — точного месяца нет */
    private static final java.util.concurrent.ConcurrentHashMap<Long, String> exactMonths = new java.util.concurrent.ConcurrentHashMap<>();

    private static SharedPreferences regDatePrefs() {
        if (ApplicationLoader.applicationContext == null) {
            return null;
        }
        return ApplicationLoader.applicationContext.getSharedPreferences("pengram_regdate", Context.MODE_PRIVATE);
    }

    /**
     * Запомнить месяц регистрации, присланный сервером (формат «2021-03»).
     * Месяц от Telegram точнее любой таблицы: он старше оценки на две головы,
     * поэтому оценка по id для этого пользователя больше не используется.
     */
    public static void noteExactMonth(long userId, String registrationMonth) {
        if (userId <= 0 || registrationMonth == null) {
            return;
        }
        final String ym = registrationMonth.trim();
        if (ym.length() < 7 || ym.charAt(4) != '-') {
            return;
        }
        final int year;
        final int month;
        try {
            year = Integer.parseInt(ym.substring(0, 4));
            month = Integer.parseInt(ym.substring(5, 7));
        } catch (Throwable ignore) {
            return;
        }
        if (month < 1 || month > 12 || year < 2013 || year > 2100) {
            return;
        }
        final String value = ym.substring(0, 7);
        if (value.equals(exactMonths.get(userId))) {
            return;
        }
        exactMonths.put(userId, value);
        estimateCache.remove(userId);
        mergedDirty = true; // точная пара — новый якорь калибровки для всех остальных
        try {
            final SharedPreferences prefs = regDatePrefs();
            if (prefs != null) {
                prefs.edit().putString("rm_" + userId, value).apply();
            }
        } catch (Throwable ignore) {
        }
    }

    /** начало точного месяца в локальной зоне или 0, если месяца нет */
    public static long exactMonthStart(long userId) {
        if (userId <= 0) {
            return 0;
        }
        String ym = exactMonths.get(userId);
        if (ym == null) {
            try {
                final SharedPreferences prefs = regDatePrefs();
                if (prefs != null) {
                    ym = prefs.getString("rm_" + userId, null);
                    if (ym != null) {
                        exactMonths.put(userId, ym);
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        if (ym == null || ym.length() < 7) {
            return 0;
        }
        try {
            final int year = Integer.parseInt(ym.substring(0, 4));
            final int month = Integer.parseInt(ym.substring(5, 7));
            if (month < 1 || month > 12) {
                return 0;
            }
            final Calendar c = Calendar.getInstance();
            c.set(Calendar.YEAR, year);
            c.set(Calendar.MONTH, month - 1);
            c.set(Calendar.DAY_OF_MONTH, 1);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c.getTimeInMillis() / 1000L;
        } catch (Throwable ignore) {
            return 0;
        }
    }

    /**
     * Сообщить точно известную дату для конкретного id (например, дату первого
     * сообщения человека — зарегистрировался он заведомо не позже).
     * Оценка после этого никогда не окажется позже этой даты.
     */
    public static void noteNotLaterThan(long userId, long unixtime) {
        if (userId <= 0 || unixtime <= 1376438400L || unixtime > System.currentTimeMillis() / 1000L) {
            return;
        }
        final Long old = known.get(userId);
        if (old == null || unixtime < old) {
            known.put(userId, unixtime);
            estimateCache.remove(userId);
        }
    }

    /**
     * Кэш оценок. Оценка зависит только от id и от уточнений в {@link #known},
     * а запрашивается по нескольку раз на один и тот же профиль (строка ID,
     * строка даты, подпись под именем) — считать её каждый раз незачем.
     */
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> estimateCache = new java.util.concurrent.ConcurrentHashMap<>();

    /** @return примерный unixtime регистрации или 0, если оценить нельзя */
    public static long estimate(long userId) {
        if (userId <= 0) {
            return 0;
        }
        final Long cached = estimateCache.get(userId);
        if (cached != null) {
            return cached;
        }
        final long exact = exactMonthStart(userId);
        if (exact > 0) {
            // месяц от Telegram: таблица и верхние границы ему не указ
            final long nowExact = System.currentTimeMillis() / 1000L;
            final long resultExact = Math.min(exact, nowExact);
            estimateCache.put(userId, resultExact);
            return resultExact;
        }
        long value = interpolate(userId);
        if (value <= 0) {
            return 0;
        }
        // факты важнее таблицы: если человек уже писал до нашей оценки — оценка неверна
        final Long upper = known.get(userId);
        if (upper != null && upper < value) {
            value = upper;
        }
        final long now = System.currentTimeMillis() / 1000L;
        final long result = Math.min(value, now);
        if (value < now - 3600L) {
            // оценку в будущем не кэшируем: она «созреет» вместе со временем
            if (estimateCache.size() > 512) {
                estimateCache.clear();   // профили листают долго — кэш не растёт бесконечно
            }
            estimateCache.put(userId, result);
        }
        return result;
    }

    // ---- самообучающаяся калибровка -------------------------------------------------
    // Точный месяц от Telegram известен для каждого когда-либо открытого профиля.
    // Эти пары (id -> середина месяца) — настоящие якоря: когда их много, интерполяция
    // между ближайшими настоящими якорями куда точнее выдуманной табличной шкалы,
    // особенно в 64-битном пространстве, где статических якорей почти нет.
    // Таблица пересобирается лениво, как только появляется новая точная пара.

    private static volatile long[][] mergedCache;
    private static volatile boolean mergedDirty = true;
    private static volatile int mergedFirstNew = -1;

    private static long monthMid(String ym) {
        try {
            final int year = Integer.parseInt(ym.substring(0, 4));
            final int month = Integer.parseInt(ym.substring(5, 7));
            if (month < 1 || month > 12) {
                return 0;
            }
            final Calendar c = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
            c.clear();
            c.set(Calendar.YEAR, year);
            c.set(Calendar.MONTH, month - 1);
            c.set(Calendar.DAY_OF_MONTH, 1);
            final long start = c.getTimeInMillis() / 1000L;
            c.add(Calendar.MONTH, 1);
            final long end = c.getTimeInMillis() / 1000L;
            return start + (end - start) / 2;
        } catch (Throwable ignore) {
            return 0;
        }
    }

    private static long[][] mergedPoints() {
        final long[][] cached = mergedCache;
        if (cached != null && !mergedDirty) {
            return cached;
        }
        synchronized (PengramRegDate.class) {
            if (mergedCache != null && !mergedDirty) {
                return mergedCache;
            }
            // подтянуть сохранённые месяцы, ещё не загруженные в память
            try {
                final SharedPreferences prefs = regDatePrefs();
                if (prefs != null) {
                    for (java.util.Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                        if (e.getKey().startsWith("rm_") && e.getValue() instanceof String) {
                            try {
                                final long id = Long.parseLong(e.getKey().substring(3));
                                exactMonths.putIfAbsent(id, (String) e.getValue());
                            } catch (Throwable ignore) {
                            }
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
            final java.util.TreeMap<Long, Long> byId = new java.util.TreeMap<>();
            for (long[] pt : POINTS) {
                byId.put(pt[0], pt[1]);
            }
            final java.util.HashSet<Long> fixed = new java.util.HashSet<>();
            for (long id : FIXED_POINTS) {
                fixed.add(id);
            }
            for (java.util.Map.Entry<Long, String> e : exactMonths.entrySet()) {
                final long mid = monthMid(e.getValue());
                if (mid > 0) {
                    byId.put(e.getKey(), mid); // точная пара старше табличной точки с тем же id
                    fixed.add(e.getKey());
                }
            }
            final long[][] src = new long[byId.size()][];
            int i = 0;
            int firstNew = byId.size();
            for (java.util.Map.Entry<Long, Long> e : byId.entrySet()) {
                src[i] = new long[]{e.getKey(), e.getValue()};
                if (firstNew == byId.size() && e.getKey() >= NEW_SPACE) {
                    firstNew = i;
                }
                i++;
            }
            mergedCache = smoothWithFixed(src, fixed);
            mergedFirstNew = firstNew;
            mergedDirty = false;
            estimateCache.clear(); // калибровка изменила шкалу — старые оценки протухли
            return mergedCache;
        }
    }

    private static boolean isRealAnchor(long id) {
        if (exactMonths.containsKey(id)) {
            return true;
        }
        for (long fixedId : FIXED_POINTS) {
            if (fixedId == id) {
                return true;
            }
        }
        return false;
    }

    /** ядро: кусочно-линейная интерполяция по слитой (статика + точные пары) таблице */
    private static long interpolate(long userId) {
        final long[][] pts = mergedPoints();
        final boolean newSpace = userId >= NEW_SPACE;
        final int from = newSpace ? mergedFirstNew : 0;
        final int to = newSpace ? pts.length : mergedFirstNew;
        if (to - from < 2) {
            return 0;
        }
        if (userId <= pts[from][0]) {
            return pts[from][1];
        }
        if (userId >= pts[to - 1][0]) {
            // за последней точкой продолжаем тем же темпом, каким шли в конце
            final long[] a = pts[to - 2];
            final long[] b = pts[to - 1];
            final double speed = (double) (b[1] - a[1]) / (double) (b[0] - a[0]);
            return (long) (b[1] + (userId - b[0]) * speed);
        }
        // двоичный поиск отрезка
        int lo = from, hi = to - 1;
        while (hi - lo > 1) {
            final int mid = (lo + hi) >>> 1;
            if (pts[mid][0] <= userId) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        final long[] prev = pts[lo];
        final long[] next = pts[hi];
        final double k = (double) (userId - prev[0]) / (double) (next[0] - prev[0]);
        return (long) (prev[1] + k * (next[1] - prev[1]));
    }

    /**
     * Насколько широк «коридор» вокруг оценки, в днях.
     * Чем дальше друг от друга опорные точки вокруг id, тем честнее показывать
     * только год, а не месяц.
     */
    public static int uncertaintyDays(long userId) {
        if (userId <= 0) {
            return Integer.MAX_VALUE;
        }
        if (exactMonthStart(userId) > 0) {
            // месяц известен точно — коридор полмесяца, формат месяц+год уместен
            return 16;
        }
        final long[][] pts = mergedPoints();
        final boolean newSpace = userId >= NEW_SPACE;
        final int from = newSpace ? mergedFirstNew : 0;
        final int to = newSpace ? pts.length : mergedFirstNew;
        if (to - from < 2) {
            return Integer.MAX_VALUE;
        }
        if (userId >= pts[to - 1][0]) {
            // за таблицей точность падает тем сильнее, чем дальше ушли
            return 365;
        }
        int lo = from, hi = to - 1;
        while (hi - lo > 1) {
            final int mid = (lo + hi) >>> 1;
            if (pts[mid][0] <= userId) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        // Pengram: коридор честнее считать от настоящих якорей (точные месяцы
        // сервера и закреплённые пары), а не от выдуманных табличных точек:
        // между двумя настоящими якорями ошибка не больше половины их разброса
        int prevReal = -1;
        for (int i = lo; i >= from; i--) {
            if (isRealAnchor(pts[i][0])) {
                prevReal = i;
                break;
            }
        }
        int nextReal = -1;
        for (int i = hi; i < to; i++) {
            if (isRealAnchor(pts[i][0])) {
                nextReal = i;
                break;
            }
        }
        if (prevReal >= 0 && nextReal >= 0) {
            final long spanDays = (pts[nextReal][1] - pts[prevReal][1]) / (24 * 3600);
            return (int) Math.max(16, Math.min(365L, spanDays / 2));
        }
        return (int) Math.max(31, (pts[hi][1] - pts[lo][1]) / (24 * 3600) / 2);
    }

    /** Оценка в виде коридора: {не раньше, не позже}. */
    public static long[] estimateRange(long userId) {
        final long value = estimate(userId);
        if (value <= 0) {
            return null;
        }
        final long half = (long) uncertaintyDays(userId) * 24 * 3600;
        final long now = System.currentTimeMillis() / 1000L;
        return new long[]{Math.max(1376438400L, value - half), Math.min(now, value + half)};
    }

    /**
     * Дата в том виде, за который не стыдно: месяц и год, если точность это позволяет,
     * иначе только год.
     */
    public static String formatSmart(long unixtime, long userId) {
        if (unixtime <= 0) {
            return null;
        }
        return uncertaintyDays(userId) <= 100 ? formatMonthYear(unixtime) : formatYearOnly(unixtime);
    }

    public static String formatYearOnly(long unixtime) {
        if (unixtime <= 0) return null;
        try {
            final Calendar c = Calendar.getInstance();
            c.setTimeInMillis(unixtime * 1000L);
            return String.valueOf(c.get(Calendar.YEAR));
        } catch (Throwable e) {
            return null;
        }
    }

    public static String formatDate(long unixtime) {
        if (unixtime <= 0) return null;
        try {
            return LocaleController.getInstance().getFormatterYear().format(new Date(unixtime * 1000L));
        } catch (Throwable e) {
            return null;
        }
    }

    public static String formatMonthYear(long unixtime) {
        if (unixtime <= 0) return null;
        try {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(unixtime * 1000L);
            String month = LocaleController.getInstance().getFormatterMonthYear().format(c.getTime());
            if (month != null && month.length() > 0) {
                return month.substring(0, 1).toUpperCase(Locale.getDefault()) + month.substring(1);
            }
        } catch (Throwable ignore) {}
        return formatDate(unixtime);
    }

    /** «3 года 2 месяца» */
    public static String formatAge(long unixtime) {
        if (unixtime <= 0) return null;
        long now = System.currentTimeMillis() / 1000L;
        long diff = Math.max(0, now - unixtime);
        int years = (int) (diff / (365L * 24 * 3600));
        int months = (int) ((diff % (365L * 24 * 3600)) / (30L * 24 * 3600));
        StringBuilder sb = new StringBuilder();
        if (years > 0) {
            sb.append(LocaleController.formatPluralString("Years", years));
        }
        if (months > 0) {
            if (sb.length() > 0) sb.append(" ");
            sb.append(LocaleController.formatPluralString("Months", months));
        }
        if (sb.length() == 0) {
            sb.append(LocaleController.formatPluralString("Days", (int) (diff / (24 * 3600))));
        }
        return sb.toString();
    }

    /** человекочитаемое расположение дата-центра: «DC 5, Singapore, SG» */
    public static String formatDc(int dcId) {
        if (dcId <= 0) {
            return null;
        }
        final String city;
        final String country;
        switch (dcId) {
            case 1: city = "Miami"; country = "US"; break;
            case 2: city = "Amsterdam"; country = "NL"; break;
            case 3: city = "Miami"; country = "US"; break;
            case 4: city = "Amsterdam"; country = "NL"; break;
            case 5: city = "Singapore"; country = "SG"; break;
            default: return "DC " + dcId;
        }
        return "DC " + dcId + ", " + city + ", " + country;
    }
}
