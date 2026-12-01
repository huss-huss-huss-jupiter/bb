package pl.bbingame;

import net.minecraft.client.gui.DrawContext;

/** Wspólny motyw graficzny (ciemny, zaokrąglone karty, akcenty). */
final class Ui {
    private Ui() {}

    static final int BG = 0xFF0E1016, PANEL = 0xFF151821, CARD = 0xFF1C202B, CARD2 = 0xFF262B3A,
            FIELD = 0xFF10131A, LINE = 0xFF2C3242, TEXT = 0xFFE9ECF5, SUB = 0xFF8E94A8,
            ACC = 0xFF7C6CFF, ACC2 = 0xFF22D3EE, GOOD = 0xFF34D399, WARN = 0xFFFBBF24, BAD = 0xFFF87171;

    static int mix(int a, int b, double t) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        int r = (int) (ar + (br - ar) * t), g = (int) (ag + (bg - ag) * t), bl = (int) (ab + (bb - ab) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    static void rrect(DrawContext c, int x, int y, int w, int h, int r, int col) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            c.fill(x, y, x + w, y + h, col);
            return;
        }
        c.fill(x, y + r, x + w, y + h - r, col);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int dx = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
            c.fill(x + dx, y + i, x + w - dx, y + i + 1, col);
            c.fill(x + dx, y + h - 1 - i, x + w - dx, y + h - i, col);
        }
    }

    static void card(DrawContext c, int x, int y, int w, int h) {
        rrect(c, x, y + 1, w, h, 5, 0x66000000);
        rrect(c, x, y, w, h, 5, LINE);
        rrect(c, x + 1, y + 1, w - 2, h - 2, 4, CARD);
    }

    static void field(DrawContext c, int x, int y, int w, int h, boolean editing, boolean hov, int accent) {
        rrect(c, x, y, w, h, 3, editing ? ACC : hov ? 0xFF3B4258 : LINE);
        rrect(c, x + 1, y + 1, w - 2, h - 2, 2, FIELD);
        if (accent != 0) c.fill(x + 3, y + h - 3, x + w - 3, y + h - 2, accent);
    }

    static void header(DrawContext c, int w, int h) {
        c.fillGradient(0, 0, w, h, 0xFF222740, 0xFF141722);
        c.fill(0, h - 1, w, h, 0xFF3A3F66);
    }
}
