package pl.fortnitemc.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class Text {
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private Text() {
    }

    public static Component c(String s) {
        return LEGACY.deserialize(s == null ? "" : s.replace('\u00a7', '&'));
    }

    public static Component item(String s) {
        return c(s).decoration(TextDecoration.ITALIC, false);
    }

    public static String plain(Component c) {
        return c == null ? "" : PlainTextComponentSerializer.plainText().serialize(c);
    }

    public static String strip(String s) {
        return s == null ? "" : s.replaceAll("(?i)&#[0-9a-f]{6}|&[0-9a-fk-or]", "");
    }
}
