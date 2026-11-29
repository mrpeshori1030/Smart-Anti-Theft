package com.smart.antitheft;

import android.Manifest;
import android.accounts.AccountManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.MobileAds;
import java.util.HashMap;

public class MainActivity extends AppCompatActivity {
    private SharedPreferences prefs;
    private DevicePolicyManager dpm;
    private ComponentName adminComponent;
    private LinearLayout rootLayout;
    private TextView tvGmailStatus;
    private boolean isSessionUnlocked = false;

    private final ActivityResultLauncher<Intent> gmailPicker =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String email = result.getData().getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                    if (email != null && !email.isEmpty()) {
                        prefs.edit()
                                .putString("sender_gmail", email)
                                .putString("receiver_gmail", email)
                                .apply();
                        if (tvGmailStatus != null) {
                            tvGmailStatus.setText("✓ GMAIL LINKED: " + email);
                            tvGmailStatus.setTextColor(Color.parseColor("#00E676"));
                        }
                        Toast.makeText(this, "Account Connected: " + email, Toast.LENGTH_SHORT).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MobileAds.initialize(this, status -> {});
        prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        adminComponent = new ComponentName(this, AdminReceiver.class);

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setGravity(Gravity.CENTER_HORIZONTAL);
        rootLayout.setBackgroundColor(Color.parseColor("#060D1A"));
        int pad = dp(18);
        rootLayout.setPadding(pad, dp(14), pad, dp(10));
        setContentView(rootLayout);

        renderScreen();
    }

    private void renderScreen() {
        rootLayout.removeAllViews();

        String connectedGmail = prefs.getString("sender_gmail", "");
        String savedUsername = prefs.getString("username", "");
        String savedPin = prefs.getString("master_pin", "");

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_vault_shield);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        logo.setLayoutParams(logoLp);
        rootLayout.addView(logo);

        TextView title = new TextView(this);
        title.setText("SMART ANTI-THEFT PRO");
        title.setTextColor(Color.parseColor("#FFD700"));
        title.setTextSize(19);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setShadowLayer(10, 0, 0, Color.parseColor("#FFD700"));
        rootLayout.addView(title);

        TextView sub = new TextView(this);
        sub.setText("GPS PIN & HARDWARE SECURITY SYSTEM");
        sub.setTextColor(Color.parseColor("#00E5FF"));
        sub.setTextSize(10);
        sub.setTypeface(null, Typeface.BOLD);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(12));
        rootLayout.addView(sub);

        if (connectedGmail.isEmpty() || savedUsername.isEmpty() || savedPin.isEmpty()) {
            showCreateAccountScreen(connectedGmail);
            addCompactAdBanner();
            return;
        }

        if (!isSessionUnlocked) {
            showLoginGateScreen(connectedGmail, savedUsername, savedPin);
            addCompactAdBanner();
            return;
        }

        showMainDashboard(connectedGmail, savedUsername, savedPin);
        addCompactAdBanner();
    }

    private void showCreateAccountScreen(String connectedGmail) {
        LinearLayout card = makeGlassCard();

        TextView heading = new TextView(this);
        heading.setText("CREATE SECURITY ACCOUNT");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(14);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(0, 0, 0, dp(10));
        card.addView(heading);

        Button btnGmail = new Button(this);
        btnGmail.setBackground(create3DPill("#00E5FF", "#006064", "#FFFFFF"));
        btnGmail.setText(connectedGmail.isEmpty() ? "1. CONNECT GMAIL ID" : "✓ GMAIL CONNECTED");
        btnGmail.setTextColor(Color.parseColor("#060D1A"));
        btnGmail.setTextSize(13);
        btnGmail.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
        btnGmail.setLayoutParams(gLp);
        btnGmail.setOnClickListener(v -> {
            Intent intent = AccountManager.newChooseAccountIntent(
                    null, null, new String[]{"com.google"}, null, null, null, null);
            gmailPicker.launch(intent);
        });
        card.addView(btnGmail);

        tvGmailStatus = new TextView(this);
        tvGmailStatus.setText(connectedGmail.isEmpty() ? "Select Gmail to receive 5-min Map Pin" : "✓ " + connectedGmail);
        tvGmailStatus.setTextColor(connectedGmail.isEmpty() ? Color.parseColor("#8892B0") : Color.parseColor("#00E676"));
        tvGmailStatus.setTextSize(11);
        tvGmailStatus.setGravity(Gravity.CENTER);
        tvGmailStatus.setPadding(0, dp(4), 0, dp(10));
        card.addView(tvGmailStatus);

        EditText etUser = makeCompactInput("2. Create Username", InputType.TYPE_CLASS_TEXT);
        EditText etPass = makeCompactInput("3. Gmail 16-Digit App Password (For Auto Mail)", InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText etPin = makeCompactInput("4. Create 4-Digit Secret Code", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        card.addView(etUser);
        card.addView(etPass);
        card.addView(etPin);

        Button btnCreate = new Button(this);
        btnCreate.setText("CREATE & ACTIVATE ACCOUNT");
        btnCreate.setBackground(create3DPill("#FFD700", "#FF6F00", "#FFFFFF"));
        btnCreate.setTextColor(Color.parseColor("#060D1A"));
        btnCreate.setTextSize(13);
        btnCreate.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        cLp.setMargins(0, dp(8), 0, 0);
        btnCreate.setLayoutParams(cLp);

        btnCreate.setOnClickListener(v -> {
            String gm = prefs.getString("sender_gmail", "");
            String un = etUser.getText().toString().trim();
            String ap = etPass.getText().toString().replace(" ", "").trim();
            String pn = etPin.getText().toString().trim();

            if (gm.isEmpty() || un.isEmpty() || pn.length() != 4) {
                Toast.makeText(this, "Connect Gmail, enter Username & 4-Digit Code!", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit()
                    .putString("username", un)
                    .putString("app_password", ap)
                    .putString("master_pin", pn)
                    .apply();
            isSessionUnlocked = true;
            renderScreen();
        });
        card.addView(btnCreate);
        rootLayout.addView(card);
    }

    private void showLoginGateScreen(String gmail, String savedUser, String savedPin) {
        LinearLayout card = makeGlassCard();

        TextView lockTitle = new TextView(this);
        lockTitle.setText("SECURITY ACCESS LOGIN");
        lockTitle.setTextColor(Color.parseColor("#FFD700"));
        lockTitle.setTextSize(15);
        lockTitle.setTypeface(null, Typeface.BOLD);
        lockTitle.setGravity(Gravity.CENTER);
        card.addView(lockTitle);

        TextView subGmail = new TextView(this);
        subGmail.setText("Linked ID: " + gmail);
        subGmail.setTextColor(Color.parseColor("#64FFDA"));
        subGmail.setTextSize(11);
        subGmail.setGravity(Gravity.CENTER);
        subGmail.setPadding(0, dp(4), 0, dp(14));
        card.addView(subGmail);

        EditText etLoginUser = makeCompactInput("Enter Username", InputType.TYPE_CLASS_TEXT);
        EditText etLoginPin = makeCompactInput("Enter 4-Digit Secret Code", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        card.addView(etLoginUser);
        card.addView(etLoginPin);

        Button btnUnlockApp = new Button(this);
        btnUnlockApp.setText("UNLOCK DASHBOARD");
        btnUnlockApp.setBackground(create3DPill("#00E676", "#00695C", "#FFFFFF"));
        btnUnlockApp.setTextColor(Color.WHITE);
        btnUnlockApp.setTextSize(14);
        btnUnlockApp.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        uLp.setMargins(0, dp(10), 0, 0);
        btnUnlockApp.setLayoutParams(uLp);

        btnUnlockApp.setOnClickListener(v -> {
            String u = etLoginUser.getText().toString().trim();
            String p = etLoginPin.getText().toString().trim();
            if (u.equalsIgnoreCase(savedUser) && p.equals(savedPin)) {
                isSessionUnlocked = true;
                renderScreen();
            } else {
                Toast.makeText(this, "Invalid Username or Code!", Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(btnUnlockApp);
        rootLayout.addView(card);
    }

    private void showMainDashboard(String gmail, String username, String pin) {
        boolean isLifetimeOn = prefs.getBoolean("lifetime_active", false);
        boolean active = isLifetimeOn && dpm.isAdminActive(adminComponent);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int circleSize = Math.min(dm.widthPixels / 2, dp(185));

        Button roundMasterBtn = new Button(this);
        roundMasterBtn.setBackground(create3DRound(
                active ? "#00E676" : "#FF1744",
                active ? "#004D40" : "#7F0000",
                active ? "#64FFDA" : "#FFD700"
        ));
        roundMasterBtn.setText(active ? "SHIELD ON\n5-MIN PIN\nACTIVE" : "TAP TO\nACTIVATE\nSHIELD");
        roundMasterBtn.setTextColor(Color.WHITE);
        roundMasterBtn.setTextSize(16);
        roundMasterBtn.setTypeface(null, Typeface.BOLD);
        roundMasterBtn.setElevation(22f);
        LinearLayout.LayoutParams roundLp = new LinearLayout.LayoutParams(circleSize, circleSize);
        roundLp.setMargins(0, dp(4), 0, dp(16));
        roundMasterBtn.setLayoutParams(roundLp);

        roundMasterBtn.setOnClickListener(v -> {
            if (!active) {
                activateLifetimeSystem();
            } else {
                Toast.makeText(this, "Auto 5-Min GPS Pin Active on " + gmail, Toast.LENGTH_SHORT).show();
            }
        });
        rootLayout.addView(roundMasterBtn);

        Button btnTray = new Button(this);
        btnTray.setBackground(create3DPill("#FFC107", "#E65100", "#FFF9C4"));
        btnTray.setText("SIM TRAY EJECT (OPEN KUNDI)");
        btnTray.setTextColor(Color.parseColor("#060D1A"));
        btnTray.setTextSize(13);
        btnTray.setTypeface(null, Typeface.BOLD);
        btnTray.setElevation(14f);
        LinearLayout.LayoutParams trayLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        trayLp.setMargins(0, 0, 0, dp(12));
        btnTray.setLayoutParams(trayLp);
        btnTray.setOnClickListener(v -> showTrayEjectDialog(pin));
        rootLayout.addView(btnTray);

        TextView infoBox = new TextView(this);
        infoBox.setText(
                "● USER: " + username + "  |  SHIELD: " + (active ? "24/7 ON" : "OFF") + "\n" +
                "● AUTO 5-MIN MAP PIN: " + gmail
        );
        infoBox.setTextColor(Color.parseColor("#E6F1FF"));
        infoBox.setTextSize(11);
        infoBox.setPadding(dp(14), dp(10), dp(14), dp(10));
        infoBox.setBackground(create3DPill("#0F2342", "#071224", "#00E5FF"));
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        infoBox.setLayoutParams(infoLp);
        rootLayout.addView(infoBox);
    }

    private void activateLifetime
