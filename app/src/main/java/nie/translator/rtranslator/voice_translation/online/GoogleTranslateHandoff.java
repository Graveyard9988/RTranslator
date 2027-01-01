package nie.translator.rtranslator.voice_translation.online;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import nie.translator.rtranslator.R;

/** Opens the public launcher only. No audio, languages or transcript cross this boundary. */
public final class GoogleTranslateHandoff {
    private static final String PACKAGE = "com.google.android.apps.translate";
    private static final String LISTING = "https://play.google.com/store/apps/details?id=" + PACKAGE;

    private GoogleTranslateHandoff() {}

    static Intent launcher() {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    }

    public static void confirm(Activity screen, Runnable pause) {
        new AlertDialog.Builder(screen)
                .setTitle(R.string.google_translate_action)
                .setMessage(R.string.google_translate_hint)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, button) -> {
                    if (screen.isFinishing() || screen.isDestroyed()) return;
                    try {
                        screen.startActivity(launcher());
                    } catch (ActivityNotFoundException | SecurityException unavailable) {
                        offerStore(screen);
                        return;
                    }
                    // Do not mute the conversation on a cancelled or unsuccessful launch.
                    pause.run();
                }).show();
    }

    private static void offerStore(Activity screen) {
        new AlertDialog.Builder(screen)
                .setTitle(R.string.google_translate_action)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Google Play", (dialog, button) -> {
                    try {
                        screen.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(LISTING)));
                    } catch (ActivityNotFoundException | SecurityException unavailable) {
                        Toast.makeText(screen, LISTING, Toast.LENGTH_LONG).show();
                    }
                }).show();
    }
}
