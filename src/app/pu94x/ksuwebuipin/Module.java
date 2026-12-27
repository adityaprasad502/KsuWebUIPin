package app.pu94x.ksuwebuipin;

import android.graphics.Bitmap;

/** An installed module that ships a WebUI, an action button, or both. */
final class Module {
    final String id;
    final String name;
    final String version;
    final String description;
    final Bitmap icon;
    final boolean hasWeb;
    final boolean hasAction;

    Module(String id, String name, String version, String description, Bitmap icon,
            boolean hasWeb, boolean hasAction) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.description = description;
        this.icon = icon;
        this.hasWeb = hasWeb;
        this.hasAction = hasAction;
    }
}
