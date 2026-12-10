package ru.alexey.vidzhet;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.TypedValue;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Calendar;
import java.util.List;

public class BirthdayCountdownWidget extends AppWidgetProvider {
    static final String MIDNIGHT = "ru.alexey.vidzhet.store.BIRTHDAY_COUNTDOWN_MIDNIGHT";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(ClockWidget.P, Context.MODE_PRIVATE); }
    static boolean inline(SharedPreferences p) { return p.getBoolean("inlineBirthday", false); }
    static boolean seconds(SharedPreferences p) { return p.getBoolean("birthdaySeconds", true); }
    static int color(SharedPreferences p) { return p.getInt("birthdayTimerColor", 0xFFFFD56D); }
    static int size(SharedPreferences p) { return Math.max(80, Math.min(120, p.getInt("birthdayTimerSize", 100))); }
    static int opacity(SharedPreferences p) { return Math.max(0, Math.min(100, p.getInt("birthdayBgOpacity", 100))); }

    static int[] ids(Context c) {
        return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, BirthdayCountdownWidget.class));
    }

    static PendingIntent midnightIntent(Context c) {
        return PendingIntent.getBroadcast(c, 72, new Intent(c, BirthdayCountdownWidget.class).setAction(MIDNIGHT),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void refreshAll(Context c) {
        int[] ids = ids(c);
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        boolean hasInline = inline(prefs(c)) && ClockWidget.mode(prefs(c)) != 1 &&
                m.getAppWidgetIds(new ComponentName(c, ClockWidget.class)).length > 0;
        if (ids.length == 0 && !hasInline) {
            AlarmManager a = c.getSystemService(AlarmManager.class);
            if (a != null) a.cancel(midnightIntent(c));
            return;
        }
        for (int id : ids) m.updateAppWidget(id, build(c, m.getAppWidgetOptions(id)));
        schedule(c);
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refreshAll(c); }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle options) {
        super.onAppWidgetOptionsChanged(c, m, id, options);
        m.updateAppWidget(id, build(c, options));
    }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (MIDNIGHT.equals(a) || Intent.ACTION_DATE_CHANGED.equals(a)
                || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)
                || Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            if (inline(prefs(c))) ClockWidget.updateAll(c);
            else refreshAll(c);
        }
    }

    @Override public void onDisabled(Context c) {
        refreshAll(c);
    }

    static long nextMidnight() {
        ZoneId zone = ZoneId.systemDefault();
        return LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
    }

    static void schedule(Context c) {
        AlarmManager a = c.getSystemService(AlarmManager.class);
        if (a == null) return;
        long now = System.currentTimeMillis();
        long next = nextMidnight() + 1000L;
        Event event = nearest(Birthdays.load(c));
        if (event != null && event.days == 1 && !seconds(prefs(c))) {
            // Minute mode uses infrequent updates, never a second-by-second background service.
            next = Math.min(next, (now / 60000L + 1L) * 60000L + 250L);
            a.set(AlarmManager.RTC, next, midnightIntent(c));
        } else a.setAndAllowWhileIdle(AlarmManager.RTC, next, midnightIntent(c));
    }

    static class Event {
        String name, date;
        long days, remaining;
    }

    static Event nearest(List<Birthdays.B> all) {
        if (all.isEmpty()) return null;
        Birthdays.B best = null;
        Calendar next = null;
        for (Birthdays.B b : all) {
            Calendar date = Birthdays.next(b);
            if (next == null || date.before(next)) { next = date; best = b; }
        }
        LocalDate target = LocalDate.of(next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1, next.get(Calendar.DAY_OF_MONTH));
        Event e = new Event();
        e.days = Math.max(0, ChronoUnit.DAYS.between(LocalDate.now(), target));
        e.remaining = Math.max(0, target.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - System.currentTimeMillis());
        int count = 0;
        for (Birthdays.B b : all) {
            Calendar d = Birthdays.next(b);
            if (d.get(Calendar.YEAR) == next.get(Calendar.YEAR) && d.get(Calendar.DAY_OF_YEAR) == next.get(Calendar.DAY_OF_YEAR)) count++;
        }
        e.name = Birthdays.shortName(best) + (count > 1 ? " +" + (count - 1) : "");
        e.date = target.getDayOfMonth() + " " + Birthdays.MONTHS_G[target.getMonthValue() - 1];
        return e;
    }

    static String dayText(long days) {
        long last = days % 10, lastTwo = days % 100;
        return days + (lastTwo >= 11 && lastTwo <= 14 ? " дней" :
                last == 1 ? " день" : last >= 2 && last <= 4 ? " дня" : " дней");
    }

    static String timerSample(Event e, boolean seconds) {
        if (e == null) return "Добавить";
        if (e.days == 0) return "Сегодня!";
        if (e.days > 1) return dayText(e.days);
        return seconds ? "88:88:88" : "88:88";
    }

    static String minuteText(Event e) {
        long minutes = (e.remaining + 59999L) / 60000L;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60L, minutes % 60L);
    }

    static void bindTimer(RemoteViews v, SharedPreferences p, Event e, int timer, int status, String todayText) {
        v.setTextColor(timer, color(p));
        v.setTextColor(status, color(p));
        v.setChronometer(timer, SystemClock.elapsedRealtime(), null, false);
        boolean live = e != null && e.days == 1 && seconds(p);
        v.setViewVisibility(timer, live ? View.VISIBLE : View.GONE);
        v.setViewVisibility(status, live ? View.GONE : View.VISIBLE);
        if (live) {
            v.setChronometerCountDown(timer, true);
            v.setChronometer(timer, SystemClock.elapsedRealtime() + e.remaining, null, true);
        } else {
            v.setTextViewText(status, e == null ? "Добавить" : e.days == 0 ? todayText : e.days > 1 ? dayText(e.days) : minuteText(e));
        }
    }

    static void bindInline(Context c, RemoteViews v, SharedPreferences p, List<Birthdays.B> all, float height, float width) {
        Event e = inline(p) && ClockWidget.mode(p) != 1 && height >= 110 ? nearest(all) : null;
        v.setViewVisibility(R.id.inline_birthday, e == null ? View.GONE : View.VISIBLE);
        if (e == null) {
            v.setChronometer(R.id.inline_timer, SystemClock.elapsedRealtime(), null, false);
            return;
        }
        v.setTextViewText(R.id.inline_name, e.name);
        float panelWidth = Math.max(30, (width - 22f) / 2.6f * Math.min(1f, ClockWidget.size(p, "clockSize") / 100f));
        float fontScale = Math.max(1f, c.getResources().getConfiguration().fontScale);
        String sample = timerSample(e, seconds(p));
        float timerSp = ClockWidget.fitTextSp(c, 11f, Math.min(15f, height * .12f), panelWidth - 4f, sample);
        float nameSp = ClockWidget.fitTextSp(c, 10f, Math.min(14f, height * .12f), panelWidth - 4f, e.name);
        v.setTextViewTextSize(R.id.inline_name, TypedValue.COMPLEX_UNIT_SP, nameSp);
        v.setTextViewTextSize(R.id.inline_timer, TypedValue.COMPLEX_UNIT_SP, timerSp);
        v.setTextViewTextSize(R.id.inline_status, TypedValue.COMPLEX_UNIT_SP, timerSp);
        bindTimer(v, p, e, R.id.inline_timer, R.id.inline_status, "Сегодня!");
        v.setOnClickPendingIntent(R.id.inline_birthday, BirthdayIconWidget.open(c));
    }

    static RemoteViews build(Context c, android.os.Bundle options) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.birthday_countdown);
        SharedPreferences p = prefs(c);
        v.setOnClickPendingIntent(R.id.birthday_countdown_root, BirthdayIconWidget.open(c));
        ClockWidget.bindBackground(v, R.id.birthday_background, opacity(p));
        float scale = size(p) / 100f;
        float width = Math.max(100f, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 200));
        float fontScale = Math.max(1f, c.getResources().getConfiguration().fontScale);
        float artWidth = Math.min(44f * scale, width * 0.26f);
        if (android.os.Build.VERSION.SDK_INT >= 31) v.setViewLayoutWidth(R.id.birthday_art, artWidth, TypedValue.COMPLEX_UNIT_DIP);
        else artWidth = 44f;
        v.setTextViewTextSize(R.id.birthday_name, TypedValue.COMPLEX_UNIT_SP, 16f * scale);
        v.setTextViewTextSize(R.id.birthday_date, TypedValue.COMPLEX_UNIT_SP, 12f * scale);
        v.setTextViewTextSize(R.id.birthday_status, TypedValue.COMPLEX_UNIT_SP, 14f * scale);
        Event e = nearest(Birthdays.load(c));
        String sample = timerSample(e, seconds(p));
        float height = Math.max(30f, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 60));
        float rowH = Math.max(4f, (height - 18f) / 3f);
        float room = Math.max(4f, width - artWidth - 29f);
        v.setTextViewTextSize(R.id.birthday_name, TypedValue.COMPLEX_UNIT_SP, ClockWidget.fitTextSp(c, 16f * scale, rowH, room, e == null ? "Дни рождения" : e.name));
        v.setTextViewTextSize(R.id.birthday_date, TypedValue.COMPLEX_UNIT_SP, ClockWidget.fitTextSp(c, 12f * scale, rowH, room, e == null ? "Список пока пуст" : e.date));
        float maxTimer = ClockWidget.fitTextSp(c, 16f * scale, rowH, room, e != null && e.days == 0 ? "Сегодня день рождения!" : sample);
        v.setTextViewTextSize(R.id.birthday_status, TypedValue.COMPLEX_UNIT_SP, maxTimer);
        v.setTextViewTextSize(R.id.birthday_timer, TypedValue.COMPLEX_UNIT_SP, Math.min(16f * scale, maxTimer));
        if (e != null && e.days > 0) v.setTextViewTextSize(R.id.birthday_status,
                TypedValue.COMPLEX_UNIT_SP, Math.min(16f * scale, maxTimer));
        v.setTextViewText(R.id.birthday_name, e == null ? "Дни рождения" : e.name);
        v.setTextViewText(R.id.birthday_date, e == null ? "Список пока пуст" : e.date);
        bindTimer(v, p, e, R.id.birthday_timer, R.id.birthday_status, "Сегодня день рождения!");
        return v;
    }
}
