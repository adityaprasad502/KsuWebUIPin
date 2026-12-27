package app.pu94x.ksuwebuipin;

import android.app.Activity;
import android.content.pm.ShortcutInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Map;

/**
 * One row of the grouped module list. Tapping it expands the row to show labeled actions; the
 * filter it is shown under decides which of the module's two kinds of action are offered.
 */
final class ModuleCard {

    interface Listener {
        void open(Module m);

        void run(Module m);

        void pin(Module m, boolean action);

        /** Hides the module from the list, or brings a hidden one back. */
        void toggleHidden(ModuleCard card);

        void expanded(ModuleCard card, boolean expanded);
    }

    final Module module;
    final LinearLayout view;
    private final Activity activity;
    private final Listener listener;
    private final View icon;
    private final ImageView shortcutIcon;
    private final boolean showWeb;
    private final boolean showAction;
    private final boolean actionFirst;
    private TextView webPin;
    private TextView actionPin;
    private final Ui.Morph morph;
    private final float outer;
    private final float inner;
    private final Spring topEnd;
    private final Spring bottomEnd;
    private float topAmount;
    private float bottomAmount;
    private final Spring reveal;
    private final Spring turn;
    private boolean expanded;
    private String shownIcon = "";

    ModuleCard(Activity activity, ThemeTokens t, Module m, FilterBar.Filter filter,
            boolean first, boolean last, Listener listener) {
        this.activity = activity;
        this.module = m;
        this.listener = listener;
        showWeb = m.hasWeb && filter != FilterBar.Filter.ACTION;
        showAction = m.hasAction && filter != FilterBar.Filter.WEBUI;
        actionFirst = filter == FilterBar.Filter.ACTION;
        outer = dp(28);
        inner = dp(6);

        view = Ui.column(activity);
        view.setPadding(dp(16), dp(16), dp(16), dp(16));
        view.setClickable(true);
        view.setFocusable(true);
        topAmount = first ? 1f : 0f;
        bottomAmount = last ? 1f : 0f;
        morph = Ui.morphOnPress(view, new Ui.Surface(t.surfaceContainerHigh, t.ripple),
                corner(topAmount), corner(bottomAmount), outer, outer);
        topEnd = Spring.effects(topAmount, p -> {
            topAmount = p;
            morph.rest(corner(topAmount), corner(bottomAmount));
        });
        bottomEnd = Spring.effects(bottomAmount, p -> {
            bottomAmount = p;
            morph.rest(corner(topAmount), corner(bottomAmount));
        });

        LinearLayout header = Ui.row(activity);
        view.addView(header, Ui.fill(0));
        // The module's own icon always wins; a module without one shows its shortcut's icon.
        FrameLayout iconSlot = new FrameLayout(activity);
        if (m.icon != null) {
            ImageView image = new ImageView(activity);
            image.setImageBitmap(m.icon);
            Ui.clipRounded(image, dp(18));
            icon = image;
        } else {
            int[][] tones = {
                    {t.primaryContainer, t.onPrimaryContainer},
                    {t.secondaryContainer, t.onSecondaryContainer},
                    {t.tertiaryContainer, t.onTertiaryContainer}};
            int[] tone = tones[Math.floorMod(m.id.hashCode(), tones.length)];
            int lobes = 6 + Math.floorMod(m.id.hashCode() / 3, 5);
            icon = new Shapes.Badge(activity, lobes, tone[0], tone[1],
                    IconArt.initials(m.name), null);
        }
        iconSlot.addView(icon);
        shortcutIcon = new ImageView(activity);
        Ui.clipRounded(shortcutIcon, dp(18));
        shortcutIcon.setVisibility(View.GONE);
        iconSlot.addView(shortcutIcon);
        header.addView(iconSlot, new LinearLayout.LayoutParams(dp(56), dp(56)));

        LinearLayout texts = Ui.column(activity);
        TextView name = Ui.text(activity, m.name, 16, 700, t.onSurface);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);
        String detail = !m.description.isEmpty() ? m.description : m.id;
        TextView description = Ui.text(activity, detail, 13, 400, t.onSurfaceVariant);
        description.setMaxLines(2);
        description.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(description, Ui.fill(dp(2)));

        LinearLayout tags = Ui.row(activity);
        // Marks entries that run a script, except where the filter already says so.
        if (m.hasAction && filter != FilterBar.Filter.ACTION) {
            tags.addView(tag("Action", t.tertiaryContainer, t.onTertiaryContainer));
        }
        if (!m.version.isEmpty()) {
            TextView version = tag(m.version, t.secondaryContainer, t.onSecondaryContainer);
            LinearLayout.LayoutParams versionLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            versionLp.leftMargin = tags.getChildCount() == 0 ? 0 : dp(4);
            tags.addView(version, versionLp);
        }
        if (tags.getChildCount() > 0) texts.addView(tags, Ui.fill(dp(8)));
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textLp.leftMargin = dp(16);
        textLp.rightMargin = dp(8);
        header.addView(texts, textLp);

        ImageView chevron = new ImageView(activity);
        chevron.setImageResource(R.drawable.ic_expand);
        chevron.setImageTintList(ColorStateList.valueOf(t.onSurfaceVariant));
        header.addView(chevron, new LinearLayout.LayoutParams(dp(24), dp(24)));

        LinearLayout actions = Ui.column(activity);
        actions.setPadding(0, dp(16), 0, 0);
        if (showWeb) {
            TextView open = Ui.joinedButton(activity, t, "Open", R.drawable.ic_open,
                    t.primary, t.onPrimary, true);
            open.setOnClickListener(v -> listener.open(m));
            webPin = addRow(actions, t, open, false,
                    t.primaryContainer, t.onPrimaryContainer);
        }
        if (showAction) {
            TextView run = Ui.joinedButton(activity, t, "Run action", R.drawable.ic_play,
                    t.tertiary, t.onTertiary, true);
            run.setOnClickListener(v -> listener.run(m));
            actionPin = addRow(actions, t, run, true,
                    t.tertiaryContainer, t.onTertiaryContainer);
        }
        TextView hide = Ui.button(activity, t,
                filter == FilterBar.Filter.HIDDEN ? "Show in list" : "Hide from list", 0,
                0, t.onSurfaceVariant, 40);
        hide.setOnClickListener(v -> listener.toggleHidden(this));
        actions.addView(hide, Ui.fill(dp(8)));
        view.addView(actions, Ui.fill(0));

        reveal = Ui.reveal(actions, false);
        turn = Spring.fast(0f, p -> chevron.setRotation(180f * p));
        view.setStateDescription("Collapsed");
        view.setOnClickListener(v -> setExpanded(!expanded));
    }

    void setExpanded(boolean next) {
        if (expanded == next) return;
        expanded = next;
        float target = next ? 1f : 0f;
        // Told first, so another open row starts closing in the same frame.
        listener.expanded(this, next);
        morph.hold.to(target);
        turn.to(target);
        reveal.to(target, next ? () -> listener.expanded(this, true) : null);
        view.setStateDescription(next ? "Expanded" : "Collapsed");
    }

    boolean isExpanded() {
        return expanded;
    }

    /** Rounds the outer corners of whichever rows are now first and last. */
    void setEnds(boolean first, boolean last) {
        topEnd.to(first ? 1f : 0f);
        bottomEnd.to(last ? 1f : 0f);
    }

    /** Folds the row away, then reports so it can be removed. */
    void collapse(Runnable onGone) {
        view.setClickable(false);
        view.setOnTouchListener(null);
        Ui.reveal(view, true).to(0f, onGone);
    }

    void sync(Map<String, ShortcutInfo> pinned) {
        boolean web = module.hasWeb && pinned.containsKey(Shortcuts.idFor(module.id, false));
        boolean act = module.hasAction && pinned.containsKey(Shortcuts.idFor(module.id, true));
        if (web) Shortcuts.adoptModuleIcon(activity, module.id, false, module.icon);
        if (act) Shortcuts.adoptModuleIcon(activity, module.id, true, module.icon);
        if (webPin != null) label(webPin, web);
        if (actionPin != null) label(actionPin, act);
        if (module.icon != null) return;
        // Which shortcut's icon stands in: the one matching the filter comes first.
        Boolean kind = actionFirst && act ? Boolean.TRUE
                : web ? Boolean.FALSE : act ? Boolean.TRUE : null;
        String stamp = kind == null ? ""
                : kind + ":" + Shortcuts.iconFile(activity, module.id, kind).lastModified();
        if (stamp.equals(shownIcon)) return;
        shownIcon = stamp;
        Bitmap saved = kind == null ? null : Shortcuts.icon(activity, module.id, kind);
        // The other layer stays underneath until the fade is done, so nothing flashes.
        if (saved != null) {
            shortcutIcon.setImageBitmap(saved);
            shortcutIcon.setAlpha(0f);
            shortcutIcon.setVisibility(View.VISIBLE);
            shortcutIcon.animate().alpha(1f).setDuration(200)
                    .withEndAction(() -> icon.setVisibility(View.INVISIBLE)).start();
        } else {
            icon.setVisibility(View.VISIBLE);
            shortcutIcon.animate().alpha(0f).setDuration(200)
                    .withEndAction(() -> shortcutIcon.setVisibility(View.GONE)).start();
        }
    }

    /**
     * Joins a button to its own shortcut button, in two tones of one color so each pair
     * reads apart from the other. Returns the shortcut button.
     */
    private TextView addRow(LinearLayout actions, ThemeTokens t, TextView main,
            boolean action, int background, int foreground) {
        LinearLayout row = Ui.row(activity);
        TextView pin = Ui.joinedButton(activity, t, "Add shortcut", R.drawable.ic_pin,
                background, foreground, false);
        pin.setOnClickListener(v -> listener.pin(module, action));
        row.addView(main, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams pinLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        pinLp.leftMargin = dp(2);
        row.addView(pin, pinLp);
        actions.addView(row, Ui.fill(actions.getChildCount() == 0 ? 0 : dp(8)));
        return pin;
    }

    private static void label(TextView pin, boolean added) {
        Ui.setLabel(pin, added ? "Added" : "Add shortcut",
                added ? R.drawable.ic_check : R.drawable.ic_pin);
        pin.setContentDescription(added ? "Shortcut added. Edit" : "Add shortcut");
    }

    private TextView tag(String value, int background, int foreground) {
        TextView chip = Ui.text(activity, value, 11, 600, foreground);
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setPadding(dp(8), dp(2), dp(8), dp(2));
        chip.setBackground(Ui.rounded(background, dp(8)));
        return chip;
    }

    private float corner(float amount) {
        return inner + (outer - inner) * amount;
    }

    private int dp(int value) {
        return ThemeTokens.dp(activity, value);
    }
}
