package home.quiet.tv;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;

/** Edits a draft. Only the footer actions change the alarm. */
final class PowerTimerSheet {
    private final ManagementUi ui;
    private final ManagementUi.Sheet sheet;
    private final boolean zh;
    private final Button close, single, repeat, standby, off, wakeChoice, cancel, apply;
    private final LinearLayout sleepClock, wakeClock;
    private final TvTimeStepper sleepTime, wakeTime;
    private final TextView timeLabel, wakeLabel;
    private final TextView status, hint, precision, summary, result;
    private PowerTimer saved;
    private boolean daily, shutdown, sleepEnabled, wakeEnabled;

    static ManagementUi.Sheet confirmShutdown(ManagementUi ui, Runnable dismissed) {
        ManagementUi.Sheet prompt = ui.new Sheet(ui.tr("关闭电视？", "Shut down the TV?"));
        prompt.confirmationLayout(prompt.dialog::dismiss);
        TextView status = ui.label("", 13);
        status.setTextColor(UiPalette.SECONDARY);
        status.setPadding(0, ui.px(12), 0, ui.px(12));
        prompt.body.addView(status);
        Button cancel = prompt.action(ui.tr("取消", "Cancel"), prompt.dialog::dismiss);
        Button confirm = prompt.action(ui.tr("关机", "Shut down"), () -> {});
        java.util.concurrent.atomic.AtomicBoolean active = new java.util.concurrent.atomic.AtomicBoolean(true);
        ManagementAdb.Listener changed = () -> {
            String problem = PhonePowerReceiver.shutdownProblem(ui.chinese());
            confirm.setEnabled(problem.isEmpty());
            status.setText(problem.isEmpty() ? ui.tr("彻底关机后无法定时唤醒，需要手动开机。",
                    "Scheduled wake will not work after shutdown. Turn the TV back on manually.") : problem);
        };
        ManagementAdb adb = ManagementAdb.get(ui);
        confirm.setOnClickListener(v -> {
            adb.removeListener(changed);
            confirm.setEnabled(false);
            status.setText(ui.tr("正在发送关机指令", "Sending shutdown request"));
            ui.saveSetting(() -> PhonePowerReceiver.command(ui, "shutdown", true, active::get), failure -> {
                if (!active.get()) return;
                status.setText(failure.isEmpty() ? ui.tr("已发送关机指令", "Shutdown requested") : failure);
                cancel.setText(ui.tr("关闭", "Close"));
                cancel.requestFocusFromTouch();
            });
        });
        prompt.dialog.setOnDismissListener(d -> {
            active.set(false);
            adb.removeListener(changed);
            dismissed.run();
        });
        adb.addListener(changed);
        changed.changed();
        prompt.show(cancel);
        return prompt;
    }

    PowerTimerSheet(ManagementUi ui, View origin, Runnable dismissed) {
        this.ui = ui;
        zh = ui.chinese();
        sheet = ui.new Sheet(ui.tr("定时开关机", "Power timer"));
        close = sheet.settingsLayout(ui.tr("关闭", "Close"), this::dismiss);
        sheet.contentSize(zh ? 476 : 506, 480);
        LinearLayout header = line(40);
        header.setPadding(0, 0, ui.px(4), 0);
        SettingsTabBar tabs = ui.settingsTabs();
        header.addView(tabs, -2, -1);
        single = tab(tabs, ui.tr("单次定时", "Once"), false);
        repeat = tab(tabs, ui.tr("每日定时", "Daily"), true);
        status = note("");
        status.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        header.addView(status, new LinearLayout.LayoutParams(0, -1, 1));
        divider();
        ui.gap(sheet.body, 12);

        sleepClock = line(50);
        timeLabel = ui.label("", 14);
        sleepClock.addView(timeLabel, new LinearLayout.LayoutParams(0, -1, 1));
        sleepTime = new TvTimeStepper(ui, sleepClock, this::render);
        sleepTime.navigate(() -> move(sleepTime.hour, -1), () -> move(sleepTime.minute, 1));
        wakeClock = line(50);
        wakeLabel = ui.label("", 14);
        wakeClock.addView(wakeLabel, new LinearLayout.LayoutParams(0, -1, 1));
        wakeTime = new TvTimeStepper(ui, wakeClock, this::render);
        wakeTime.navigate(() -> move(wakeTime.hour, -1), () -> move(wakeTime.minute, 1));
        LinearLayout action = line(54);
        action.addView(ui.label(ui.tr("到时执行", "Action"), 14), new LinearLayout.LayoutParams(0, -1, 1));
        standby = choice(action, 0);
        off = choice(action, 1);
        wakeChoice = choice(action, 2);
        hint = note("");
        sheet.body.addView(hint);
        precision = note(ui.tr("未开启精确定时，后台执行可能延迟", "Background timers may be delayed without exact alarm access."));
        sheet.body.addView(precision);
        result = note("");
        sheet.body.addView(result);
        ui.gap(sheet.body, 16);
        divider();
        summary = ui.label("", 13);
        sheet.actions.addView(summary, new LinearLayout.LayoutParams(0, -1, 1));
        cancel = sheet.action("", () -> save(true));
        apply = sheet.action("", () -> save(false));
        sheet.actions.getLayoutParams().height = ui.px(40);
        apply.setPadding(ui.px(18), 0, ui.px(18), 0);
        apply.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, ui.px(14));
        for (View v : new View[]{close, single, repeat, standby, off, wakeChoice, cancel, apply})
            v.setOnKeyListener(this::key);
        sheet.dialog.setOnDismissListener(dialog -> {
            summary.removeCallbacks(tick);
            if (origin.isShown()) origin.requestFocusFromTouch();
            dismissed.run();
        });
        saved = PhonePowerReceiver.read(ui);
        select(saved.isDaily() || saved.wakeAt > 0 && (saved.armed == 0 || saved.wakeAt <= saved.armed)
                && saved.wake >= 0 && (saved.onceWake <= 0
                || PhonePowerReceiver.nextDaily(java.util.Calendar.getInstance(), saved.wake) <= saved.onceWake));
        sheet.show(sleepEnabled ? sleepTime.hour : wakeEnabled ? wakeTime.hour : standby);
    }

    private LinearLayout line(int height) {
        LinearLayout row = ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.px(10), 0, ui.px(6), 0);
        sheet.body.addView(row, -1, ui.px(height));
        return row;
    }
    private TextView note(String text) {
        TextView label = ui.label(text, 12);
        label.setTextColor(UiPalette.SECONDARY);
        label.setPadding(ui.px(10), ui.px(3), 0, ui.px(3));
        return label;
    }
    private void divider() {
        View line = new View(ui);
        line.setBackgroundColor(UiPalette.EDGE);
        sheet.body.addView(line, -1, Math.max(1, ui.px(1)));
    }
    private Button tab(SettingsTabBar row, String name, boolean repeating) {
        SettingsTabBar.Tab b = ui.settingsTab(row, name, () -> {
            if (daily != repeating) select(repeating);
            (sleepEnabled ? sleepTime.hour : wakeEnabled ? wakeTime.hour : standby).requestFocusFromTouch();
        });
        b.underlineSelection();
        b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, ui.px(14));
        b.setPadding(ui.px(10), 0, ui.px(10), ui.px(3));
        row.addView(b, -2, ui.px(36));
        return b;
    }
    private Button choice(LinearLayout row, int code) {
        Button b = ui.button("", () -> toggle(code));
        b.setPadding(ui.px(7), 0, ui.px(7), 0);
        b.setBackgroundDrawable(ui.settingsControl(8, 0, 0, false));
        ui.marginAdd(row, b, zh ? 62 : 92, 33, 5);
        return b;
    }
    private void toggle(int code) {
        if (code == 0) {
            if (sleepEnabled && !shutdown) sleepEnabled = false;
            else {
                sleepEnabled = true;
                shutdown = false;
            }
        } else if (code == 1) {
            if (sleepEnabled && shutdown) sleepEnabled = false;
            else {
                sleepEnabled = true;
                shutdown = true;
                wakeEnabled = false;
            }
        } else {
            wakeEnabled = !wakeEnabled;
            if (wakeEnabled && sleepEnabled && shutdown) shutdown = false;
        }
        render();
    }
    private void select(boolean repeating) {
        daily = repeating;
        sleepEnabled = saved.enabled(daily);
        wakeEnabled = saved.wakeEnabled(daily);
        shutdown = sleepEnabled && saved.action(daily) && !wakeEnabled;
        sleepTime.set(sleepEnabled ? saved.minutes(daily) : daily ? 23 * 60 : 30, daily);
        wakeTime.set(saved.wakeMinutes(daily), daily);
        render();
    }
    private Button selectedTab() { return daily ? repeat : single; }
    private View[] focusPath() {
        ArrayList<View> path = new ArrayList<>();
        path.add(close);
        path.add(selectedTab());
        if (sleepEnabled) {
            path.add(sleepTime.hour);
            path.add(sleepTime.minute);
        }
        if (wakeEnabled) {
            path.add(wakeTime.hour);
            path.add(wakeTime.minute);
        }
        path.add(standby);
        path.add(off);
        path.add(wakeChoice);
        path.add(apply);
        return path.toArray(new View[0]);
    }
    private void move(View from, int delta) {
        View[] path = focusPath();
        if (from == cancel) from = apply;
        for (int i = 0; i < path.length; i++) if (path[i] == from) {
            for (int next = i + delta; next >= 0 && next < path.length; next += delta) {
                View target = path[next];
                if (target == apply && (!apply.isShown() || !apply.isEnabled()) && cancel.isShown()) target = cancel;
                if (target.isShown() && target.isEnabled() && target.requestFocusFromTouch()) return;
            }
            break;
        }
    }
    private void moveAction(View from, int delta) {
        View[] choices = {standby, off, wakeChoice};
        int at = from == standby ? 0 : from == off ? 1 : 2;
        for (int next = at + delta; next >= 0 && next < choices.length; next += delta)
            if (choices[next].isEnabled() && choices[next].requestFocusFromTouch()) return;
    }
    private boolean key(View from, int code, KeyEvent e) {
        if (!KeyFeedback.direction(code)) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        int delta = code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1;
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) move(from, delta);
        else if (from == single || from == repeat) {
            if (daily != (delta > 0)) select(delta > 0);
            selectedTab().requestFocus();
        } else if (from == standby || from == off || from == wakeChoice) moveAction(from, delta);
        else if (from == apply || from == cancel) {
            View target = delta < 0 ? cancel : apply;
            if (target.isShown()) target.requestFocus();
        }
        return true;
    }
    private boolean enabled() { return saved.enabled(daily) || saved.wakeEnabled(daily); }
    private boolean changed() {
        boolean savedSleep = saved.enabled(daily), savedWake = saved.wakeEnabled(daily);
        if (sleepEnabled != savedSleep || wakeEnabled != savedWake) return true;
        if (sleepEnabled && (sleepTime.value() != saved.minutes(daily) || shutdown != saved.action(daily))) return true;
        return wakeEnabled && wakeTime.value() != saved.wakeMinutes(daily);
    }
    void refresh() {
        PowerTimer current = PhonePowerReceiver.read(ui);
        boolean reset = current.revision != saved.revision || current.once != saved.once || current.onceWake != saved.onceWake;
        saved = current;
        if (reset) select(daily);
        else render();
    }
    private final Runnable tick = this::refresh;
    private void render() {
        boolean savedEnabled = enabled();
        boolean hasActions = sleepEnabled || wakeEnabled;
        boolean adb = PhonePowerReceiver.available();
        String wakeProblem = PhonePowerReceiver.wakeProblem(zh);
        boolean wakeAvailable = wakeProblem.isEmpty();
        Boolean support = PhonePowerReceiver.shutdownAvailable();
        boolean supported = Boolean.TRUE.equals(support);
        single.setSelected(!daily);
        repeat.setSelected(daily);
        sleepClock.setVisibility(sleepEnabled ? View.VISIBLE : View.GONE);
        wakeClock.setVisibility(wakeEnabled ? View.VISIBLE : View.GONE);
        status.setText(changed() ? ui.tr("修改中", "Editing") : savedEnabled ? ui.tr("已开启", "On") : ui.tr("未开启", "Off"));
        timeLabel.setText(daily
                ? ui.tr(shutdown ? "关机时间" : "待机时间", shutdown ? "Shutdown time" : "Standby time")
                : ui.tr(shutdown ? "关机倒计时" : "待机倒计时", shutdown ? "Shutdown countdown" : "Standby countdown"));
        wakeLabel.setText(daily ? ui.tr("唤醒时间", "Wake time") : ui.tr("唤醒倒计时", "Wake countdown"));
        standby.setSelected(sleepEnabled && !shutdown);
        off.setSelected(sleepEnabled && shutdown);
        wakeChoice.setSelected(wakeEnabled);
        off.setEnabled(supported);
        standby.setText(SettingsSelectionMark.label(PowerTimer.label(false, zh), sleepEnabled && !shutdown, ui.unit));
        off.setText(SettingsSelectionMark.label(PowerTimer.label(true, zh), sleepEnabled && shutdown, ui.unit));
        wakeChoice.setText(SettingsSelectionMark.label(ui.tr("唤醒", "Wake"), wakeEnabled, ui.unit));
        hint.setText(wakeEnabled ? (!wakeAvailable ? wakeProblem
                        : sleepEnabled && shutdown ? ui.tr("彻底关机后无法定时唤醒，请改选待机", "Shutdown cannot wake automatically. Use standby instead.")
                        : ui.tr("仅可从待机唤醒。彻底关机或断电后无法自动开机。", "Wake works from standby only. It cannot start a powered-off TV."))
                : !sleepEnabled ? ui.tr("请选择到时执行的动作", "Choose an action")
                : !adb && !PhonePowerReceiver.guardStandbyAvailable() ? PhonePowerReceiver.standbyRequirement(zh)
                : !adb ? ui.tr("待机可用，关机需连接本机 ADB", "Standby available. Shutdown requires local ADB.")
                : support == null ? ui.tr("正在检查关机支持情况", "Checking shutdown support")
                : !supported ? ui.tr("无法确认支持彻底关机，仅可设置待机", "Shutdown unavailable. Only standby can be scheduled.")
                : shutdown ? ui.tr("彻底关机后，下次使用需重新开机", "After shutdown, power on the TV to use it again.")
                : ui.tr("按遥控器电源键可唤醒电视", "Press the power button to wake the TV."));
        precision.setVisibility(hasActions && !PhonePowerReceiver.exact(ui) ? View.VISIBLE : View.GONE);
        result.setText(saved.result);
        result.setVisibility(saved.result.isEmpty() ? View.GONE : View.VISIBLE);
        long now = System.currentTimeMillis();
        int sleepMinutes = sleepTime.value(), wakeMinutes = wakeTime.value();
        boolean valid = (!sleepEnabled || daily || sleepMinutes > 0) && (!wakeEnabled || daily || wakeMinutes > 0);
        ArrayList<String> parts = new ArrayList<>();
        if (sleepEnabled) {
            String when = daily ? ui.tr("每天 ", "Daily ") + PowerTimer.clock(sleepMinutes)
                    : PowerTimer.when(saved.deadline(sleepMinutes, now), zh);
            parts.add(when + "  " + PowerTimer.label(shutdown, zh));
        }
        if (wakeEnabled) {
            String when = daily ? ui.tr("每天 ", "Daily ") + PowerTimer.clock(wakeMinutes)
                    : PowerTimer.when(saved.wakeDeadline(wakeMinutes, now), zh);
            parts.add(when + "  " + ui.tr("唤醒", "Wake"));
        }
        if (!hasActions) summary.setText(ui.tr("请选择到时执行的动作", "Choose an action"));
        else if (!valid) summary.setText(ui.tr("倒计时至少为 1 分钟", "Set at least 1 minute"));
        else {
            String format = savedEnabled && !changed() ? "%s" : ui.tr("预计%s", "Expected %s");
            summary.setText(String.format(Locale.US, format, String.join("  ", parts)));
        }
        cancel.setVisibility(savedEnabled ? View.VISIBLE : View.GONE);
        cancel.setText(daily ? ui.tr("关闭每日定时", "Turn off") : ui.tr("取消本次定时", "Cancel timer"));
        apply.setVisibility(savedEnabled && !changed() ? View.GONE : View.VISIBLE);
        apply.setText(!savedEnabled ? ui.tr("开启定时", "Start timer") : ui.tr("保存修改", "Save"));
        boolean requirements = (!sleepEnabled || (shutdown ? adb && supported : adb || PhonePowerReceiver.guardStandbyAvailable()))
                && (!wakeEnabled || wakeAvailable);
        apply.setEnabled(hasActions && valid && (savedEnabled && !changed() || requirements));
        summary.removeCallbacks(tick);
        summary.postDelayed(tick, 60000 - now % 60000);
    }
    private void save(boolean clear) {
        if (!clear && enabled() && !changed()) { dismiss(); return; }
        try {
            boolean saveSleep = !clear && sleepEnabled, saveWake = !clear && wakeEnabled;
            PhonePowerReceiver.savePlan(ui, daily, saveSleep, sleepTime.value(), saveSleep && shutdown,
                    saveWake, wakeTime.value(), saved.revision);
            dismiss();
            PhoneSettingsSession.get(ui).configurationChanged();
        } catch (IOException error) {
            refresh();
            ui.message(error.getMessage());
        }
    }
    void dismiss() { sheet.dialog.dismiss(); }
}
