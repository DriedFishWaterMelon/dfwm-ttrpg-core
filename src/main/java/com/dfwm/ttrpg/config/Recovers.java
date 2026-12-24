package com.dfwm.ttrpg.config;

import com.dfwm.ttrpg.config.TtrpgConfig.Recovery;

/** What a character runs out of. Each kind can return in its own way. */
public enum Recovers {
    SPELL_SLOTS("spell slots"),
    CLASS_FEATURES("class features"),
    FEATS("feats"),
    SPECIES_TRAITS("species traits"),
    /** And exhaustion, which a night of sleep also cures. */
    HIT_DICE("Hit Dice");

    /** As players read it in the middle of a sentence. */
    public final String words;

    Recovers(String words) {
        this.words = words;
    }

    private TtrpgConfig.Rule<TtrpgConfig.OwnRecovery> rule() {
        return switch (this) {
            case SPELL_SLOTS -> TtrpgConfig.SPELL_SLOTS_RETURN;
            case CLASS_FEATURES -> TtrpgConfig.CLASS_FEATURES_RETURN;
            case FEATS -> TtrpgConfig.FEATS_RETURN;
            case SPECIES_TRAITS -> TtrpgConfig.SPECIES_TRAITS_RETURN;
            case HIT_DICE -> TtrpgConfig.HIT_DICE_RETURN;
        };
    }

    public Recovery mode() {
        return switch (rule().get()) {
            case SAME -> TtrpgConfig.RECOVERY.get();
            case RESTS -> Recovery.RESTS;
            case COOLDOWNS -> Recovery.COOLDOWNS;
            case ALL_AT_ONCE -> Recovery.ALL_AT_ONCE;
        };
    }

    public boolean onLongRest() {
        return mode() == Recovery.RESTS || mode() == Recovery.COOLDOWNS && TtrpgConfig.SLEEP_RESTORES_TOO.get();
    }

    public boolean onShortRest() {
        return mode() == Recovery.RESTS || mode() == Recovery.COOLDOWNS && TtrpgConfig.SHORT_RESTS_TOO.get();
    }

    public boolean onCooldown() {
        return mode() == Recovery.COOLDOWNS;
    }

    public boolean allAtOnce() {
        return mode() == Recovery.ALL_AT_ONCE;
    }

    /** Put in front of a text about something of this kind, so that {@link Turns#words} says how it returns. */
    public String mark(String text) {
        return text.toLowerCase(java.util.Locale.ROOT).contains(" rest") ? marker() + text : text;
    }

    String marker() {
        return "{" + name() + "}";
    }
}
