package ai.twolab.edition;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** The screen that asks for the server address. It also carries the reason a connection failed. */
final class ServerPrompt {
    interface Listener {
        /** The reader submitted a valid address. */
        void onAddress(String url);

        /** The reader took the second button: back to the running page, or the saved server. */
        void onOtherServer();
    }

    final View view;
    private final Activity activity;
    private final EditText field;
    private final TextView message;
    private final Button open;
    private final Button other;
    private final Listener listener;
    /** The text put in by the app; anything else in the field was typed by the reader. */
    private String prefilled = "";
    private String failedUrl;

    ServerPrompt(Activity activity, ViewGroup parent, Listener listener) {
        this.activity = activity;
        this.listener = listener;
        view = activity.getLayoutInflater().inflate(R.layout.server_prompt, parent, false);
        field = view.findViewById(R.id.prompt_address);
        message = view.findViewById(R.id.prompt_message);
        open = view.findViewById(R.id.prompt_open);
        other = view.findViewById(R.id.prompt_other);
        // MainActivity saves the text itself, together with the rest of the prompt.
        field.setSaveEnabled(false);
        field.setOnEditorActionListener((v, action, event) -> {
            // A hardware Enter key arrives twice, down and up.
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) submit();
            return true;
        });
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable text) {
                updateOpenLabel();
            }
        });
        open.setOnClickListener(v -> submit());
        other.setOnClickListener(v -> listener.onOtherServer());
    }

    void show(String address) {
        prefilled = address;
        setText(address);
        setMessage(null, null);
        view.setVisibility(View.VISIBLE);
        // Takes the keyboard away from the page underneath.
        field.requestFocus();
    }

    Bundle save() {
        Bundle saved = new Bundle();
        saved.putString("prefilled", prefilled);
        saved.putString("text", text());
        saved.putCharSequence("message", message.getVisibility() == View.VISIBLE ? message.getText() : null);
        saved.putString("failedUrl", failedUrl);
        return saved;
    }

    void restore(Bundle saved) {
        show(saved.getString("prefilled", ""));
        setText(saved.getString("text", ""));
        setMessage(saved.getCharSequence("message"), saved.getString("failedUrl"));
    }

    private void setText(String text) {
        field.setText(text);
        field.setSelection(field.length());
    }

    void hide() {
        if (!isOpen()) return;
        activity.getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(view.getWindowToken(), 0);
        field.clearFocus();
        view.setVisibility(View.GONE);
    }

    boolean isOpen() {
        return view.getVisibility() == View.VISIBLE;
    }

    private String text() {
        return field.getText().toString();
    }

    boolean isEdited() {
        return !text().equals(prefilled);
    }

    /** @param failedUrl the server the message is about; its address in the field means "Retry" */
    void setMessage(CharSequence text, String failedUrl) {
        this.failedUrl = failedUrl;
        message.setText(text);
        message.setVisibility(text == null ? View.GONE : View.VISIBLE);
        updateOpenLabel();
        if (text == null) return;
        // With the keyboard open the message can be below the visible part.
        message.post(() -> message.requestRectangleOnScreen(
                new Rect(0, 0, message.getWidth(), message.getHeight())));
    }

    void setOther(String label) {
        other.setText(label);
        other.setVisibility(label == null ? View.GONE : View.VISIBLE);
    }

    static int problemText(EditionUrls.Problem problem) {
        switch (problem) {
            case EMPTY: return R.string.address_empty;
            case NEEDS_HTTPS: return R.string.address_needs_https;
            default: return R.string.address_invalid;
        }
    }

    private void updateOpenLabel() {
        boolean retry = failedUrl != null && failedUrl.equals(EditionUrls.parseServer(text()).url);
        open.setText(retry ? R.string.prompt_retry : R.string.prompt_open);
    }

    private void submit() {
        EditionUrls.Address address = EditionUrls.parseServer(text());
        if (address.problem == EditionUrls.Problem.NONE) {
            listener.onAddress(address.url);
        } else {
            setMessage(activity.getText(problemText(address.problem)), null);
            field.requestFocus();
        }
    }
}
