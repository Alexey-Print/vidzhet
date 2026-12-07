package ru.alexey.vidzhet;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Calendar;
import java.util.List;

public class BirthdayCountdownWidget extends AppWidgetProvider {
    static final String MIDNIGHT = "ru.alexey.vidzhet.BIRTHDAY_COUNTDOWN_MIDNIGHT";

    static int[] ids(Context c) {
        return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, BirthdayCountdownWidget.class));
    }

    static PendingIntent midnightIntent(Context c) {
        return PendingIntent.getBroadcast(c, 72, new Intent(c, BirthdayCountdownWidget.class).setAction(MIDNIGHT),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void refreshAll(Context c) {
        int[] ids = ids(c);
        if (ids.length == 0) return;
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : ids) m.updateAppWidget(id, build(c));
        schedule(c);
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refreshAll(c); }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (MIDNIGHT.equals(a) || Intent.ACTION_DATE_CHANGED.equals(a)
                || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)
                || Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a))
            refreshAll(c);
    }

    @Override public void onDisabled(Context c) {
        AlarmManager a = c.getSystemService(AlarmManager.class);
        if (a != null) a.cancel(midnightIntent(c));
    }

    static long nextMidnight() {
        ZoneId zone = ZoneId.systemDefault();
        return LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
    }

    static void schedule(Context c) {
        AlarmManager a = c.getSystemService(AlarmManager.class);
        if (a != null) a.setAndAllowWhileIdle(AlarmManager.RTC, nextMidnight() + 1000L, midnightIntent(c));
    }

    static RemoteViews build(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.birthday_countdown);
        v.setOnClickPendingIntent(R.id.birthday_countdown_root, BirthdayIconWidget.open(c));
        List<Birthdays.B> all = Birthdays.sorted(c);
        v.setViewVisibility(R.id.birthday_time_row, View.GONE);
        v.setViewVisibility(R.id.birthday_status, View.VISIBLE);
        v.setChronometer(R.id.birthday_timer, SystemClock.elapsedRealtime(), null, false);
        if (all.isEmpty()) {
            v.setTextViewText(R.id.birthday_name, "Дни рождения");
            v.setTextViewText(R.id.birthday_date, "Список пока пуст");
            v.setTextViewText(R.id.birthday_status, "Добавить");
            return v;
        }
        Birthdays.B b = all.get(0);
        Calendar next = Birthdays.next(b);
        LocalDate target = LocalDate.of(next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1, next.get(Calendar.DAY_OF_MONTH));
        long d = Math.max(0, ChronoUnit.DAYS.between(LocalDate.now(), target));
        int count = 0;
        for (Birthdays.B person : all) {
            Calendar date = Birthdays.next(person);
            if (date.get(Calendar.YEAR) == next.get(Calendar.YEAR)
                    && date.get(Calendar.DAY_OF_YEAR) == next.get(Calendar.DAY_OF_YEAR)) count++;
        }
        v.setTextViewText(R.id.birthday_name, Birthdays.shortName(b) + (count > 1 ? " +" + (count - 1) : ""));
        v.setTextViewText(R.id.birthday_date, target.getDayOfMonth() + " " + Birthdays.MONTHS_G[target.getMonthValue() - 1]);
        if (d == 0) {
            v.setTextViewText(R.id.birthday_status, "Сегодня день рождения!");
        } else {
            v.setViewVisibility(R.id.birthday_status, View.GONE);
            v.setViewVisibility(R.id.birthday_time_row, View.VISIBLE);
            v.setTextViewText(R.id.birthday_days, (d - 1) + " д.");
            long remaining = Math.max(0, nextMidnight() - System.currentTimeMillis());
            v.setChronometerCountDown(R.id.birthday_timer, true);
            v.setChronometer(R.id.birthday_timer, SystemClock.elapsedRealtime() + remaining, null, true);
        }
        return v;
    }
}
