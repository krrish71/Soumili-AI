package com.soumili.ai;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class SoumiliAccessibilityService extends AccessibilityService {
    public static final String ACTION_CLICK_VISIBLE_TEXT = "com.soumili.ai.CLICK_VISIBLE_TEXT";
    public static final String ACTION_GO_HOME = "com.soumili.ai.GO_HOME";
    public static final String EXTRA_LABEL = "label";
    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
        "com.facebook.katana", "com.whatsapp", "com.facebook.orca",
        "com.google.android.dialer", "com.android.dialer", "com.google.android.youtube",
        "com.android.contacts", "com.google.android.contacts"
    ));
    private static final Set<String> BLOCKED = new HashSet<>(Arrays.asList(
        "com.bKash.customerapp", "com.nagad", "com.dutchbanglabank",
        "com.bracbank.astha", "com.rocket", "com.communitybank"
    ));

    private final BroadcastReceiver commandReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (ACTION_GO_HOME.equals(intent.getAction())) {
                AccessibilityNodeInfo activeRoot = getRootInActiveWindow();
                if (activeRoot == null) return;
                try {
                    CharSequence activePkg = activeRoot.getPackageName();
                    String packageName = activePkg == null ? "" : activePkg.toString();
                    if (ALLOWED.contains(packageName) && !BLOCKED.contains(packageName)) {
                        performGlobalAction(GLOBAL_ACTION_HOME);
                    }
                } finally {
                    activeRoot.recycle();
                }
                return;
            }
            if (!ACTION_CLICK_VISIBLE_TEXT.equals(intent.getAction())) return;
            String label = intent.getStringExtra(EXTRA_LABEL);
            if (label == null || label.trim().isEmpty() || label.length() > 80) return;
            clickExactVisibleLabel(label.trim());
        }
    };
    private boolean receiverRegistered = false;

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_CLICK_VISIBLE_TEXT);
        filter.addAction(ACTION_GO_HOME);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(commandReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(commandReceiver, filter);
        }
        receiverRegistered = true;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // Deliberately do not collect, store, or speak screen contents.
    }

    @Override public void onInterrupt() { }

    private void clickExactVisibleLabel(String label) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            CharSequence pkg = root.getPackageName();
            String activePackage = pkg == null ? "" : pkg.toString();
            if (BLOCKED.contains(activePackage) || !ALLOWED.contains(activePackage)) return;
            for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(label)) {
                if (node == null) continue;
                CharSequence text = node.getText();
                CharSequence desc = node.getContentDescription();
                boolean exact = (text != null && label.equalsIgnoreCase(text.toString().trim()))
                    || (desc != null && label.equalsIgnoreCase(desc.toString().trim()));
                if (exact && node.isEnabled() && node.isClickable()) {
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    return;
                }
            }
        } finally {
            root.recycle();
        }
    }

    @Override public void onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(commandReceiver); } catch (Exception ignored) { }
            receiverRegistered = false;
        }
        super.onDestroy();
    }
}