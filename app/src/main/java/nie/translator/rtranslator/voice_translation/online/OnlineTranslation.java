package nie.translator.rtranslator.voice_translation.online;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import nie.translator.rtranslator.R;
import nie.translator.rtranslator.tools.CustomLocale;
import nie.translator.rtranslator.voice_translation.neural_networks.translation.Translator;

public enum OnlineTranslation {
    WALKIE, CONVERSATION;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService queue = Executors.newSingleThreadExecutor();
    private volatile ChatTranslation session;
    private Fragment owner;
    private AlertDialog dialog;

    public void menu(Fragment fragment, Menu menu) {
        MenuItem item = menu.add(Menu.NONE, R.id.online_translation, Menu.NONE, R.string.remote_translation);
        item.setCheckable(true).setChecked(session != null);
        item.setOnMenuItemClickListener(clicked -> {
            if (session != null) {
                stop(fragment);
                clicked.setChecked(false);
            } else {
                configure(fragment, clicked);
            }
            return true;
        });
    }

    private static EditText field(LinearLayout form, String label, String value, boolean secret) {
        EditText edit = new EditText(form.getContext());
        edit.setHint(label);
        edit.setContentDescription(label);
        edit.setSingleLine(true);
        edit.setSaveEnabled(false);
        edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_TEXT_VARIATION_URI));
        edit.setTextDirection(View.TEXT_DIRECTION_LTR);
        edit.setText(value);
        form.addView(edit);
        return edit;
    }

    private void configure(Fragment fragment, MenuItem item) {
        Context context = fragment.requireContext();
        owner = fragment;
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        int inset = (int) (20 * context.getResources().getDisplayMetrics().density);
        form.setPadding(inset, 0, inset, 0);
        EditText url = field(form, "HTTPS URL", "https://api.openai.com/v1/chat/completions", false);
        EditText model = field(form, context.getString(R.string.remote_model), "gpt-4.1-mini", false);
        EditText key = field(form, context.getString(R.string.remote_key), "", true);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(form);
        AlertDialog prompt = new AlertDialog.Builder(context)
                .setTitle(R.string.remote_translation)
                .setMessage(R.string.remote_notice)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null).create();
        dialog = prompt;
        prompt.setOnDismissListener(d -> {
            key.setText("");
            if (dialog == prompt) dialog = null;
        });
        prompt.show();
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                session = new ChatTranslation(url.getText().toString().trim(),
                        model.getText().toString().trim(), key.getText().toString().trim());
                item.setChecked(true);
                prompt.dismiss();
            } catch (IllegalArgumentException invalid) {
                Toast.makeText(context, R.string.remote_invalid, Toast.LENGTH_LONG).show();
            }
        });
    }

    public void stop(Fragment fragment) {
        if (owner != fragment) return;
        owner = null;
        if (dialog != null) dialog.dismiss();
        ChatTranslation current = session;
        session = null;
        if (current != null) current.close();
    }

    public void translate(Translator translator, String text, CustomLocale from, CustomLocale to,
                          Translator.TranslateListener listener, Runnable offline) {
        ChatTranslation current = session;
        if (current == null || from == null || to == null || from.equals(to)
                || text == null || text.trim().isEmpty() || text.length() > 4096) {
            offline.run();
            return;
        }
        queue.execute(() -> {
            String result = null;
            if (current == session) {
                try {
                    result = current.translate(text, from.toLanguageTag(), to.toLanguageTag());
                } catch (IOException | RuntimeException ignored) {
                    // Avoid recording text, credentials, or provider responses in logs.
                }
            }
            String translated = result;
            main.post(() -> {
                if (current != session || translated == null) {
                    if (current == session && owner != null) {
                        Fragment screen = owner;
                        if (screen.isAdded()) {
                            Toast.makeText(screen.requireContext(), R.string.remote_fallback, Toast.LENGTH_LONG).show();
                            screen.requireActivity().invalidateOptionsMenu();
                        }
                        stop(screen);
                    }
                    offline.run();
                    return;
                }
                listener.onTranslatedText(text, translated, null, translator.incrementCurrentResultID(),
                        true, Translator.TranslateListener.ResultType.NORMAL, from, to);
            });
        });
    }
}
