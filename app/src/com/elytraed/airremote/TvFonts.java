package com.elytraed.airremote;

import android.content.Context;
import android.graphics.Typeface;

/** Allo by Josh Puckett — bundled under the SIL Open Font License 1.1. */
final class TvFonts {
    private static Typeface light, regular, medium, semibold, bold;
    private static boolean ready;

    static synchronized void init(Context context) {
        if (ready) return;
        Context app = context.getApplicationContext();
        light = load(app, "Allo-Light.otf", "sans-serif-light");
        regular = load(app, "Allo-Regular.otf", "sans-serif");
        medium = load(app, "Allo-Medium.otf", "sans-serif-medium");
        semibold = load(app, "Allo-SemiBold.otf", "sans-serif-medium");
        bold = load(app, "Allo-Bold.otf", "sans-serif");
        ready = true;
    }

    private static Typeface load(Context context, String name, String fallback) {
        try {
            return Typeface.createFromAsset(context.getAssets(), "fonts/" + name);
        } catch (Throwable ignored) {
            return Typeface.create(fallback, Typeface.NORMAL);
        }
    }

    static Typeface light() { return light != null ? light : Typeface.DEFAULT; }
    static Typeface regular() { return regular != null ? regular : Typeface.DEFAULT; }
    static Typeface medium() { return medium != null ? medium : Typeface.DEFAULT; }
    static Typeface semibold() { return semibold != null ? semibold : Typeface.DEFAULT; }
    static Typeface bold() { return bold != null ? bold : Typeface.DEFAULT; }

    private TvFonts() { }
}
