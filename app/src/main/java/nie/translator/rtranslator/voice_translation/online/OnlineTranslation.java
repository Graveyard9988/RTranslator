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
import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import nie.translator.rtranslator.R;
import nie.translator.rtranslator.tools.CustomLocale;
import nie.translator.rtranslator.voice_translation.neural_networks.translation.Translator;

public enum OnlineTranslation {
    WALKIE, CONVERSATION;

    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService queue;
    private final ArrayDeque<Request> pending = new ArrayDeque<>();
    private volatile ChatTranslation session;
    private volatile long handoff;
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
                queue = Executors.newSingleThreadExecutor();
                item.setChecked(true);
                prompt.dismiss();
            } catch (IllegalArgumentException invalid) {
                Toast.makeText(context, R.string.remote_invalid, Toast.LENGTH_LONG).show();
            }
        });
    }

    public void stop(Fragment fragment) {
        end(fragment, true);
    }

    public void leaveForExternalApp(Fragment fragment) {
        handoff++;
        end(fragment, false);
    }

    private void end(Fragment fragment, boolean fallback) {
        if (owner != fragment) return;
        owner = null;
        if (dialog != null) dialog.dismiss();
        ChatTranslation current = session;
        session = null;
        if (current != null) current.close();
        if (queue != null) queue.shutdownNow();
        queue = null;
        while (!pending.isEmpty()) {
            Request request = pending.removeFirst();
            main.removeCallbacks(request);
            if (fallback) request.offline.run();
        }
    }

    public void translate(Translator translator, String text, CustomLocale from, CustomLocale to,
                          Translator.TranslateListener listener, Runnable offline) {
        long generation = handoff;
        ChatTranslation current = session;
        if (current == null || from == null || to == null || from.equals(to)
                || text == null || text.trim().isEmpty() || text.length() > 4096) {
            offline.run();
            return;
        }
        main.post(() -> {
            if (generation != handoff) return;
            if (session != current || queue == null) {
                offline.run();
                return;
            }
            Request request = new Request(current, text, from.toLanguageTag(), to.toLanguageTag(),
                    offline, result -> listener.onTranslatedText(text, result, null,
                            translator.incrementCurrentResultID(), true,
                            Translator.TranslateListener.ResultType.NORMAL, from, to));
            pending.addLast(request);
            // Bound total wait, including queueing and slow or stalled responses.
            main.postDelayed(request, 15000);
            if (pending.size() == 1) request.start();
        });
    }

    // Only the main thread owns the queue. An old callback cannot finish a newer turn.
    private final class Request implements Runnable {
        final ChatTranslation client;
        final String text, from, to;
        final Runnable offline;
        final java.util.function.Consumer<String> success;

        Request(ChatTranslation client, String text, String from, String to, Runnable offline,
                java.util.function.Consumer<String> success) {
            this.client = client;
            this.text = text;
            this.from = from;
            this.to = to;
            this.offline = offline;
            this.success = success;
        }

        void start() {
            queue.execute(() -> {
                if (client != session) return;
                try {
                    String result = client.translate(text, from, to);
                    main.post(() -> finish(result));
                } catch (IOException | RuntimeException ignored) {
                    main.post(this);
                }
            });
        }

        @Override public void run() {
            if (client != session || !pending.contains(this)) return;
            Fragment screen = owner;
            if (screen != null && screen.isAdded()) {
                Toast.makeText(screen.requireContext(), R.string.remote_fallback, Toast.LENGTH_LONG).show();
                screen.requireActivity().invalidateOptionsMenu();
            }
            stop(screen);
        }

        private void finish(String translated) {
            if (client != session || pending.peekFirst() != this) return;
            main.removeCallbacks(this);
            pending.removeFirst();
            success.accept(translated);
            if (client == session && !pending.isEmpty()) pending.getFirst().start();
        }
    }
}
