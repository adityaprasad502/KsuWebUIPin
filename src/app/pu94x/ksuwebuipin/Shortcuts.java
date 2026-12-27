package app.pu94x.ksuwebuipin;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Home-screen shortcut state. Android does not let an app read a shortcut's icon back,
 * so the icon and the choices that produced it are saved here.
 */
final class Shortcuts {

    private static final String WEB_PREFIX = "webui_";
    private static final String ACTION_PREFIX = "action_";

    private Shortcuts() {}

    /** A module can have one shortcut for its WebUI and another for its action. */
    static String idFor(String moduleId, boolean action) {
        return (action ? ACTION_PREFIX : WEB_PREFIX) + moduleId;
    }

    /** WebUI keys are the bare module id, as older versions saved them. */
    private static String key(String moduleId, boolean action) {
        // Module ids cannot contain a colon, so the two kinds never collide.
        return action ? "action:" + moduleId : moduleId;
    }

    /** Shortcuts currently on the home screen, keyed by shortcut id. */
    static Map<String, ShortcutInfo> pinned(Context ctx) {
        Map<String, ShortcutInfo> result = new HashMap<>();
        ShortcutManager manager = ctx.getSystemService(ShortcutManager.class);
        if (manager == null) return result;
        for (ShortcutInfo info : manager.getPinnedShortcuts()) {
            if (info.isEnabled()) result.put(info.getId(), info);
        }
        return result;
    }

    static File iconFile(Context ctx, String moduleId, boolean action) {
        return new File(ctx.getFilesDir(), idFor(moduleId, action) + ".png");
    }

    /** The saved shortcut icon, or null for shortcuts added by older versions. */
    static Bitmap icon(Context ctx, String moduleId, boolean action) {
        return BitmapFactory.decodeFile(iconFile(ctx, moduleId, action).getPath());
    }

    static SharedPreferences choices(Context ctx) {
        return ctx.getSharedPreferences("shortcuts", Context.MODE_PRIVATE);
    }

    /**
     * Switches a shortcut to the module's own icon when the module gains one after the
     * shortcut was made. A choice made while the module already had an icon is left alone.
     */
    static void adoptModuleIcon(Context ctx, String moduleId, boolean action, Bitmap moduleIcon) {
        SharedPreferences saved = choices(ctx);
        String name = key(moduleId, action);
        String key = name + ".hadIcon";
        boolean hasIcon = moduleIcon != null;
        // Shortcuts from older versions have no record, so only note the current state.
        if (!saved.contains(key)) {
            saved.edit().putBoolean(key, hasIcon).apply();
            return;
        }
        if (!hasIcon || saved.getBoolean(key, false)) return;
        ShortcutManager manager = ctx.getSystemService(ShortcutManager.class);
        // Only the icon is set, so label and target stay as they are.
        ShortcutInfo update = new ShortcutInfo.Builder(ctx, idFor(moduleId, action))
                .setIcon(Icon.createWithAdaptiveBitmap(IconArt.adaptive(moduleIcon)))
                .build();
        if (manager != null && manager.updateShortcuts(List.of(update))) {
            save(ctx, moduleId, action, moduleIcon, true,
                    saved.getString(name + ".text", ""),
                    saved.getInt(name + ".color", IconArt.accentFor(moduleId)), true);
        }
    }

    /** Whether the shortcut was saved with a picked or module image rather than a monogram. */
    static boolean usesImage(Context ctx, String moduleId, boolean action, boolean fallback) {
        return choices(ctx).getBoolean(key(moduleId, action) + ".image", fallback);
    }

    static String text(Context ctx, String moduleId, boolean action, String fallback) {
        return choices(ctx).getString(key(moduleId, action) + ".text", fallback);
    }

    static int color(Context ctx, String moduleId, boolean action, int fallback) {
        return choices(ctx).getInt(key(moduleId, action) + ".color", fallback);
    }

    static void save(Context ctx, String moduleId, boolean action, Bitmap icon,
            boolean useImage, String text, int color, boolean moduleHasIcon) {
        try (FileOutputStream out = new FileOutputStream(iconFile(ctx, moduleId, action))) {
            icon.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException ignored) {
            // Only the in-app preview is lost; the shortcut itself is unaffected.
        }
        choices(ctx).edit()
                .putBoolean(key(moduleId, action) + ".image", useImage)
                .putString(key(moduleId, action) + ".text", text)
                .putInt(key(moduleId, action) + ".color", color)
                .putBoolean(key(moduleId, action) + ".hadIcon", moduleHasIcon)
                .apply();
    }
}
