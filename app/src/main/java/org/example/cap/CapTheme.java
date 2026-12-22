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
        background = color("#f4f6f1", "#101915");
        surface = color("#ffffff", "#19251f");
        ink = color("#152c24", "#f2f5ee");
        muted = color("#53695d", "#a3b6aa");
        accent = color("#216045", "#c6e7ad");
        onAccent = color("#ffffff", "#18231b");
        tint = color("#dceddb", "#2a4336");
        line = color("#dce4dc", "#304039");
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
