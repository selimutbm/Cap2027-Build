package org.example.cap;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Dispatch a single, system-classified touch effect for a committed UI action. */
final class TouchHaptics {
    private final View surface;
    private final Vibrator vibrator;

    TouchHaptics(View surface) {
        this.surface = surface;
        Context context = surface.getContext();
        if (Build.VERSION.SDK_INT >= 31) {
            VibratorManager manager = context.getSystemService(VibratorManager.class);
            vibrator = manager == null ? null : manager.getDefaultVibrator();
        } else {
            vibrator = context.getSystemService(Vibrator.class);
        }
    }

    void play(String kind) {
        int preset;
        int feedback;
        if ("success".equals(kind)) {
            preset = VibrationEffect.EFFECT_HEAVY_CLICK;
            feedback = HapticFeedbackConstants.LONG_PRESS;
        } else if ("tick".equals(kind)) {
            preset = VibrationEffect.EFFECT_TICK;
            feedback = HapticFeedbackConstants.CLOCK_TICK;
        } else if ("tap".equals(kind)) {
            preset = VibrationEffect.EFFECT_CLICK;
            feedback = HapticFeedbackConstants.KEYBOARD_TAP;
        } else {
            return;
        }
        if (!surface.isAttachedToWindow() || !surface.isHapticFeedbackEnabled()) return;
        if (Build.VERSION.SDK_INT < 29 || vibrator == null || !vibrator.hasVibrator()) {
            surface.performHapticFeedback(feedback);
            return;
        }
        VibrationEffect effect = VibrationEffect.createPredefined(preset);
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH));
        } else if (Settings.System.getInt(surface.getContext().getContentResolver(),
                Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0) {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            vibrator.vibrate(effect, attributes);
        }
    }
}
