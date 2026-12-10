package ru.alexey.vidzhet;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import java.util.Calendar;
import java.util.Collections;

public class CompatSmoke extends Instrumentation {
    private boolean promo;
    @Override public void onCreate(Bundle b) { super.onCreate(b); promo = b != null && "true".equals(b.getString("promo")); start(); }
    static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    static android.widget.Button findHeader(View v, String title) {
        if (v instanceof android.widget.Button && ((android.widget.Button)v).getText().toString().startsWith(title))
            return (android.widget.Button)v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup)v;
            for (int i=0;i<g.getChildCount();i++) {
                android.widget.Button found = findHeader(g.getChildAt(i),title);
                if (found != null) return found;
            }
        }
        return null;
    }
    void writePng(Context c, String name, android.graphics.Bitmap bitmap) throws Exception {
        require(bitmap != null && bitmap.getWidth() > 0 && bitmap.getHeight() > 0, "Screenshot " + name);
        try (java.io.FileOutputStream out = c.openFileOutput("promo-"+name+".png", Context.MODE_PRIVATE)) {
            require(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out), "PNG " + name);
        }
        bitmap.recycle();
    }
    void capture(Context c, String name) throws Exception {
        waitForIdleSync();
        android.os.SystemClock.sleep(650);
        writePng(c, name, getUiAutomation().takeScreenshot());
    }
    void render(Context c, String name, RemoteViews rv, int w, int h) throws Exception {
        final android.graphics.Bitmap[] image = new android.graphics.Bitmap[1];
        runOnMainSync(() -> {
            float density = c.getResources().getDisplayMetrics().density;
            int width = Math.round(w*density), height = Math.round(h*density);
            FrameLayout frame = new FrameLayout(c);
            View view = rv.apply(c, frame);
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            view.layout(0,0,width,height);
            image[0] = android.graphics.Bitmap.createBitmap(width,height,android.graphics.Bitmap.Config.ARGB_8888);
            view.draw(new android.graphics.Canvas(image[0]));
        });
        writePng(c, name, image[0]);
    }
    Activity open(Class<? extends Activity> cls) {
        return startActivitySync(new android.content.Intent(getTargetContext(),cls)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    void close(Activity a) { runOnMainSync(a::finish); waitForIdleSync(); }
    void shell(String command) throws Exception {
        try (android.os.ParcelFileDescriptor fd = getUiAutomation().executeShellCommand(command);
             java.io.InputStream in = new java.io.FileInputStream(fd.getFileDescriptor())) {
            byte[] buf = new byte[1024]; while (in.read(buf) != -1) {}
        }
    }
    void capturePromo(Context c) throws Exception {
        // Only disposable emulator data, never real users.
        java.util.Locale ru = new java.util.Locale("ru","RU");
        java.util.Locale.setDefault(ru);
        android.content.res.Configuration cfg = new android.content.res.Configuration(c.getResources().getConfiguration());
        cfg.setLocale(ru);
        c.getResources().updateConfiguration(cfg,c.getResources().getDisplayMetrics());
        android.app.NotificationManager nm = c.getSystemService(android.app.NotificationManager.class);
        runOnMainSync(() -> { Birthdays.save(c,Collections.emptyList()); nm.cancelAll(); });
        Calendar date = Calendar.getInstance(); date.add(Calendar.DAY_OF_MONTH,7);
        EditBirthdayActivity editor = (EditBirthdayActivity) open(EditBirthdayActivity.class);
        android.graphics.Bitmap photo;
        try (java.io.InputStream input = getContext().getAssets().open("demo-person.jpg")) {
            photo = android.graphics.BitmapFactory.decodeStream(input);
        }
        require(photo != null, "Demo portrait");
        runOnMainSync(() -> {
            editor.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            editor.name.setText("Марина");
            editor.day.setText(String.valueOf(date.get(Calendar.DAY_OF_MONTH)));
            editor.month.setSelection(date.get(Calendar.MONTH));
            editor.year.setText("");
            editor.askPhoto();
        });
        capture(c,"01-photo-menu");
        getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
        waitForIdleSync();
        runOnMainSync(() -> { editor.newPhoto = photo; editor.showPhoto(photo); });
        capture(c,"02-add-birthday");
        runOnMainSync(editor::save);
        waitForIdleSync();
        java.util.List<Birthdays.B> people = Birthdays.load(c);
        require(people.size() == 1 && Birthdays.photo(c,people.get(0).id) != null, "Birthday and demo photo saved");
        Activity list = open(BirthdaysActivity.class);
        android.os.SystemClock.sleep(2200);
        capture(c,"03-birthdays");
        close(list);
        SharedPreferences p = c.getSharedPreferences(ClockWidget.P, Context.MODE_PRIVATE);
        p.edit().putBoolean("showCake",true).putBoolean("showSec",true).putBoolean("inlineBirthday",true)
            .putInt("calendarSize",100).putInt("clockSize",100).putInt("alpha",100).commit();
        for (int mode : new int[]{0,1,2}) {
            p.edit().putInt("widgetMode",mode).commit();
            render(c,"widget-"+mode,ClockWidget.build(c,340,175),340,175);
        }
        Bundle opts = new Bundle();
        opts.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,300);
        opts.putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,85);
        render(c,"birthday-countdown",BirthdayCountdownWidget.build(c,opts),300,85);
        render(c,"birthday-icon",new RemoteViews(c.getPackageName(),R.layout.birthday_icon),85,85);
        for (int mode : new int[]{1,2}) {
            p.edit().putInt("widgetMode",mode).commit();
            Activity preview = open(SettingsActivity.class);
            capture(c,"preview-"+mode);
            close(preview);
        }
        p.edit().putInt("widgetMode",0).commit();
        Activity settings = open(SettingsActivity.class);
        capture(c,"04-settings");
        close(settings);
        Activity reminder = open(RemindersActivity.class);
        capture(c,"05-reminders");
        close(reminder);
        Birthdays.B person = people.get(0);
        Calendar soon = Calendar.getInstance(); soon.add(Calendar.DAY_OF_MONTH,3);
        person.day = soon.get(Calendar.DAY_OF_MONTH); person.month = soon.get(Calendar.MONTH)+1;
        runOnMainSync(() -> {
            Birthdays.save(c,Collections.singletonList(person));
            nm.cancelAll();
            Reminders.post(c,person,3);
        });
        android.os.SystemClock.sleep(1000);
        android.service.notification.StatusBarNotification[] active = nm.getActiveNotifications();
        require(active.length == 1, "Actual reminder posted");
        android.app.Notification actual = active[0].getNotification();
        require("Марина: день рождения через 3 дня".contentEquals(actual.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)), "Natural Russian reminder title");
        require(actual.getSmallIcon().getResId() == R.drawable.ic_cake_notify && actual.getLargeIcon() != null, "Notification silhouette and photo");
        shell("input keyevent KEYCODE_HOME");
        shell("cmd statusbar expand-notifications");
        capture(c,"06-notification-shade");
        shell("cmd statusbar collapse");
        nm.cancelAll();
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context c = getTargetContext();
            if (promo) { capturePromo(c); result.putString("stream", "PASS: real promo captures"); finish(Activity.RESULT_OK, result); return; }
            runOnMainSync(() -> {
                SharedPreferences p = c.getSharedPreferences(ClockWidget.P, Context.MODE_PRIVATE);
                Birthdays.B person = new Birthdays.B();
                Calendar tomorrow = Calendar.getInstance();
                tomorrow.add(Calendar.DAY_OF_MONTH, 1);
                person.name = "Тест";
                person.day = tomorrow.get(Calendar.DAY_OF_MONTH);
                person.month = tomorrow.get(Calendar.MONTH) + 1;
                Birthdays.save(c, Collections.singletonList(person));
                require(Birthdays.load(c).size() == 1, "Birthday save/load");
                for (int mode = 0; mode < 3; mode++) {
                    for (int size : new int[]{60, 100, 140}) {
                        for (boolean seconds : new boolean[]{false,true}) {
                            p.edit().putInt("widgetMode", mode).putInt("clockSize", size)
                                .putInt("calendarSize", size).putBoolean("birthdaySeconds", seconds)
                                .putBoolean("showSec", seconds).putBoolean("showCake", true)
                                .putBoolean("inlineBirthday", true).commit();
                            FrameLayout parent = new FrameLayout(c);
                            RemoteViews rv = ClockWidget.build(c, 300, 150);
                            View v = rv.apply(c, parent);
                            v.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(150, View.MeasureSpec.EXACTLY));
                            v.layout(0,0,300,150);
                            require(v.findViewById(R.id.left).getVisibility() == (mode==2?View.GONE:View.VISIBLE), "Calendar mode");
                            if (v.findViewById(R.id.right) != null)
                                require(v.findViewById(R.id.right).getVisibility() == (mode==1?View.GONE:View.VISIBLE), "Clock mode");
                            require(v.findViewById(R.id.c0) != null, "Calendar cells");
                            require(v.findViewById(R.id.inline_birthday).getVisibility() == (mode==1?View.GONE:View.VISIBLE), "Inline timer");
                            Bundle opts = new Bundle();
                            View countdown = BirthdayCountdownWidget.build(c,opts).apply(c,parent);
                            require(countdown.findViewById(R.id.birthday_timer).getVisibility() == (seconds?View.VISIBLE:View.GONE), "Countdown mode");
                            require(countdown.findViewById(R.id.birthday_status).getVisibility() == (seconds?View.GONE:View.VISIBLE), "Countdown status");
                        }
                    }
                }
                require(BirthdayCountdownWidget.dayText(77).equals("77 дней"), "77 days");
                require(BirthdayCountdownWidget.dayText(4).equals("4 дня"), "4 days");
                require(BirthdayCountdownWidget.dayText(11).equals("11 дней"), "11 days");
                require(BirthdayCountdownWidget.dayText(21).equals("21 день"), "21 days");
                p.edit().putBoolean("birthdaySeconds", true).putBoolean("inlineBirthday", true)
                    .putInt("alpha", 0).putInt("birthdayBgOpacity", 0)
                    .putInt("calendarSize", 100).putInt("clockSize", 100).commit();
                for (int days : new int[]{77, 4, 2, 1, 0}) {
                    Calendar target = Calendar.getInstance();
                    target.add(Calendar.DAY_OF_MONTH, days);
                    person.day = target.get(Calendar.DAY_OF_MONTH);
                    person.month = target.get(Calendar.MONTH) + 1;
                    Birthdays.save(c, Collections.singletonList(person));
                    BirthdayCountdownWidget.Event event = BirthdayCountdownWidget.nearest(Birthdays.load(c));
                    require(event.days == days, "Days to event: " + days);
                    View b = BirthdayCountdownWidget.build(c,new Bundle()).apply(c,new FrameLayout(c));
                    require(b.findViewById(R.id.birthday_background).getVisibility() == View.GONE, "No countdown background");
                    require(b.findViewById(R.id.birthday_timer).getVisibility() == (days == 1 ? View.VISIBLE : View.GONE), "Live only last day");
                    if (days > 1) require(((android.widget.TextView)b.findViewById(R.id.birthday_status)).getText().toString().equals(BirthdayCountdownWidget.dayText(days)), "Day text");
                    p.edit().putInt("widgetMode", 0).commit();
                    View inline = ClockWidget.build(c,300,150).apply(c,new FrameLayout(c));
                    require(inline.findViewById(R.id.inline_timer).getVisibility() == (days == 1 ? View.VISIBLE : View.GONE), "Inline live only last day");
                }
                float density = c.getResources().getDisplayMetrics().density;
                int w = Math.round(300 * density), h = Math.round(120 * density);
                for (int mode : new int[]{1, 2}) {
                    p.edit().putInt("widgetMode", mode).putBoolean("inlineBirthday", false).commit();
                    View v = ClockWidget.build(c, 300, 180).apply(c, new FrameLayout(c));
                    v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                    v.layout(0, 0, w, h);
                    View panel = v.findViewById(mode == 1 ? R.id.left : R.id.right);
                    View header = v.findViewById(mode == 1 ? R.id.date_header : R.id.time);
                    require(panel.getTop() >= 0 && panel.getBottom() <= h, "Single panel fits host");
                    require(header.getHeight() > 0 && header.getTop() >= 0, "Header visible");
                    require(v.findViewById(R.id.bg).getVisibility() == View.GONE, "No main background");
                    android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
                    v.draw(new android.graphics.Canvas(bitmap));
                    require(android.graphics.Color.alpha(bitmap.getPixel(1,1)) == 0, "Transparent corner");
                    try (java.io.FileOutputStream f = c.openFileOutput("widget-mode-" + mode + ".png", Context.MODE_PRIVATE)) {
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, f);
                    } catch (java.io.IOException e) { throw new RuntimeException(e); }
                    bitmap.recycle();
                }
                // 1.50: подложка только вокруг содержимого и меняется вместе с ползунками размеров.
                p.edit().putInt("alpha", 100).putBoolean("inlineBirthday", true).commit();
                int hw = Math.round(300 * density), hh2 = Math.round(180 * density);
                for (int mode : new int[]{1, 2, 0}) {
                    int prevW = -1;
                    for (int size : new int[]{70, 100, 130}) {
                        p.edit().putInt("widgetMode", mode).putInt("calendarSize", size).putInt("clockSize", size).commit();
                        View v = ClockWidget.build(c, 300, 180).apply(c, new FrameLayout(c));
                        v.measure(View.MeasureSpec.makeMeasureSpec(hw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hh2, View.MeasureSpec.EXACTLY));
                        v.layout(0, 0, hw, hh2);
                        View card = v.findViewById(R.id.card), bgv = v.findViewById(R.id.bg);
                        String msg = " mode=" + mode + " size=" + size;
                        // Android 8–11 и исходный большой вид (оба блока, 100%) — прежние разметки без card.
                        if (card == null) {
                            require(android.os.Build.VERSION.SDK_INT < 31 || (mode == 0 && size == 100), "Card present" + msg);
                            continue;
                        }
                        require(card.getLeft() >= 0 && card.getRight() <= hw && card.getTop() >= 0 && card.getBottom() <= hh2, "Card inside host" + msg);
                        require(bgv.getWidth() == card.getWidth() && bgv.getHeight() == card.getHeight(), "Background equals card" + msg);
                        if (mode != 0) require(card.getWidth() < hw * 0.85f, "Background hugs width" + msg);
                        if (mode != 0 && size <= 100) require(card.getHeight() < hh2, "Background hugs height" + msg);
                        if (mode != 0) require(card.getWidth() > prevW, "Background follows size" + msg);
                        prevW = card.getWidth();
                        if (size == 100) {
                            android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(hw, hh2, android.graphics.Bitmap.Config.ARGB_8888);
                            v.draw(new android.graphics.Canvas(bitmap));
                            if (mode != 0) require(android.graphics.Color.alpha(bitmap.getPixel(1, hh2 / 2)) == 0, "Empty side transparent" + msg);
                            try (java.io.FileOutputStream f = c.openFileOutput("widget-card-" + mode + ".png", Context.MODE_PRIVATE)) {
                                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, f);
                            } catch (java.io.IOException e) { throw new RuntimeException(e); }
                            bitmap.recycle();
                        }
                    }
                }
                p.edit().putInt("alpha", 100).putInt("birthdayBgOpacity", 100).putInt("widgetMode", 0).commit();
                View restored = ClockWidget.build(c,300,150).apply(c,new FrameLayout(c));
                require(restored.findViewById(R.id.bg).getVisibility() == View.VISIBLE, "Restore background");
                // Exercise compact, wide and tall hosts with the largest slider setting and large fonts.
                for (float fontScale : new float[]{1f, 1.3f, 1.6f}) {
                    android.content.res.Configuration cfg = new android.content.res.Configuration(c.getResources().getConfiguration());
                    cfg.fontScale = fontScale;
                    Context large = c.createConfigurationContext(cfg);
                    float dd = large.getResources().getDisplayMetrics().density;
                    for (int mode : new int[]{0, 1, 2}) {
                        p.edit().putInt("widgetMode", mode).putInt("calendarSize",140)
                            .putInt("clockSize",140).putBoolean("inlineBirthday",true).commit();
                        for (int[] dims : new int[][]{{200,100},{250,110},{300,150},{360,180}}) {
                            int ww = Math.round(dims[0]*dd), hh = Math.round(dims[1]*dd);
                            View v = ClockWidget.build(large,dims[0],dims[1]).apply(large,new FrameLayout(large));
                            v.measure(View.MeasureSpec.makeMeasureSpec(ww,View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(hh,View.MeasureSpec.EXACTLY));
                            v.layout(0,0,ww,hh);
                            String msg = " mode="+mode+" font="+fontScale+" size="+dims[0]+"x"+dims[1];
                            if (mode != 2) {
                                View panel = v.findViewById(R.id.left);
                                require(panel.getTop() >= 0 && panel.getBottom() <= hh, "Calendar bounds"+msg);
                                for (int id : ClockWidget.CELLS) {
                                    android.widget.TextView cell = v.findViewById(id);
                                    if (cell.getText().length()>0) {
                                        require(cell.getHeight()>0 && cell.getWidth()>0, "Calendar cell visible"+msg);
                                        require(cell.getPaint().measureText(cell.getText().toString()) <= cell.getWidth()+1, "Calendar cell width"+msg);
                                        require(cell.getPaint().descent()-cell.getPaint().ascent() <= cell.getHeight()+1, "Calendar cell height"+msg);
                                    }
                                }
                            }
                            if (mode != 1) {
                                View panel = v.findViewById(R.id.right);
                                require(panel.getTop() >= 0 && panel.getBottom() <= hh, "Clock bounds"+msg);
                                require(v.findViewById(R.id.time).getHeight()>0, "Clock header"+msg);
                                require(v.findViewById(R.id.dial_box).getHeight()>0, "Dial visible"+msg);
                            }
                        }
                    }
                }
                p.edit().putInt("calendarSize",100).putInt("clockSize",100).putInt("widgetMode",0).commit();
                require(Updater.current(c)>0, "Version detection");
                require(!Updater.hasUpdate(c), "No GitHub updates");
                require(c.getPackageName().equals("ru.alexey.vidzhet.store"), "Separate test package");
                for (String permission : new String[]{"android.permission.INTERNET","android.permission.REQUEST_INSTALL_PACKAGES","android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"}) {
                    require(c.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED, "No permission: "+permission);
                }
                require(c.getPackageManager().resolveContentProvider(c.getPackageName()+".files",0)!=null, "Store camera provider");

            });
            android.content.Intent intent = new android.content.Intent(getTargetContext(), SettingsActivity.class);
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity activity = startActivitySync(intent);
            try {
                runOnMainSync(() -> {
                    View root = activity.findViewById(android.R.id.content);
                    for (String title : new String[]{"Общий вид и размеры", "Оформление календаря", "Цифровые часы", "Стрелочные часы", "Фон и прозрачность"}) {
                        android.widget.Button header = findHeader(root,title);
                        require(header != null, "Section exists: "+title);
                        android.view.ViewGroup parent = (android.view.ViewGroup)header.getParent();
                        View body = parent.getChildAt(parent.indexOfChild(header)+1);
                        require(body.getVisibility() == View.GONE && header.getText().toString().endsWith("▾"), "Initially collapsed: "+title);
                        header.performClick();
                        require(body.getVisibility() == View.VISIBLE, "Opens: "+title);
                        header.performClick();
                        require(body.getVisibility() == View.GONE, "Closes: "+title);
                    }
                    require(findHeader(root,"На рабочий стол") != null, "Home button present");
                    require(findHeader(root,"Конфиденциальность") != null, "Privacy notice present");
                    require(findHeader(root,"Проверить обновления") == null, "No direct updater button");
                    require(findHeader(root,"Открыть будильник") == null, "Obsolete alarm button removed");
                    android.content.pm.ActivityInfo provider;
                    try {
                        provider = activity.getPackageManager().getReceiverInfo(
                            new android.content.ComponentName(activity, ClockWidget.class), 0);
                    } catch (android.content.pm.PackageManager.NameNotFoundException e) { throw new RuntimeException(e); }
                    require("Моё время".contentEquals(provider.loadLabel(activity.getPackageManager())), "Updated widget label");
                    android.graphics.drawable.Drawable icon = activity.getApplicationInfo().loadIcon(activity.getPackageManager());
                    require(icon != null, "Launcher icon loads");
                });
            } finally { runOnMainSync(activity::finish); }
            for (int mode : new int[]{0,2}) {
                for (boolean seconds : new boolean[]{true,false}) {
                    // Use a different foreground activity, with a real attached RemoteViews.
                    // Observe lifecycle, rather than ActivityMonitor (PendingIntent is sent by the system).
                    Activity host = startActivitySync(new android.content.Intent(getTargetContext(), CalendarActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                    waitForIdleSync();
                    java.util.concurrent.CountDownLatch resumed = new java.util.concurrent.CountDownLatch(1);
                    java.util.concurrent.atomic.AtomicReference<Activity> opened = new java.util.concurrent.atomic.AtomicReference<>();
                    android.app.Application app = host.getApplication();
                    android.app.Application.ActivityLifecycleCallbacks callbacks = new android.app.Application.ActivityLifecycleCallbacks() {
                        public void onActivityCreated(Activity a, Bundle b) {}
                        public void onActivityStarted(Activity a) {}
                        public void onActivityResumed(Activity a) {
                            if (a instanceof SettingsActivity) { opened.set(a); resumed.countDown(); }
                        }
                        public void onActivityPaused(Activity a) {}
                        public void onActivityStopped(Activity a) {}
                        public void onActivitySaveInstanceState(Activity a, Bundle b) {}
                        public void onActivityDestroyed(Activity a) {}
                    };
                    try {
                        final View[] click = new View[1];
                        runOnMainSync(() -> {
                            app.registerActivityLifecycleCallbacks(callbacks);
                            Context ctx = host;
                            ctx.getSharedPreferences(ClockWidget.P, Context.MODE_PRIVATE).edit()
                                .putInt("widgetMode", mode).putBoolean("showSec", seconds).commit();
                            FrameLayout frame = new FrameLayout(ctx);
                            View widget = ClockWidget.build(ctx, 300, 150).apply(ctx, frame);
                            float density = ctx.getResources().getDisplayMetrics().density;
                            frame.addView(widget, new FrameLayout.LayoutParams(Math.round(300*density), Math.round(150*density)));
                            host.setContentView(frame);
                            click[0] = widget.findViewById(seconds && android.os.Build.VERSION.SDK_INT >= 31 ? R.id.analog : R.id.analog_nosec);
                        });
                        waitForIdleSync();
                        runOnMainSync(() -> require(click[0] != null && click[0].isShown() && click[0].performClick(), "Visible attached analog click"));
                        require(resumed.await(15, java.util.concurrent.TimeUnit.SECONDS), "Settings did not resume from clock: mode="+mode+" seconds="+seconds);
                        require(opened.get() instanceof SettingsActivity, "Analog click opens settings");
                    } finally {
                        runOnMainSync(() -> {
                            app.unregisterActivityLifecycleCallbacks(callbacks);
                            if (opened.get() != null) opened.get().finish();
                            host.finish();
                        });
                        waitForIdleSync();
                    }
                }
            }
            result.putString("stream", "PASS: widget modes, countdown, saved birthday and version check; all sections collapsed, open and close; launcher icon loads; compact hosts and large fonts; home button present; no alarm button; widget label; analog opens settings; background hugs content");
            finish(Activity.RESULT_OK, result);
        } catch(Throwable t) {
            result.putString("stream", "FAIL: "+android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
