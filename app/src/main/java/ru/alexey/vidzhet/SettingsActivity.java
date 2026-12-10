package ru.alexey.vidzhet;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

public class SettingsActivity extends Activity {
    static final String LINK = "https://github.com/Alexey-Print/vidzhet/releases/download/latest/vidzhet.apk";
    SharedPreferences p;
    FrameLayout preview;
    LinearLayout root;
    Button updBtn;
    TextView birthdayWidgetStatus, currentSummary;
    boolean previewQueued;
    Switch inlineSwitch;

    int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences(ClockWidget.P, MODE_PRIVATE);
        getWindow().setStatusBarColor(Color.BLACK);
        if (getIntent().getBooleanExtra("birthdayWidgets", false)) buildBirthdaySettings();
        else build();
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
        }
    }

    boolean dialMode;

    void build() {
        dialMode = getIntent().getBooleanExtra("dial", false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF111317);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));

        preview = new FrameLayout(this);
        root.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
        preview.addOnLayoutChangeListener((v, l, t, right, bottom, oldL, oldT, oldR, oldB) -> {
            if (right - l != oldR - oldL && right > l) queuePreview();
        });
        refresh();

        updBtn = new Button(this);
        updBtn.setText("Есть новая версия — обновить");
        updBtn.setAllCaps(false);
        updBtn.setTextSize(15);
        updBtn.setTextColor(0xFF3A1D00);
        updBtn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFFF8A3D));
        Ui.fit(updBtn);
        updBtn.setOnClickListener(v -> Updater.install(this));
        updBtn.setVisibility(!dialMode && Updater.hasUpdate(this) ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-1, dp(44));
        up.topMargin = dp(4);
        root.addView(updBtn, up);


        // кнопки сразу под виджетом — всегда видны
        Button save = new Button(this);
        save.setText("Сохранить");
        save.setAllCaps(false);
        save.setTextSize(15);
        save.setTextColor(0xFF08210E);
        save.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF66D17A));
        save.setOnClickListener(v -> {
            ClockWidget.updateAll(this);
            Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
            finish();
        });
        Button share = new Button(this);
        share.setText("Поделиться");
        share.setAllCaps(false);
        share.setTextSize(15);
        share.setTextColor(Color.WHITE);
        share.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF3A3F47));
        share.setOnClickListener(v -> {
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND);
            i.setType("application/vnd.android.package-archive");
            i.putExtra(android.content.Intent.EXTRA_STREAM, FilesProvider.APK);
            i.setClipData(android.content.ClipData.newRawUri(FilesProvider.NAME, FilesProvider.APK));
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(android.content.Intent.createChooser(i, "Отправить программу"));
        });
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, dp(44), 1);
        l1.rightMargin = dp(6);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, dp(44), 1);
        l2.leftMargin = dp(6);
        if (dialMode) {
            share.setText("‹ Назад");
            share.setOnClickListener(v -> finish());
        }
        Ui.fit(share);
        Ui.fit(save);
        btns.addView(share, l1);
        btns.addView(save, l2);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = dp(4);
        root.addView(btns, bp);
        if (!dialMode) {
            Button home = new Button(this);
            home.setText("На рабочий стол");
            home.setAllCaps(false);
            home.setTextSize(14);
            home.setTextColor(Color.WHITE);
            home.setBackground(Ui.round(this, 0xFF2A2E35, 18));
            Ui.fit(home);
            home.setOnClickListener(v -> {
                ClockWidget.updateAll(this);
                try {
                    android.content.Intent desktop = new android.content.Intent(android.content.Intent.ACTION_MAIN);
                    desktop.addCategory(android.content.Intent.CATEGORY_HOME);
                    desktop.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(desktop);
                } catch (RuntimeException ignored) {
                    Toast.makeText(this, "Настройки сохранены", Toast.LENGTH_SHORT).show();
                }
                finish();
            });
            LinearLayout.LayoutParams homeParams = new LinearLayout.LayoutParams(-1, dp(40));
            homeParams.topMargin = dp(4);
            root.addView(home, homeParams);
        }
        if (!dialMode) {
            currentSummary = label("");
            currentSummary.setTextSize(12);
            currentSummary.setTextColor(0xFFA8DDB2);
            root.addView(currentSummary);
            updateCurrentSummary();
        }

        // если виджета на экране нет — кнопка, которая сама предлагает его поставить
        android.appwidget.AppWidgetManager awm = android.appwidget.AppWidgetManager.getInstance(this);
        android.content.ComponentName cn = new android.content.ComponentName(this, ClockWidget.class);
        if (!dialMode && awm.getAppWidgetIds(cn).length == 0) {
            Button pin = new Button(this);
            pin.setText("Поставить виджет на экран");
            pin.setAllCaps(false);
            pin.setTextSize(15);
            pin.setTextColor(0xFF062033);
            pin.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF4FC3F7));
            pin.setOnClickListener(v -> {
                if (!requestPinSafely(awm, cn)) {
                    new android.app.AlertDialog.Builder(this)
                        .setTitle("Добавление виджета")
                        .setMessage("Удерживайте палец на свободном месте рабочего стола, откройте «Виджеты» и выберите «Моё время».")
                        .setPositiveButton("Понятно", null).show();
                }
            });
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, dp(44));
            pp.topMargin = dp(4);
            root.addView(pin, pp);
        }

        LinearLayout main = root;
        if (!dialMode) {
            addBirthdayWidgetPicker(main);
            TextView heading = new TextView(this);
            heading.setText("Настройки виджета");
            heading.setTextColor(0xFF66D17A);
            heading.setTextSize(20);
            heading.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(-1, -2);
            headingParams.topMargin = dp(14);
            headingParams.bottomMargin = dp(2);
            main.addView(heading, headingParams);
            root = section(main, "Общий вид и размеры");
            widgetModeRows();
            Switch cake = new Switch(this);
            cake.setText("Показывать тортик (дни рождения)");
            cake.setTextSize(14);
            cake.setTextColor(Color.WHITE);
            cake.setChecked(ClockWidget.showCake(p));
            int[][] cakeStates = {{android.R.attr.state_checked}, {}};
            cake.setThumbTintList(new android.content.res.ColorStateList(cakeStates, new int[]{0xFF66D17A, 0xFFBDBDBD}));
            cake.setTrackTintList(new android.content.res.ColorStateList(cakeStates, new int[]{0xFF2E6B3A, 0xFF555555}));
            cake.setOnCheckedChangeListener((v, on) -> {
                p.edit().putBoolean("showCake", on).apply();
                refresh();
            });
            root.addView(cake, new LinearLayout.LayoutParams(-1, dp(44)));
            addInlineSwitch(root);
            root = section(main, "Оформление календаря");
            colorRow("Дата", "date", null);
            colorRow("День недели", "wday", null);
            colorRow("Кружок «сегодня»", "today", null);
            colorRow("Выходные дни", "weekend", null);
            root = section(main, "Цифровые часы");
            colorRow("Цвет цифровых часов", "time", null);
            root = section(main, "Стрелочные часы");
        }

        {
        if (android.os.Build.VERSION.SDK_INT < 31) {
            root.addView(label("На Android 8–11: стандартные стрелочные часы без секундной стрелки. Размеры панелей меняются средствами рабочего стола; размер текста — в настройках."));
        } else {
        Switch sw = new Switch(this);
        sw.setChecked(ClockWidget.showSec(p));
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new android.content.res.ColorStateList(st, new int[]{0xFF66D17A, 0xFFBDBDBD}));
        sw.setTrackTintList(new android.content.res.ColorStateList(st, new int[]{0xFF2E6B3A, 0xFF555555}));
        sw.setOnCheckedChangeListener((v, on) -> { p.edit().putBoolean("showSec", on).apply(); refresh(); });
        colorRow("Секундная стрелка", "second", sw);

        root.addView(label("Циферблат"));
        LinearLayout nrow = new LinearLayout(this);
        nrow.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"Чёрточки", "+ цифры", "Крупные цифры"};
        Button[] opts = new Button[3];
        for (int k = 0; k < 3; k++) {
            Button o = new Button(this);
            o.setText(names[k]);
            o.setAllCaps(false);
            Ui.fit(o);
            final int idx = k;
            o.setOnClickListener(v -> {
                p.edit().putInt("dial", idx).apply();
                for (int j = 0; j < 3; j++) paintOpt(opts[j], j == idx);
                refresh();
            });
            opts[k] = o;
            paintOpt(o, k == ClockWidget.dialStyle(p));
            LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(0, dp(38), k == 2 ? 1.4f : 1f);
            op.leftMargin = k == 0 ? 0 : dp(4);
            nrow.addView(o, op);
        }
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = dp(2);
        root.addView(nrow, np);
        colorRow("Цвет цифр", "dialc", null);
        colorRow("Цвет часовой и минутной стрелок", "handc", null);
        }
        Button alarm = new Button(this);
        alarm.setText("Открыть будильник");
        alarm.setAllCaps(false);
        alarm.setTextColor(Color.WHITE);
        alarm.setBackground(Ui.round(this, 0xFF2A2E35, 18));
        Ui.fit(alarm);
        alarm.setOnClickListener(v -> {
            try {
                startActivity(new android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS));
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, "Будильник недоступен", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(alarm, new LinearLayout.LayoutParams(-1, dp(44)));
        }
        root = main;

        if (!dialMode) {
        root = section(main, "Фон и прозрачность");
        // фон: подпись и ползунок в одну строку
        LinearLayout fon = new LinearLayout(this);
        fon.setOrientation(LinearLayout.HORIZONTAL);
        fon.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView al = label("Прозрачность " + (100 - ClockWidget.alpha(p)) + "%");
        al.setPadding(0, 0, 0, 0);
        fon.addView(al, new LinearLayout.LayoutParams(dp(142), -2));
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(100 - ClockWidget.alpha(p));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean u) {
                al.setText("Прозрачность " + v + "%");
                p.edit().putInt("alpha", 100 - v).apply(); refresh();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        fon.addView(sb, new LinearLayout.LayoutParams(0, dp(36), 1));
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.topMargin = dp(6);
        root.addView(fon, fp);
        root = main;

        TextView hint = new TextView(this);
        String ver = "";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) {}
        hint.setText("Цифровое время — настройки, календарь — большой календарь, тортик — дни рождения. В режиме «Только часы» стрелки тоже открывают настройки. В общем виджете стрелки открывают будильник.");
        hint.setTextColor(0xFF9A9A9A);
        hint.setTextSize(11);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(4);
        root.addView(hint, hp);

        LinearLayout vr = Updater.versionRow(this);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = dp(4);
        root.addView(vr, vp);
        }

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setBackgroundColor(0xFF111317);
        sv.addView(root);
        setContentView(sv);
    }

    // Все разделы свёрнуты при входе; основной заголовок остаётся выделенным.
    LinearLayout section(LinearLayout parent, String title) {
        Button header = new Button(this);
        header.setAllCaps(false);
        boolean primary = "Общий вид и размеры".equals(title);
        header.setTextSize(primary ? 16 : 13);
        header.setTextColor(primary ? 0xFF94E5A0 : 0xFFE0E3E7);
        header.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        header.setPadding(dp(14), 0, dp(12), 0);
        header.setBackground(Ui.round(this, primary ? 0xFF244533 : 0xFF272B31, 14));
        header.setText(title + "  ▾");
        Ui.fit(header);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, dp(primary ? 44 : 36));
        hp.topMargin = dp(primary ? 6 : 5);
        parent.addView(header, hp);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setVisibility(View.GONE);
        body.setPadding(0, dp(4), 0, dp(4));
        parent.addView(body, new LinearLayout.LayoutParams(-1, -2));
        header.setOnClickListener(v -> {
            boolean open = body.getVisibility() != View.VISIBLE;
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            header.setText(title + (open ? "  ▴" : "  ▾"));
            header.setTextColor(open || primary ? 0xFF94E5A0 : 0xFFE0E3E7);
            header.setBackground(Ui.round(this, open || primary ? 0xFF244533 : 0xFF272B31, 14));
        });
        return body;
    }

    // Независимые виджеты: не меняют выбранный режим основного виджета.
    void addBirthdayWidgetPicker(LinearLayout parent) {
        TextView heading = label("Отдельные виджеты дней рождения");
        heading.setTextColor(0xFFFF91C5);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(8);
        parent.addView(heading, hp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button icon = birthdayPinButton("Ярлык ДР", BirthdayIconWidget.class);
        Button countdown = birthdayPinButton("Обратный отсчёт", BirthdayCountdownWidget.class);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(0, dp(44), 1);
        ip.rightMargin = dp(4);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, dp(44), 1);
        cp.leftMargin = dp(4);
        row.addView(icon, ip);
        row.addView(countdown, cp);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));

        birthdayWidgetStatus = label("");
        birthdayWidgetStatus.setTextSize(11);
        birthdayWidgetStatus.setTextColor(0xFFB7B7B7);
        parent.addView(birthdayWidgetStatus);
        updateBirthdayWidgetStatus();
        if (!getIntent().getBooleanExtra("birthdayWidgets", false)) {
            Button options = birthdayAction("Настройки дней рождения");
            options.setOnClickListener(v -> startActivity(new android.content.Intent(this, SettingsActivity.class)
                    .putExtra("birthdayWidgets", true)));
            parent.addView(options, new LinearLayout.LayoutParams(-1, dp(38)));
        }
    }

    static boolean requestPinSafely(android.appwidget.AppWidgetManager manager, android.content.ComponentName provider) {
        try {
            return manager != null && manager.isRequestPinAppWidgetSupported() && manager.requestPinAppWidget(provider, null, null);
        } catch (RuntimeException e) {
            android.util.Log.w("SettingsActivity", "Launcher declined widget pin", e);
            return false;
        }
    }

    Button birthdayPinButton(String name, Class<?> provider) {
        Button b = new Button(this);
        b.setText(name);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(0xFFFFD4E9);
        b.setBackground(Ui.round(this, 0xFF47283E, 14));
        Ui.fit(b);
        b.setOnClickListener(v -> {
            android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(this);
            android.content.ComponentName cn = new android.content.ComponentName(this, provider);
            if (requestPinSafely(m, cn)) {
                Toast.makeText(this, "Подтвердите добавление на рабочий стол", Toast.LENGTH_SHORT).show();
            } else {
                new android.app.AlertDialog.Builder(this)
                        .setTitle("Добавление виджета")
                        .setMessage("Удерживайте палец на рабочем столе, откройте «Виджеты», найдите «Моё время» и выберите нужный виджет дней рождения.")
                        .setPositiveButton("Понятно", null).show();
            }
        });
        return b;
    }

    void updateBirthdayWidgetStatus() {
        if (birthdayWidgetStatus == null) return;
        android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(this);
        int icons = m.getAppWidgetIds(new android.content.ComponentName(this, BirthdayIconWidget.class)).length;
        int timers = m.getAppWidgetIds(new android.content.ComponentName(this, BirthdayCountdownWidget.class)).length;
        birthdayWidgetStatus.setText("На экране: ярлык — " + (icons > 0 ? "есть" : "нет")
                + ", отсчёт — " + (timers > 0 ? "есть" : "нет") + ". Нажмите, чтобы добавить.");
    }

    void updateCurrentSummary() {
        if (currentSummary == null) return;
        int mode = ClockWidget.mode(p);
        String[] names = {"Календарь и часы", "Только календарь", "Только часы"};
        currentSummary.setText("Сейчас: " + names[mode]
                + (mode == 2 ? "" : " · календарь " + ClockWidget.size(p, "calendarSize") + "%")
                + (mode == 1 ? "" : " · часы " + ClockWidget.size(p, "clockSize") + "%")
                + "\nТортик: " + (ClockWidget.showCake(p) ? "вкл." : "выкл.")
                + " · отсчёт под часами: " + (BirthdayCountdownWidget.inline(p) && mode != 1 ? "вкл." : "выкл."));
    }

    Button birthdayAction(String title) {
        Button b = new Button(this);
        b.setText(title); b.setAllCaps(false); b.setTextSize(14);
        b.setTextColor(0xFFFFD4E9); b.setBackground(Ui.round(this, 0xFF47283E, 14));
        Ui.fit(b);
        return b;
    }

    // Match the existing cake and second-hand switches in both states.
    void tintBirthdaySwitch(Switch sw) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new android.content.res.ColorStateList(states, new int[]{0xFF66D17A, 0xFFBDBDBD}));
        sw.setTrackTintList(new android.content.res.ColorStateList(states, new int[]{0xFF2E6B3A, 0xFF555555}));
    }

    void addInlineSwitch(LinearLayout parent) {
        Switch sw = new Switch(this);
        sw.setText("Отсчёт под стрелочными часами");
        sw.setTextSize(14); sw.setTextColor(Color.WHITE);
        sw.setChecked(BirthdayCountdownWidget.inline(p));
        tintBirthdaySwitch(sw);
        inlineSwitch = sw;
        sw.setOnCheckedChangeListener((v, checked) -> {
            p.edit().putBoolean("inlineBirthday", checked).apply();
            refresh();
        });
        parent.addView(sw, new LinearLayout.LayoutParams(-1, dp(48)));
    }

    void buildBirthdaySettings() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF111317);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        TextView title = label("Настройки дней рождения");
        title.setTextColor(0xFFFF91C5); title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);
        addBirthdayWidgetPicker(root);

        addInlineSwitch(root);
        Switch seconds = new Switch(this);
        seconds.setText("Показывать секунды");
        seconds.setTextColor(Color.WHITE); seconds.setTextSize(14);
        seconds.setChecked(BirthdayCountdownWidget.seconds(p));
        tintBirthdaySwitch(seconds);
        seconds.setOnCheckedChangeListener((v, checked) -> {
            p.edit().putBoolean("birthdaySeconds", checked).apply();
            refresh();
        });
        root.addView(seconds, new LinearLayout.LayoutParams(-1, dp(44)));
        TextView minuteNote = label("Без секунд время обновляется примерно раз в минуту; Android может задерживать обновление.");
        minuteNote.setTextSize(11); minuteNote.setTextColor(0xFF9A9A9A);
        root.addView(minuteNote);

        root.addView(label("Цвет обратного отсчёта"));
        LinearLayout colors = new LinearLayout(this);
        int[] values = {0xFFFFD56D, 0xFFFF91C5, 0xFF66D17A, 0xFF4FC3F7, 0xFFFFFFFF};
        String[] labels = {"Золотой", "Розовый", "Зелёный", "Голубой", "Белый"};
        Button[] swatches = new Button[values.length];
        for (int i = 0; i < values.length; i++) {
            final int index = i;
            Button b = new Button(this);
            b.setText("●"); b.setTextColor(values[i]); b.setTextSize(24);
            b.setContentDescription(labels[i]); b.setAllCaps(false);
            b.setBackground(Ui.round(this, BirthdayCountdownWidget.color(p) == values[i] ? 0xFF555C65 : 0xFF272B31, 10));
            swatches[i] = b;
            b.setOnClickListener(v -> {
                p.edit().putInt("birthdayTimerColor", values[index]).apply();
                for (int k = 0; k < values.length; k++)
                    swatches[k].setBackground(Ui.round(this, k == index ? 0xFF555C65 : 0xFF272B31, 10));
                refresh();
            });
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, dp(40), 1);
            bp.leftMargin = dp(2); bp.rightMargin = dp(2);
            colors.addView(b, bp);
        }
        root.addView(colors);
        birthdaySlider("Размер отдельного отсчёта", "birthdayTimerSize", 80, 120, BirthdayCountdownWidget.size(p));
        birthdaySlider("Прозрачность отдельного отсчёта", "birthdayBgOpacity", 0, 100, 100 - BirthdayCountdownWidget.opacity(p));

        Button remove = birthdayAction("Убрать отдельный виджет");
        remove.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setTitle("Убрать виджет")
                .setMessage("На рабочем столе удерживайте нужный виджет и нажмите «Удалить». Дни рождения и уведомления сохранятся. Android не позволяет приложению удалить виджет вместо рабочего стола.")
                .setPositiveButton("Понятно", null).show());
        root.addView(remove, new LinearLayout.LayoutParams(-1, dp(44)));
        Button back = birthdayAction("Готово");
        back.setOnClickListener(v -> { refresh(); finish(); });
        root.addView(back, new LinearLayout.LayoutParams(-1, dp(44)));
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    void birthdaySlider(String title, String key, int min, int max, int value) {
        TextView t = label(title + " " + value + "%");
        root.addView(t);
        SeekBar slider = new SeekBar(this);
        slider.setMax((max - min) / 5);
        slider.setProgress((value - min) / 5);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                int n = min + progress * 5;
                t.setText(title + " " + n + "%");
                p.edit().putInt(key, "birthdayBgOpacity".equals(key) ? 100 - n : n).apply();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { refresh(); }
        });
        root.addView(slider, new LinearLayout.LayoutParams(-1, dp(40)));
    }

    void widgetModeRows() {
        root.addView(label("Вид виджета"));
        android.widget.RadioGroup modes = new android.widget.RadioGroup(this);
        modes.setOrientation(LinearLayout.VERTICAL);
        String[] names = {"Календарь и часы", "Только календарь", "Только часы"};
        int[] ids = new int[names.length];
        for (int i = 0; i < names.length; i++) {
            android.widget.RadioButton b = new android.widget.RadioButton(this);
            ids[i] = View.generateViewId();
            b.setId(ids[i]); b.setText(names[i]); b.setTextColor(Color.WHITE);
            b.setTextSize(14);
            b.setButtonTintList(android.content.res.ColorStateList.valueOf(0xFF66D17A));
            modes.addView(b, new android.widget.RadioGroup.LayoutParams(-1, dp(36)));
        }
        root.addView(modes);
        modes.check(ids[ClockWidget.mode(p)]);
        boolean legacy = android.os.Build.VERSION.SDK_INT < 31;
        LinearLayout calendar = sizeRow(legacy ? "Размер текста календаря" : "Размер календаря", "calendarSize");
        LinearLayout clock = sizeRow(legacy ? "Размер текста часов" : "Размер часов", "clockSize");
        calendar.setVisibility(ClockWidget.mode(p) == 2 ? View.GONE : View.VISIBLE);
        clock.setVisibility(ClockWidget.mode(p) == 1 ? View.GONE : View.VISIBLE);
        modes.setOnCheckedChangeListener((g, checked) -> {
            for (int i = 0; i < ids.length; i++) if (ids[i] == checked) {
                p.edit().putInt("widgetMode", i).apply();
                calendar.setVisibility(i == 2 ? View.GONE : View.VISIBLE);
                clock.setVisibility(i == 1 ? View.GONE : View.VISIBLE);
                refresh(); break;
            }
        });
        Button reset = new Button(this);
        reset.setText("Вернуть исходные размеры");
        reset.setAllCaps(false); reset.setTextSize(14); reset.setTextColor(Color.WHITE);
        reset.setBackground(Ui.round(this, 0xFF2A2E35, 18)); Ui.fit(reset);
        reset.setOnClickListener(v -> {
            p.edit().putInt("calendarSize", 100).putInt("clockSize", 100).apply();
            ((SeekBar) calendar.getChildAt(1)).setProgress(8);
            ((SeekBar) clock.getChildAt(1)).setProgress(8);
            refresh();
        });
        root.addView(reset, new LinearLayout.LayoutParams(-1, dp(40)));
        TextView note = label(legacy ? "Android 8–11: ползунки меняют текст. Размер автоматически ограничен доступным местом." : "Размер автоматически ограничивается свободным местом. 100% — исходный размер.");
        note.setTextSize(11); note.setTextColor(0xFF9A9A9A);
        root.addView(note);
    }

    LinearLayout sizeRow(String name, String key) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        TextView caption = label(name + " " + ClockWidget.size(p, key) + "%");
        row.addView(caption);
        SeekBar slider = new SeekBar(this);
        slider.setMax(16);
        slider.setProgress((ClockWidget.size(p, key) - 60) / 5);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                int value = 60 + v * 5;
                caption.setText(name + " " + value + "%");
                p.edit().putInt(key, value).apply();
                if (user) { updateCurrentSummary(); queuePreview(); }
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { refresh(); }
        });
        row.addView(slider, new LinearLayout.LayoutParams(-1, dp(36)));
        root.addView(row);
        return row;
    }

    void paintOpt(Button o, boolean sel) {
        o.setBackground(Ui.round(this, sel ? 0xFF66D17A : 0xFF2A2E35, 18));
        o.setTextColor(sel ? 0xFF08210E : 0xFFDDDDDD);
    }

    TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(14);
        t.setPadding(0, dp(4), 0, 0);
        return t;
    }

    void colorRow(String title, String key, View extra) {
        if (extra == null) {
            root.addView(label(title));
        } else {
            LinearLayout h = new LinearLayout(this);
            h.setOrientation(LinearLayout.HORIZONTAL);
            h.setGravity(Gravity.CENTER_VERTICAL);
            h.addView(label(title), new LinearLayout.LayoutParams(0, -2, 1));
            h.addView(extra);
            root.addView(h);
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int sel = p.getInt(key, defaultFor(key));
        View[] rings = new View[Pal.COLORS.length];
        for (int i = 0; i < Pal.COLORS.length; i++) {
            FrameLayout cell = new FrameLayout(this);
            View sw = new View(this);
            sw.setBackgroundResource(Pal.SWATCH[i]);
            FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER);
            cell.addView(sw, sp);
            View ring = new View(this);
            ring.setBackgroundResource(R.drawable.ring);
            ring.setVisibility(i == sel ? View.VISIBLE : View.INVISIBLE);
            cell.addView(ring, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
            rings[i] = ring;
            final int idx = i;
            cell.setOnClickListener(v -> {
                p.edit().putInt(key, idx).apply();
                for (int k = 0; k < rings.length; k++) rings[k].setVisibility(k == idx ? View.VISIBLE : View.INVISIBLE);
                refresh();
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, dp(30), 1));
        }
        root.addView(row);
    }

    int defaultFor(String key) {
        switch (key) {
            case "time": return ClockWidget.time(p);
            case "today": return ClockWidget.today(p);
            case "date": return ClockWidget.date(p);
            case "wday": return ClockWidget.wday(p);
            case "dialc": return ClockWidget.dialColor(p);
            case "handc": return ClockWidget.handColor(p);
            case "weekend": return ClockWidget.weekend(p);
            default: return ClockWidget.second(p);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (inlineSwitch != null && inlineSwitch.isChecked() != BirthdayCountdownWidget.inline(p))
            inlineSwitch.setChecked(BirthdayCountdownWidget.inline(p));
        refresh();
        updateBirthdayWidgetStatus();
    }

    void refresh() {
        ClockWidget.updateAll(this);
        updateCurrentSummary();
        queuePreview();
    }

    void queuePreview() {
        if (preview == null || previewQueued) return;
        previewQueued = true;
        preview.post(() -> {
            previewQueued = false;
            refreshPreview();
        });
    }

    void refreshPreview() {
        if (preview == null) return;
        try {
            float density = getResources().getDisplayMetrics().density;
            float width = preview.getWidth() > 0 ? preview.getWidth() / density :
                    getResources().getDisplayMetrics().widthPixels / density - 24;
            float height = preview.getHeight() > 0 ? preview.getHeight() / density : 150;
            android.widget.RemoteViews remote = ClockWidget.build(this, width, height);
            View v;
            try {
                v = remote.apply(this, preview);
            } catch (RuntimeException directError) {
                // Some launchers support RemoteViews actions which require a real widget host.
                android.appwidget.AppWidgetManager manager = android.appwidget.AppWidgetManager.getInstance(this);
                android.content.ComponentName provider = new android.content.ComponentName(this, ClockWidget.class);
                android.appwidget.AppWidgetProviderInfo info = null;
                for (android.appwidget.AppWidgetProviderInfo item : manager.getInstalledProviders()) {
                    if (provider.equals(item.provider)) { info = item; break; }
                }
                if (info == null) throw directError;
                android.appwidget.AppWidgetHostView host = new android.appwidget.AppWidgetHostView(this);
                int[] ids = manager.getAppWidgetIds(provider);
                host.setAppWidget(ids.length > 0 ? ids[0] : android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID, info);
                host.setPadding(0, 0, 0, 0);
                host.updateAppWidget(remote);
                v = host;
            }
            // Never remove the last successful preview before a replacement is ready.
            preview.removeAllViews();
            preview.addView(v, new FrameLayout.LayoutParams(-1, -1));
        } catch (RuntimeException e) {
            android.util.Log.e("SettingsActivity", "Preview rendering failed", e);
            if (preview.getChildCount() == 0) {
                TextView error = label("Предпросмотр недоступен. Текущие параметры указаны ниже.");
                error.setGravity(Gravity.CENTER);
                preview.addView(error, new FrameLayout.LayoutParams(-1, -1));
            }
        }
    }
}
