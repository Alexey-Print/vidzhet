package ru.alexey.vidzhet;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Icon;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

// Напоминания о днях рождения. Включены по умолчанию: за 3 дня, накануне и в сам день, в 9:00
public class Reminders extends BroadcastReceiver {
    static final String ACT_RUN = "ru.alexey.vidzhet.BD_RUN";
    static final String ACT_SNOOZE = "ru.alexey.vidzhet.BD_SNOOZE";
    static final String CH = "birthdays";
    public static final int[] DAYS = {7, 3, 1, 0};
    public static final String[] DAY_NAMES = {"за неделю", "за 3 дня", "накануне", "в сам день"};
    public static final int[] HOURS = {8, 9, 10, 12};
    public static final String DEF_TEXT = "{имя}, с днём рождения! 🎉 Здоровья, счастья и всего самого доброго!";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("reminders", Context.MODE_PRIVATE); }
    public static Set<String> days(Context c) {
        return new HashSet<>(prefs(c).getStringSet("days", new HashSet<>(java.util.Arrays.asList("3", "1", "0"))));
    }
    public static int hour(Context c) { return prefs(c).getInt("hour", 9); }
    public static String text(Context c) { return prefs(c).getString("text", DEF_TEXT); }
    static String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().getTime()); }

    static final int RECOVERY_JOB = 3081;
    static final long RETRY_MS = 30 * 60_000L;

    static boolean exactAllowed(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        return am != null && (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms());
    }

    static NotificationManager channel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(CH, "Дни рождения", NotificationManager.IMPORTANCE_HIGH));
        return nm;
    }

    static boolean canNotify(Context c) {
        NotificationManager nm = channel(c);
        if (nm == null || !nm.areNotificationsEnabled()) return false;
        NotificationChannel ch = nm.getNotificationChannel(CH);
        return ch != null && ch.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    // One daily alarm and a low-frequency persisted recovery job. Independent of widget placement.
    public static void schedule(Context c) { schedule(c, true); }

    static synchronized void schedule(Context c, boolean ensureJob) {
        Calendar n = Calendar.getInstance();
        n.set(Calendar.HOUR_OF_DAY, hour(c)); n.set(Calendar.MINUTE, 0);
        n.set(Calendar.SECOND, 0); n.set(Calendar.MILLISECOND, 0);
        long now = System.currentTimeMillis();
        PendingIntent pi = PendingIntent.getBroadcast(c, 30, new Intent(c, Reminders.class).setAction(ACT_RUN),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        android.app.job.JobScheduler jobs = c.getSystemService(android.app.job.JobScheduler.class);
        if (Birthdays.load(c).isEmpty()) {
            if (am != null) am.cancel(pi);
            if (jobs != null) jobs.cancel(RECOVERY_JOB);
            return;
        }
        if (n.getTimeInMillis() <= now) {
            boolean complete = run(c);
            n.add(Calendar.DAY_OF_MONTH, 1);
            // Retry actual send errors today; blocked permissions are handled by recovery/onResume.
            if (!complete && canNotify(c)) {
                long retry = now + RETRY_MS;
                Calendar end = Calendar.getInstance();
                end.add(Calendar.DAY_OF_MONTH, 1);
                end.set(Calendar.HOUR_OF_DAY, 0); end.set(Calendar.MINUTE, 0);
                end.set(Calendar.SECOND, 0); end.set(Calendar.MILLISECOND, 0);
                if (retry < end.getTimeInMillis()) n.setTimeInMillis(retry);
            }
        }
        if (am != null) {
            boolean exact = false;
            if (exactAllowed(c)) {
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.getTimeInMillis(), pi);
                    exact = true;
                } catch (SecurityException e) { android.util.Log.w("Reminders", "Exact alarm unavailable", e); }
            }
            if (!exact) {
                try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.getTimeInMillis(), pi); }
                catch (RuntimeException e) { android.util.Log.w("Reminders", "Daily alarm failed; recovery job remains", e); }
            }
        }
        if (ensureJob && jobs != null && jobs.getPendingJob(RECOVERY_JOB) == null) {
            try {
                android.app.job.JobInfo info = new android.app.job.JobInfo.Builder(RECOVERY_JOB,
                        new android.content.ComponentName(c, ReminderRecoveryJob.class))
                        .setPeriodic(6 * 60 * 60_000L).setPersisted(true).build();
                if (jobs.schedule(info) != android.app.job.JobScheduler.RESULT_SUCCESS)
                    android.util.Log.w("Reminders", "Recovery job not scheduled");
            } catch (RuntimeException e) { android.util.Log.w("Reminders", "Recovery job failed", e); }
        }
    }

    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (ACT_SNOOZE.equals(a)) {
            String id = i.getStringExtra("id");
            if (id == null) return;
            Calendar t = Calendar.getInstance();
            t.add(Calendar.DAY_OF_MONTH, 1);
            prefs(c).edit().putString("snooze_" + id, new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(t.getTime())).apply();
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null) nm.cancel(i.getIntExtra("nid", 0));
        }
        // Includes alarm, reboot, time/time-zone changes, app update and granting exact-alarm access.
        schedule(c);
    }

    interface Sender { boolean send(Context c, Birthdays.B b, int d); }

    static boolean run(Context c) { return run(c, Reminders::postNotification); }

    static synchronized boolean run(Context c, Sender sender) {
        SharedPreferences p = prefs(c);
        String td = today();
        Set<String> sel = days(c);
        boolean complete = true;
        for (Birthdays.B b : Birthdays.load(c)) {
            int d = Birthdays.daysUntil(b);
            boolean snoozed = td.equals(p.getString("snooze_" + b.id, ""));
            if (sel.contains(String.valueOf(d)) || (snoozed && d >= 0)) {
                if (!deliverOnce(c, b, d, sender)) complete = false;
            }
        }
        // Legacy lastRun was written before notify; never use it to skip a person's reminder.
        if (complete) p.edit().putString("lastRun", td).apply();
        return complete;
    }

    static synchronized boolean deliverOnce(Context c, Birthdays.B b, int d, Sender sender) {
        String key = "sent_" + b.id;
        String token = today() + ":" + d;
        SharedPreferences p = prefs(c);
        if (token.equals(p.getString(key, ""))) return true;
        try {
            if (!sender.send(c, b, d)) return false;
            // Each person is marked only after NotificationManager accepted the notification.
            // Persist immediately so recovery after a process restart does not duplicate it.
            p.edit().putString(key, token).commit();
            return true;
        } catch (RuntimeException ex) {
            android.util.Log.w("Reminders", "Reminder delivery failed", ex);
            return false;
        }
    }

    static boolean post(Context c, Birthdays.B b, int d) {
        return deliverOnce(c, b, d, Reminders::postNotification);
    }

    static boolean postTest(Context c) {
        try {
            if (!canNotify(c)) return false;
            NotificationManager nm = channel(c);
            Notification n = new Notification.Builder(c, CH)
                    .setSmallIcon(R.drawable.ic_cake_notify)
                    .setContentTitle("Проверка уведомлений")
                    .setContentText("Уведомления о днях рождения разрешены")
                    .setAutoCancel(true).build();
            nm.notify(100, n);
            return true;
        } catch (RuntimeException ex) {
            android.util.Log.w("Reminders", "Test notification failed", ex);
            return false;
        }
    }

    static boolean postNotification(Context c, Birthdays.B b, int d) {
        if (!canNotify(c)) return false;
        NotificationManager nm = channel(c);
        int accent = Birthdays.theme(b.id)[1];
        int nid = 1000 + Math.abs(b.id.hashCode() % 100000);
        String name = b.name.trim();
        int age = Birthdays.ageNext(b);
        String title, sub;
        String wd = BirthdayCardActivity.WD[Birthdays.next(b).get(Calendar.DAY_OF_WEEK) - 1];
        if (d == 0) {
            title = "Сегодня день рождения у " + name + "!";
            sub = age > 0 ? "Исполнилось " + age : "Не забудьте поздравить";
        } else if (d == 1) {
            title = "Завтра день рождения у " + name;
            sub = (age > 0 ? "Исполнится " + age + " · " : "") + "не забудьте поздравить";
        } else {
            title = "Через " + d + " " + BirthdayCardActivity.days(d) + " день рождения у " + name;
            sub = (age > 0 ? "Исполнится " + age + " · " : "") + wd + ", " + b.day + " " + Birthdays.MONTHS_G[b.month - 1];
        }
        PendingIntent open = PendingIntent.getActivity(c, nid,
                new Intent(c, BirthdayCardActivity.class).putExtra("id", b.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder nb = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.life_launcher) // цветной значок программы (как у «Пробега»); старый ic_cake_notify оставлен в ресурсах
                .setColor(accent)
                .setLargeIcon(round(c, b, accent))
                .setContentTitle(title)
                .setContentText(sub)
                .setContentIntent(open)
                .setAutoCancel(true);
        if (d <= 1) {
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text(c).replace("{имя}", b.name.trim()));
            Intent chooser = Intent.createChooser(send, "Поздравить").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent congr = PendingIntent.getActivity(c, nid + 1, chooser,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nb.addAction(new Notification.Action.Builder(null, "Поздравить", congr).build());
            nb.addAction(new Notification.Action.Builder(null, "Открыть", open).build());
        } else {
            nb.addAction(new Notification.Action.Builder(null, "Открыть", open).build());
            PendingIntent sn = PendingIntent.getBroadcast(c, nid + 2,
                    new Intent(c, Reminders.class).setAction(ACT_SNOOZE).putExtra("id", b.id).putExtra("nid", nid),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            nb.addAction(new Notification.Action.Builder(null, "Напомнить завтра", sn).build());
        }
        nm.notify(nid, nb.build());
        return true;
    }

    // круглое фото с цветным кольцом для уведомления
    static Icon round(Context c, Birthdays.B b, int accent) {
        int S = 192;
        Bitmap out = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(accent);
        cv.drawCircle(S / 2f, S / 2f, S / 2f, p);
        Bitmap ph = Birthdays.photo(c, b.id);
        // Full-colour cake for reminders without a photo; retain photo when present.
        android.graphics.drawable.Drawable cake = c.getDrawable(R.drawable.ic_cake_color);
        if (ph == null && cake != null) {
            out.eraseColor(android.graphics.Color.TRANSPARENT);
            cake.setBounds(0, 0, S, S);
            cake.draw(cv);
            return Icon.createWithBitmap(out);
        }
        float r = S / 2f - 10;
        if (ph != null) {
            Bitmap sc = Bitmap.createScaledBitmap(ph, (int) (2 * r), (int) (2 * r), true);
            Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            sp.setShader(new android.graphics.BitmapShader(sc, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
            cv.translate(10, 10);
            cv.drawCircle(r, r, r, sp);
        } else {
            p.setColor(0xFF1D2128);
            cv.drawCircle(S / 2f, S / 2f, r, p);
            p.setColor(accent);
            p.setTextSize(64);
            p.setTextAlign(Paint.Align.CENTER);
            p.setFakeBoldText(true);
            cv.drawText(Birthdays.initials(b), S / 2f, S / 2f - (p.ascent() + p.descent()) / 2, p);
        }
        // A colour cake badge on the existing photo, not a replacement for it.
        if (cake != null) {
            int side = 94;
            cake.setBounds(S - side, S - side, S, S);
            cake.draw(new Canvas(out));
        }
        return Icon.createWithBitmap(out);
    }
}
