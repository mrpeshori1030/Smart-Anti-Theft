\\\\\package com.smart.antitheft;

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

        // Sirf SystemUI (Power Menu / Notification Panel) aur Settings (Reset) ko check karein
        String pkg = event.getPackageName() != null ? event.getPackageName().toString() : "";
        if (!pkg.equals("com.android.systemui") && !pkg.equals("com.android.settings")) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastTriggerTime < 2500) return;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        if (isBlockedActionOnScreen(root, pkg)) {
            lastTriggerTime = now;

            performGlobalAction(GLOBAL_ACTION_BACK);
            performGlobalAction(GLOBAL_ACTION_HOME);

            Intent lockIntent = new Intent(this, MainActivity.class);
            lockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            lockIntent.putExtra("FORCE_PIN_LOCK", true);
            lockIntent.putExtra("LOCK_REASON", "POWER OFF / FLIGHT MODE BLOCKED — ENTER PIN");
            startActivity(lockIntent);
        }
    }

    private boolean isBlockedActionOnScreen(AccessibilityNodeInfo node, String pkg) {
        if (node == null) return false;

        if (pkg.equals("com.android.systemui")) {
            if (node.getViewIdResourceName() != null) {
                String id = node.getViewIdResourceName().toLowerCase();
                if (id.contains("power_off") || id.contains("poweroff")
                        || id.contains("reboot") || id.contains("restart")
                        || id.contains("shutdown")) {
                    return true;
                }
            }

            if (node.getText() != null) {
                String txt = node.getText().toString().trim().toLowerCase();
                if (txt.equals("power off") || txt.equals("restart") || txt.equals("reboot")
                        || txt.equals("shut down") || txt.contains("slide to power")
                        || txt.contains("tap to power") || txt.contains("tap to restart")
                        || txt.equals("airplane mode") || txt.equals("flight mode")
                        || txt.equals("aeroplane mode")) {
                    return true;
                }
            }

            if (node.getContentDescription() != null) {
                String desc = node.getContentDescription().toString().trim().toLowerCase();
                if (desc.equals("power off") || desc.equals("restart") || desc.equals("reboot")
                        || desc.contains("airplane mode") || desc.contains("flight mode")) {
                    return true;
                }
            }
        } else if (pkg.equals("com.android.settings")) {
            if (node.getText() != null) {
                String txt = node.getText().toString().trim().toLowerCase();
                if (txt.equals("erase all data (factory reset)") || txt.equals("erase all data")
                        || txt.equals("factory data reset")) {
                    return true;
                }
            }
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            if (isBlockedActionOnScreen(node.getChild(i), pkg)) return true;
        }
        return false;
    }

    @Override
    public void onInterrupt() {}
}
