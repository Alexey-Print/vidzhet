package ru.alexey.vidzhet;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Set;

// Настройка напоминаний: когда, во сколько, текст поздравления. Без ползунков — только выбор
public class RemindersActivity extends Activity {
    Set<String> days;
    LinearLayout checks;
    int hour;

    int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF111317);
        getWindow().setNavigationBarColor(0xFF111317);
        days = Reminders.days(this);
        hour = Reminders.hour(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF111317);
        root.setPadding(dp(14), dp(36), dp(14), dp(14));
        TextView t = new TextView(this);
        t.setText("Напоминания");
        t.setTextColor(Color.WHITE);
        t.setTextSize(22);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(t);

        root.addView(label("Когда напоминать (нажмите, чтобы отметить)"));
        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        Button[] db = new Button[Reminders.DAYS.length];
        for (int i = 0; i < db.length; i++) {
            final String key = String.valueOf(Reminders.DAYS[i]);
            Button x = chip(Reminders.DAY_NAMES[i]);
            db[i] = x;
            paint(x, days.contains(key));
            x.setOnClickListener(v -> {
                if (days.contains(key)) days.remove(key); else days.add(key);
                paint(x, days.contains(key));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1);
            lp.leftMargin = i == 0 ? 0 : dp(4);
            r1.addView(x, lp);
        }
        root.addView(r1);

        root.addView(label("Во сколько"));
        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        Button[] hb = new Button[Reminders.HOURS.length];
        for (int i = 0; i < hb.length; i++) {
            final int h = Reminders.HOURS[i];
            Button x = chip(h + ":00");
            hb[i] = x;
            paint(x, h == hour);
            x.setOnClickListener(v -> {
                hour = h;
                for (int k = 0; k < hb.length; k++) paint(hb[k], Reminders.HOURS[k] == hour);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1);
            lp.leftMargin = i == 0 ? 0 : dp(4);
            r2.addView(x, lp);
        }
        root.addView(r2);

        root.addView(label("Текст поздравления ({имя} заменится на имя)"));
        EditText txt = new EditText(this);
        txt.setText(Reminders.text(this));
        txt.setTextColor(Color.WHITE);
        txt.setTextSize(15);
        txt.setBackground(Ui.round(this, 0xFF1D2128, 10));
        txt.setPadding(dp(10), dp(8), dp(10), dp(8));
        txt.setMinLines(3);
        root.addView(txt, new LinearLayout.LayoutParams(-1, -2));

        // важно: чтобы напоминания точно приходили (особенно на Xiaomi, Huawei, Honor и т.п.)
        root.addView(label("Надёжность напоминаний"));
        checks = new LinearLayout(this);
        checks.setOrientation(LinearLayout.VERTICAL);
        root.addView(checks);

        root.addView(new android.view.View(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        Button back = new Button(this);
        back.setText("‹ Назад");
        back.setAllCaps(false);
        back.setTextColor(Color.WHITE);
        back.setBackground(Ui.round(this, 0xFF3A3F47, 22));
        Ui.fit(back);
        back.setOnClickListener(v -> finish());
        Button save = new Button(this);
        save.setText("Сохранить");
        save.setAllCaps(false);
        save.setTextColor(0xFF08210E);
        save.setBackground(Ui.round(this, 0xFF66D17A, 22));
        Ui.fit(save);
        save.setOnClickListener(v -> {
            String tx = txt.getText().toString().trim();
            Reminders.prefs(this).edit()
                    .putStringSet("days", new java.util.HashSet<>(days))
                    .putInt("hour", hour)
                    .putString("text", tx.isEmpty() ? Reminders.DEF_TEXT : tx)
                    .apply();
            Reminders.schedule(this);
            Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
            finish();
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, dp(46), 1);
        l1.rightMargin = dp(6);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, dp(46), 1);
        l2.leftMargin = dp(6);
        btns.addView(back, l1);
        btns.addView(save, l2);
        root.addView(btns);
        // Compact phones and larger system fonts must still expose every setting and Save.
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root, new android.widget.ScrollView.LayoutParams(-1, -2));
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        Reminders.schedule(this);
        if (checks != null) fillChecks();
    }

    static String brand() {
        return (android.os.Build.MANUFACTURER + " " + android.os.Build.BRAND).toLowerCase(java.util.Locale.ROOT);
    }

    static String manufacturerFamily(String b) {
        b = b.toLowerCase(java.util.Locale.ROOT);
        if (b.contains("xiaomi") || b.contains("redmi") || b.contains("poco")) return "xiaomi";
        if (b.contains("honor") || b.contains("huawei")) return "huawei";
        if (b.contains("oppo") || b.contains("realme") || b.contains("oneplus")) return "oppo";
        if (b.contains("vivo") || b.contains("iqoo")) return "vivo";
        if (b.contains("tecno") || b.contains("infinix") || b.contains("itel")) return "transsion";
        if (b.contains("samsung")) return "samsung";
        return "android";
    }

    void fillChecks() {
        checks.removeAllViews();
        android.app.NotificationManager nm = Reminders.channel(this);
        boolean appEnabled = nm != null && nm.areNotificationsEnabled();
        boolean notif = Reminders.canNotify(this);
        checkRow(notif, "Уведомления разрешены", appEnabled ? "Канал «Дни рождения» выключен" : "Уведомления выключены",
                "Включить", () -> {
            android.content.Intent i = new android.content.Intent(appEnabled
                    ? android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                    : android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
            if (appEnabled) i.putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, Reminders.CH);
            try { startActivity(i); } catch (RuntimeException e) { openAppSettings(); }
        });
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            checkRow(Reminders.exactAllowed(this), "Точное время разрешено", "Возможна задержка напоминания", "Разрешить", () ->
                guide("Точное время", "Разрешите «Будильники и напоминания», чтобы Android мог доставлять уведомления в выбранное время. Без разрешения напоминания продолжают работать, но возможна задержка.", this::openExact));
        }
        // The standard Android setting does not report vendor-specific background restrictions.
        android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
        boolean batt = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        checkRow(batt, "Android: без оптимизации", "Экономия батареи может усыпить", "Проверить", this::openBattery);

        String family = manufacturerFamily(brand());
        if (!"android".equals(family)) {
            String guideText;
            if ("xiaomi".equals(family)) {
                guideText = "Xiaomi / Redmi / POCO: откройте информацию о приложении → Экономия батареи → Нет ограничений. Названия пунктов могут отличаться в MIUI и HyperOS.";
            } else if ("huawei".equals(family)) {
                guideText = "Huawei / Honor: в настройках батареи найдите «Запуск приложений». Для этого приложения разрешите автозапуск, вторичный запуск и работу в фоновом режиме, если такие переключатели есть.";
            } else if ("samsung".equals(family)) {
                guideText = "Samsung: Настройки → Батарея → Ограничения фонового использования. Проверьте, что приложение не находится среди спящих и глубоко спящих приложений; при необходимости добавьте его в список приложений без сна.";
            } else if ("oppo".equals(family)) {
                guideText = "OPPO / realme / OnePlus: в настройках приложения и батареи разрешите фоновую активность и автозапуск, если он предусмотрен. Названия отличаются между версиями оболочки.";
            } else if ("vivo".equals(family)) {
                guideText = "vivo / iQOO: найдите настройки фонового энергопотребления и разрешите приложению работать в фоне и запускаться автоматически.";
            } else {
                guideText = "TECNO / Infinix / itel: проверьте настройки экономии батареи, фоновой работы и автозапуска приложения. Пункты зависят от версии оболочки.";
            }
            manualRow("Фоновая работа: проверить", () -> guide("Настройки вашего телефона", guideText, this::openAppSettings));
            if (!"samsung".equals(family)) {
                manualRow("Автозапуск: проверить", () -> guide("Автозапуск",
                        "Найдите приложение в списке автозапуска и разрешите его запуск, если такой пункт есть. Если открылась информация о приложении, нужная настройка может находиться в разделе батареи или безопасности.", this::openAutostart));
            }
            TextView h = new TextView(this);
            h.setText("Серые строки проверяются вручную: Android не сообщает точное состояние настроек вашей марки.");
            h.setTextColor(0xFF9A9A9A);
            h.setTextSize(12);
            h.setPadding(dp(4), dp(4), dp(4), 0);
            checks.addView(h);
        }
        Button test = chip("Проверить уведомление");
        test.setTextColor(Color.WHITE);
        test.setBackground(Ui.round(this, 0xFF3A3F47, 16));
        test.setOnClickListener(v -> Toast.makeText(this, Reminders.postTest(this)
                ? "Проверьте шторку уведомлений"
                : "Отправка недоступна. Проверьте разрешения.", Toast.LENGTH_LONG).show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(44));
        lp.topMargin = dp(6);
        checks.addView(test, lp);
    }

    void openExact() {
        if (android.os.Build.VERSION.SDK_INT < 31) return;
        try {
            startActivity(new android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) { openAppSettings(); }
    }

    void openBattery() {
        try {
            startActivity(new android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Exception e) { openAppSettings(); }
    }

    void guide(String title, String message, Runnable open) {
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setNegativeButton("Назад", null)
                .setPositiveButton("Открыть настройки", (dialog, which) -> open.run()).show();
    }

    void manualRow(String title, Runnable open) {
        addCheckRow(false, true, title, "Проверить", open);
    }


    void checkRow(boolean ok, String okText, String badText, String btnText, Runnable fix) {
        addCheckRow(ok, false, ok ? okText : badText, btnText, fix);
    }

    void addCheckRow(boolean ok, boolean manual, String title, String btnText, Runnable fix) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.setBackground(Ui.round(this, 0xFF1D2128, 10));
        r.setPadding(dp(10), dp(4), dp(6), dp(4));
        TextView t = new TextView(this);
        t.setText((manual ? "" : ok ? "✓  " : "⚠  ") + title);
        t.setTextColor(manual ? 0xFFDDDDDD : ok ? 0xFF66D17A : 0xFFFFC94D);
        t.setTextSize(14);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (!ok) {
            Button b = new Button(this);
            b.setText(btnText);
            b.setAllCaps(false);
            b.setTextColor(manual ? Color.WHITE : 0xFF3A1D00);
            b.setBackground(Ui.round(this, manual ? 0xFF3A3F47 : 0xFFFFC94D, 16));
            Ui.fit(b);
            b.setOnClickListener(v -> fix.run());
            r.addView(b, new LinearLayout.LayoutParams(dp(96), dp(36)));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(46));
        lp.bottomMargin = dp(4);
        checks.addView(r, lp);
    }

    void openAppSettings() {
        try {
            startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            Toast.makeText(this, "Откройте настройки приложения вручную", Toast.LENGTH_LONG).show();
        }
    }

    void openAutostart() {
        String[][] comps = {
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"}};
        for (String[] c : comps) {
            try {
                startActivity(new android.content.Intent().setComponent(new android.content.ComponentName(c[0], c[1])));
                return;
            } catch (Exception ignored) {}
        }
        openAppSettings();
    }

    TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFFAAAAAA);
        t.setTextSize(13);
        t.setPadding(0, dp(16), 0, dp(6));
        return t;
    }

    Button chip(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        Ui.fit(b);
        return b;
    }

    void paint(Button b, boolean on) {
        b.setBackground(Ui.round(this, on ? 0xFF66D17A : 0xFF2A2E35, 18));
        b.setTextColor(on ? 0xFF08210E : 0xFFDDDDDD);
    }
}
