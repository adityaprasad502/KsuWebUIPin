package app.pu94x.ksuwebuipin;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.Consumer;

/** The row of filter chips above the module list. */
final class FilterBar extends HorizontalScrollView {

    enum Filter {
        ALL("All"), WEBUI("WebUI"), ACTION("Action"), ADDED("Added"), HIDDEN("Hidden");

        final String label;

        Filter(String label) {
            this.label = label;
        }
    }

    private final TextView[] chips = new TextView[Filter.values().length];
    private final Spring[] shapes = new Spring[chips.length];
    private final Spring[] colors = new Spring[chips.length];
    private boolean hiddenShown;

    FilterBar(Context ctx, ThemeTokens t, Filter selected, Consumer<Filter> onPick) {
        super(ctx);
        setHorizontalScrollBarEnabled(false);
        setClipToPadding(false);
        LinearLayout row = Ui.row(ctx);
        addView(row);
        for (Filter filter : Filter.values()) {
            int i = filter.ordinal();
            boolean on = filter == selected;
            TextView chip = Ui.text(ctx, filter.label, 14, 600,
                    on ? t.onPrimary : t.onSurfaceVariant);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(16), 0, dp(16), 0);
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setSelected(on);
            Ui.Surface surface = new Ui.Surface(on ? t.primary : t.surfaceContainerHigh, t.ripple);
            shapes[i] = Ui.morphOnPress(chip, surface, dp(12), dp(12), dp(20), dp(20)).hold;
            colors[i] = Spring.effects(on ? 1f : 0f, p -> {
                float mix = Math.max(0f, Math.min(1f, p));
                surface.setColor(ThemeTokens.blend(t.surfaceContainerHigh, t.primary, mix));
                chip.setTextColor(ThemeTokens.blend(t.onSurfaceVariant, t.onPrimary, mix));
            });
            if (on) shapes[i].to(1f);
            chip.setOnClickListener(v -> onPick.accept(filter));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(40));
            lp.leftMargin = i == 0 ? 0 : dp(8);
            row.addView(chip, lp);
            chips[i] = chip;
        }
        // Only offered once something has been hidden.
        chips[Filter.HIDDEN.ordinal()].setVisibility(View.GONE);
    }

    void select(Filter selected) {
        for (Filter filter : Filter.values()) {
            int i = filter.ordinal();
            boolean on = filter == selected;
            chips[i].setSelected(on);
            shapes[i].to(on ? 1f : 0f);
            colors[i].to(on ? 1f : 0f);
        }
    }

    void count(Filter filter, int count) {
        TextView chip = chips[filter.ordinal()];
        chip.setText(filter.label + "  " + count);
        if (filter != Filter.HIDDEN || hiddenShown == count > 0) return;
        hiddenShown = count > 0;
        chip.animate().cancel();
        if (hiddenShown) {
            chip.setAlpha(0f);
            chip.setVisibility(View.VISIBLE);
            chip.animate().alpha(1f).setDuration(200).withEndAction(null).start();
        } else {
            chip.animate().alpha(0f).setDuration(150)
                    .withEndAction(() -> chip.setVisibility(View.GONE)).start();
        }
    }

    private int dp(int value) {
        return ThemeTokens.dp(getContext(), value);
    }
}
