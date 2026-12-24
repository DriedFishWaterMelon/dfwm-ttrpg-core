package com.dfwm.ttrpg.config;

import com.dfwm.ttrpg.TtrpgMod;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.ArrayList;
import java.util.List;

/** What each player sets for themselves, in all worlds. It only changes what they see and hear, never the rules. */
public final class Mine {
    public enum Place {
        TOP_LEFT(0, 0), TOP_MIDDLE(1, 0), TOP_RIGHT(2, 0), MIDDLE_LEFT(0, 1), MIDDLE_RIGHT(2, 1), BOTTOM_LEFT(0, 2), BOTTOM_RIGHT(2, 2);

        /** 0 is left or top, 1 the middle, 2 right or bottom. */
        public final int across, down;

        Place(int across, int down) {
            this.across = across;
            this.down = down;
        }
    }

    /** Multiplied with the pale dice, so all are light enough for dark numbers. */
    public enum DiceColor {
        BONE(0xFFFFFF), MY_CLASS(0), RED(0xFF9C92), ORANGE(0xFFBE84), YELLOW(0xFFE886), GREEN(0xA6E296), TEAL(0x90E0D6), BLUE(0x9CC4FF), PURPLE(0xCFAEFF), PINK(0xFFB0DA), GRAY(0xB8B8C2);

        public final int tint;

        DiceColor(int tint) {
            this.tint = tint;
        }
    }

    public enum WheelSize { LARGE, SMALL }

    public enum Accent { MY_CLASS, RUST, MAGENTA, TEAL, OLIVE, RED, JADE, BLUE, GREEN, PINE, CRIMSON, VIOLET, INDIGO }

    /** Multiplied with the pages. Dark ink stays easy to read on all of them. */
    public enum Paper {
        CREAM(0xFFFFFF), GRAY(0xE9EBF2), SKY(0xE3F0FF), MINT(0xE2FBE8), ROSE(0xFFE8EA), LILAC(0xF1E8FF), SAND(0xFFF1D2);

        public final int tint;

        Paper(int tint) {
            this.tint = tint;
        }
    }

    public enum DarkvisionLook { BLACK_AND_WHITE, PALE_COLORS, FULL_COLORS }

    /** One option. It keeps its own copy, so it can be read before the file is and on every frame. */
    public static final class Option<T> implements Setting<T> {
        private final ForgeConfigSpec.ConfigValue<T> value;
        private final T usual;
        private final String about;
        private final Range range;
        private volatile T now;

        private Option(ForgeConfigSpec.ConfigValue<T> value, T usual, String about, Range range) {
            this.value = value;
            this.usual = usual;
            this.about = about;
            this.range = range;
            this.now = usual;
            ALL.add(this);
        }

        @Override
        public T get() {
            return now;
        }

        /** Counts at once. {@link Mine#save} keeps it for the next time. */
        @SuppressWarnings("unchecked")
        public void set(Object to) {
            now = (T) to;
            changed = true;
        }

        @Override
        public String name() {
            return value.getPath().get(1);
        }

        @Override
        public String section() {
            return value.getPath().get(0);
        }

        @Override
        public String about() {
            return about;
        }

        @Override
        public T usual() {
            return usual;
        }

        @Override
        public Range range() {
            return range;
        }
    }

    /** Forge reads the file again shortly after it was saved. By then the player may have changed more. */
    private static final long OWN_SAVE_MS = 3000;
    private static volatile long savedAt;
    private static boolean changed;

    private static final List<Option<?>> ALL = new ArrayList<>();
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();

    // --- Dice ---

    public static final Option<Boolean> DICE_PICTURES;
    public static final Option<Boolean> DICE_IN_CHAT;
    public static final Option<Place> DICE_PLACE;
    public static final Option<DiceColor> DICE_COLOR;
    public static final Option<Integer> DICE_SIZE;
    public static final Option<Double> DICE_SECONDS;
    public static final Option<Integer> DICE_AT_ONCE;
    public static final Option<Boolean> DICE_SPIN;
    public static final Option<Boolean> DICE_TEXT;

    // --- Wheels ---

    public static final Option<Integer> WHEEL_DARKNESS;
    public static final Option<WheelSize> WHEEL_SIZE;
    public static final Option<Boolean> WHEEL_TEXT;
    public static final Option<Boolean> RELEASE_CHOOSES;
    public static final Option<Boolean> WALK_WITH_WHEEL;
    public static final Option<Boolean> QUICK_BAR;
    public static final Option<Boolean> HOLD_FOR_CANTRIPS;
    public static final Option<Boolean> SAY_WHAT_IS_ACTIVE;
    public static final Option<Boolean> SAY_WHAT_RETURNED;

    // --- Windows ---

    public static final Option<Accent> ACCENT_COLOR;
    public static final Option<Paper> PAPER;
    public static final Option<Boolean> PAGE_PICTURES;
    public static final Option<Integer> DIM_BEHIND;
    public static final Option<Integer> PAGE_VOLUME;
    public static final Option<Boolean> INVENTORY_BUTTON;
    public static final Option<Integer> INVENTORY_BUTTON_X;
    public static final Option<Integer> INVENTORY_BUTTON_Y;
    public static final Option<Boolean> ARMOR_TOOLTIPS;
    public static final Option<Boolean> GREEN_HEARTS;

    // --- Magic ---

    public static final Option<Integer> SPARKS;
    public static final Option<Boolean> CIRCLING_ME;
    public static final Option<Integer> MAGIC_VOLUME;

    // --- Darkvision ---

    public static final Option<DarkvisionLook> DARKVISION_LOOK;
    public static final Option<Integer> DARKVISION_BEYOND;

    public static final ForgeConfigSpec SPEC;

    static {
        B.comment("The dice you roll, and what is said about them.").push("dice");
        DICE_PICTURES = yes("dicePictures", true, "Shows your dice on the screen for a moment.");
        DICE_IN_CHAT = yes("diceInChat", false, "Also writes every roll in your chat. Nobody else sees it.");
        DICE_PLACE = choice("dicePlace", Place.MIDDLE_RIGHT, "Where on the screen the dice appear.");
        DICE_COLOR = choice("diceColor", DiceColor.BONE, "What your dice are made of. A 20 still turns green and a 1 red.");
        DICE_SIZE = number("diceSize", 1, 1, 3, "How large the dice are. 2 is twice as large.");
        DICE_SECONDS = number("diceSeconds", 2.0, 0.5, 20.0, "How long dice stay. Long texts stay a little longer.");
        DICE_AT_ONCE = number("diceAtOnce", 3, 1, 8, "How many rolls are shown at the same time. Older ones make room.");
        DICE_SPIN = yes("diceSpin", true, "The numbers spin for a moment before the dice settle.");
        DICE_TEXT = yes("diceText", true, "Words under the dice that say what came of the roll.");
        B.pop();

        B.comment("The spell wheel, the feature wheel and the quick bar.").push("wheels");
        WHEEL_DARKNESS = number("wheelDarkness", 58, 0, 100, "How dark the wheels are, in percent. With 0 you see only the pictures.");
        WHEEL_SIZE = choice("wheelSize", WheelSize.LARGE, "On a small screen the wheels are always small.");
        WHEEL_TEXT = yes("wheelText", true, "The explanation below the wheel.");
        RELEASE_CHOOSES = yes("releaseChooses", true, "Letting go of the key chooses what you point at. When off the wheel stays open until you click, so you never have to hold a key.");
        WALK_WITH_WHEEL = yes("walkWithWheel", true, "You can keep walking while a wheel is open.");
        QUICK_BAR = yes("quickBar", true, "The nine places below the wheels. When off the number keys do nothing in a wheel.");
        HOLD_FOR_CANTRIPS = yes("holdForCantrips", true, "Holding the cast key goes on casting a cantrip.");
        SAY_WHAT_IS_ACTIVE = yes("sayWhatIsActive", true, "After you choose something, a line says what it is and which key uses it.");
        SAY_WHAT_RETURNED = yes("sayWhatReturned", true, "In worlds with cooldowns, a line says when something you had run out of is back.");
        B.pop();

        B.comment("The book and other things on your screen.").push("windows");
        ACCENT_COLOR = choice("accentColor", Accent.MY_CLASS, "The color of headings, bookmarks and the main button. Every class has its own unless you pick one.");
        PAPER = choice("paper", Paper.CREAM, "The color of the pages.");
        PAGE_PICTURES = yes("pagePictures", true, "The faint landscape at the top of the left page.");
        DIM_BEHIND = number("dimBehind", 63, 0, 100, "How dark the world is behind an open window, in percent.");
        PAGE_VOLUME = number("pageVolume", 50, 0, 100, "How loud a page turns. 0 is silent.");
        INVENTORY_BUTTON = yes("inventoryButton", true, "The d20 button in the inventory. The character key still opens the sheet when it is off.");
        INVENTORY_BUTTON_X = number("inventoryButtonX", 0, -400, 400, "Moves the d20 button to the right, or to the left below 0. Use it when a button of another mod is in the way.");
        INVENTORY_BUTTON_Y = number("inventoryButtonY", 0, -400, 400, "Moves the d20 button down, or up below 0.");
        ARMOR_TOOLTIPS = yes("armorTooltips", true, "Armor and shields say whether they are light, medium or heavy and whether you are trained.");
        GREEN_HEARTS = yes("greenHearts", true, "Temporary hit points are green hearts. When off they stay yellow as in Minecraft.");
        B.pop();

        B.comment("How spells look and sound to you.").push("magic");
        SPARKS = number("sparks", 100, 0, 100, "How many small sparks fly around, in percent. Less is calmer and faster. The areas of spells stay visible.");
        CIRCLING_ME = yes("circlingMe", true, "Shields, spirits and blades that circle you are also shown in your own view. Others always see them.");
        MAGIC_VOLUME = number("magicVolume", 100, 0, 100, "How loud all sounds of this mod are, in percent.");
        B.pop();

        B.comment("How seeing in the dark looks to you.").push("darkvision");
        DARKVISION_LOOK = choice("darkvisionLook", DarkvisionLook.BLACK_AND_WHITE, "What you see with darkvision. In the original rules the dark has no colors.");
        DARKVISION_BEYOND = number("darkvisionBeyond", 12, 0, 30, "How bright the night is beyond the reach of your darkvision, in percent.");
        B.pop();

        SPEC = B.build();
    }

    private Mine() {}

    private static Option<Boolean> yes(String name, boolean usual, String about) {
        return new Option<>(B.comment(about).define(name, usual), usual, about, null);
    }

    private static Option<Integer> number(String name, int usual, int min, int max, String about) {
        return new Option<>(B.comment(about).defineInRange(name, usual, min, max), usual, about, new Setting.Range(min, max));
    }

    private static Option<Double> number(String name, double usual, double min, double max, String about) {
        return new Option<>(B.comment(about).defineInRange(name, usual, min, max), usual, about, new Setting.Range(min, max));
    }

    private static <E extends Enum<E>> Option<E> choice(String name, E usual, String about) {
        return new Option<>(B.comment(about).defineEnum(name, usual), usual, about, null);
    }

    public static List<Option<?>> all() {
        return List.copyOf(ALL);
    }

    public static void onFileRead(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC || event instanceof ModConfigEvent.Unloading) return;
        if (event instanceof ModConfigEvent.Reloading && System.currentTimeMillis() - savedAt < OWN_SAVE_MS) return;
        ALL.forEach(Mine::read);
    }

    private static <T> void read(Option<T> o) {
        o.now = o.value.get();
    }

    /** Writes everything into the file, if something was changed. */
    public static void save() {
        if (!changed || !SPEC.isLoaded()) return;
        savedAt = System.currentTimeMillis();
        try {
            ALL.forEach(Mine::write);
            SPEC.save();
            changed = false;
        } catch (RuntimeException e) { // a virus scanner may hold the file; the next closed window tries again
            TtrpgMod.LOGGER.error("Could not write your own settings", e);
        }
        savedAt = System.currentTimeMillis();
    }

    private static <T> void write(Option<T> o) {
        o.value.set(o.now);
    }
}
