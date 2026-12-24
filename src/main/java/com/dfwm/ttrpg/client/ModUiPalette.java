package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.data.CharacterClass;
import net.minecraft.client.gui.Font;

/** UI colours and text helpers. */
public final class ModUiPalette {
    public static final int PAPER = 0xFFEFEADD;
    public static final int RAISED = 0xFFDDD6C6;
    public static final int HOVER = 0xFFCFC7B5;
    public static final int TEXT = 0xFF2B2A33;
    public static final int TEXT_MUTED = 0xFF55515B;
    public static final int GOOD = 0xFF1F6B33;
    public static final int BAD = 0xFFA82A26;
    public static final int NEUTRAL = 0xFF2F5B9E;
    public static final int BARBARIAN = 0xFF96401A;
    public static final int BARD = 0xFF9A2F74;
    public static final int CLERIC = 0xFF17627A;
    public static final int DRUID = 0xFF496413;
    public static final int FIGHTER = 0xFFA03530;
    public static final int MONK = 0xFF1A665B;
    public static final int PALADIN = 0xFF3E5590;
    public static final int RANGER = 0xFF2D6829;
    public static final int ROGUE = 0xFF22663F;
    public static final int SORCERER = 0xFFA8284A;
    public static final int WARLOCK = 0xFF7032A0;
    public static final int WIZARD = 0xFF5542A8;

    private ModUiPalette() {}

    /** The color the player picked, or that of the class. */
    public static int accent(CharacterClass clazz) {
        return switch (Mine.ACCENT_COLOR.get()) {
            case MY_CLASS -> ofClass(clazz);
            case RUST -> BARBARIAN;
            case MAGENTA -> BARD;
            case TEAL -> CLERIC;
            case OLIVE -> DRUID;
            case RED -> FIGHTER;
            case JADE -> MONK;
            case BLUE -> PALADIN;
            case GREEN -> RANGER;
            case PINE -> ROGUE;
            case CRIMSON -> SORCERER;
            case VIOLET -> WARLOCK;
            case INDIGO -> WIZARD;
        };
    }

    static int ofClass(CharacterClass clazz) {
        if (clazz == null) return NEUTRAL;
        return switch (clazz.name()) {
            case "FIGHTER" -> FIGHTER;
            case "ROGUE" -> ROGUE;
            case "CLERIC" -> CLERIC;
            case "WIZARD" -> WIZARD;
            case "BARBARIAN" -> BARBARIAN;
            case "BARD" -> BARD;
            case "DRUID" -> DRUID;
            case "MONK" -> MONK;
            case "PALADIN" -> PALADIN;
            case "RANGER" -> RANGER;
            case "SORCERER" -> SORCERER;
            case "WARLOCK" -> WARLOCK;
            default -> NEUTRAL;
        };
    }

    /** Halfway to paper, for use on dark. */
    public static int lighter(int color) {
        return 0xFF000000 | ((color & 0xFEFEFE) >> 1) + ((PAPER & 0xFEFEFE) >> 1);
    }

    /** Shortens text with an ellipsis so it never runs past its box. */
    public static String fit(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        return font.plainSubstrByWidth(text, maxWidth - font.width("...")).stripTrailing() + "...";
    }

    public static String signed(int value) {
        return value >= 0 ? "+" + value : String.valueOf(value);
    }
}
