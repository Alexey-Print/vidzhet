package ru.alexey.vidzhet;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

// Проверка обновлений: на GitHub лежит version.txt с номером последней сборки
public class Updater {
    static final String BASE = "https://github.com/Alexey-Print/vidzhet/releases/download/latest/";
    static final String CH = "updates";

    static long current(Context c) {
        try {
            android.content.pm.PackageInfo info = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        }
        catch (Exception e) { return 0; }
    }

    static boolean hasUpdate(Context c) {
        return c.getSharedPreferences(ClockWidget.P, Context.MODE_PRIVATE).getLong("remoteVer", 0) > current(c);
    }

    static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setInstanceFollowRedirects(true);
        return h;
    }

    // вызывать НЕ из главного потока
    static boolean check(Context c, boolean notify) {
        try {
            HttpURLConnection h = open(BASE + "version.txt");
            String s;
            try (InputStream in = h.getInputStream()) {
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[256];
                int r;
                while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
                s = bo.toString("UTF-8").trim();
            }
            long remote = Long.parseLong(s);
            android.content.SharedPreferences p = c.getSharedPreferences(ClockWidget.P, Context.MODE_PRIVATE);
            long before = p.getLong("remoteVer", 0);
            p.edit().putLong("remoteVer", remote).apply();
            boolean upd = remote > current(c);
            if (upd && notify && remote != before) notifyUpdate(c);
            return upd;
        } catch (Exception e) {
            return false;
        }
    }

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "Обновления", NotificationManager.IMPORTANCE_DEFAULT));
    }

    static void notifyUpdate(Context c) {
        channels(c);
        PendingIntent pi = PendingIntent.getActivity(c, 20,
                new Intent(c, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.life_launcher) // цветной значок программы
                .setContentTitle("Даты рядом — дни рождения: есть обновление")
                .setContentText("Нажмите, чтобы обновить")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        try { c.getSystemService(NotificationManager.class).notify(1, n); } catch (Exception ignored) {}
    }

    // строка «Версия N  [Проверить обновления]» — для любого экрана
    static android.widget.LinearLayout versionRow(Activity a) {
        android.widget.LinearLayout vr = new android.widget.LinearLayout(a);
        vr.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        vr.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.widget.TextView vt = new android.widget.TextView(a);
        String ver = "";
        try { ver = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        vt.setText("Версия " + ver);
        vt.setTextColor(0xFF9A9A9A);
        vt.setTextSize(13);
        vr.addView(vt, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        android.widget.Button chk = new android.widget.Button(a);
        chk.setAllCaps(false);
        chk.setTextColor(0xFFFFFFFF);
        boolean has0 = hasUpdate(a);
        chk.setText(has0 ? "Обновить" : "Проверить обновления");
        chk.setBackground(Ui.round(a, has0 ? 0xFFFF8A3D : 0xFF2A2E35, 16));
        Ui.fit(chk);
        Handler ui = new Handler(Looper.getMainLooper());
        chk.setOnClickListener(v -> {
            if (hasUpdate(a)) { install(a); return; }
            chk.setEnabled(false);
            chk.setText("Проверяю…");
            new Thread(() -> {
                boolean has = check(a.getApplicationContext(), false);
                ClockWidget.updateAll(a.getApplicationContext());
                ui.post(() -> {
                    chk.setEnabled(true);
                    chk.setText(has ? "Обновить" : "Проверить обновления");
                    chk.setBackground(Ui.round(a, has ? 0xFFFF8A3D : 0xFF2A2E35, 16));
                    Toast.makeText(a, has ? "Есть новая версия — нажмите «Обновить»" : "У вас последняя версия",
                            Toast.LENGTH_SHORT).show();
                });
            }).start();
        });
        vr.addView(chk, new android.widget.LinearLayout.LayoutParams(Ui.dp(a, 190), Ui.dp(a, 38)));
        return vr;
    }

    static void showManualInstall(Activity a, String message) {
        if (a.isFinishing() || a.isDestroyed()) return;
        new android.app.AlertDialog.Builder(a).setTitle("Установка обновления")
                .setMessage(message)
                .setPositiveButton("Открыть ссылку", (d, w) -> {
                    try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(BASE + "vidzhet.apk"))); }
                    catch (RuntimeException e) { Toast.makeText(a, "Браузер недоступен", Toast.LENGTH_LONG).show(); }
                })
                .setNegativeButton("Закрыть", null).show();
    }

    // скачать и открыть установщик
    static void install(Activity a) {
        if (!a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "Разрешите установку для «Даты рядом — дни рождения» и нажмите «Обновить» ещё раз", Toast.LENGTH_LONG).show();
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            } catch (RuntimeException e) {
                android.util.Log.w("Updater", "Per-app installer settings unavailable", e);
                showManualInstall(a, "Откройте настройки безопасности телефона и проверьте, разрешена ли установка приложений из выбранного источника.");
            }
            return;
        }
        Toast.makeText(a, "Скачиваю обновление…", Toast.LENGTH_SHORT).show();
        Handler ui = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            try {
                File f = new File(a.getCacheDir(), "update.apk");
                HttpURLConnection h = open(BASE + "vidzhet.apk");
                try (InputStream in = h.getInputStream(); FileOutputStream out = new FileOutputStream(f)) {
                    byte[] buf = new byte[16384];
                    int r;
                    while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                }
                ui.post(() -> {
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(FilesProvider.UPDATE, "application/vnd.android.package-archive");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    i.setClipData(android.content.ClipData.newRawUri(FilesProvider.NAME, FilesProvider.UPDATE));
                    try {
                        a.startActivity(i);
                    } catch (RuntimeException e) {
                        android.util.Log.w("Updater", "Package installer unavailable", e);
                        showManualInstall(a, "Не удалось открыть установщик. Проверьте разрешение на установку приложений из этого источника или скачайте APK через браузер.");
                    }
                });
            } catch (Exception e) {
                ui.post(() -> Toast.makeText(a, "Не удалось скачать. Проверьте интернет", Toast.LENGTH_LONG).show());
            }
        }).start();
    }
}
