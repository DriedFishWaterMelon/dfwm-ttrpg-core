package com.dfwm.ttrpg.client;

import net.minecraftforge.client.event.ClientChatReceivedEvent;
import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.item.SpellScroll;
import com.dfwm.ttrpg.network.ClassActionC2SPacket;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.dfwm.ttrpg.systems.ArmorClass;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.Input;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ShieldItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;


/** The wheels choose what is active and their use keys use it. Also the inventory button and the AC lines on armor. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT)
public final class ClientInput {
    private static final String CATEGORY = "key.categories.dfwm_ttrpg";
    public static final KeyMapping SPELL_WHEEL = new KeyMapping("key.dfwm_ttrpg.spell_wheel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    public static final KeyMapping FEATURE_WHEEL = new KeyMapping("key.dfwm_ttrpg.feature_wheel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    public static final KeyMapping USE_SPELL = new KeyMapping("key.dfwm_ttrpg.use_spell", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping USE_FEATURE = new KeyMapping("key.dfwm_ttrpg.use_feature", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);

    /** Opens and closes the character sheet. */
    public static final KeyMapping SHEET = new KeyMapping("key.dfwm_ttrpg.sheet", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);

    /** A use key that is still down from its last use. Held keys repeat, and must not spend anything twice. */
    private static boolean spellHeld;
    private static boolean featureHeld;

    /** A held key repeats, which would reopen a wheel that was just closed by clicking. */
    private static boolean waitForRelease;

    private ClientInput() {}

    @Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent
        public static void onReload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> Art.forgetIcons());
        }

        private Registration() {}

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(SPELL_WHEEL);
            event.register(FEATURE_WHEEL);
            event.register(USE_SPELL);
            event.register(USE_FEATURE);
            event.register(SHEET);
        }
    }

    private static boolean lying;
    private static int downTicks;
    /** How long the key to give up has been held, or -1 until it is let go: it may still be down from the fight. */
    private static int givingUp;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null) return;
        ClientSheetState.tick(mc);
        boolean down = ClientSheetState.getSheet().isDowned(); // everyone else sees it through the server
        if (down) mc.player.setForcedPose(Pose.SWIMMING);
        else if (lying) mc.player.setForcedPose(null);
        if (!lying) {
            downTicks = 0;
            givingUp = -1;
        }
        lying = down;
        if (mc.screen instanceof WheelScreen) waitForRelease = true;
        if (mc.screen != null) {
            givingUp = -1;
            return;
        }
        CharacterSheet sheet = ClientSheetState.getSheet();
        if (clicked(SHEET)) {
            openSheet();
            return;
        }
        boolean spells = clicked(SPELL_WHEEL);
        boolean features = clicked(FEATURE_WHEEL);
        boolean useSpell = clicked(USE_SPELL);
        boolean useFeature = clicked(USE_FEATURE) && !featureHeld;
        boolean repeats = useSpell && spellHeld;
        spellHeld = isHeld(mc, USE_SPELL);
        featureHeld = isHeld(mc, USE_FEATURE);
        if (waitForRelease) {
            waitForRelease = isHeld(mc, SPELL_WHEEL) || isHeld(mc, FEATURE_WHEEL);
            if (waitForRelease) spells = features = false;
        }
        if (sheet.isDowned()) {
            whileDown(mc, featureHeld);
            return;
        }
        if (!spells && !features && !useSpell && !useFeature) return;
        if (!sheet.missingContent().isEmpty()) {
            hint(mc, "Your character needs " + sheet.missingContent() + ", which isn't installed right now.");
            return;
        }
        if (!sheet.isCreated()) {
            hint(mc, "Open your inventory and press the d20 button to create a character first.");
            return;
        }
        boolean forSpells = spells || useSpell;
        Actives.Active active = forSpells ? Actives.spell(sheet) : Actives.feature(sheet);
        if (repeats && active != null && (active.level() > 0 || !Mine.HOLD_FOR_CANTRIPS.get())) return; // only cantrips go on while the key is held
        if (active == null) {
            hint(mc, forSpells ? "This character knows no spells." : "Nothing to use yet. Your class brings its first ability at a later level.");
        } else if (spells) {
            mc.setScreen(new WheelScreen(true, SPELL_WHEEL));
        } else if (features) {
            mc.setScreen(new WheelScreen(false, FEATURE_WHEEL));
        } else if (active.ready()) {
            active.use().accept(forSpells ? Actives.slot() : 0);
        } else {
            hint(mc, active.whyNot());
        }
    }

    /** Every tick while lying on the ground: says how to give up, and counts while the key is held. */
    public static void whileDown(Minecraft mc, boolean held) {
        int needed = TtrpgConfig.GIVE_UP_SECONDS.get() * 20;
        if (!held) givingUp = 0;
        else if (givingUp >= 0) givingUp++;
        if (needed > 0 && givingUp >= needed) {
            givingUp = -1;
            ModNetwork.sendToServer(new ClassActionC2SPacket(ClassActionC2SPacket.Action.GIVE_UP));
        } else if (needed > 0 && givingUp > 0) {
            hint(mc, "Giving up in " + (needed - givingUp + 19) / 20 + " s. Let go to stop.");
        } else if (downTicks % 60 == 0) {
            hint(mc, "You are down." + (needed > 0 ? " Hold " + USE_FEATURE.getTranslatedKeyMessage().getString() + " to give up and die." : " Any healing gets you up."));
        }
        downTicks++;
    }

    /** Tells the player what a wheel made active, the way vanilla names a newly held item. */
    static void announce(Actives.Active active, boolean spell, int slot) {
        if (!Mine.SAY_WHAT_IS_ACTIVE.get()) return;
        String key = (spell ? USE_SPELL : USE_FEATURE).getTranslatedKeyMessage().getString();
        Minecraft.getInstance().player.displayClientMessage(Component.literal(active.name()).withStyle(s -> s.withColor(active.color() & 0xFFFFFF))
                .append(Component.literal(slot > 0 ? " (level " + slot + " slot) ready. " : " ready. ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("Press " + key + " to " + (spell ? "cast." : "use.")).withStyle(ChatFormatting.WHITE)), true);
    }

    private static boolean clicked(KeyMapping key) {
        boolean any = false;
        while (key.consumeClick()) any = true;
        return any;
    }

    static void hint(Minecraft mc, String text) {
        mc.player.displayClientMessage(Component.literal(text), true);
    }

    /** Lets the player keep moving while a wheel is open. */
    @SubscribeEvent
    public static void onMovement(MovementInputUpdateEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof WheelScreen) || !Mine.WALK_WITH_WHEEL.get()) return;
        Input in = event.getInput();
        in.up = isHeld(mc, mc.options.keyUp);
        in.down = isHeld(mc, mc.options.keyDown);
        in.left = isHeld(mc, mc.options.keyLeft);
        in.right = isHeld(mc, mc.options.keyRight);
        in.jumping = isHeld(mc, mc.options.keyJump);
        in.shiftKeyDown = isHeld(mc, mc.options.keyShift);
        float slow = mc.player.isMovingSlowly() ? 0.3f : 1.0f;
        in.forwardImpulse = (in.up == in.down ? 0 : in.up ? 1 : -1) * slow;
        in.leftImpulse = (in.left == in.right ? 0 : in.left ? 1 : -1) * slow;
    }

    static boolean isHeld(Minecraft mc, KeyMapping key) {
        InputConstants.Key k = key.getKey();
        if (k.getType() == InputConstants.Type.MOUSE) return GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), k.getValue()) == GLFW.GLFW_PRESS;
        return k.getType() == InputConstants.Type.KEYSYM && k.getValue() >= 0 && InputConstants.isKeyDown(mc.getWindow().getWindow(), k.getValue());
    }

    @SubscribeEvent
    public static void onMessage(ClientChatReceivedEvent.System event) {
        if (Minecraft.getInstance().screen instanceof PanelScreen) PanelScreen.say(event.getMessage());
    }

    // --- Inventory button ---

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof InventoryScreen || event.getScreen() instanceof CreativeModeInventoryScreen) {
            event.addListener(new SheetButton((AbstractContainerScreen<?>) event.getScreen()));
        }
    }

    public static void openSheet() {
        Minecraft mc = Minecraft.getInstance();
        mc.player.closeContainer(); // so the server puts any held item back
        CharacterSheet sheet = ClientSheetState.getSheet();
        if (!sheet.missingContent().isEmpty()) {
            mc.setScreen(null);
            hint(mc, "Your character needs " + sheet.missingContent() + ", which isn't installed right now.");
        } else if (sheet.isCreated()) mc.setScreen(new CharacterSheetScreen());
        else CharacterCreation.open();
    }

    /** Sits beside the recipe book button and follows the inventory when the recipe book slides it over. */
    private static final class SheetButton extends PanelButton {
        private final AbstractContainerScreen<?> screen;

        SheetButton(AbstractContainerScreen<?> screen) {
            super(0, 0, 20, "Character", 0, ClientInput::openSheet);
            height = 18;
            this.screen = screen;
            place();
        }

        private void place() {
            boolean creative = screen instanceof CreativeModeInventoryScreen;
            visible = Mine.INVENTORY_BUTTON.get() && (!(screen instanceof CreativeModeInventoryScreen c) || c.isInventoryOpen());
            setPosition(screen.getGuiLeft() + (creative ? 136 : 126) + Mine.INVENTORY_BUTTON_X.get(), screen.getGuiTop() + (creative ? 20 : 61) + Mine.INVENTORY_BUTTON_Y.get());
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            place();
            super.render(g, mouseX, mouseY, partialTick);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            CharacterSheet sheet = ClientSheetState.getSheet();
            boolean attention = !sheet.isCreated() || !Choices.missing(sheet.build()).isEmpty();
            // Vanilla's own button look, because this sits in a vanilla screen
            g.blitNineSliced(WIDGETS_LOCATION, getX(), getY(), width, height, 20, 4, 200, 20, 0, isHovered() ? 86 : 66);
            Art.d20(g, getX() + 2, getY() + 1);
            boolean richer = !attention && sheet.getLevel() < TtrpgConfig.MAX_LEVEL.get() && Minecraft.getInstance().player.experienceLevel >= sheet.levelUpCost();
            if (richer) g.fill(getX() + 14, getY() + 2, getX() + 18, getY() + 6, 0xFF4FBF5B);
            if (attention) g.fill(getX() + 14, getY() + 2, getX() + 18, getY() + 6, 0xFFE03C31);
            if (!isHovered()) return;
            var player = Minecraft.getInstance().player;
            String tip = "Create your character";
            if (sheet.isCreated()) {
                ArmorClass.Result ac = ArmorClass.of(player, sheet, player.level().getGameTime());
                tip = "Character sheet\nArmor Class " + ac.total() + "\n" + ac.explain() + (attention ? "\nYou have choices to make" : richer ? "\nYou can level up" : "");
            }
            setTooltip(Tooltip.create(Component.literal(tip)));
        }
    }

    // --- Training on armor ---

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        CharacterSheet sheet = ClientSheetState.getSheet();
        SpellDef written = SpellRegistry.get(SpellScroll.spellId(event.getItemStack()));
        if (written != null && !written.isCantrip() && event.getItemStack().getItem() instanceof SpellScroll && sheet.isCreated() && sheet.build().usesSpellbook()) {
            event.getToolTip().add(Component.literal(TtrpgConfig.SCROLLS_NEED_TABLE.get() ? "At a Scribe's Table: learn it" : "Sneak and hold use: copy it into your spellbook").withStyle(ChatFormatting.BLUE));
        }
        if (written != null && written.shortId().equals("teleport") && (TtrpgConfig.SCROLLS_NEED_TABLE.get() || !sheet.build().usesSpellbook()) && sheet.isCreated()) {
            event.getToolTip().add(Component.literal("Sneak and hold use: remember this place, without using it up").withStyle(ChatFormatting.BLUE));
        }
        if (event.getEntity() == null || !sheet.isCreated() || !Mine.ARMOR_TOOLTIPS.get()) return;
        ArmorClass.Weight weight = ArmorClass.weight(event.getItemStack());
        if (weight != null) {
            event.getToolTip().add(Component.literal(weight.label + " armor").withStyle(ChatFormatting.BLUE));
            if (!ArmorClass.isTrained(sheet, weight)) untrained(event);
        } else if (event.getItemStack().getItem() instanceof ShieldItem) {
            if (!ArmorClass.canUseShields(sheet)) untrained(event);
        }
    }

    private static void untrained(ItemTooltipEvent event) {
        event.getToolTip().add(Component.literal("Not trained: weaker attacks, no spells").withStyle(ChatFormatting.RED));
    }
}
