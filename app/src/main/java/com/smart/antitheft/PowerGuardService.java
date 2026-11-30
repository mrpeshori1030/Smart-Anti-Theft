package com.smart.antitheft;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

public class PowerGuardService extends AccessibilityService {

    private long lastTriggerTime = 0;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        if (!prefs.getBoolean("lifetime_active", false)) return;

        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";
        if (getPackageName().equals(pkg)) return;

        long now = System.currentTimeMillis();
        if (now - lastTriggerTime < 2000) return;

        String cls = event.getClassName() != null ? event.getClassName().toString().toLowerCase() : "";
        boolean isPowerWindow = cls.contains("globalactions") || cls.contains("powermenu")
                || cls.contains("shutdown") || cls.contains("reboot");

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (isPowerWindow || isBlockedActionOnScreen(root)) {
            lastTriggerTime = now;

            performGlobalAction(GLOBAL_ACTION_BACK);
            performGlobalAction(GLOBAL_ACTION_HOME);

            Intent lockIntent = new Intent(this, MainActivity.class);
            lockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            lockIntent.putExtra("FORCE_PIN_LOCK", true);
            lockIntent.putExtra("LOCK_REASON", "POWER OFF / RESET BLOCKED — ENTER 4-DIGIT PIN");
            startActivity(lockIntent);
        }
    }

    private boolean isBlockedActionOnScreen(AccessibilityNodeInfo node) {
        if (node == null) return false;

        if (node.getViewIdResourceName() != null) {
            String id = node.getViewIdResourceName().toLowerCase();
            if (id.contains("power_off") || id.contains("poweroff")
                    || id.contains("reboot") || id.contains("restart")
                    || id.contains("shutdown") || id.contains("global_actions")) {
                return true;
            }
        }

        if (node.getText() != null) {
            String txt = node.getText().toString().trim().toLowerCase();
            if (txt.contains("power off") || txt.contains("restart") || txt.contains("reboot")
                    || txt.contains("shut down") || txt.contains("slide to power")
                    || txt.contains("tap to power") || txt.contains("tap to restart")
                    || txt.equals("lockdown") || txt.contains("airplane")
                    || txt.contains("flight mode") || txt.contains("aeroplane")
                    || txt.contains("factory data reset") || txt.contains("erase all data")
                    || txt.contains("reset phone") || txt.contains("reset all settings")) {
                return true;
            }
        }

        if (node.getContentDescription() != null) {
            String desc = node.getContentDescription().toString().trim().toLowerCase();
            if (desc.contains("power off") || desc.contains("restart") || desc.contains("reboot")
                    || desc.contains("shut down") || desc.contains("airplane")
                    || desc.contains("flight mode") || desc.contains("aeroplane")) {
                return true;
            }
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            if (isBlockedActionOnScreen(node.getChild(i))) return true;
        }
        return false;
    }

    @Override
    public void onInterrupt() {}
}
