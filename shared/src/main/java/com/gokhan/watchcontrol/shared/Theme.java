package com.gokhan.watchcontrol.shared;

/** Telefon ve saatte ortak renk temaları. */
public final class Theme {
    public final String name;
    public final int bg, card, accent, accent2, text, sub;

    private Theme(String name, long bg, long card, long accent, long accent2, long text, long sub) {
        this.name = name;
        this.bg = (int) bg; this.card = (int) card; this.accent = (int) accent;
        this.accent2 = (int) accent2; this.text = (int) text; this.sub = (int) sub;
    }

    private static Theme dark(String n, long bg, long card, long a, long a2) {
        return new Theme(n, bg, card, a, a2, 0xFFF4F6FA, 0xFF9AA3B2);
    }

    private static Theme light(String n, long bg, long card, long a, long a2) {
        return new Theme(n, bg, card, a, a2, 0xFF141821, 0xFF5B6474);
    }

    public static final Theme[] ALL = {
        dark("Neon Turuncu", 0xFF090C12, 0xFF171C27, 0xFFFF7A1A, 0xFFFFC163),
        dark("Gece Mavisi", 0xFF070B18, 0xFF121A30, 0xFF3D8BFF, 0xFF6FE3FF),
        dark("AMOLED Siyah", 0xFF000000, 0xFF111111, 0xFFFFFFFF, 0xFF8E8E8E),
        dark("Zümrüt", 0xFF06120E, 0xFF10231C, 0xFF1ED995, 0xFFB6F36A),
        dark("Yakut", 0xFF13070A, 0xFF241116, 0xFFFF3B5C, 0xFFFF9A8B),
        dark("Mor Galaksi", 0xFF0D0818, 0xFF1C1330, 0xFF9D6BFF, 0xFFFF7AD9),
        dark("Siber Pembe", 0xFF110718, 0xFF22102E, 0xFFFF2E97, 0xFF2EF2FF),
        dark("Matrix", 0xFF010801, 0xFF0A180A, 0xFF33FF66, 0xFF9CFFB0),
        dark("Altın", 0xFF0F0C06, 0xFF201A0E, 0xFFE8B84A, 0xFFFFE29A),
        dark("Okyanus", 0xFF04121A, 0xFF0C2330, 0xFF17C3D9, 0xFF7CF5D4),
        dark("Lav", 0xFF140805, 0xFF26110B, 0xFFFF4D1F, 0xFFFFB02E),
        dark("Buz", 0xFF0A1016, 0xFF17222D, 0xFF9FDBFF, 0xFFE3F6FF),
        dark("Karbon", 0xFF121314, 0xFF1F2123, 0xFFB7C0C9, 0xFFFF5A36),
        dark("Orman", 0xFF0A1008, 0xFF172213, 0xFF8BC34A, 0xFFE6D36A),
        dark("Lacivert Altın", 0xFF081027, 0xFF121E42, 0xFFFFCB47, 0xFF6C8CFF),
        dark("Kiraz Çiçeği", 0xFF170B11, 0xFF2A1620, 0xFFFF8FB7, 0xFFFFD1DF),
        dark("Yarış Kırmızısı", 0xFF0B0B0D, 0xFF1A1A1F, 0xFFE10600, 0xFFFFFFFF),
        dark("Gün Batımı", 0xFF150A1A, 0xFF271330, 0xFFFF6B6B, 0xFFFFD166),
        light("Açık Gündüz", 0xFFF3F5F9, 0xFFFFFFFF, 0xFFE8650A, 0xFFFF9F43),
        light("Açık Mavi", 0xFFEEF4FF, 0xFFFFFFFF, 0xFF1E66F5, 0xFF16B5D8),
        light("Açık Nane", 0xFFEFF8F3, 0xFFFFFFFF, 0xFF0E9F6E, 0xFF5BBF3A),
        light("Krem", 0xFFFAF5EA, 0xFFFFFCF5, 0xFF9A5B22, 0xFFD49443),
    };

    public static Theme get(int i) {
        return ALL[i >= 0 && i < ALL.length ? i : 0];
    }
}
