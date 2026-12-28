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

    /**
     * Настоящие пары id -> дата регистрации известных аккаунтов (середина месяца,
     * если точнее неизвестно) — 250 аккаунтов, 167 из них в 64-битном пространстве,
     * где статическая шкала выше была по большей части выдумана. Пары старше
     * табличных точек с теми же id и не двигаются сглаживанием (фиксированные якоря).
     */
    private static final long[] ANCHOR_PAIRS = {
            50L, 1384473600L, 3682227L, 1390891886L, 7292263L, 1392422400L, 25215399L, 1393344000L, 48090808L, 1402769829L, 56819867L, 1412096914L,
            61682931L, 1413458743L, 67887963L, 1420140343L, 83103846L, 1429549714L, 122225049L, 1439724343L, 135010916L, 1447150629L, 202697602L, 1460526171L,
            220214639L, 1467429943L, 273188989L, 1475753143L, 321982193L, 1487376000L, 332464668L, 1492214400L, 363919143L, 1494806400L, 410389898L, 1505433600L,
            441431908L, 1505433600L, 450622142L, 1509173486L, 490482145L, 1515464229L, 568226947L, 1524861257L, 588727173L, 1528638171L, 623206769L, 1539561600L,
            653566559L, 1539689143L, 672328924L, 1543721143L, 687609056L, 1542240000L, 698176971L, 1547000229L, 726176074L, 1552608000L, 783319560L, 1550188800L,
            811577867L, 1564041600L, 828150024L, 1561544229L, 857092075L, 1564551771L, 870859029L, 1563403886L, 880965992L, 1565827200L, 888965441L, 1563658971L,
            894121478L, 1569739886L, 912170327L, 1571607771L, 918527202L, 1576368000L, 935023808L, 1576121143L, 949543269L, 1571352686L, 959682329L, 1574516571L,
            977003511L, 1573776000L, 991718494L, 1579046400L, 1053882904L, 1579046400L, 1085742179L, 1585633371L, 1094855050L, 1584230400L, 1111237052L, 1586522057L,
            1117666817L, 1584740571L, 1123693953L, 1587525943L, 1164336274L, 1592672914L, 1195539788L, 1589500800L, 1209347459L, 1592179200L, 1241186742L, 1592179200L,
            1260789160L, 1597704686L, 1287074908L, 1594771200L, 1307744756L, 1600128000L, 1347952197L, 1600128000L, 1361724491L, 1597449600L, 1369641142L, 1600128000L,
            1388988012L, 1600498286L, 1411819412L, 1607990400L, 1425312851L, 1605398400L, 1446538457L, 1607990400L, 1482518046L, 1605645257L, 1501695726L, 1610541257L,
            1590482588L, 1610668800L, 1615344525L, 1615766400L, 1635309255L, 1613347200L, 1684950747L, 1613347200L, 1701354540L, 1618444800L, 1790223639L, 1618444800L,
            1807294869L, 1623715200L, 1891778572L, 1623715200L, 1908053913L, 1628985600L, 2013758116L, 1631664000L, 2022328847L, 1634132571L, 2027735706L, 1631664000L,
            2037940349L, 1631664000L, 2044581014L, 1634256000L, 2089075379L, 1634256000L, 2103331272L, 1636934400L, 2147437542L, 1638168686L, 5082124184L, 1639653943L,
            5109072068L, 1647302400L, 5293897665L, 1647302400L, 5298352055L, 1650709029L, 5308677352L, 1652572800L, 5386396518L, 1652572800L, 5406506743L, 1657843200L,
            5491591351L, 1657843200L, 5503636735L, 1660521600L, 5521914509L, 1657970743L, 5578255123L, 1657843200L, 5605431007L, 1665051429L, 5655066466L, 1665919543L,
            5666097626L, 1668342857L, 5750424493L, 1665792000L, 5767589662L, 1668470400L, 5785193037L, 1665792000L, 5806467082L, 1673740800L, 5975852252L, 1673740800L,
            6000100472L, 1681261714L, 6023298454L, 1679858743L, 6046977655L, 1686787200L, 6069341513L, 1684108800L, 6177432284L, 1685384229L, 6204996028L, 1682874514L,
            6290525411L, 1686910629L, 6315725393L, 1694736000L, 6370505095L, 1691547429L, 6377222811L, 1694353371L, 6401798370L, 1694736000L, 6410601428L, 1697328000L,
            6472485298L, 1697328000L, 6479588232L, 1701364114L, 6533669177L, 1695106286L, 6543119648L, 1698093257L, 6646162881L, 1696710857L, 6656032907L, 1699496229L,
            6686748104L, 1696834286L, 6708449831L, 1705276800L, 6819919500L, 1705276800L, 6828502572L, 1707572571L, 6836252837L, 1705276800L, 6880087114L, 1705276800L,
            6889580787L, 1707955200L, 6917626969L, 1704511543L, 6980595277L, 1705276800L, 6988292524L, 1710102857L, 7014140645L, 1715731200L, 7041129786L, 1717644343L,
            7046329001L, 1715731200L, 7070448583L, 1715731200L, 7083086365L, 1718409600L, 7093717665L, 1715731200L, 7136368795L, 1717257600L, 7171913575L, 1714743771L,
            7187312565L, 1715731200L, 7197004283L, 1720384457L, 7231812705L, 1726358400L, 7268251764L, 1723680000L, 7287029617L, 1727222400L, 7296155432L, 1723935086L,
            7315485739L, 1723680000L, 7334657964L, 1726979657L, 7348501757L, 1723680000L, 7391961072L, 1723680000L, 7406779114L, 1730373943L, 7425334170L, 1723680000L,
            7438773637L, 1726358400L, 7445945395L, 1723680000L, 7485741906L, 1723680000L, 7498442200L, 1729604571L, 7502635890L, 1736006400L, 7506858362L, 1737919543L,
            7514546127L, 1737026743L, 7531571838L, 1743272229L, 7542034517L, 1739577600L, 7564796160L, 1736899200L, 7574635485L, 1736899200L, 7587730152L, 1741996800L,
            7627947323L, 1743654857L, 7639433181L, 1739322514L, 7653413703L, 1745292343L, 7660094165L, 1743144686L, 7675027139L, 1744292571L, 7696786040L, 1739577600L,
            7723551670L, 1743144686L, 7731753866L, 1739577600L, 7762511811L, 1741420800L, 7767045524L, 1739413029L, 7771756802L, 1741651200L, 7777999870L, 1739668114L,
            7783879993L, 1742124343L, 7793241152L, 1741099886L, 7796306455L, 1745164800L, 7806344214L, 1747267200L, 7815059025L, 1741996800L, 7839868702L, 1740038400L,
            7858251276L, 1744675200L, 7882489217L, 1738047086L, 7896699448L, 1741881600L, 7950355757L, 1744292571L, 7958656820L, 1750686171L, 7974979186L, 1749945600L,
            7979131286L, 1752167314L, 7993258606L, 1749945600L, 8005395681L, 1752537600L, 8007378827L, 1750311771L, 8013420476L, 1749941486L, 8017657149L, 1755216000L,
            8031921509L, 1752537600L, 8040394028L, 1747267200L, 8052466357L, 1749945600L, 8106571572L, 1749945600L, 8118649766L, 1747267200L, 8127486002L, 1750933029L,
            8142865014L, 1751426743L, 8167851759L, 1749945600L, 8173113730L, 1747267200L, 8185534508L, 1748666057L, 8188340083L, 1751797029L, 8191806759L, 1751920457L,
            8200470555L, 1760486400L, 8215307749L, 1763164800L, 8226731869L, 1760486400L, 8237954904L, 1763164800L, 8258446836L, 1763164800L, 8262402921L, 1760486400L,
            8279873322L, 1760613943L, 8282724322L, 1762782171L, 8292828794L, 1760486400L, 8295966556L, 1763164800L, 8305128519L, 1763037257L, 8308256768L, 1760486400L,
            8315368835L, 1763164800L, 8322459744L, 1763037257L, 8325973793L, 1760486400L, 8337501977L, 1760486400L, 8342552426L, 1763164800L, 8348333044L, 1760486400L,
            8376288365L, 1760613943L, 8383725589L, 1763164800L, 8391623069L, 1760486400L, 8417475544L, 1760613943L, 8420138391L, 1763037257L, 8423423824L, 1760486400L,
            8435745736L, 1762654629L, 8437962531L, 1760486400L, 8464353252L, 1762654629L, 8467602744L, 1760486400L, 8482949009L, 1760486400L, 8485768845L, 1763164800L,
            8492784956L, 1760741486L, 8500164243L, 1765756800L, 8595704446L, 1765756800L, 8599316001L, 1771985829L, 8610688332L, 1775701029L, 8644275427L, 1776211200L,
            8651198211L, 1778679771L, 8685056524L, 1776211200L, 8755893345L, 1776211200L, 8799366869L, 1781481600L, 8881685267L, 1786369371L, 8890547807L, 1784073600L,
            8992933657L, 1784073600L, 8997560980L, 1785518836L, 8999436795L, 1789372800L, 9167961862L, 1792022400L,
    };

    private static final java.util.HashSet<Long> ANCHOR_ID_SET = new java.util.HashSet<>();

    static {
        for (int i = 0; i + 1 < ANCHOR_PAIRS.length; i += 2) {
            ANCHOR_ID_SET.add(ANCHOR_PAIRS[i]);
        }
    }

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
            if (fixed.contains(pts[i][0]) && !fixed.contains(pts[i - 1][0]) && pts[i][1] < pts[i - 1][1]) {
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
        if (exactMonths.size() > 8192) {
            exactMonths.clear();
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
            if (known.size() > 8192) {
                known.clear();
            }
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
            for (int i = 0; i + 1 < ANCHOR_PAIRS.length; i += 2) {
                byId.put(ANCHOR_PAIRS[i], ANCHOR_PAIRS[i + 1]); // настоящая пара старше табличной точки
                fixed.add(ANCHOR_PAIRS[i]);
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
        if (exactMonths.containsKey(id) || ANCHOR_ID_SET.contains(id)) {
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

    /** Русские месяцы в предложном падеже — после предлога «в» нужна именно эта форма. */
    private static final String[] RU_MONTHS_PREPOSITIONAL = {
            "январе", "феврале", "марте", "апреле", "мае", "июне",
            "июле", "августе", "сентябре", "октябре", "ноябре", "декабре"
    };

    private static boolean isRussianUi() {
        try {
            final Locale loc = LocaleController.getInstance().getCurrentLocale();
            final String lang = loc != null && loc.getLanguage() != null ? loc.getLanguage() : "";
            return "ru".equalsIgnoreCase(lang);
        } catch (Throwable ignore) {
            return false;
        }
    }

    /**
     * Дата для предложения с предлогом («создан в …»): по-русски — месяц в
     * предложном падеже с «года» («в мае 2024 года», а не «в мая 2024»),
     * в остальных локалях — обычная formatMonthYear.
     */
    public static String formatMonthYearIn(long unixtime) {
        if (unixtime <= 0) {
            return null;
        }
        if (isRussianUi()) {
            try {
                final Calendar c = Calendar.getInstance();
                c.setTimeInMillis(unixtime * 1000L);
                final String month = RU_MONTHS_PREPOSITIONAL[c.get(Calendar.MONTH)];
                return month.substring(0, 1).toUpperCase(Locale.getDefault()) + month.substring(1)
                        + " " + c.get(Calendar.YEAR) + " года";
            } catch (Throwable ignore) {}
        }
        return formatMonthYear(unixtime);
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
