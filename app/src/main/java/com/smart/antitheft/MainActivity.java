package com.smart.antitheft;

import android.Manifest;
import android.accounts.AccountManager;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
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
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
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
    private boolean isEditingSetup = false;
    private boolean isForcePinLock = false;
    private String lockReasonText = "ENTER 4-DIGIT SECURITY PIN TO UNLOCK";
    private ObjectAnimator pulseAnimator;

    private final ActivityResultLauncher<Intent> gmailPicker =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String email = result.getData().getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                    if (email != null && !email.isEmpty()) {
                        prefs.edit().putString("sender_gmail", email).putString("receiver_gmail", email).apply();
                        if (tvGmailStatus != null) {
                            tvGmailStatus.setText("LINKED: " + email);
                            tvGmailStatus.setTextColor(Color.parseColor("#00E676"));
                        }
                        Toast.makeText(this, "Gmail Connected: " + email, Toast.LENGTH_SHORT).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(Color.parseColor("#050B16"));
            getWindow().setNavigationBarColor(Color.parseColor("#040810"));
        }

        MobileAds.initialize(this, status -> {});
        prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        adminComponent = new ComponentName(this, AdminReceiver.class);

        handleLockIntent(getIntent());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!isSessionUnlocked && isAppConfigured()) {
                    Toast.makeText(MainActivity.this, "SECURITY LOCKED: Enter 4-Digit PIN!", Toast.LENGTH_SHORT).show();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setBackground(new PeshawarCommandBackground());

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setGravity(Gravity.CENTER_HORIZONTAL);
        rootLayout.setPadding(dp(14), dp(10), dp(14), dp(12));

        scrollView.addView(rootLayout);
        setContentView(scrollView);
        renderScreen();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLockIntent(intent);
        renderScreen();
    }

    private void handleLockIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra("FORCE_PIN_LOCK", false)) {
            isSessionUnlocked = false;
            isForcePinLock = true;
            String reason = intent.getStringExtra("LOCK_REASON");
            if (reason != null && !reason.isEmpty()) {
                lockReasonText = reason;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true);
                setTurnScreenOn(true);
            } else {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            }
        }
    }

    private boolean isAppConfigured() {
        String connectedGmail = prefs.getString("sender_gmail", "");
        String savedPin = prefs.getString("master_pin", "");
        String savedUser = prefs.getString("username", "");
        String savedPass = prefs.getString("app_password", "");
        return !connectedGmail.isEmpty()
                && savedPin.length() == 4
                && !savedUser.isEmpty()
                && savedPass.length() >= 16;
    }

    private void renderScreen() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        rootLayout.removeAllViews();

        String connectedGmail = prefs.getString("sender_gmail", "");
        String savedPin = prefs.getString("master_pin", "");
        String savedUser = prefs.getString("username", "");
        String savedPass = prefs.getString("app_password", "");
        boolean isConfigured = isAppConfigured();

        addPoliceCommandHeader();
        addTitleBanner();

        if (!isConfigured || isEditingSetup) {
            showUnifiedSetupWizard(connectedGmail, savedPin, savedUser, savedPass);
            addProtocolFooter();
            addCompactAdBanner();
            return;
        }

        if (!isSessionUnlocked) {
            showPinGateScreen(connectedGmail, savedPin);
            addProtocolFooter();
            addCompactAdBanner();
            return;
        }

        showSingleOrbCommandCenter(connectedGmail, savedUser, savedPin);
        addProtocolFooter();
        addCompactAdBanner();
    }

    private void addPoliceCommandHeader() {
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.setMargins(0, 0, 0, dp(6));
        headerRow.setLayoutParams(hLp);

        ImageView crestView = new ImageView(this);
        crestView.setImageDrawable(new PoliceCrestDrawable());
        LinearLayout.LayoutParams crestLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        crestLp.setMargins(0, 0, dp(8), 0);
        crestView.setLayoutParams(crestLp);
        headerRow.addView(crestView);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        leftCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvPolice = new TextView(this);
        tvPolice.setText("PESHAWAR POLICE");
        tvPolice.setTextColor(Color.WHITE);
        tvPolice.setTextSize(13.5f);
        tvPolice.setTypeface(null, Typeface.BOLD);
        tvPolice.setLetterSpacing(0.04f);

        TextView tvDiv = new TextView(this);
        tvDiv.setText("SECURITY COMMAND DIVISION");
        tvDiv.setTextColor(Color.parseColor("#B0BEC5"));
        tvDiv.setTextSize(8.5f);
        tvDiv.setTypeface(null, Typeface.BOLD);
        tvDiv.setLetterSpacing(0.06f);

        leftCol.addView(tvPolice);
        leftCol.addView(tvDiv);
        headerRow.addView(leftCol);

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setGravity(Gravity.END);

        LinearLayout badgePill = new LinearLayout(this);
        badgePill.setOrientation(LinearLayout.HORIZONTAL);
        badgePill.setGravity(Gravity.CENTER_VERTICAL);
        badgePill.setPadding(dp(8), dp(4), dp(9), dp(4));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(8));
        badgeBg.setColor(Color.parseColor("#3010B981"));
        badgeBg.setStroke(dp(1), Color.parseColor("#22C55E"));
        badgePill.setBackground(badgeBg);

        ImageView miniShield = new ImageView(this);
        miniShield.setImageDrawable(new MiniCheckShieldDrawable(Color.parseColor("#6EE7B7")));
        LinearLayout.LayoutParams msLp = new LinearLayout.LayoutParams(dp(12), dp(12));
        msLp.setMargins(0, 0, dp(5), 0);
        miniShield.setLayoutParams(msLp);
        badgePill.addView(miniShield);

        TextView tvSecure = new TextView(this);
        tvSecure.setText("SECURE • ENCRYPTED");
        tvSecure.setTextColor(Color.parseColor("#86EFAC"));
        tvSecure.setTextSize(8.5f);
        tvSecure.setTypeface(null, Typeface.BOLD);
        badgePill.addView(tvSecure);

        TextView tvProto = new TextView(this);
        tvProto.setText("OFFICIAL PROTOCOL v4.2");
        tvProto.setTextColor(Color.parseColor("#94A3B8"));
        tvProto.setTextSize(8.5f);
        tvProto.setTypeface(null, Typeface.BOLD);
        tvProto.setPadding(0, dp(3), dp(2), 0);

        rightCol.addView(badgePill);
        rightCol.addView(tvProto);
        headerRow.addView(rightCol);

        rootLayout.addView(headerRow);

        View goldLine = new View(this);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        lineLp.setMargins(0, 0, 0, dp(10));
        goldLine.setLayoutParams(lineLp);
        GradientDrawable lineGrad = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.TRANSPARENT, Color.parseColor("#88D4AF37"), Color.TRANSPARENT});
        goldLine.setBackground(lineGrad);
        rootLayout.addView(goldLine);
    }

    private void addTitleBanner() {
        TextView title = new TextView(this);
        title.setText("PESHAWAR SHIELD");
        title.setTextSize(26);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.04f);
        title.setShadowLayer(10, 0, 3, Color.parseColor("#CC000000"));
        float textPx = title.getTextSize();
        title.getPaint().setShader(new LinearGradient(
                0, 0, 0, textPx * 1.15f,
                new int[]{Color.parseColor("#FFF2B2"), Color.parseColor("#D8B45A"), Color.parseColor("#9B7427")},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        rootLayout.addView(title);

        TextView sub = new TextView(this);
        sub.setText("SMART ANTI-THEFT PRO — EMERGENCY DEFENSE SUITE");
        sub.setTextColor(Color.parseColor("#D5DEE8"));
        sub.setTextSize(9.5f);
        sub.setTypeface(null, Typeface.BOLD);
        sub.setLetterSpacing(0.06f);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(10));
        rootLayout.addView(sub);
    }

    private void showUnifiedSetupWizard(String gmail, String pin, String user, String pass) {
        LinearLayout card = makeGlassCard("#CC0B1626", "#D4AF37");
        LinearLayout.LayoutParams cLp = (LinearLayout.LayoutParams) card.getLayoutParams();
        cLp.setMargins(0, dp(12), 0, dp(12));
        card.setLayoutParams(cLp);

        TextView heading = new TextView(this);
        heading.setText("INITIAL COMMAND CONFIGURATION");
        heading.setTextColor(Color.parseColor("#F5D06F"));
        heading.setTextSize(13);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setLetterSpacing(0.05f);
        heading.setGravity(Gravity.CENTER);
        heading.setPadding(0, 0, 0, dp(10));
        card.addView(heading);

        Button btnGmail = new Button(this);
        btnGmail.setBackground(create3DPill("#10B981", "#047857", "#6EE7B7"));
        btnGmail.setText(gmail.isEmpty() ? "1. SELECT COMMAND GMAIL" : "GMAIL: " + gmail);
        btnGmail.setTextColor(Color.WHITE);
        btnGmail.setTextSize(12);
        btnGmail.setTypeface(null, Typeface.BOLD);
        btnGmail.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));
        btnGmail.setOnClickListener(v -> gmailPicker.launch(AccountManager.newChooseAccountIntent(
                null, null, new String[]{"com.google"}, null, null, null, null)));
        card.addView(btnGmail);

        tvGmailStatus = new TextView(this);
        tvGmailStatus.setText(gmail.isEmpty() ? "Required for live Peshawar GPS alert" : "LINKED: " + gmail);
        tvGmailStatus.setTextColor(gmail.isEmpty() ? Color.parseColor("#94A3B8") : Color.parseColor("#4ADE80"));
        tvGmailStatus.setTextSize(10);
        tvGmailStatus.setGravity(Gravity.CENTER);
        tvGmailStatus.setPadding(0, dp(4), 0, dp(6));
        card.addView(tvGmailStatus);

        EditText etUser = makeCompactInput("2. Owner / Officer Full Name", InputType.TYPE_CLASS_TEXT, 40);
        if (!user.isEmpty()) etUser.setText(user);
        card.addView(etUser);

        EditText etPin = makeCompactInput("3. Set 4-Digit Security PIN (For Power Off)",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, 4);
        if (!pin.isEmpty()) etPin.setText(pin);
        card.addView(etPin);

        Button btnGetCode = new Button(this);
        btnGetCode.setBackground(create3DPill("#1E3A5F", "#0F2038", "#38BDF8"));
        btnGetCode.setText("GET 16-DIGIT GOOGLE APP CODE");
        btnGetCode.setTextColor(Color.parseColor("#E0F2FE"));
        btnGetCode.setTextSize(11);
        btnGetCode.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams gcLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        gcLp.setMargins(0, dp(4), 0, dp(4));
        btnGetCode.setLayoutParams(gcLp);
        btnGetCode.setOnClickListener(v -> {
            Toast.makeText(this, "Copy 16-Digit Code & paste below!", Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")));
            } catch (Exception e) {
                Toast.makeText(this, "Open myaccount.google.com/apppasswords", Toast.LENGTH_LONG).show();
            }
        });
        card.addView(btnGetCode);

        EditText etPass = makeCompactInput("4. Paste 16-Digit Google Code", InputType.TYPE_TEXT_VARIATION_PASSWORD, 24);
        if (!pass.isEmpty()) etPass.setText(pass);
        card.addView(etPass);

        Button btnFinish = new Button(this);
        btnFinish.setText("SAVE & ARM COMMAND SHIELD");
        btnFinish.setBackground(create3DPill("#E5B84B", "#9A6B16", "#FFF2B2"));
        btnFinish.setTextColor(Color.parseColor("#07111F"));
        btnFinish.setTextSize(12.5f);
        btnFinish.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        fLp.setMargins(0, dp(8), 0, 0);
        btnFinish.setLayoutParams(fLp);

        btnFinish.setOnClickListener(v -> {
            String gm = prefs.getString("sender_gmail", "");
            String un = etUser.getText().toString().trim();
            String pn = etPin.getText().toString().trim();
            String ap = etPass.getText().toString().replace(" ", "").trim();

            if (gm.isEmpty()) {
                Toast.makeText(this, "Connect your Gmail ID first!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (un.isEmpty()) {
                Toast.makeText(this, "Enter Owner / Officer Name!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (pn.length() != 4) {
                Toast.makeText(this, "Enter a 4-Digit Security PIN!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (ap.length() < 16) {
                Toast.makeText(this, "Enter valid 16-Digit Google Code!", Toast.LENGTH_SHORT).show();
                return;
            }

            prefs.edit()
                    .putString("username", un)
                    .putString("master_pin", pn)
                    .putString("app_password", ap)
                    .apply();

            isEditingSetup = false;
            isSessionUnlocked = true;
            renderScreen();
        });
        card.addView(btnFinish);

        if (isEditingSetup && isAppConfigured()) {
            TextView tvCancel = new TextView(this);
            tvCancel.setText("CANCEL & RETURN TO SHIELD");
            tvCancel.setTextColor(Color.parseColor("#94A3B8"));
            tvCancel.setTextSize(10.5f);
            tvCancel.setTypeface(null, Typeface.BOLD);
            tvCancel.setGravity(Gravity.CENTER);
            tvCancel.setPadding(0, dp(10), 0, dp(2));
            tvCancel.setOnClickListener(v -> {
                isEditingSetup = false;
                renderScreen();
            });
            card.addView(tvCancel);
        }

        rootLayout.addView(card);
    }

    private void showPinGateScreen(String gmail, String savedPin) {
        LinearLayout card = makeGlassCard("#D90A1524", isForcePinLock ? "#EF4444" : "#D4AF37");
        LinearLayout.LayoutParams cLp = (LinearLayout.LayoutParams) card.getLayoutParams();
        cLp.setMargins(0, dp(24), 0, dp(24));
        card.setLayoutParams(cLp);

        ImageView lockShield = new ImageView(this);
        lockShield.setImageDrawable(new OrbLockShieldDrawable(
                isForcePinLock ? Color.parseColor("#EF4444") : Color.parseColor("#E5B84B")));
        LinearLayout.LayoutParams lsLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        lsLp.gravity = Gravity.CENTER_HORIZONTAL;
        lsLp.setMargins(0, dp(4), 0, dp(8));
        lockShield.setLayoutParams(lsLp);
        card.addView(lockShield);

        TextView alertBanner = new TextView(this);
        alertBanner.setText(isForcePinLock ? "SECURITY ALERT: POWER / TAMPER BLOCKED" : "PESHAWAR SHIELD LOCKED");
        alertBanner.setTextColor(isForcePinLock ? Color.parseColor("#FCA5A5") : Color.parseColor("#F5D06F"));
        alertBanner.setTextSize(13.5f);
        alertBanner.setTypeface(null, Typeface.BOLD);
        alertBanner.setGravity(Gravity.CENTER);
        card.addView(alertBanner);

        TextView reasonTv = new TextView(this);
        reasonTv.setText(lockReasonText + "\nProtected ID: " + gmail);
        reasonTv.setTextColor(Color.parseColor("#6EE7B7"));
        reasonTv.setTextSize(10.5f);
        reasonTv.setGravity(Gravity.CENTER);
        reasonTv.setPadding(0, dp(6), 0, dp(14));
        card.addView(reasonTv);

        EditText etLoginPin = makeCompactInput("Enter 4-Digit Security PIN",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, 4);
        etLoginPin.setGravity(Gravity.CENTER);
        etLoginPin.setTextSize(18);
        card.addView(etLoginPin);

        Button btnUnlockApp = new Button(this);
        btnUnlockApp.setText("CONFIRM PIN & UNLOCK");
        btnUnlockApp.setBackground(create3DPill("#10B981", "#047857", "#6EE7B7"));
        btnUnlockApp.setTextColor(Color.WHITE);
        btnUnlockApp.setTextSize(13.5f);
        btnUnlockApp.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        uLp.setMargins(0, dp(12), 0, 0);
        btnUnlockApp.setLayoutParams(uLp);

        btnUnlockApp.setOnClickListener(v -> {
            if (etLoginPin.getText().toString().trim().equals(savedPin)) {
                isSessionUnlocked = true;
                isForcePinLock = false;
                lockReasonText = "ENTER 4-DIGIT SECURITY PIN TO UNLOCK";
                Toast.makeText(this, "PIN VERIFIED — WELCOME BACK!", Toast.LENGTH_SHORT).show();
                renderScreen();
            } else {
                Toast.makeText(this, "WRONG PIN! Peshawar GPS Alert Active!", Toast.LENGTH_SHORT).show();
                etLoginPin.setText("");
            }
        });
        card.addView(btnUnlockApp);
        rootLayout.addView(card);
    }

    private void showSingleOrbCommandCenter(String gmail, String user, String pin) {
        boolean isLifetimeOn = prefs.getBoolean("lifetime_active", false);
        boolean isAdminOn = dpm.isAdminActive(adminComponent);
        boolean isAntiTamperOn = isAccessibilityEnabled();
        boolean isFullyArmed = isLifetimeOn && isAdminOn && isAntiTamperOn;

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int hudSize = Math.min((int) (dm.widthPixels * 0.78f), dp(290));
        int orbSize = Math.round(hudSize * 0.62f);

        // 1. Center HUD Radar + 3D Metallic Shield Orb
        FrameLayout hudContainer = new FrameLayout(this);
        hudContainer.setBackground(new HudRadarDrawable(isFullyArmed, isLifetimeOn));
        LinearLayout.LayoutParams hudLp = new LinearLayout.LayoutParams(hudSize, hudSize);
        hudLp.setMargins(0, dp(2), 0, dp(8));
        hudContainer.setLayoutParams(hudLp);

        String orbHeadline;
        String orbSubtitle;
        int accentColor;
        if (isFullyArmed) {
            orbHeadline = "SHIELD ARMED";
            orbSubtitle = "SYSTEM ACTIVE — GUARDING";
            accentColor = Color.parseColor("#4ADE80");
        } else if (isLifetimeOn) {
            orbHeadline = "TAP TO COMPLETE";
            orbSubtitle = "ENABLE POWER-OFF LOCK";
            accentColor = Color.parseColor("#FBBF24");
        } else {
            orbHeadline = "TAP TO ARM DEFENSE";
            orbSubtitle = "SYSTEM STANDBY — OFF";
            accentColor = Color.parseColor("#F87171");
        }

        ShieldOrbView masterOrb = new ShieldOrbView(this, orbHeadline, orbSubtitle, accentColor, isFullyArmed);
        FrameLayout.LayoutParams orbLp = new FrameLayout.LayoutParams(orbSize, orbSize, Gravity.CENTER);
        masterOrb.setLayoutParams(orbLp);

        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
                masterOrb,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 1.035f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 1.035f)
        );
        pulseAnimator.setDuration(1300);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        pulseAnimator.start();

        masterOrb.setOnClickListener(v -> {
            if (isLifetimeOn) {
                if (!isAdminOn) {
                    activateCoreShield();
                } else if (!isAntiTamperOn) {
                    Toast.makeText(this, "Tap 'Smart Anti-Theft Pro' & turn ON!", Toast.LENGTH_LONG).show();
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } else {
                    deactivateShieldCompletely();
                }
            } else {
                activateCoreShield();
            }
        });

        hudContainer.addView(masterOrb);
        rootLayout.addView(hudContainer);

        // 2. Emerald / Status Glass Card
        String statusCardBg;
        String statusBorder;
        String statusTitle;
        String statusHeadlineColor;
        int shieldBadgeColor;

        if (isFullyArmed) {
            statusCardBg = "#BF0D2D23";
            statusBorder = "#22C55E";
            statusTitle = "SHIELD ARMED";
            statusHeadlineColor = "#4ADE80";
            shieldBadgeColor = Color.parseColor("#4ADE80");
        } else if (isLifetimeOn) {
            statusCardBg = "#BF261E0A";
            statusBorder = "#F59E0B";
            statusTitle = "PARTIAL PROTECTION";
            statusHeadlineColor = "#FCD34D";
            shieldBadgeColor = Color.parseColor("#FBBF24");
        } else {
            statusCardBg = "#BF280E16";
            statusBorder = "#EF4444";
            statusTitle = "SHIELD DISARMED";
            statusHeadlineColor = "#FCA5A5";
            shieldBadgeColor = Color.parseColor("#F87171");
        }

        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.HORIZONTAL);
        statusCard.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.setPadding(dp(14), dp(11), dp(14), dp(11));
        GradientDrawable scBg = new GradientDrawable();
        scBg.setCornerRadius(dp(12));
        scBg.setColor(Color.parseColor(statusCardBg));
        scBg.setStroke(dp(1), Color.parseColor(statusBorder));
        statusCard.setBackground(scBg);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        scLp.setMargins(0, 0, 0, dp(10));
        statusCard.setLayoutParams(scLp);

        ImageView statusShieldIcon = new ImageView(this);
        statusShieldIcon.setImageDrawable(new MiniCheckShieldDrawable(shieldBadgeColor));
        LinearLayout.LayoutParams ssiLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        ssiLp.setMargins(0, 0, dp(12), 0);
        statusShieldIcon.setLayoutParams(ssiLp);
        statusCard.addView(statusShieldIcon);

        LinearLayout statusTextCol = new LinearLayout(this);
        statusTextCol.setOrientation(LinearLayout.VERTICAL);
        statusTextCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvStatusHead = new TextView(this);
        tvStatusHead.setText(statusTitle);
        tvStatusHead.setTextColor(Color.parseColor(statusHeadlineColor));
        tvStatusHead.setTextSize(13.5f);
        tvStatusHead.setTypeface(null, Typeface.BOLD);
        statusTextCol.addView(tvStatusHead);

        addStatusLine(statusTextCol, "Status: " + (isFullyArmed ? "Active & Guarded" : isLifetimeOn ? "Action Required" : "Standby")
                + " • " + user.toUpperCase());
        addStatusLine(statusTextCol, "GPS Dispatch: " + (isLifetimeOn ? "3-Min Active" : "Off")
                + " • Admin: " + (isAdminOn ? "Protected" : "Off"));
        addStatusLine(statusTextCol, "Command Gmail: " + gmail);

        statusCard.addView(statusTextCol);
        rootLayout.addView(statusCard);

        // 3. 2x2 Tactical Module Grid
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r1Lp.setMargins(0, 0, 0, dp(8));
        row1.setLayoutParams(r1Lp);

        boolean powerShieldActive = isLifetimeOn && isAntiTamperOn;
        LinearLayout cardPower = createModuleCard(
                ModuleIconDrawable.TYPE_POWER,
                "POWER BUTTON SHIELD:\n10s PIN PROTECTED",
                powerShieldActive ? "Active / Locked" : "Tap to Enable",
                powerShieldActive ? "#4ADE80" : "#FBBF24"
        );
        cardPower.setOnClickListener(v -> {
            if (!isAntiTamperOn) {
                Toast.makeText(this, "Tap 'Smart Anti-Theft Pro' & turn ON!", Toast.LENGTH_LONG).show();
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } else if (!isLifetimeOn) {
                activateCoreShield();
            } else {
                Toast.makeText(this, "Power & Airplane Mode PIN Lock is Active!", Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout cardSim = createModuleCard(
                ModuleIconDrawable.TYPE_SIM,
                "SIM TRAY PROTECTION:\nANTI-EJECT BLACKBOX",
                isLifetimeOn ? "Armed" : "Tap to Eject",
                isLifetimeOn ? "#4ADE80" : "#FBBF24"
        );
        cardSim.setOnClickListener(v -> showTrayEjectDialog(pin));

        addGridPair(row1, cardPower, cardSim);
        rootLayout.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2Lp.setMargins(0, 0, 0, dp(8));
        row2.setLayoutParams(r2Lp);

        LinearLayout cardMovement = createModuleCard(
                ModuleIconDrawable.TYPE_TARGET,
                "SMART MOVEMENT ALERT:\n<25m GPS DISPATCH",
                isLifetimeOn ? "Armed" : "Off",
                isLifetimeOn ? "#4ADE80" : "#F87171"
        );
        cardMovement.setOnClickListener(v -> {
            if (isLifetimeOn) {
                Intent gpsIntent = new Intent(this, GuardService.class);
                gpsIntent.setAction("ACTION_SEND_GPS_NOW");
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(gpsIntent);
                else startService(gpsIntent);
                Toast.makeText(this, "Triggering Live Peshawar GPS Dispatch!", Toast.LENGTH_SHORT).show();
            } else {
                activateCoreShield();
            }
        });

        LinearLayout cardBlackbox = createModuleCard(
                ModuleIconDrawable.TYPE_WIFI,
                "OFFLINE BLACKBOX:\nAUTO WI-FI HUNTER",
                isAdminOn ? "Armed" : "Admin Off",
                isAdminOn ? "#4ADE80" : "#F87171"
        );
        cardBlackbox.setOnClickListener(v -> {
            if (!isAdminOn) {
                activateCoreShield();
            } else {
                Toast.makeText(this, "Device Admin & Blackbox Active! Tap [ EDIT SETUP ] below to update settings.", Toast.LENGTH_SHORT).show();
            }
        });

        addGridPair(row2, cardMovement, cardBlackbox);
        rootLayout.addView(row2);

        // Quick Action Strip (Preserves original SIM Tray Eject & Edit Setup shortcuts)
        LinearLayout quickRow = new LinearLayout(this);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        quickRow.setGravity(Gravity.CENTER);
        quickRow.setPadding(0, dp(2), 0, dp(6));

        TextView tvSimRelease = makeFooterActionPill("SIM TRAY EJECT", "#F5D06F", "#55D4AF37");
        tvSimRelease.setOnClickListener(v -> showTrayEjectDialog(pin));

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));

        TextView tvEditSetup = makeFooterActionPill("EDIT SETUP", "#CBD5E1", "#4464748B");
        tvEditSetup.setOnClickListener(v -> {
            isEditingSetup = true;
            renderScreen();
        });

        quickRow.addView(tvSimRelease);
        quickRow.addView(spacer);
        quickRow.addView(tvEditSetup);
        rootLayout.addView(quickRow);
    }

    private void addStatusLine(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#E2E8F0"));
        tv.setTextSize(10f);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(0, dp(1), 0, 0);
        parent.addView(tv);
    }

    private LinearLayout createModuleCard(int iconType, String title, String statusText, String statusColorHex) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(9), dp(9), dp(9), dp(9));

        GradientDrawable cardBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#D9111C2D"), Color.parseColor("#E60B1320")});
        cardBg.setCornerRadius(dp(10));
        cardBg.setStroke(dp(1), Color.parseColor("#33475F"));
        card.setBackground(cardBg);

        FrameLayout iconBox = new FrameLayout(this);
        GradientDrawable ibBg = new GradientDrawable();
        ibBg.setCornerRadius(dp(6));
        ibBg.setColor(Color.parseColor("#162235"));
        ibBg.setStroke(dp(1), Color.parseColor("#88D4AF37"));
        iconBox.setBackground(ibBg);
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        ibLp.setMargins(0, 0, dp(8), 0);
        iconBox.setLayoutParams(ibLp);

        ImageView iconView = new ImageView(this);
        iconView.setImageDrawable(new ModuleIconDrawable(iconType, Color.parseColor("#E5B84B")));
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER);
        iconView.setLayoutParams(ivLp);
        iconBox.addView(iconView);
        card.addView(iconBox);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.parseColor("#F1F5F9"));
        tvTitle.setTextSize(8.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setLineSpacing(dp(1), 1f);
        textCol.addView(tvTitle);

        TextView tvStatus = new TextView(this);
        tvStatus.setText(statusText);
        tvStatus.setTextColor(Color.parseColor(statusColorHex));
        tvStatus.setTextSize(9f);
        tvStatus.setTypeface(null, Typeface.BOLD);
        tvStatus.setPadding(0, dp(2), 0, 0);
        textCol.addView(tvStatus);

        card.addView(textCol);
        return card;
    }

    private void addGridPair(LinearLayout row, LinearLayout leftCard, LinearLayout rightCard) {
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lLp.setMargins(0, 0, dp(4), 0);
        leftCard.setLayoutParams(lLp);

        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        rLp.setMargins(dp(4), 0, 0, 0);
        rightCard.setLayoutParams(rLp);

        row.addView(leftCard);
        row.addView(rightCard);
    }

    private TextView makeFooterActionPill(String text, String textColor, String borderColor) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor(textColor));
        tv.setTextSize(9f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(12), dp(5), dp(12), dp(5));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(Color.parseColor("#AA0B1524"));
        bg.setStroke(dp(1), Color.parseColor(borderColor));
        tv.setBackground(bg);
        return tv;
    }

    private void addProtocolFooter() {
        View divider = new View(this);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        dLp.setMargins(0, dp(4), 0, dp(6));
        divider.setLayoutParams(dLp);
        divider.setBackgroundColor(Color.parseColor("#2294A3B8"));
        rootLayout.addView(divider);

        TextView footer = new TextView(this);
        footer.setText("PESHAWAR SECURITY COMMAND • ENCRYPTED SYSTEM • EMERGENCY POLICE PROTOCOL");
        footer.setTextColor(Color.parseColor("#64748B"));
        footer.setTextSize(7.8f);
        footer.setTypeface(null, Typeface.BOLD);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, 0, 0, dp(4));
        rootLayout.addView(footer);
    }

    private void activateCoreShield() {
        ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.CAMERA,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        }, 101);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                try {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception ignored) {}
            }
        }

        prefs.edit().putBoolean("lifetime_active", true).apply();
        Intent serviceIntent = new Intent(this, GuardService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent);
        else startService(serviceIntent);

        if (!dpm.isAdminActive(adminComponent)) {
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Peshawar Anti-Theft GPS & Power-Off PIN Shield");
            startActivity(intent);
        }
        AdminReceiver.applyEnterpriseLocks(this);
        Toast.makeText(this, "LIFETIME SHIELD ON! First GPS Email sending in 10s...", Toast.LENGTH_SHORT).show();
        renderScreen();
    }

    private void deactivateShieldCompletely() {
        prefs.edit().putBoolean("lifetime_active", false).apply();

        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            Intent intent = new Intent(this, GuardService.class);
            intent.setAction("ACTION_SEND_GPS_NOW");
            PendingIntent pi = PendingIntent.getService(
                    this, 2002, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (am != null) am.cancel(pi);
        } catch (Exception ignored) {}

        stopService(new Intent(this, GuardService.class));

        try {
            if (dpm.isAdminActive(adminComponent)) {
                dpm.removeActiveAdmin(adminComponent);
            }
        } catch (Exception ignored) {}

        Toast.makeText(this, "SHIELD TURNED OFF!", Toast.LENGTH_SHORT).show();
        renderScreen();
    }

    private boolean isAccessibilityEnabled() {
        String expectedService = getPackageName() + "/" + PowerGuardService.class.getCanonicalName();
        try {
            int enabled = Settings.Secure.getInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED);
            if (enabled == 1) {
                String settingValue = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
                if (settingValue != null) {
                    TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
                    splitter.setString(settingValue);
                    while (splitter.hasNext()) {
                        if (splitter.next().equalsIgnoreCase(expectedService)) return true;
                    }
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void showTrayEjectDialog(String savedPin) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint("Enter 4-Digit Security PIN");
        new AlertDialog.Builder(this)
                .setTitle("SIM TRAY HARDWARE EJECT")
                .setMessage("Enter 4-Digit PIN to release SIM Tray Lock:")
                .setView(input)
                .setPositiveButton("EJECT", (d, w) -> {
                    if (input.getText().toString().equals(savedPin)) triggerNitinolPulse();
                    else {
                        Toast.makeText(this, "UNAUTHORIZED PIN!", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void triggerNitinolPulse() {
        UsbManager usbManager = (UsbManager) getSystemService(Context.USB_SERVICE);
        HashMap<String, UsbDevice> devices = usbManager.getDeviceList();
        if (devices.isEmpty()) {
            Toast.makeText(this, "PIN VERIFIED! Connect Nitinol Type-C Actuator to eject SIM Tray.", Toast.LENGTH_LONG).show();
            return;
        }
        for (UsbDevice device : devices.values()) {
            if (usbManager.hasPermission(device)) {
                UsbDeviceConnection conn = usbManager.openDevice(device);
                if (conn != null) {
                    conn.controlTransfer(0x40, 0x01, 1, 0, null, 0, 1000);
                    new Handler(Looper.getMainLooper()).postDelayed(conn::close, 1000);
                    Toast.makeText(this, "5V ACTUATOR PULSE SENT — SIM TRAY RELEASED!", Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    private void addCompactAdBanner() {
        AdView adView = new AdView(this);
        adView.setAdSize(AdSize.BANNER);
        adView.setAdUnitId("ca-app-pub-3940256099942544/6300978111");
        LinearLayout.LayoutParams adLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        adLp.setMargins(0, dp(4), 0, 0);
        adLp.gravity = Gravity.CENTER_HORIZONTAL;
        adView.setLayoutParams(adLp);
        adView.loadAd(new AdRequest.Builder().build());
        rootLayout.addView(adView);
    }

    private LinearLayout makeGlassCard(String bgColor, String borderColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(bgColor), Color.parseColor("#E6070E1A")});
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor(borderColor));
        card.setBackground(bg);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private EditText makeCompactInput(String hint, int type, int maxLen) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#7E90A8"));
        et.setTextColor(Color.WHITE);
        et.setTextSize(13);
        et.setInputType(type);
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        et.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(Color.parseColor("#132238"));
        bg.setStroke(dp(1), Color.parseColor("#334F73"));
        et.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        lp.setMargins(0, dp(3), 0, dp(5));
        et.setLayoutParams(lp);
        return et;
    }

    private LayerDrawable create3DPill(String topColor, String bottomColor, String borderColor) {
        GradientDrawable shadow = new GradientDrawable();
        shadow.setShape(GradientDrawable.RECTANGLE);
        shadow.setCornerRadius(dp(12));
        shadow.setColor(Color.parseColor(bottomColor));
        GradientDrawable face = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor(topColor), Color.parseColor(bottomColor)});
        face.setShape(GradientDrawable.RECTANGLE);
        face.setCornerRadius(dp(12));
        face.setStroke(dp(1), Color.parseColor(borderColor));
        LayerDrawable layer = new LayerDrawable(new GradientDrawable[]{shadow, face});
        layer.setLayerInset(1, 0, 0, 0, dp(3));
        return layer;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs.getBoolean("lifetime_active", false)) {
            Intent serviceIntent = new Intent(this, GuardService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent);
            else startService(serviceIntent);
        }
        renderScreen();
    }

    @Override
    protected void onDestroy() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        super.onDestroy();
    }

    // =========================================================================
    // CUSTOM CANVAS GRAPHICS — PESHAWAR SHIELD COMMAND VISUAL SUITE
    // =========================================================================

    private static class PeshawarCommandBackground extends Drawable {
        @Override
        public void draw(@NonNull Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            if (w <= 0 || h <= 0) return;

            float cx = w * 0.5f;
            float baseY = Math.min(h * 0.41f, w * 0.86f);

            // 1. Midnight Khyber Night Sky
            Paint skyPaint = new Paint();
            skyPaint.setShader(new LinearGradient(0, 0, 0, baseY,
                    new int[]{Color.parseColor("#060E1A"), Color.parseColor("#0D213B"), Color.parseColor("#182B44")},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, baseY, skyPaint);

            // Warm horizon haze behind Bab-e-Khyber
            Paint horizonGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
            horizonGlow.setShader(new RadialGradient(cx, baseY - w * 0.1f, w * 0.65f,
                    new int[]{Color.parseColor("#33FFB74D"), Color.parseColor("#14D97706"), Color.TRANSPARENT},
                    null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, baseY - w * 0.1f, w * 0.65f, horizonGlow);

            // Distant silhouette trees/buildings on left and right
            Paint silPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            silPaint.setColor(Color.parseColor("#09111C"));
            Path leftSil = new Path();
            leftSil.moveTo(0, baseY);
            leftSil.lineTo(0, baseY - w * 0.14f);
            leftSil.quadTo(w * 0.09f, baseY - w * 0.18f, w * 0.18f, baseY - w * 0.11f);
            leftSil.lineTo(w * 0.25f, baseY);
            leftSil.close();
            canvas.drawPath(leftSil, silPaint);

            Path rightSil = new Path();
            rightSil.moveTo(w, baseY);
            rightSil.lineTo(w, baseY - w * 0.13f);
            rightSil.lineTo(w * 0.88f, baseY - w * 0.15f);
            rightSil.lineTo(w * 0.82f, baseY - w * 0.10f);
            rightSil.lineTo(w * 0.74f, baseY);
            rightSil.close();
            canvas.drawPath(rightSil, silPaint);

            // Distant street light glows
            drawStreetLamp(canvas, w * 0.08f, baseY - w * 0.07f, w * 0.06f);
            drawStreetLamp(canvas, w * 0.16f, baseY - w * 0.05f, w * 0.045f);
            drawStreetLamp(canvas, w * 0.90f, baseY - w * 0.08f, w * 0.07f);
            drawStreetLamp(canvas, w * 0.82f, baseY - w * 0.05f, w * 0.045f);

            // 2. Bab-e-Khyber Monument
            float towerW = w * 0.145f;
            float towerH = w * 0.275f;
            float spanW = w * 0.34f;
            float leftTowerX = cx - spanW * 0.5f - towerW;
            float rightTowerX = cx + spanW * 0.5f;

            // Central spanning arch bridge
            float bridgeTop = baseY - towerH * 0.80f;
            float bridgeBottom = baseY - towerH * 0.62f;
            Paint bridgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bridgePaint.setShader(new LinearGradient(cx - spanW * 0.5f, bridgeTop, cx + spanW * 0.5f, bridgeBottom,
                    new int[]{Color.parseColor("#8D704A"), Color.parseColor("#C7A573"), Color.parseColor("#7D613D")},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(cx - spanW * 0.52f, bridgeTop, cx + spanW * 0.52f, bridgeBottom, bridgePaint);

            // Bridge arch underside
            Paint archCurvePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            archCurvePaint.setShader(new LinearGradient(cx, bridgeBottom, cx, baseY,
                    Color.parseColor("#0D192B"), Color.parseColor("#132033"), Shader.TileMode.CLAMP));
            Path archVoid = new Path();
            archVoid.moveTo(cx - spanW * 0.5f, baseY);
            archVoid.lineTo(cx - spanW * 0.5f, bridgeBottom + w * 0.02f);
            archVoid.quadTo(cx, bridgeBottom - w * 0.06f, cx + spanW * 0.5f, bridgeBottom + w * 0.02f);
            archVoid.lineTo(cx + spanW * 0.5f, baseY);
            archVoid.close();
            canvas.drawPath(archVoid, archCurvePaint);

            // Arch rim stone
            Paint archRim = new Paint(Paint.ANTI_ALIAS_FLAG);
            archRim.setStyle(Paint.Style.STROKE);
            archRim.setStrokeWidth(w * 0.012f);
            archRim.setColor(Color.parseColor("#C8A878"));
            Path archRimPath = new Path();
            archRimPath.moveTo(cx - spanW * 0.5f, bridgeBottom + w * 0.022f);
            archRimPath.quadTo(cx, bridgeBottom - w * 0.058f, cx + spanW * 0.5f, bridgeBottom + w * 0.022f);
            canvas.drawPath(archRimPath, archRim);

            // Central stone inscription plaque
            Paint plaquePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            plaquePaint.setColor(Color.parseColor("#DDD0B8"));
            canvas.drawRect(cx - w * 0.04f, bridgeTop + w * 0.01f, cx + w * 0.04f, bridgeTop + w * 0.036f, plaquePaint);

            // Battlements along central bridge
            drawBattlements(canvas, cx - spanW * 0.5f, bridgeTop, spanW, w * 0.018f, 9);

            // Pakistan Flag at center top of arch
            Paint polePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            polePaint.setColor(Color.parseColor("#94A3B8"));
            polePaint.setStrokeWidth(2.5f);
            float poleTop = bridgeTop - w * 0.075f;
            canvas.drawLine(cx, bridgeTop - w * 0.016f, cx, poleTop, polePaint);

            Paint flagGreen = new Paint(Paint.ANTI_ALIAS_FLAG);
            flagGreen.setColor(Color.parseColor("#0B5D34"));
            Path flagPath = new Path();
            flagPath.moveTo(cx, poleTop);
            flagPath.quadTo(cx + w * 0.025f, poleTop + w * 0.008f, cx + w * 0.045f, poleTop + w * 0.003f);
            flagPath.lineTo(cx + w * 0.045f, poleTop + w * 0.030f);
            flagPath.quadTo(cx + w * 0.025f, poleTop + w * 0.034f, cx, poleTop + w * 0.027f);
            flagPath.close();
            canvas.drawPath(flagPath, flagGreen);

            Paint flagWhite = new Paint(Paint.ANTI_ALIAS_FLAG);
            flagWhite.setColor(Color.parseColor("#E2E8F0"));
            canvas.drawRect(cx, poleTop, cx + w * 0.011f, poleTop + w * 0.027f, flagWhite);

            // Left & Right Cylindrical Watchtowers
            drawWatchTower(canvas, leftTowerX, baseY, towerW, towerH, true);
            drawWatchTower(canvas, rightTowerX, baseY, towerW, towerH, false);

            // Iron fence silhouette beside monument
            Paint fencePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fencePaint.setColor(Color.parseColor("#080E18"));
            fencePaint.setStrokeWidth(2f);
            canvas.drawLine(0, baseY - w * 0.028f, leftTowerX, baseY - w * 0.028f, fencePaint);
            canvas.drawLine(rightTowerX + towerW, baseY - w * 0.028f, w, baseY - w * 0.028f, fencePaint);

            // 3. Night Asphalt Road & Lower Dark Command Surface
            Paint groundBg = new Paint();
            groundBg.setShader(new LinearGradient(0, baseY, 0, h,
                    new int[]{Color.parseColor("#111B2B"), Color.parseColor("#0B1320"), Color.parseColor("#060B14")},
                    new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, baseY, w, h, groundBg);

            Paint roadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            roadPaint.setShader(new LinearGradient(0, baseY, 0, h * 0.72f,
                    Color.parseColor("#1A2638"), Color.parseColor("#09111E"), Shader.TileMode.CLAMP));
            Path road = new Path();
            road.moveTo(cx - spanW * 0.52f, baseY);
            road.lineTo(cx + spanW * 0.52f, baseY);
            road.lineTo(w * 0.98f, h * 0.78f);
            road.lineTo(w * 0.02f, h * 0.78f);
            road.close();
            canvas.drawPath(road, roadPaint);

            // Subtle warm & cyan road glow reflections
            Paint roadGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
            roadGlow.setShader(new RadialGradient(cx, baseY + w * 0.25f, w * 0.45f,
                    new int[]{Color.parseColor("#2200E5FF"), Color.parseColor("#14FFB74D"), Color.TRANSPARENT},
                    null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, baseY + w * 0.25f, w * 0.45f, roadGlow);
        }

        private void drawStreetLamp(Canvas canvas, float x, float y, float r) {
            Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
            halo.setShader(new RadialGradient(x, y, r,
                    new int[]{Color.parseColor("#BBFFB74D"), Color.parseColor("#33FF9800"), Color.TRANSPARENT},
                    null, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r, halo);
        }

        private void drawWatchTower(Canvas canvas, float x, float baseY, float tw, float th, boolean litFromRight) {
            float top = baseY - th;
            int[] colors = litFromRight
                    ? new int[]{Color.parseColor("#544029"), Color.parseColor("#A48358"), Color.parseColor("#DFC191")}
                    : new int[]{Color.parseColor("#DFC191"), Color.parseColor("#A48358"), Color.parseColor("#544029")};

            Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bodyPaint.setShader(new LinearGradient(x, top, x + tw, top, colors, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(x, top, x + tw, baseY, bodyPaint);

            // Stone masonry courses
            Paint mortar = new Paint(Paint.ANTI_ALIAS_FLAG);
            mortar.setColor(Color.parseColor("#442B1D0E"));
            mortar.setStrokeWidth(1.5f);
            int rows = 11;
            float rowStep = th / rows;
            for (int r = 1; r < rows; r++) {
                float ry = top + r * rowStep;
                canvas.drawLine(x, ry, x + tw, ry, mortar);
            }

            // Flared parapet crown
            float crownH = tw * 0.22f;
            float crownPad = tw * 0.06f;
            Paint crownPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            crownPaint.setShader(new LinearGradient(x - crownPad, top, x + tw + crownPad, top, colors,
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(x - crownPad, top - crownH * 0.5f, x + tw + crownPad, top + crownH * 0.4f, crownPaint);
            drawBattlements(canvas, x - crownPad, top - crownH * 0.5f, tw + crownPad * 2f, crownH * 0.65f, 4);

            // Uplight glow at tower base
            Paint uplight = new Paint(Paint.ANTI_ALIAS_FLAG);
            uplight.setShader(new RadialGradient(x + tw * 0.5f, baseY - th * 0.1f, tw * 1.1f,
                    new int[]{Color.parseColor("#44FFCA6A"), Color.TRANSPARENT}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(x + tw * 0.5f, baseY - th * 0.1f, tw * 1.1f, uplight);

            // Arched wooden door
            Paint doorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            doorPaint.setColor(Color.parseColor("#2B1A0E"));
            float dw = tw * 0.44f;
            float dh = th * 0.22f;
            float dx = x + (tw - dw) * 0.5f;
            Path door = new Path();
            door.moveTo(dx, baseY);
            door.lineTo(dx, baseY - dh * 0.68f);
            door.quadTo(dx + dw * 0.5f, baseY - dh * 1.05f, dx + dw, baseY - dh * 0.68f);
            door.lineTo(dx + dw, baseY);
            door.close();
            canvas.drawPath(door, doorPaint);
        }

        private void drawBattlements(Canvas canvas, float startX, float baseLineY, float totalW, float mh, int count) {
            Paint merlonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            merlonPaint.setColor(Color.parseColor("#C7A573"));
            float step = totalW / (count * 2f - 1f);
            for (int i = 0; i < count; i++) {
                float mx = startX + i * 2f * step;
                canvas.drawRect(mx, baseLineY - mh, mx + step, baseLineY, merlonPaint);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(@Nullable ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static class PoliceCrestDrawable extends Drawable {
        @Override
        public void draw(@NonNull Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            float cx = w * 0.5f;
            float cy = h * 0.52f;
            float r = Math.min(w, h) * 0.42f;

            Paint darkDisc = new Paint(Paint.ANTI_ALIAS_FLAG);
            darkDisc.setColor(Color.parseColor("#0D1C30"));
            canvas.drawCircle(cx, cy, r, darkDisc);

            Paint goldRing = new Paint(Paint.ANTI_ALIAS_FLAG);
            goldRing.setStyle(Paint.Style.STROKE);
            goldRing.setStrokeWidth(r * 0.14f);
            goldRing.setShader(new LinearGradient(0, 0, w, h,
                    Color.parseColor("#FFF0A5"), Color.parseColor("#B88928"), Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r * 0.9f, goldRing);

            // Inner shield silhouette
            Paint shield = new Paint(Paint.ANTI_ALIAS_FLAG);
            shield.setStyle(Paint.Style.STROKE);
            shield.setStrokeWidth(r * 0.09f);
            shield.setColor(Color.parseColor("#E5B84B"));
            Path sp = new Path();
            sp.moveTo(cx, cy - r * 0.46f);
            sp.lineTo(cx + r * 0.42f, cy - r * 0.28f);
            sp.lineTo(cx + r * 0.35f, cy + r * 0.2f);
            sp.quadTo(cx, cy + r * 0.54f, cx, cy + r * 0.54f);
            sp.quadTo(cx, cy + r * 0.54f, cx - r * 0.35f, cy + r * 0.2f);
            sp.lineTo(cx - r * 0.42f, cy - r * 0.28f);
            sp.close();
            canvas.drawPath(sp, shield);

            // Crescent & star top accent
            Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            starPaint.setColor(Color.parseColor("#F5D06F"));
            canvas.drawCircle(cx, cy - r * 0.05f, r * 0.16f, starPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(@Nullable ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static class MiniCheckShieldDrawable extends Drawable {
        private final int color;

        MiniCheckShieldDrawable(int color) {
            this.color = color;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            float cx = w * 0.5f;

            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setColor(Color.argb(45, Color.red(color), Color.green(color), Color.blue(color)));

            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(w * 0.08f, 2f));
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setColor(color);

            Path p = new Path();
            p.moveTo(cx, h * 0.08f);
            p.lineTo(w * 0.86f, h * 0.24f);
            p.lineTo(w * 0.80f, h * 0.58f);
            p.quadTo(cx, h * 0.90f, cx, h * 0.92f);
            p.quadTo(cx, h * 0.90f, w * 0.20f, h * 0.58f);
            p.lineTo(w * 0.14f, h * 0.24f);
            p.close();
            canvas.drawPath(p, fill);
            canvas.drawPath(p, stroke);

            Paint check = new Paint(Paint.ANTI_ALIAS_FLAG);
            check.setStyle(Paint.Style.STROKE);
            check.setStrokeWidth(Math.max(w * 0.09f, 2.2f));
            check.setStrokeCap(Paint.Cap.ROUND);
            check.setStrokeJoin(Paint.Join.ROUND);
            check.setColor(color);
            Path cp = new Path();
            cp.moveTo(w * 0.32f, h * 0.50f);
            cp.lineTo(w * 0.45f, h * 0.63f);
            cp.lineTo(w * 0.68f, h * 0.37f);
            canvas.drawPath(cp, check);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(@Nullable ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static class OrbLockShieldDrawable extends Drawable {
        private final int accent;

        OrbLockShieldDrawable(int accent) {
            this.accent = accent;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            float cx = w * 0.5f;

            Paint shieldFill = new Paint(Paint.ANTI_ALIAS_FLAG);
            shieldFill.setShader(new LinearGradient(0, 0, 0, h,
                    Color.parseColor("#2A3B52"), Color.parseColor("#111B2B"), Shader.TileMode.CLAMP));

            Paint shieldStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            shieldStroke.setStyle(Paint.Style.STROKE);
            shieldStroke.setStrokeWidth(w * 0.07f);
            shieldStroke.setColor(accent);

            Path sp = new Path();
            sp.moveTo(cx, h * 0.08f);
            sp.lineTo(w * 0.85f, h * 0.22f);
            sp.lineTo(w * 0.78f, h * 0.62f);
            sp.quadTo(cx, h * 0.92f, cx, h * 0.92f);
            sp.quadTo(cx, h * 0.92f, w * 0.22f, h * 0.62f);
            sp.lineTo(w * 0.15f, h * 0.22f);
            sp.close();
            canvas.drawPath(sp, shieldFill);
            canvas.drawPath(sp, shieldStroke);

            // Padlock inside shield
            Paint lockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            lockPaint.setColor(accent);
            RectF lockBody = new RectF(cx - w * 0.17f, h * 0.45f, cx + w * 0.17f, h * 0.70f);
            canvas.drawRoundRect(lockBody, w * 0.04f, w * 0.04f, lockPaint);

            Paint shackle = new Paint(Paint.ANTI_ALIAS_FLAG);
            shackle.setStyle(Paint.Style.STROKE);
            shackle.setStrokeWidth(w * 0.055f);
            shackle.setColor(accent);
            RectF shackleRect = new RectF(cx - w * 0.10f, h * 0.28f, cx + w * 0.10f, h * 0.48f);
            canvas.drawArc(shackleRect, 180, 180, false, shackle);

            Paint keyhole = new Paint(Paint.ANTI_ALIAS_FLAG);
            keyhole.setColor(Color.parseColor("#111B2B"));
            canvas.drawCircle(cx, h * 0.55f, w * 0.036f, keyhole);
            canvas.drawRect(cx - w * 0.015f, h * 0.56f, cx + w * 0.015f, h * 0.63f, keyhole);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(@Nullable ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static class HudRadarDrawable extends Drawable {
        private final boolean isArmed;
        private final boolean isLifetime;

        HudRadarDrawable(boolean isArmed, boolean isLifetime) {
            this.isArmed = isArmed;
            this.isLifetime = isLifetime;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float maxR = Math.min(w, h) * 0.48f;

            int cyanColor = isArmed ? Color.parseColor("#2DD4BF")
                    : isLifetime ? Color.parseColor("#FBBF24")
                    : Color.parseColor("#F87171");

            // Radial soft glow behind orb
            Paint backGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
            backGlow.setShader(new RadialGradient(cx, cy, maxR,
                    new int[]{Color.argb(55, Color.red(cyanColor), Color.green(cyanColor), Color.blue(cyanColor)),
                            Color.TRANSPARENT},
                    null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, maxR, backGlow);

            // 4-way crosshair lines
            Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            crossPaint.setColor(Color.parseColor("#442DD4BF"));
            crossPaint.setStrokeWidth(1.5f);
            canvas.drawLine(cx - maxR, cy, cx + maxR, cy, crossPaint);
            canvas.drawLine(cx, cy - maxR, cx, cy + maxR, crossPaint);

            // Outer cyan segmented ring
            Paint cyanArc = new Paint(Paint.ANTI_ALIAS_FLAG);
            cyanArc.setStyle(Paint.Style.STROKE);
            cyanArc.setStrokeWidth(w * 0.008f);
            cyanArc.setColor(cyanColor);
            RectF rOuter = new RectF(cx - maxR * 0.92f, cy - maxR * 0.92f, cx + maxR * 0.92f, cy + maxR * 0.92f);
            canvas.drawArc(rOuter, -135, 95, false, cyanArc);
            canvas.drawArc(rOuter, 150, 50, false, cyanArc);
            canvas.drawArc(rOuter, -25, 55, false, cyanArc);

            // Gold secondary arc ring
            Paint goldArc = new Paint(Paint.ANTI_ALIAS_FLAG);
            goldArc.setStyle(Paint.Style.STROKE);
            goldArc.setStrokeWidth(w * 0.006f);
            goldArc.setColor(Color.parseColor("#D4AF37"));
            RectF rMid = new RectF(cx - maxR * 0.82f, cy - maxR * 0.82f, cx + maxR * 0.82f, cy + maxR * 0.82f);
            canvas.drawArc(rMid, -55, 110, false, goldArc);
            canvas.drawArc(rMid, 125, 110, false, goldArc);

            // Fine radar tick marks
            Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            tickPaint.setStrokeWidth(1.5f);
            float tickIn = maxR * 0.72f;
            float tickOut = maxR * 0.76f;
            for (int deg = 0; deg < 360; deg += 5) {
                double rad = Math.toRadians(deg);
                tickPaint.setColor(deg % 30 == 0 ? Color.parseColor("#CC2DD4BF") : Color.parseColor("#5594A3B8"));
                float x1 = (float) (cx + Math.cos(rad) * tickIn);
                float y1 = (float) (cy + Math.sin(rad) * tickIn);
                float x2 = (float) (cx + Math.cos(rad) * tickOut);
                float y2 = (float) (cy + Math.sin(rad) * tickOut);
                canvas.drawLine(x1, y1, x2, y2, tickPaint);
            }

            // Gold glowing nodes at left and right
            Paint nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            nodePaint.setColor(Color.parseColor("#E5B84B"));
            canvas.drawCircle(cx - maxR * 0.82f, cy, w * 0.012f, nodePaint);
            canvas.drawCircle(cx + maxR * 0.82f, cy, w * 0.012f, nodePaint);

            // Curved HUD label along bottom arc
            Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setColor(Color.parseColor("#CBD5E1"));
            textPaint.setTextSize(w * 0.027f);
            textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            textPaint.setTextAlign(Paint.Align.CENTER);

            Path textArc = new Path();
            float textR = maxR * 0.86f;
            RectF textRect = new RectF(cx - textR, cy - textR, cx + textR, cy + textR);
            textArc.addArc(textRect, 155, -130);
            canvas.drawTextOnPath("LIFETIME GPS TRACKING ACTIVE • 25M MOVEMENT DETECTOR", textArc, 0, 0, textPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(@Nullable ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static class ShieldOrbView extends View {
        private final String headline;
        private final String subtitle;
        private final int stateAccent;
        private final boolean isArmed;
        private boolean isPressedDown = false;

        ShieldOrbView(Context context, String headline, String subtitle, int stateAccent, boolean isArmed) {
            super(context);
            this.headline = headline;
            this.subtitle = subtitle;
            this.stateAccent = stateAccent;
            this.isArmed = isArmed;
            setClickable(true);
            setFocusable(true);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    isPressedDown = true;
                    invalidate();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    isPressedDown = false;
                    invalidate();
                    break;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = Math.min(w, h) * 0.48f;
            if (isPressedDown) {
                canvas.save();
                canvas.scale(0.96f, 0.96f, cx, cy);
            }

            // 1. Brushed Metallic Silver Outer Bezel
            Paint silverRim = new Paint(Paint.ANTI_ALIAS_FLAG);
            silverRim.setShader(new SweepGradient(cx, cy,
                    new int[]{
                            Color.parseColor("#CBD5E1"),
                            Color.parseColor("#475569"),
                            Color.parseColor("#F1F5F9"),
                            Color.parseColor("#64748B"),
                            Color.parseColor("#E2E8F0"),
                            Color.parseColor("#334155"),
                            Color.parseColor("#CBD5E1")
                    }, null));
            canvas.drawCircle(cx, cy, r, silverRim);

            // Outer sharp highlight ring
            Paint rimStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            rimStroke.setStyle(Paint.Style.STROKE);
            rimStroke.setStrokeWidth(2f);
            rimStroke.setColor(Color.parseColor("#99FFFFFF"));
            canvas.drawCircle(cx, cy, r * 0.99f, rimStroke);

            // 2. Inner Gold / State Glow Ring
            float innerBezelR = r * 0.84f;
            Paint goldRing = new Paint(Paint.ANTI_ALIAS_FLAG);
            goldRing.setStyle(Paint.Style.STROKE);
            goldRing.setStrokeWidth(r * 0.06f);
            goldRing.setShader(new LinearGradient(0, cy - innerBezelR, 0, cy + innerBezelR,
                    isArmed ? Color.parseColor("#FFF0A5") : stateAccent,
                    Color.parseColor("#A87C24"),
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, innerBezelR, goldRing);

            // 3. Glossy Midnight Dome Face
            float faceR = r * 0.81f;
            Paint domePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            domePaint.setShader(new RadialGradient(cx, cy - faceR * 0.2f, faceR * 1.15f,
                    new int[]{Color.parseColor("#2B3D54"), Color.parseColor("#162336"), Color.parseColor("#0A121F")},
                    new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, faceR, domePaint);

            // Curved upper glass sheen
            Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            sheenPaint.setShader(new LinearGradient(cx, cy - faceR, cx, cy,
                    Color.parseColor("#38FFFFFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            Path sheenPath = new Path();
            sheenPath.addOval(new RectF(cx - faceR * 0.78f, cy - faceR * 0.92f,
                    cx + faceR * 0.78f, cy + faceR * 0.1f), Path.Direction.CW);
            canvas.save();
            Path clipFace = new Path();
            clipFace.addCircle(cx, cy, faceR * 0.98f, Path.Direction.CW);
            canvas.clipPath(clipFace);
            canvas.drawPath(sheenPath, sheenPaint);
            canvas.restore();

            // 4. Gold Shield + Padlock Vector Icon
            float iconSize = r * 0.56f;
            float iconTop = cy - r * 0.54f;
            drawGoldShieldLock(canvas, cx - iconSize * 0.5f, iconTop, iconSize, iconSize);

            // 5. Crisp Command Text Inside Orb
            Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            headPaint.setTextAlign(Paint.Align.CENTER);
            headPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            headPaint.setTextSize(r * 0.145f);
            headPaint.setColor(Color.parseColor("#F5D06F"));
            canvas.drawText(headline, cx, cy + r * 0.25f, headPaint);

            Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            subPaint.setTextAlign(Paint.Align.CENTER);
            subPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            subPaint.setTextSize(r * 0.088f);
            subPaint.setColor(isArmed ? Color.parseColor("#CBD5E1") : stateAccent);
            canvas.drawText(subtitle, cx, cy + r * 0.40f, subPaint);

            if (isPressedDown) {
                canvas.restore();
            }
        }

        private void drawGoldShieldLock(Canvas canvas, float left, float top, float iw, float ih) {
            float cx = left + iw * 0.5f;

            Paint outerGold = new Paint(Paint.ANTI_ALIAS_FLAG);
            outerGold.setStyle(Paint.Style.STROKE);
            outerGold.setStrokeWidth(iw * 0.08f);
            outerGold.setShader(new LinearGradient(left, top, left + iw, top + ih,
                    Color.parseColor("#FFF0A5"), Color.parseColor("#B08227"), Shader.TileMode.CLAMP));

            Paint innerFill = new Paint(Paint.ANTI_ALIAS_FLAG);
            innerFill.setShader(new LinearGradient(left, top, left, top + ih,
                    Color.parseColor("#3A3429"), Color.parseColor("#182230"), Shader.TileMode.CLAMP));

            Path sp = new Path();
            sp.moveTo(cx, top + ih * 0.06f);
            sp.lineTo(left + iw * 0.88f, top + ih * 0.22f);
            sp.lineTo(left + iw * 0.80f, top + ih * 0.64f);
            sp.quadTo(cx, top + ih * 0.94f, cx, top + ih * 0.94f);
            sp.quadTo(cx, top + ih * 0.94f, left + iw * 0.20f, top + ih * 0.64f);
            sp.lineTo(left + iw * 0.12f, top + ih * 0.22f);
            sp.close();
            canvas.drawPath(sp, innerFill);
            canvas.drawPath(sp, outerGold);

            // Gold Padlock
            Paint goldSolid = new Paint(Paint.ANTI_ALIAS_FLAG);
            goldSolid.setShader(new LinearGradient(left, top + ih * 0.3f, left + iw, top + ih * 0.8f,
                    Color.parseColor("#FFF0A5"), Color.parseColor("#C29230"), Shader.TileMode.CLAMP));

            Paint shackle = new Paint(Paint.ANTI_ALIAS_FLAG);
            shackle.setStyle(Paint.Style.STROKE);
            shackle.setStrokeWidth(iw * 0.065f);
            shackle.setColor(Color.parseColor("#F5D06F"));
            RectF sRect = new RectF(cx - iw * 0.12f, top + ih * 0.26f, cx + iw * 0.12f, top + ih * 0.48f);
            canvas.drawArc(sRect, 180, 180, false, shackle);

            RectF bodyRect = new RectF(cx - iw * 0.20f, top + ih * 0.44f, cx + iw * 0.20f, top + ih * 0.72f);
            canvas.drawRoundRect(bodyRect, iw * 0.05f, iw * 0.05f, goldSolid);

            Paint keyHole = new Paint(Paint.ANTI_ALIAS_FLAG);
            keyHole.setColor(Color.parseColor("#182230"));
            canvas.drawCircle(cx, top + ih * 0.55f, iw * 0.042f, keyHole);
            canvas.drawRect(cx - iw * 0.018f, top + ih * 0.56f, cx + iw * 0.018f, top + ih * 0.64f, keyHole);
        }
    }

    private static class ModuleIconDrawable extends Drawable {
        static final int TYPE_POWER = 1;
        static final int TYPE_SIM = 2;
        static final int TYPE_TARGET = 3;
        static final int TYPE_WIFI = 4;

        private final int type;
        private final int color;

        ModuleIconDrawable(int type, int color) {
            this.type = type;
            this.color = color;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            float cx = w * 0.5f;
            float cy = h * 0.5f;

            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(w * 0.10f, 2f));
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setColor(color);

            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setColor(color);

            if (type == TYPE_POWER) {
                RectF arcRect = new RectF(w * 0.18f, h * 0.20f, w * 0.82f, h * 0.84f);
                canvas.drawArc(arcRect, -55, 290, false, stroke);
                canvas.drawLine(cx, h * 0.12f, cx, h * 0.46f, stroke);
            } else if (type == TYPE_SIM) {
                Path sim = new Path();
                sim.moveTo(w * 0.22f, h * 0.14f);
                sim.lineTo(w * 0.62f, h * 0.14f);
                sim.lineTo(w * 0.78f, h * 0.30f);
                sim.lineTo(w * 0.78f, h * 0.86f);
                sim.lineTo(w * 0.22f, h * 0.86f);
                sim.close();
                canvas.drawPath(sim, stroke);
                canvas.drawRect(w * 0.35f, h * 0.42f, w * 0.65f, h * 0.72f, stroke);
            } else if (type == TYPE_TARGET) {
                canvas.drawCircle(cx, cy, w * 0.32f, stroke);
                canvas.drawCircle(cx, cy, w * 0.10f, fill);
                canvas.drawLine(cx, h * 0.08f, cx, h * 0.24f, stroke);
                canvas.drawLine(cx, h * 0.76f, cx, h * 0.92f, stroke);
                canvas.drawLine(w * 0.08f, cy, w * 0.24f, cy, stroke);
                canvas.drawLine(w * 0.76f, cy, w * 0.92f, cy, stroke);
            } else if (type == TYPE_WIFI) {
                canvas.drawCircle(cx, h * 0.78f, w * 0.08f, fill);
                RectF r1 = new RectF(w * 0.28f, h * 0.48f, w * 0.72f, h * 0.92f);
                canvas.drawArc(r1, -135, 90, false, stroke);
                RectF r2 = new RectF(w * 0.12f, h * 0.26f, w * 0.88f, h * 1.02f);
                canvas.drawArc(r2, -135, 90, false, stroke);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(@Nullable ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
