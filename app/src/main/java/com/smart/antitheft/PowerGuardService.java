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

        // Apni app ke andar jab user PIN daal raha ho to rukawat na dalein
        if (event.getPackageName() != null &&
                getPackageName().equals(event.getPackageName().toString())) {
            return;
        }

        // 2.5 second ka cooldown taake screen kabhi blink ya loop na kare
        long now = System.currentTimeMillis();
        if (now - lastTriggerTime < 2500) return;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        if (isBlockedActionOnScreen(root)) {
            lastTriggerTime = now;

            // Pehle Power Menu / Flight Mode menu ko band karein
            performGlobalAction(GLOBAL_ACTION_BACK);
            performGlobalAction(GLOBAL_ACTION_HOME);

            // Bina screen black kiye seedha Confirm PIN screen kholein
            Intent lockIntent = new Intent(this, MainActivity.class);
            lockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            lockIntent.putExtra("FORCE_PIN_LOCK", true);
            lockIntent.putExtra("LOCK_REASON", "POWER OFF / TAMPER BLOCKED — ENTER PIN");
            startActivity(lockIntent);
        }
    }

    private boolean isBlockedActionOnScreen(AccessibilityNodeInfo node) {
        if (node == null) return false;

        if (node.getText() != null) {
            String txt = node.getText().toString().trim().toLowerCase();
            // Sirf asli Power Off, Restart, Flight Mode, aur Factory Reset ko pakdein
            if (txt.equals("power off") || txt.equals("restart") || txt.equals("reboot")
                    || txt.equals("shut down") || txt.equals("emergency")
                    || txt.contains("tap to power off") || txt.contains("tap to restart")
                    || txt.equals("airplane mode") || txt.equals("flight mode")
                    || txt.equals("aeroplane mode") || txt.contains("factory data reset")
                    || txt.contains("erase all data")) {
                return true;
            }
        }

        if (node.getContentDescription() != null) {
            String desc = node.getContentDescription().toString().trim().toLowerCase();
            if (desc.equals("power off") || desc.equals("restart") || desc.equals("reboot")
                    || desc.equals("airplane mode") || desc.equals("flight mode")
                    || desc.equals("aeroplane mode")) {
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
