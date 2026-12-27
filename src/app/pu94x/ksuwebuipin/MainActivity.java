package app.pu94x.ksuwebuipin;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** Lists KernelSU modules with a WebUI or an action and lets the user launch or pin them. */
public final class MainActivity extends Activity implements ModuleCard.Listener {

    private static final int REQ_PICK_IMAGE = 1001;
    private static final String RELEASES_API_URL =
            "https://api.github.com/repos/adityaprasad502/KsuWebUIPin/releases/latest";
    private static final String RELEASES_PAGE_URL =
            "https://github.com/adityaprasad502/KsuWebUIPin/releases/latest";

    // Shell built-ins only: a process per line would take seconds with many modules.
    private static final String MODULES_SCAN_CMD =
            "cr=$(printf '\\r'); tab=$(printf '\\t'); "
            + "for d in /data/adb/modules/*; do "
            + "web=0; [ -d \"$d/webroot\" ] && web=1; act=0; [ -f \"$d/action.sh\" ] && act=1; "
            + "[ $web = 1 ] || [ $act = 1 ] || continue; "
            + "[ ! -f \"$d/disable\" ] && [ ! -f \"$d/remove\" ] || continue; "
            + "id=${d##*/}; name=$id; ver=''; desc=''; icon=''; "
            + "if [ -f \"$d/module.prop\" ]; then "
            + "while IFS='=' read -r k v || [ -n \"$k\" ]; do "
            + "v=${v%\"$cr\"}; v=${v//\"$tab\"/ }; "
            + "case \"$k\" in "
            + "name) name=\"$v\" ;; "
            + "version) ver=\"$v\" ;; "
            + "description) desc=\"$v\" ;; "
            + "webuiIcon) icon=\"$v\" ;; "
            + "icon|actionIcon) [ -z \"$icon\" ] && icon=\"$v\" ;; "
            + "esac; "
            + "done < \"$d/module.prop\"; "
            + "fi; "
            + "printf '%s\\t%s\\t%s\\t%s\\t%s\\t%s\\t%s\\n' "
            + "\"$id\" \"$name\" \"$ver\" \"$desc\" \"$icon\" $web $act; "
            + "done";

    private final ExecutorService executor = Executors.newCachedThreadPool();
    private ThemeTokens t;
    private ScrollView scroll;
    private LinearLayout page;
    private LinearLayout listContainer;
    private LinearLayout appBar;
    private TextView subtitle;
    private Shapes.Loader loader;
    private LinearLayout toolbar;
    private boolean loading;
    private boolean rootGranted;
    private PinSheet pinSheet;
    private SetupScreen setup;
    private final List<Module> modules = new ArrayList<>();
    private final List<ModuleCard> cards = new ArrayList<>();
    private final Set<String> hidden = new HashSet<>();
    private ModuleCard openCard;
    private FilterBar filterBar;
    private FilterBar.Filter filter;
    private SharedPreferences view;
    private BottomSheet sheet;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        t = ThemeTokens.of(this);

        Window window = getWindow();
        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setNavigationBarContrastEnforced(false);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(t.surface);

        page = Ui.column(this);
        page.addView(Ui.text(this, "KsuWebUIPin", 14, 700, t.primary));
        page.addView(Ui.text(this, "Modules", 45, 800, t.onSurface));
        subtitle = Ui.text(this, "Scanning…", 16, 400, t.onSurfaceVariant);
        page.addView(subtitle);
        view = getSharedPreferences("view", MODE_PRIVATE);
        hidden.addAll(view.getStringSet("hidden", Set.of()));
        filter = savedFilter();
        filterBar = new FilterBar(this, t, filter, this::pickFilter);
        // Holds its space until the first scan, so the list does not jump.
        filterBar.setVisibility(View.INVISIBLE);
        // Reaches both screen edges, so chips scroll out of sight rather than clip short.
        filterBar.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout.LayoutParams filterLp = Ui.fill(dp(16));
        filterLp.leftMargin = -dp(16);
        filterLp.rightMargin = -dp(16);
        page.addView(filterBar, filterLp);
        listContainer = Ui.column(this);
        page.addView(listContainer, Ui.fill(dp(16)));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(page);
        root.addView(scroll);

        // Small app bar that fades in once the large title scrolls away.
        appBar = Ui.row(this);
        appBar.setBackgroundColor(t.surfaceContainer);
        appBar.addView(Ui.text(this, "Modules", 22, 600, t.onSurface));
        appBar.setAlpha(0f);
        root.addView(appBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        Spring barFade = Spring.effects(0f, appBar::setAlpha);
        boolean[] barShown = {false};
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            boolean show = y > dp(72);
            if (show != barShown[0]) {
                barShown[0] = show;
                barFade.to(show ? 1f : 0f);
            }
        });

        loader = new Shapes.Loader(this, t);
        loader.setVisibility(View.GONE);
        root.addView(loader, new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER));

        // Floating toolbar holding the page actions.
        toolbar = Ui.row(this);
        toolbar.setPadding(dp(8), dp(8), dp(8), dp(8));
        toolbar.setBackground(Ui.rounded(t.surfaceContainerHighest, dp(32)));
        toolbar.setElevation(dp(3));
        TextView refresh = Ui.button(this, t, "Refresh", R.drawable.ic_refresh,
                t.primary, t.onPrimary, 48);
        refresh.setOnClickListener(v -> loadModules());
        toolbar.addView(refresh);
        ImageView about = Ui.iconButton(this, t, R.drawable.ic_info,
                t.secondaryContainer, t.onSecondaryContainer, "About");
        about.setOnClickListener(v -> show(InfoSheets.about(
                this, t, appVersion(), rootGranted, () -> checkForUpdates(true))));
        LinearLayout.LayoutParams aboutLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        aboutLp.leftMargin = dp(8);
        toolbar.addView(about, aboutLp);
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        root.addView(toolbar, barLp);

        SharedPreferences prefs = getSharedPreferences("setup", MODE_PRIVATE);
        if (!prefs.getBoolean("done", false)) {
            setup = new SetupScreen(this, t, executor, () -> finishSetup(prefs));
            // Above the floating toolbar, which is elevated.
            setup.setElevation(dp(8));
            root.addView(setup);
            scroll.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            toolbar.setImportantForAccessibility(
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            var sys = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(sys.left, 0, sys.right, 0);
            page.setPadding(dp(16), sys.top + dp(24), dp(16), sys.bottom + dp(104));
            if (setup != null) setup.applyInsets(sys.top, sys.bottom);
            appBar.setPadding(dp(24), sys.top + dp(16), dp(24), dp(16));
            barLp.bottomMargin = sys.bottom + dp(16);
            toolbar.setLayoutParams(barLp);
            return WindowInsets.CONSUMED;
        });

        setContentView(root);
        WindowInsetsController ctrl = window.getInsetsController();
        if (ctrl != null) {
            int lightFlags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            ctrl.setSystemBarsAppearance(t.isDark ? 0 : lightFlags, lightFlags);
        }
        // The first scan waits for setup, so root is not requested before it is explained.
        if (setup == null) loadModules();
        if (savedInstanceState == null) checkForUpdates(false);
    }

    private void finishSetup(SharedPreferences prefs) {
        prefs.edit().putBoolean("done", true).apply();
        scroll.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        toolbar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        SetupScreen leaving = setup;
        setup = null;
        leaving.animate()
                .alpha(0f)
                .translationY(-dp(48))
                .setDuration(250)
                .withEndAction(() -> ((FrameLayout) leaving.getParent()).removeView(leaving))
                .start();
        loadModules();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        if (sheet != null) sheet.dismiss();
        super.onDestroy();
    }

    private void show(BottomSheet next) {
        if (isFinishing() || isDestroyed()) return;
        if (sheet != null) sheet.dismiss();
        sheet = next;
        sheet.show();
    }

    private void loadModules() {
        if (loading) return;
        loading = true;
        subtitle.setText("Scanning…");
        loader.setVisibility(View.VISIBLE);
        // Existing cards stay in place and dim, so the layout does not jump.
        listContainer.animate().alpha(0.4f).setDuration(150).start();

        executor.execute(() -> {
            SuShell.Result res = SuShell.run(MODULES_SCAN_CMD);
            List<Module> items = new ArrayList<>();
            if (res.exitCode == 0) {
                for (String line : res.stdoutText().split("\n")) {
                    String[] parts = line.split("\t", -1);
                    if (parts.length < 7) continue;
                    String id = parts[0];
                    items.add(new Module(id, parts[1].isEmpty() ? id : parts[1],
                            parts[2], parts[3], loadModuleBitmap(id, parts[4]),
                            "1".equals(parts[5]), "1".equals(parts[6])));
                }
            }
            runOnUiThread(() -> {
                loading = false;
                if (!isFinishing() && !isDestroyed()) renderModules(res, items);
            });
        });
    }

    private void renderModules(SuShell.Result res, List<Module> items) {
        loader.setVisibility(View.GONE);
        modules.clear();
        modules.addAll(items);
        rootGranted = res.exitCode == 0;
        if (rootGranted && !modules.isEmpty()) {
            filterBar.setVisibility(View.VISIBLE);
            renderList();
            return;
        }
        clearList();
        filterBar.setVisibility(View.GONE);
        if (!rootGranted) {
            subtitle.setText("Root required");
            String error = res.stderrText().trim();
            showEmptyState(R.drawable.ic_lock, "Root access needed",
                    "Grant root to app.pu94x.ksuwebuipin in your root manager, then tap Refresh."
                            + (error.isEmpty() ? "" : "\n\n" + error));
        } else {
            subtitle.setText("0 modules");
            showEmptyState(R.drawable.ic_apps, "Nothing here yet",
                    "No enabled modules with a WebUI or an action were found.");
        }
    }

    private void clearList() {
        listContainer.animate().cancel();
        listContainer.setAlpha(1f);
        listContainer.removeAllViews();
        cards.clear();
        openCard = null;
    }

    /** Builds only the rows the current filter shows. */
    private void renderList() {
        clearList();
        Map<String, ShortcutInfo> pinned = Shortcuts.pinned(this);
        List<Module> shown = matching(filter, pinned);
        for (int i = 0; i < shown.size(); i++) {
            ModuleCard card = new ModuleCard(this, t, shown.get(i), filter,
                    i == 0, i == shown.size() - 1, this);
            cards.add(card);
            listContainer.addView(card.view, Ui.fill(i == 0 ? 0 : dp(3)));
            float offset = dp(32);
            Spring enter = Spring.spatial(0f, p -> {
                card.view.setAlpha(Math.max(0f, Math.min(1f, p)));
                card.view.setTranslationY((1f - p) * offset);
            });
            card.view.setAlpha(0f);
            card.view.postDelayed(() -> enter.to(1f), Math.min(i * 40L, 240L));
        }
        if (shown.isEmpty()) showEmptyFilter();
        syncShortcuts();
    }

    private List<Module> matching(FilterBar.Filter which, Map<String, ShortcutInfo> pinned) {
        List<Module> result = new ArrayList<>();
        for (Module m : modules) {
            boolean isHidden = hidden.contains(m.id);
            boolean match;
            switch (which) {
                case HIDDEN:
                    match = isHidden;
                    break;
                case WEBUI:
                    match = !isHidden && m.hasWeb;
                    break;
                case ACTION:
                    match = !isHidden && m.hasAction;
                    break;
                case ADDED:
                    match = !isHidden
                            && (m.hasWeb && pinned.containsKey(Shortcuts.idFor(m.id, false))
                            || m.hasAction && pinned.containsKey(Shortcuts.idFor(m.id, true)));
                    break;
                default:
                    match = !isHidden;
                    break;
            }
            if (match) result.add(m);
        }
        return result;
    }

    private void showEmptyFilter() {
        String title = "Nothing here";
        String message;
        switch (filter) {
            case WEBUI:
                message = "No modules with a WebUI to show.";
                break;
            case ACTION:
                message = "No modules with an action to show.";
                break;
            case ADDED:
                title = "No shortcuts yet";
                message = "Modules you add to your home screen appear here.";
                break;
            default:
                message = "Every module is hidden. Bring them back from Hidden.";
                break;
        }
        showEmptyState(R.drawable.ic_apps, title, message);
        View box = listContainer.getChildAt(0);
        box.setAlpha(0f);
        box.animate().alpha(1f).setDuration(200).start();
    }

    private FilterBar.Filter savedFilter() {
        String saved = view.getString("filter", "");
        for (FilterBar.Filter value : FilterBar.Filter.values()) {
            if (value.name().equals(saved)
                    && (value != FilterBar.Filter.HIDDEN || !hidden.isEmpty())) {
                return value;
            }
        }
        return FilterBar.Filter.WEBUI;
    }

    private void pickFilter(FilterBar.Filter next) {
        if (next == filter) return;
        filter = next;
        view.edit().putString("filter", next.name()).apply();
        filterBar.select(next);
        listContainer.animate().cancel();
        listContainer.animate().alpha(0f).setDuration(90).withEndAction(this::renderList).start();
    }

    /** Chip counts and the line under the title. */
    private void updateSummary(Map<String, ShortcutInfo> pinned) {
        for (FilterBar.Filter value : FilterBar.Filter.values()) {
            filterBar.count(value, matching(value, pinned).size());
        }
        if (loading) return;
        int n = matching(filter, pinned).size();
        String one = n == 1 ? "" : "s";
        switch (filter) {
            case WEBUI:
                subtitle.setText(n + " WebUI" + one + " ready");
                break;
            case ACTION:
                subtitle.setText(n + " action" + one + " ready");
                break;
            case ADDED:
                subtitle.setText(n + " on your home screen");
                break;
            case HIDDEN:
                subtitle.setText(n + " hidden");
                break;
            default:
                subtitle.setText(n + " module" + one);
                break;
        }
    }

    private void showEmptyState(int iconRes, String title, String message) {
        LinearLayout box = Ui.column(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(48), dp(24), 0);
        box.addView(new Shapes.Badge(this, 9, t.tertiaryContainer, t.onTertiaryContainer,
                "", getDrawable(iconRes).mutate()), new LinearLayout.LayoutParams(dp(128), dp(128)));
        TextView heading = Ui.text(this, title, 24, 700, t.onSurface);
        heading.setGravity(Gravity.CENTER);
        box.addView(heading, Ui.fill(dp(24)));
        TextView body = Ui.text(this, message, 14, 400, t.onSurfaceVariant);
        body.setGravity(Gravity.CENTER);
        box.addView(body, Ui.fill(dp(8)));
        listContainer.addView(box, Ui.fill(0));
    }

    private void keepAboveToolbar(View card) {
        int[] cardAt = new int[2];
        int[] toolbarAt = new int[2];
        card.getLocationInWindow(cardAt);
        toolbar.getLocationInWindow(toolbarAt);
        int hidden = cardAt[1] + card.getHeight() + dp(8) - toolbarAt[1];
        if (hidden > 0) scroll.smoothScrollBy(0, hidden);
    }

    private void syncShortcuts() {
        if (isFinishing() || isDestroyed() || modules.isEmpty()) return;
        Map<String, ShortcutInfo> pinned = Shortcuts.pinned(this);
        // A shortcut added or removed changes which rows belong under Added.
        if (filter == FilterBar.Filter.ADDED && matching(filter, pinned).size() != cards.size()) {
            renderList();
            return;
        }
        for (ModuleCard card : cards) {
            card.sync(pinned);
        }
        updateSummary(pinned);
    }

    /** Catches shortcuts confirmed or removed while the launcher had focus. */
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) return;
        syncShortcuts();
        if (setup != null) setup.onReturn();
    }

    /** Some launchers add shortcuts without ever taking focus, so check again shortly after. */
    private void syncShortcutsSoon() {
        syncShortcuts();
        listContainer.postDelayed(this::syncShortcuts, 600);
        listContainer.postDelayed(this::syncShortcuts, 2000);
    }

    @Override
    public void open(Module m) {
        if (isFinishing() || isDestroyed()) return;
        startActivity(WebUIActivity.launchIntent(this, m.id, m.name));
    }

    @Override
    public void run(Module m) {
        show(new ActionSheet(this, t, m.id, m.name, null));
    }

    @Override
    public void pin(Module m, boolean action) {
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            Toast.makeText(this, "Launcher does not support pinned shortcuts", Toast.LENGTH_SHORT)
                    .show();
            return;
        }
        pinSheet = new PinSheet(this, t, sm, m, action,
                Shortcuts.pinned(this).get(Shortcuts.idFor(m.id, action)),
                this::pickImage, this::syncShortcutsSoon);
        show(pinSheet);
    }

    @Override
    public void toggleHidden(ModuleCard card) {
        int index = cards.indexOf(card);
        if (index < 0) return;
        String id = card.module.id;
        if (!hidden.remove(id)) hidden.add(id);
        view.edit().putStringSet("hidden", new HashSet<>(hidden)).apply();
        cards.remove(index);
        if (openCard == card) openCard = null;
        if (!cards.isEmpty()) {
            cards.get(0).setEnds(true, cards.size() == 1);
            // The first row has no gap above it; dropping it now avoids a jump at the end.
            ((LinearLayout.LayoutParams) cards.get(0).view.getLayoutParams()).topMargin = 0;
            cards.get(cards.size() - 1).setEnds(cards.size() == 1, true);
        }
        updateSummary(Shortcuts.pinned(this));
        card.collapse(() -> {
            // A rescan or filter change may have rebuilt the list in the meantime.
            if (card.view.getParent() != listContainer) return;
            listContainer.removeView(card.view);
            if (!cards.isEmpty()) return;
            if (filter == FilterBar.Filter.HIDDEN && hidden.isEmpty()) {
                pickFilter(FilterBar.Filter.WEBUI);
            } else {
                renderList();
            }
        });
    }

    @Override
    public void expanded(ModuleCard card, boolean expanded) {
        if (!expanded) {
            if (openCard == card) openCard = null;
            return;
        }
        if (openCard == card) {
            // Reported again once fully open, when its final height is known.
            keepAboveToolbar(card.view);
            return;
        }
        ModuleCard previous = openCard;
        openCard = card;
        if (previous != null) previous.setExpanded(false);
    }

    private void pickImage() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*"), REQ_PICK_IMAGE);
        } catch (Exception e) {
            Toast.makeText(this, "No file picker found", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_IMAGE || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        PinSheet target = pinSheet;
        if (uri == null || target == null) return;
        executor.execute(() -> {
            Bitmap decoded = IconArt.fromUri(getContentResolver(), uri);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (decoded != null) {
                    target.setImage(decoded);
                } else {
                    Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private Bitmap loadModuleBitmap(String id, String iconPath) {
        String modDir = "/data/adb/modules/" + id;
        String[] candidates = new String[] {
                iconPath.isEmpty() ? null : modDir + "/" + iconPath,
                modDir + "/webroot/icon.png",
                modDir + "/icon.png"
        };
        for (String path : candidates) {
            if (path == null || path.contains("..")) continue;
            String lower = path.toLowerCase();
            if (!lower.endsWith(".png") && !lower.endsWith(".jpg") && !lower.endsWith(".jpeg")
                    && !lower.endsWith(".webp")) {
                continue;
            }
            SuShell.Result res = SuShell.run("cat " + SuShell.quote(path));
            if (res.exitCode == 0 && res.stdout.length > 0) {
                Bitmap bmp = IconArt.fromBytes(res.stdout);
                if (bmp != null) return bmp;
            }
        }
        return null;
    }

    private void checkForUpdates(boolean manual) {
        if (manual) {
            Toast.makeText(this, "Checking for updates…", Toast.LENGTH_SHORT).show();
        }
        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(RELEASES_API_URL).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "KsuWebUIPin/" + appVersion());
                if (conn.getResponseCode() != 200) {
                    if (manual) {
                        runOnUiThread(() -> Toast.makeText(
                                this, "Update check failed", Toast.LENGTH_SHORT).show());
                    }
                    return;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = conn.getInputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                }
                JSONObject json = new JSONObject(out.toString(StandardCharsets.UTF_8));
                String tag = json.optString("tag_name", "").trim();
                String htmlUrl = json.optString("html_url", RELEASES_PAGE_URL).trim();
                String body = json.optString("body", "").trim();
                if (htmlUrl.isEmpty()) htmlUrl = RELEASES_PAGE_URL;
                final String finalUrl = htmlUrl;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!tag.isEmpty() && isNewerVersion(tag, appVersion())) {
                        show(InfoSheets.update(this, t, appVersion(), tag, finalUrl, body));
                    } else if (manual) {
                        Toast.makeText(this, "You're on the latest version (v" + appVersion() + ")",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception ignored) {
                if (manual) {
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, "Update check failed", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static boolean isNewerVersion(String remoteTag, String localVer) {
        String r = remoteTag.startsWith("v") || remoteTag.startsWith("V")
                ? remoteTag.substring(1) : remoteTag;
        String l = localVer.startsWith("v") || localVer.startsWith("V")
                ? localVer.substring(1) : localVer;
        String[] rp = r.split("[-+ ]", 2)[0].split("[^0-9]+");
        String[] lp = l.split("[-+ ]", 2)[0].split("[^0-9]+");
        int len = Math.max(rp.length, lp.length);
        for (int i = 0; i < len; i++) {
            long rv = versionPart(rp, i);
            long lv = versionPart(lp, i);
            if (rv != lv) return rv > lv;
        }
        return false;
    }

    private static long versionPart(String[] parts, int i) {
        if (i >= parts.length || parts[i].isEmpty()) return 0;
        // Cap the length so a malformed tag cannot overflow and crash the parse.
        return Long.parseLong(parts[i].substring(0, Math.min(parts[i].length(), 18)));
    }

    private String appVersion() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "1.0.1";
        } catch (Exception e) {
            return "1.0.1";
        }
    }

    private int dp(int v) {
        return ThemeTokens.dp(this, v);
    }
}
