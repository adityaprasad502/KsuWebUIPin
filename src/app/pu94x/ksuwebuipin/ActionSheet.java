package app.pu94x.ksuwebuipin;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Runs a module's action and shows what it prints. */
final class ActionSheet extends BottomSheet {

    private final ActionRun run;
    private final TextView status;
    private final TextView hint;
    private final TextView output;
    private final ScrollView console;
    private final Shapes.Loader loader;
    private final ImageView mark;
    private final Runnable onFinished;
    private boolean reported;

    /** {@code onFinished} may be null; it is called once, when the script has exited. */
    @SuppressLint("ClickableViewAccessibility")
    ActionSheet(Activity activity, ThemeTokens t, String moduleId, String name,
            Runnable onFinished) {
        super(activity, t);
        this.onFinished = onFinished;

        TextView title = Ui.text(activity, name, 24, 700, t.onSurface);
        content.addView(title, Ui.fill(0));

        LinearLayout state = Ui.row(activity);
        // The loader and the result icon share one slot, so the text never moves.
        FrameLayout slot = new FrameLayout(activity);
        loader = new Shapes.Loader(activity, t);
        slot.addView(loader);
        mark = new ImageView(activity);
        mark.setAlpha(0f);
        slot.addView(mark);
        state.addView(slot, new LinearLayout.LayoutParams(dp(24), dp(24)));
        status = Ui.text(activity, "Running action…", 14, 600, t.onSurfaceVariant);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        statusLp.leftMargin = dp(12);
        state.addView(status, statusLp);
        content.addView(state, Ui.fill(dp(8)));

        output = Ui.text(activity, "", 12, 400, t.onSurface);
        output.setTypeface(Typeface.MONOSPACE);
        output.setPadding(dp(16), dp(12), dp(16), dp(12));
        console = new ScrollView(activity);
        console.addView(output);
        console.setOnTouchListener((v, event) -> {
            // Keeps the sheet from taking over while the output scrolls.
            v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        });
        FrameLayout frame = new FrameLayout(activity);
        frame.setBackground(Ui.rounded(t.surfaceContainerHigh, dp(20)));
        Ui.clipRounded(frame, dp(20));
        frame.addView(console);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(200));
        frameLp.topMargin = dp(16);
        content.addView(frame, frameLp);

        hint = Ui.text(activity, "Closing this does not stop the action.",
                12, 400, t.onSurfaceVariant);
        hint.setGravity(Gravity.CENTER);
        content.addView(hint, Ui.fill(dp(8)));

        TextView close = Ui.button(activity, t, "Close", 0,
                t.secondaryContainer, t.onSecondaryContainer, 48);
        close.setOnClickListener(v -> dismissAnimated());
        content.addView(close, Ui.fill(dp(12)));

        run = ActionRun.start(moduleId);
    }

    @Override
    protected void onStart() {
        super.onStart();
        run.listen(this::refresh);
    }

    @Override
    protected void onStop() {
        run.listen(null);
        super.onStop();
    }

    private void refresh() {
        output.setText(run.output);
        console.post(() -> console.fullScroll(View.FOCUS_DOWN));
        if (!run.finished() || reported) return;
        reported = true;
        int code = run.exitCode();
        boolean ok = code == 0;
        // Our own checks print nothing; a script may use the same exit codes.
        boolean silent = run.output.length() == 0;
        status.setText(ok ? "Done"
                : silent && code == ActionRun.EXIT_DISABLED ? "This module is disabled"
                : silent && code == ActionRun.EXIT_MISSING ? "This module has no action any more"
                : "Failed (exit " + code + ")");
        status.setTextColor(ok ? t.primary : t.onSurface);
        mark.setImageResource(ok ? R.drawable.ic_check : R.drawable.ic_info);
        mark.setImageTintList(ColorStateList.valueOf(ok ? t.primary : t.onSurface));
        mark.animate().alpha(1f).setDuration(200).start();
        if (silent) output.setText("No output");
        loader.animate().alpha(0f).setDuration(200)
                .withEndAction(() -> loader.setVisibility(View.INVISIBLE)).start();
        hint.animate().alpha(0f).setDuration(200).start();
        if (onFinished != null) onFinished.run();
    }

    private int dp(int value) {
        return ThemeTokens.dp(getContext(), value);
    }
}
