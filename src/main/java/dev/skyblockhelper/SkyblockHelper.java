package dev.skyblockhelper;

import com.mojang.brigadier.Command;
import dev.skyblockhelper.config.ModConfig;
import dev.skyblockhelper.data.DataManager;
import dev.skyblockhelper.gui.HelperScreen;
import dev.skyblockhelper.gui.HudOverlay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyblockHelper implements ClientModInitializer {
    public static final String MOD_ID = "skyblockhelper";
    public static final Logger LOGGER = LoggerFactory.getLogger("SkyblockHelper");

    public static ModConfig CONFIG;
    public static DataManager DATA;

    private static KeyBinding openKey;

    @Override
    public void onInitializeClient() {
        CONFIG = ModConfig.load();
        DATA = new DataManager(CONFIG, SkyblockHelper::scanningAllowed);
        DATA.start();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.skyblockhelper.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new HelperScreen(null));
            }
        });

        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.of(MOD_ID, "hud"), new HudOverlay());

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommandManager.literal("sbh")
                        .executes(ctx -> open(null))
                        .then(ClientCommandManager.literal("fusion").executes(ctx -> open(DataManager.Tab.FUSION)))
                        .then(ClientCommandManager.literal("bazaar").executes(ctx -> open(DataManager.Tab.BAZAAR)))
                        .then(ClientCommandManager.literal("craft").executes(ctx -> open(DataManager.Tab.CRAFT)))
                        .then(ClientCommandManager.literal("npc").executes(ctx -> open(DataManager.Tab.NPC)))
                        .then(ClientCommandManager.literal("ah").executes(ctx -> open(DataManager.Tab.AUCTION)))
                        .then(ClientCommandManager.literal("reload").executes(ctx -> {
                            DATA.reloadFusions();
                            ctx.getSource().sendFeedback(Text.literal("§6[SB Helper] §aFusion-Rezepte neu geladen: §f"
                                    + DATA.fusionRecipeCount() + " aktiv"));
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(ClientCommandManager.literal("hud").executes(ctx -> {
                            CONFIG.hudEnabled = !CONFIG.hudEnabled;
                            CONFIG.save();
                            ctx.getSource().sendFeedback(Text.literal("§6[SB Helper] §fHUD " + (CONFIG.hudEnabled ? "§aan" : "§caus")));
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(ClientCommandManager.literal("help").executes(ctx -> {
                            ctx.getSource().sendFeedback(Text.literal(String.join("\n",
                                    "§6§lSkyblock Helper",
                                    "§eTaste B §7oder §e/sbh §7- Menue oeffnen",
                                    "§e/sbh fusion|bazaar|craft|npc|ah §7- direkt zu einem Tab",
                                    "§e/sbh reload §7- shard_fusions.json neu laden",
                                    "§e/sbh hud §7- HUD an/aus")));
                            return Command.SINGLE_SUCCESS;
                        }))));

        LOGGER.info("Skyblock Helper geladen");
    }

    private static int open(DataManager.Tab tab) {
        MinecraftClient client = MinecraftClient.getInstance();
        // Erst im naechsten Tick oeffnen, sonst schliesst der Chat das Menue sofort wieder
        client.send(() -> client.setScreen(new HelperScreen(tab)));
        return Command.SINGLE_SUCCESS;
    }

    public static boolean isOnHypixel() {
        ServerInfo info = MinecraftClient.getInstance().getCurrentServerEntry();
        if (info == null || info.address == null) return false;
        String a = info.address.toLowerCase();
        return a.contains("hypixel.net") || a.contains("hypixel.io");
    }

    /** Scans laufen nur auf Hypixel (abschaltbar), oder solange das Menue offen ist. */
    public static boolean scanningAllowed() {
        if (!CONFIG.onlyOnHypixel) return true;
        return isOnHypixel() || MinecraftClient.getInstance().currentScreen instanceof HelperScreen;
    }
}
