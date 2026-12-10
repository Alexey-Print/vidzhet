package ru.alexey.vidzhet;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.view.View;
import android.widget.RemoteViews;
import java.util.Calendar;

public class ClockWidget extends AppWidgetProvider {
    static final String ACTION_MIDNIGHT = "ru.alexey.vidzhet.MIDNIGHT";
    static final int[] CELLS = new int[42];
    static final int[] ROWS = {R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5};
    static final int[] HDR = {R.id.h0, R.id.h1, R.id.h2, R.id.h3, R.id.h4, R.id.h5, R.id.h6};
    static {
        int[] c = {R.id.c0,R.id.c1,R.id.c2,R.id.c3,R.id.c4,R.id.c5,R.id.c6,R.id.c7,R.id.c8,R.id.c9,
            R.id.c10,R.id.c11,R.id.c12,R.id.c13,R.id.c14,R.id.c15,R.id.c16,R.id.c17,R.id.c18,R.id.c19,
            R.id.c20,R.id.c21,R.id.c22,R.id.c23,R.id.c24,R.id.c25,R.id.c26,R.id.c27,R.id.c28,R.id.c29,
            R.id.c30,R.id.c31,R.id.c32,R.id.c33,R.id.c34,R.id.c35,R.id.c36,R.id.c37,R.id.c38,R.id.c39,
            R.id.c40,R.id.c41};
        System.arraycopy(c, 0, CELLS, 0, 42);
    }

    // настройки
    static final String P = "nastroiki";
    static int time(SharedPreferences p)    { return p.getInt("time", 4); }
    static int today(SharedPreferences p)   { return p.getInt("today", 4); }
    static int weekend(SharedPreferences p) { return p.getInt("weekend", 1); }
    static int second(SharedPreferences p)  { return p.getInt("second", 0); }
    static boolean showSec(SharedPreferences p) { return p.getBoolean("showSec", true); }
    static boolean showCake(SharedPreferences p) { return p.getBoolean("showCake", true); }
    static int date(SharedPreferences p)    { return p.getInt("date", 10); }
    static int wday(SharedPreferences p)    { return p.getInt("wday", 11); }
    // вид циферблата: 0 — чёрточки, 1 — чёрточки и цифры, 2 — крупные цифры
    static int dialStyle(SharedPreferences p) { return p.getInt("dial", p.getBoolean("nums", false) ? 1 : 0); }
    static int dialColor(SharedPreferences p) { return p.getInt("dialc", time(p)); }
    static int handColor(SharedPreferences p) { return p.getInt("handc", 10); }
    static int alpha(SharedPreferences p)   { return p.getInt("alpha", 100); }

    // 0 = both, 1 = calendar, 2 = clock. Legacy defaults stay unchanged.
    static int mode(SharedPreferences p) { return Math.max(0, Math.min(2, p.getInt("widgetMode", 0))); }
    static int size(SharedPreferences p, String key) { return Math.max(60, Math.min(140, p.getInt(key, 100))); }
    static boolean original(SharedPreferences p) { return mode(p) == 0 && size(p, "calendarSize") == 100 && size(p, "clockSize") == 100; }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle options) {
        super.onAppWidgetOptionsChanged(c, m, id, options);
        m.updateAppWidget(id, buildForOptions(c, options));
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        updateAll(c);
        scheduleMidnight(c);

    }
    @Override public void onEnabled(Context c) { scheduleMidnight(c); }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (ACTION_MIDNIGHT.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_DATE_CHANGED.equals(a)
                || Intent.ACTION_LOCALE_CHANGED.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            updateAll(c);
            scheduleMidnight(c);
            Reminders.schedule(c);
            // обновления — раз в неделю (и при открытии настроек)
            SharedPreferences up = c.getSharedPreferences(P, Context.MODE_PRIVATE);
            long nowMs = System.currentTimeMillis();
            boolean weekPassed = nowMs - up.getLong("lastCheck", 0) > 7L * 24 * 3600_000L;
            if (weekPassed && (ACTION_MIDNIGHT.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a))) {
                up.edit().putLong("lastCheck", nowMs).apply();
                final PendingResult pr = goAsync();
                final Context app = c.getApplicationContext();
                new Thread(() -> { try { if (Updater.check(app, true)) updateAll(app); } finally { pr.finish(); } }).start();
            }
        }
    }

    static void scheduleMidnight(Context c) {
        Calendar n = Calendar.getInstance();
        n.add(Calendar.DAY_OF_MONTH, 1);
        n.set(Calendar.HOUR_OF_DAY, 0); n.set(Calendar.MINUTE, 0);
        n.set(Calendar.SECOND, 5); n.set(Calendar.MILLISECOND, 0);
        Intent i = new Intent(c, ClockWidget.class).setAction(ACTION_MIDNIGHT);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.set(AlarmManager.RTC, n.getTimeInMillis(), pi);
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, ClockWidget.class));
        for (int id : ids) m.updateAppWidget(id, buildForOptions(c, m.getAppWidgetOptions(id)));
        try { BirthdayCountdownWidget.refreshAll(c); }
        catch (RuntimeException e) { android.util.Log.w("ClockWidget", "Birthday widget refresh failed", e); }
    }

    static RemoteViews buildForOptions(Context c, android.os.Bundle opts) {
        SharedPreferences p = c.getSharedPreferences(P, Context.MODE_PRIVATE);
        if (android.os.Build.VERSION.SDK_INT >= 31) {
        java.util.ArrayList<android.util.SizeF> sizes = opts.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
        if (sizes != null && !sizes.isEmpty() && sizes.size() <= 4) {
            java.util.Map<android.util.SizeF, RemoteViews> variants = new java.util.LinkedHashMap<>();
            for (android.util.SizeF s : sizes) {
                if (s != null && s.getWidth() > 0 && s.getHeight() > 0)
                    variants.put(s, build(c, s.getWidth(), s.getHeight()));
            }
            if (!variants.isEmpty()) return new RemoteViews(variants);
        }
        }
        float pw = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300);
        float ph = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 150);
        float lw = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, (int) pw);
        float lh = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, (int) ph);
        return new RemoteViews(build(c, lw, lh), build(c, pw, ph));
    }

    static RemoteViews build(Context c) {
        return build(c, c.getResources().getDisplayMetrics().widthPixels /
                c.getResources().getDisplayMetrics().density - 24, 150);
    }

    static RemoteViews build(Context c, float width, float height) {
        SharedPreferences p = c.getSharedPreferences(P, Context.MODE_PRIVATE);
        boolean sized = !original(p) || width < 260 || height < 150 * Math.max(1f, c.getResources().getConfiguration().fontScale);
        boolean modern = android.os.Build.VERSION.SDK_INT >= 31;
        RemoteViews v = new RemoteViews(c.getPackageName(), modern ? (sized ? R.layout.widget_single : R.layout.widget) : (sized ? R.layout.widget_single_legacy : R.layout.widget_legacy));
        int dialDp = sized ? applySize(c, v, p, width, height) : 0;
        if (!sized) fitCalendarHeader(c, v, Math.max(40, width - 22) * 1.6f / 2.6f, 1f, showCake(p));

        bindBackground(v, R.id.bg, alpha(p));
        v.setTextColor(R.id.time, Pal.COLORS[time(p)]);
        int dc = Pal.COLORS[date(p)];
        v.setTextColor(R.id.date, dc);
        v.setTextColor(R.id.wday, Pal.COLORS[wday(p)]);
        if (modern) {
        int ds = dialStyle(p);
        Icon dial, hh, mh;
        int hc = Pal.COLORS[handColor(p)];
        if (ds == 2) {
            dial = Icon.createWithBitmap(Dial.make(c, 2, Pal.COLORS[dialColor(p)]));
            hh = Icon.createWithBitmap(Dial.hand(c, 48, 6, hc));
            mh = Icon.createWithBitmap(Dial.hand(c, 82, 5, hc));
        } else {
            dial = ds == 1 ? Icon.createWithBitmap(Dial.make(c, 1, Pal.COLORS[dialColor(p)]))
                    : Icon.createWithResource(c, R.drawable.dial);
            hh = Icon.createWithBitmap(Dial.hand(c, 45, 9, hc));
            mh = Icon.createWithBitmap(Dial.hand(c, 72, 7, hc));
        }
        if (dialDp > 0) {
            dial = scaleIcon(c, dial, dialDp);
            hh = scaleIcon(c, hh, dialDp);
            mh = scaleIcon(c, mh, dialDp);
        }
        for (int cid : new int[]{R.id.analog, R.id.analog_nosec}) {
            v.setIcon(cid, "setDial", dial);
            v.setIcon(cid, "setHourHand", hh);
            v.setIcon(cid, "setMinuteHand", mh);
        }
        boolean sec = showSec(p);
        v.setViewVisibility(R.id.analog, sec ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.analog_nosec, sec ? View.GONE : View.VISIBLE);
        if (sec) {
            Icon sh = Icon.createWithResource(c, Pal.SECOND[second(p)]);
            v.setIcon(R.id.analog, "setSecondHand", dialDp > 0 ? scaleIcon(c, sh, dialDp) : sh);
        }

        } else {
            v.setViewVisibility(R.id.analog, View.GONE);
            v.setViewVisibility(R.id.analog_nosec, View.VISIBLE);
        }

        int we = Pal.COLORS[weekend(p)];
        v.setTextColor(HDR[5], we);
        v.setTextColor(HDR[6], we);

        Calendar cal = Calendar.getInstance();
        int todayDay = cal.get(Calendar.DAY_OF_MONTH);
        int curY = cal.get(Calendar.YEAR), curM = cal.get(Calendar.MONTH) + 1;
        java.util.List<Birthdays.B> allB = Birthdays.load(c);
        BirthdayCountdownWidget.bindInline(c, v, p, allB, height, width);
        java.util.List<Birthdays.B> todayB = Birthdays.on(allB, curY, curM, todayDay);
        boolean cake = showCake(p);
        int widgetMode = mode(p);
        // Compare actual calendar days, including month/year boundaries and leap days.
        Calendar tomorrow = (Calendar) cal.clone();
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);
        java.util.List<Birthdays.B> tomorrowB = Birthdays.on(allB, tomorrow.get(Calendar.YEAR),
                tomorrow.get(Calendar.MONTH) + 1, tomorrow.get(Calendar.DAY_OF_MONTH));
        boolean cakeToday = !todayB.isEmpty();
        boolean cakeTomorrow = !tomorrowB.isEmpty();
        int cakeRes = cakeToday || cakeTomorrow ? R.drawable.ic_cake_widget : R.drawable.ic_cake_widget_idle;
        String cakeDescription = "Дни рождения: " + (cakeToday ? "сегодня " + todayB.size() : "сегодня нет")
                + (cakeTomorrow ? ", завтра " + tomorrowB.size() : ", завтра нет");
        v.setViewVisibility(R.id.cake_calendar, cake && widgetMode != 2 ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.cake_clock, cake && widgetMode == 2 ? View.VISIBLE : View.GONE);
        for (int id : new int[]{R.id.cake_calendar, R.id.cake_clock}) {
            v.setImageViewResource(id, cakeRes);
            v.setContentDescription(id, cakeDescription);
        }
        v.setTextViewCompoundDrawables(R.id.bday, cake ? 0 : R.drawable.ic_cake, 0, 0, 0);
        boolean upd = Updater.hasUpdate(c);
        v.setViewVisibility(R.id.upd, View.GONE);
        if (todayB.isEmpty()) {
            v.setViewVisibility(R.id.wday, upd ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.upd, upd ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.bday, View.GONE);
        } else {
            String t = Birthdays.shortName(todayB.get(0));
            if (todayB.size() > 1) t += " +" + (todayB.size() - 1);
            v.setTextViewText(R.id.bday, t);
            v.setViewVisibility(R.id.wday, View.GONE);
            v.setViewVisibility(R.id.bday, View.VISIBLE);
        }
        cal.set(Calendar.DAY_OF_MONTH, 1);
        int off = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int n = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        int tc = Pal.COLORS[today(p)];
        int onToday = isLight(tc) ? 0xFF101010 : 0xFFFFFFFF;
        for (int i = 0; i < 42; i++) {
            int day = i - off + 1;
            int id = CELLS[i];
            if (day < 1 || day > n) {
                v.setTextViewText(id, "");
                v.setInt(id, "setBackgroundResource", 0);
                continue;
            }
            boolean hasB = !Birthdays.on(allB, curY, curM, day).isEmpty();
            if (hasB) {
                // день рождения: число подчёркнуто
                android.text.SpannableString ss = new android.text.SpannableString(String.valueOf(day));
                ss.setSpan(new android.text.style.UnderlineSpan(), 0, ss.length(), 0);
                ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, ss.length(), 0);
                v.setTextViewText(id, ss);
            } else {
                v.setTextViewText(id, String.valueOf(day));
            }
            boolean wkend = (i % 7) >= 5;
            if (day == todayDay) {
                v.setInt(id, "setBackgroundResource", Pal.TODAY[today(p)]);
                v.setTextColor(id, onToday);
            } else {
                v.setInt(id, "setBackgroundResource", 0);
                v.setTextColor(id, hasB ? Birthdays.PINK : (wkend ? we : 0xFFEEEEEE));
            }
        }
        v.setViewVisibility(ROWS[5], off + n > 35 ? View.VISIBLE : View.GONE);

        // нажатия
        PendingIntent settings = PendingIntent.getActivity(c, 10,
                new Intent(c, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.time, settings);
        v.setOnClickPendingIntent(R.id.upd, settings);
        if (mode(p) == 1) v.setOnClickPendingIntent(R.id.date, settings);

        // Both analog clock variants open the same settings as digital time.
        v.setOnClickPendingIntent(R.id.analog, settings);
        v.setOnClickPendingIntent(R.id.analog_nosec, settings);

        PendingIntent calPi = PendingIntent.getActivity(c, 12,
                new Intent(c, CalendarActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.cal, calPi);
        PendingIntent birthdays = PendingIntent.getActivity(c, 13,
                new Intent(c, BirthdaysActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.cake_calendar, birthdays);
        v.setOnClickPendingIntent(R.id.cake_clock, birthdays);
        v.setOnClickPendingIntent(R.id.bday, birthdays);
        return v;
    }

    // All four dial layers must have the same intrinsic size to stay aligned.
    static Icon scaleIcon(Context c, Icon icon, int dp) {
        android.graphics.drawable.Drawable d = icon.loadDrawable(c);
        if (d == null) return icon;
        int px = Math.max(1, Math.round(dp * c.getResources().getDisplayMetrics().density));
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
        b.setDensity(c.getResources().getDisplayMetrics().densityDpi);
        d.setBounds(0, 0, px, px);
        d.draw(new android.graphics.Canvas(b));
        return Icon.createWithBitmap(b);
    }

    static int applySize(Context c, RemoteViews v, SharedPreferences p, float width, float height) {
        final int dp = android.util.TypedValue.COMPLEX_UNIT_DIP;
        final int sp = android.util.TypedValue.COMPLEX_UNIT_SP;
        int mode = mode(p);
        float w = Math.max(40, width - 22), h = Math.max(40, height - 18);
        float baseC = w * 1.6f / 2.6f, baseT = w / 2.6f;
        float cs = size(p, "calendarSize") / 100f, ts = size(p, "clockSize") / 100f;
        float cw = mode == 2 ? 0 : baseC * cs;
        float tw = mode == 1 ? 0 : baseT * ts;
        // Only use the available width; preserve the other panel's requested size
        // whenever it fits. When both request more than fits, share the space.
        if (cw + tw > w) {
            float excess = cw + tw - w;
            float growC = mode == 2 ? 0 : Math.max(0, cw - baseC);
            float growT = mode == 1 ? 0 : Math.max(0, tw - baseT);
            float grow = growC + growT;
            if (grow > 0) {
                cw -= Math.min(growC, excess * growC / grow);
                tw -= Math.min(growT, excess * growT / grow);
            }
            if (cw + tw > w) { float f = w / (cw + tw); cw *= f; tw *= f; }
        }
        v.setViewVisibility(R.id.left, mode == 2 ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.right, mode == 1 ? View.GONE : View.VISIBLE);
        if (android.os.Build.VERSION.SDK_INT >= 31) v.setViewLayoutWidth(R.id.left, Math.max(1, (int) cw), dp);
        if (android.os.Build.VERSION.SDK_INT >= 31) v.setViewLayoutWidth(R.id.right, Math.max(1, (int) tw), dp);
        // The panels fill the actual host rather than forcing a height reported by the launcher.
        // Reserve room for seven calendar rows even in six-week months.
        boolean modern = android.os.Build.VERSION.SDK_INT >= 31;
        if (!modern) {
            cw = mode == 1 ? w : mode == 2 ? 0 : baseC;
            tw = mode == 2 ? w : mode == 1 ? 0 : baseT;
        }
        float fontScale = Math.max(1f, c.getResources().getConfiguration().fontScale);
        float safeH = Math.max(25f, h - 8f);
        float textC = Math.min(cs, cw / Math.max(1f, baseC));
        float textT = Math.min(ts, tw / Math.max(1f, baseT));
        float calHeader = 0f, calRow = 0f, timeHeader = 0f;
        calCellSp = 11f;
        if (mode != 2) {
            float headerBudget = Math.min(30f, safeH * 0.30f);
            // Legacy layouts have a fixed 28dp birthday icon.
            if (!modern && showCake(p)) headerBudget = Math.max(30f, headerBudget);
            float rowBudget = Math.max(2f, (safeH - headerBudget - 4f) / 7f);
            textC = Math.max(0.05f, Math.min(textC,
                    Math.min(fitTextSp(c, 22f, headerBudget - 2f, cw, "88 сентября") / 22f,
                            fitTextSp(c, 11f, rowBudget - 1f, cw / 7f - 1f, "88") / 11f)));
            v.setTextViewTextSize(R.id.date, sp, 22f * textC);
            for (int id : HDR) v.setTextViewTextSize(id, sp, 11f * textC);
            for (int id : CELLS) v.setTextViewTextSize(id, sp, 11f * textC);
            calHeader = fitCalendarHeader(c, v, cw, textC, showCake(p));
            calCellSp = 11f * textC;
            float cellH = textHeightDp(c, calCellSp);
            calRow = Math.max(cellH + 1f, Math.min(rowBudget, Math.max(cellH * 1.6f, 18f * Math.min(1f, textC))));
        }
        if (mode != 1) {
            float timeBudget = Math.min(30f, safeH * 0.30f);
            float cakeWidth = mode == 2 && showCake(p) ? (modern ? Math.min(28f, tw * .4f) : 28f) : 0f;
            textT = Math.max(0.05f, Math.min(textT,
                    fitTextSp(c, 24f, timeBudget - 3f, tw - cakeWidth - 13f, "88:88") / 24f));
            v.setTextViewTextSize(R.id.time, sp, 24f * textT);
            timeHeader = textHeightDp(c, 24f * textT) + 2f;
            if (mode == 2 && showCake(p)) timeHeader = fitCakeClock(c, v, tw, textT);
        }
        // AnalogClock itself scales to its measured frame, leaving the header and countdown room.
        float inlineReserve = BirthdayCountdownWidget.inline(p) && mode != 1 ? Math.min(32f * fontScale, safeH * .30f) : 0f;
        float baseDial = Math.min(160f, Math.min(tw, Math.max(8f, safeH - Math.min(30f, safeH * .30f) - inlineReserve)));
        int dialDp = mode == 1 || ts == 1f ? 0 : Math.max(8, Math.round(baseDial * Math.min(1f, ts)));
        if (modern) fitCard(c, v, p, mode, cw, tw, height, calHeader, calRow, timeHeader, dialDp);
        return dialDp;
    }

    // Чёрная подложка только вокруг часов/календаря, а не на всю ячейку рабочего стола.
    // card в разметке имеет размер по содержимому; здесь задаются отступы и высота строк календаря,
    // поэтому подложка меняется вместе с ползунками размеров. Если места меньше — строки сжимаются весами.
    static void fitCard(Context c, RemoteViews v, SharedPreferences p, int mode, float cw, float tw, float height,
                        float calHeader, float calRow, float timeHeader, int dialDp) {
        float density = c.getResources().getDisplayMetrics().density;
        int padStart = mode == 2 ? 8 : 14;
        v.setViewPadding(R.id.content, Math.round(padStart * density), Math.round(10 * density),
                Math.round(8 * density), Math.round(8 * density));
        if (mode != 2 && calRow > 0f) {
            float cellH = (float) Math.ceil(textHeightDp(c, calCellSp) * density) / density;
            int pad = Math.max(0, Math.round((calRow - cellH) / 2f * density));
            for (int id : HDR) v.setViewPadding(id, 0, pad, 0, pad);
            for (int id : CELLS) v.setViewPadding(id, 0, pad, 0, pad);
        }
    }

    static float calCellSp = 11f;

    static float textHeightDp(Context c, float spSize) {
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
        paint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, spSize, dm));
        android.graphics.Paint.FontMetrics fm = paint.getFontMetrics();
        return (fm.descent - fm.ascent) / dm.density;
    }

    // Use actual Android font metrics (including accessibility font scaling).
    static float fitTextSp(Context c, float desired, float heightDp, float widthDp, String sample) {
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
        float low = 0f, high = Math.max(0f, desired);
        for (int i = 0; i < 12; i++) {
            float mid = (low + high) / 2f;
            paint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, mid, dm));
            android.graphics.Paint.FontMetrics fm = paint.getFontMetrics();
            if ((fm.descent - fm.ascent) / dm.density + 1f <= Math.max(1f, heightDp)
                    && paint.measureText(sample) / dm.density * 1.12f + 1f <= Math.max(1f, widthDp)) low = mid;
            else high = mid;
        }
        return Math.max(1f, low);
    }

    // Reserve real widths for BOTH date and weekday, not only the date.
    // The margin also accounts for the phone's accessibility bold-text setting.
    static float textWidthDp(Context c, String text, float spSize) {
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        paint.setTextSize(android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, spSize, c.getResources().getDisplayMetrics()));
        return paint.measureText(text) / c.getResources().getDisplayMetrics().density * 1.12f + 2f;
    }

    static float fitCalendarHeader(Context c, RemoteViews v, float panelWidth, float scale, boolean cake) {
        final int dp = android.util.TypedValue.COMPLEX_UNIT_DIP, sp = android.util.TypedValue.COMPLEX_UNIT_SP;
        float iconSide = Math.min(28f, Math.max(8f, 28f * scale));
        iconSide = android.os.Build.VERSION.SDK_INT >= 31 ? Math.min(iconSide, panelWidth * 0.26f) : 28f;
        if (android.os.Build.VERSION.SDK_INT >= 31) v.setViewLayoutWidth(R.id.cake_calendar, iconSide, dp);
        if (android.os.Build.VERSION.SDK_INT >= 31) v.setViewLayoutHeight(R.id.cake_calendar, iconSide, dp);
        java.util.Date now = new java.util.Date();
        java.util.Locale locale = java.util.Locale.getDefault();
        String date = new java.text.SimpleDateFormat("d MMMM", locale).format(now);
        String weekday = new java.text.SimpleDateFormat("EEEE", locale).format(now);
        float available = Math.max(2f, panelWidth - 8f - (cake ? iconSide + 3f : 0f) - 5f);
        float dateSp = 22f * scale, weekdaySp = 14f * scale;
        float needed = textWidthDp(c, date, dateSp) + textWidthDp(c, weekday, weekdaySp);
        float factor = Math.min(1f, available / needed);
        dateSp = Math.max(1f, dateSp * factor);
        weekdaySp = Math.max(1f, weekdaySp * factor);
        float dateWidth = Math.min(textWidthDp(c, date, dateSp),
                Math.max(1f, available - textWidthDp(c, weekday, weekdaySp)));
        if (android.os.Build.VERSION.SDK_INT >= 31) v.setViewLayoutWidth(R.id.date, Math.max(1f, dateWidth), dp);
        v.setTextViewTextSize(R.id.date, sp, dateSp);
        v.setTextViewTextSize(R.id.wday, sp, weekdaySp);
        // Высота строки заголовка: дата, день недели/имя (до 16sp), значок торта.
        return Math.max(Math.max(textHeightDp(c, dateSp), textHeightDp(c, Math.min(16f, Math.max(weekdaySp, dateSp))) + 1f),
                cake ? iconSide + 1f : 0f);
    }

    static float fitCakeClock(Context c, RemoteViews v, float panelWidth, float scale) {
        final int dp = android.util.TypedValue.COMPLEX_UNIT_DIP, sp = android.util.TypedValue.COMPLEX_UNIT_SP;
        float iconSide = Math.min(28f, Math.max(18f, 28f * scale));
        iconSide = android.os.Build.VERSION.SDK_INT >= 31 ? Math.min(iconSide, panelWidth * 0.40f) : 28f;
        if (android.os.Build.VERSION.SDK_INT >= 31) v.setViewLayoutWidth(R.id.cake_clock, iconSide, dp);
        if (android.os.Build.VERSION.SDK_INT >= 31) v.setViewLayoutHeight(R.id.cake_clock, iconSide, dp);
        float density = c.getResources().getDisplayMetrics().density;
        v.setViewPadding(R.id.time, 0, 0, Math.round(3f * density), Math.round(2f * density));
        float desired = 24f * scale;
        float fit = Math.max(1f, desired * Math.min(1f,
                Math.max(1f, panelWidth - iconSide - 5f) / textWidthDp(c, "88:88", desired)));
        v.setTextViewTextSize(R.id.time, sp, fit);
        return Math.max(textHeightDp(c, fit) + 2f, iconSide);
    }

    static void bindBackground(RemoteViews v, int id, int opacity) {
        int a = Math.max(0, Math.min(100, opacity));
        v.setInt(id, "setImageAlpha", Math.round(a * 255 / 100f));
        // Do not leave a background drawable visible at zero opacity.
        v.setViewVisibility(id, a == 0 ? View.GONE : View.VISIBLE);
    }

    static boolean isLight(int col) {
        int r = (col >> 16) & 255, g = (col >> 8) & 255, b = col & 255;
        return (r * 299 + g * 587 + b * 114) / 1000 > 150;
    }
}
