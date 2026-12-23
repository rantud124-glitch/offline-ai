package com.rantu.offlineai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

public class ControlService extends AccessibilityService {
    static ControlService instance;

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    void back() {
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    void home() {
        performGlobalAction(GLOBAL_ACTION_HOME);
    }

    void scroll(boolean down) {
        DisplayMetrics m = getResources().getDisplayMetrics();
        float x = m.widthPixels / 2f;
        float from = m.heightPixels * (down ? 0.75f : 0.3f);
        float to = m.heightPixels * (down ? 0.3f : 0.75f);
        Path path = new Path();
        path.moveTo(x, from);
        path.lineTo(x, to);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 400))
                .build(), null, null);
    }

    boolean tap(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByText(text);
        for (AccessibilityNodeInfo node : found) {
            while (node != null) {
                if (node.isClickable()) {
                    return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
                node = node.getParent();
            }
        }
        return false;
    }
}
