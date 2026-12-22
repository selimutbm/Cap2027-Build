package org.example.cap;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import org.json.JSONObject;

final class CapTheme {
    final boolean light;
    final int background, surface, ink, muted, accent, onAccent, tint, line, danger;
    final Typeface body, title;

    CapTheme(Context context) {
        light = isLight(context,preference(context));
        background = color("#f6f5ef", "#101512");
        surface = color("#fffdf8", "#1a221d");
        ink = color("#202b22", "#f4f3e9");
        muted = color("#536154", "#9daa9e");
        accent = color("#455e29", "#dbed9c");
        onAccent = color("#ffffff", "#18231b");
        tint = color("#dce6cc", "#32422a");
        line = color("#bdc5b8", "#354139");
        danger = color("#97402e", "#f3aa92");
        body = Typeface.DEFAULT;
        title = Typeface.DEFAULT;
    }

    static String preference(Context context) {
        try {
            String state = context.getSharedPreferences("cap2027_local", Context.MODE_PRIVATE)
                    .getString("state", "{}");
            return new JSONObject(state).optString("theme", "system");
        } catch (org.json.JSONException ignored) { return "system"; }
    }

    static boolean systemLight(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                != Configuration.UI_MODE_NIGHT_YES;
    }

    static boolean isLight(Context context,String setting) {
        return "light".equals(setting) || ("system".equals(setting) && systemLight(context));
    }

    private int color(String day, String night) { return Color.parseColor(light ? day : night); }

    void apply(Activity activity) {
        activity.setTheme(light ? android.R.style.Theme_Material_Light_NoActionBar
                : android.R.style.Theme_Material_NoActionBar);
        activity.getWindow().setStatusBarColor(background);
        activity.getWindow().setNavigationBarColor(background);
        activity.getWindow().getDecorView().setSystemUiVisibility(light
                ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
    }
}
