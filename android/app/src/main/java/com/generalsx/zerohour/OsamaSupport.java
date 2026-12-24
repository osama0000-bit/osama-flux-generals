/*
 * Command & Conquer Generals Zero Hour(tm) - Generals (Osama build, based on Flux Build)
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package com.generalsx.zerohour;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.Toast;

/**
 * GeneralsX @feature Osama build 25/12/2026 Support & donations: the maintainer's USDT (TRC20)
 * address, shown in the launcher with a copy button. The address is public by design; the wallet
 * itself lives outside the app.
 */
final class OsamaSupport {
    static final String USDT_TRC20_ADDRESS = "TE6Jx4dyCUpCX3honu5PaZ3hotLJLNLdcc";

    private OsamaSupport() {}

    static String address() {
        return USDT_TRC20_ADDRESS;
    }

    static void copyAddress(Activity activity) {
        try {
            ClipboardManager clipboard =
                (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("USDT TRC20", USDT_TRC20_ADDRESS));
            }
            Toast.makeText(activity,
                LocaleHelper.isArabic(activity) ? "تم نسخ عنوان USDT" : "USDT address copied",
                Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
            // Clipboard unavailable on this device; the address stays visible to copy by hand.
        }
    }
}
