package com.example.secureroute.util;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.Toast;

public final class ClipboardHelper {

    private ClipboardHelper() {}

    public static boolean copyText(Context context, String label, String text) {
        if (context == null || text == null || text.isEmpty()) {
            return false;
        }
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            return false;
        }
        String clipLabel = (label != null && !label.isEmpty()) ? label : "SecureRoute";
        clipboard.setPrimaryClip(ClipData.newPlainText(clipLabel, text));
        Toast.makeText(context, clipLabel + " copied to clipboard", Toast.LENGTH_SHORT).show();
        return true;
    }
}
