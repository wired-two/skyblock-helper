package dev.skyblockhelper;

import com.mojang.brigadier.Command;
import dev.skyblockhelper.config.ModConfig;
import dev.skyblockhelper.data.DataManager;
import dev.skyblockhelper.gui.HelperScreen;
import dev.skyblockhelper.gui.HudOverlay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyblockHelper implements ClientModInitializer {
    public static final String MOD_ID = "skyblockhelper";
    public static final Logger LOGGER = LoggerFactory.getLogger("SkyblockHelper");

    public static ModConfig CONFIG;
    public static DataManager DATA;

    private static KeyMapping openKey;

    @Override
    public void onInitializeClient() {
        CONFIG = ModConfig.load();
        DATA = new DataManager(CONFIG, SkyblockHelper::scanningAllowed);
        DATA.start();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.skyblockhelper.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new HelperScreen(null));
            }
        });

        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(MOD_ID, "hud"), new HudOverlay());

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommands.literal("sbh")
                        .executes(ctx -> open(null))
                        .then(ClientCommands.literal("fusion").executes(ctx -> open(DataManager.Tab.FUSION)))
                        .then(ClientCommands.literal("bazaar").executes(ctx -> open(DataManager.Tab.BAZAAR)))
                        .then(ClientCommands.literal("craft").executes(ctx -> open(DataManager.Tab.CRAFT)))
                        .then(ClientCommands.literal("npc").executes(ctx -> open(DataManager.Tab.NPC)))
                        .then(ClientCommands.literal("ah").executes(ctx -> open(DataManager.Tab.AUCTION)))
                        .then(ClientCommands.literal("reload").executes(ctx -> {
                            DATA.reloadFusions();
                            ctx.getSource().sendFeedback(Component.literal("§6[SB Helper] §aFusion-Rezepte neu geladen: §f"
                                    + DATA.fusionRecipeCount() + " aktiv"));
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(ClientCommands.literal("hud").executes(ctx -> {
                            CONFIG.hudEnabled = !CONFIG.hudEnabled;
                            CONFIG.save();
                            ctx.getSource().sendFeedback(Component.literal("§6[SB Helper] §fHUD " + (CONFIG.hudEnabled ? "§aan" : "§caus")));
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(ClientCommands.literal("help").executes(ctx -> {
                            ctx.getSource().sendFeedback(Component.literal(String.join("\n",
                                    "§6§lSkyblock Helper",
                                    "§eTaste B §7oder §e/sbh §7- Menü öffnen",
                                    "§e/sbh fusion|bazaar|craft|npc|ah §7- direkt zu einem Tab",
                                    "§e/sbh reload §7- shard_fusions.json neu laden",
                                    "§e/sbh hud §7- HUD an/aus")));
                            return Command.SINGLE_SUCCESS;
                        }))));

        LOGGER.info("Skyblock Helper geladen");
    }

    private static int open(DataManager.Tab tab) {
        Minecraft client = Minecraft.getInstance();
        // Erst im nächsten Tick öffnen, sonst schließt der Chat das Menü sofort wieder
        client.execute(() -> client.gui.setScreen(new HelperScreen(tab)));
        return Command.SINGLE_SUCCESS;
    }

    public static boolean isOnHypixel() {
        ServerData info = Minecraft.getInstance().getCurrentServer();
        if (info == null || info.ip == null) return false;
        String a = info.ip.toLowerCase();
        return a.contains("hypixel.net") || a.contains("hypixel.io");
    }

    /** Scans laufen nur auf Hypixel (abschaltbar), oder solange das Menü offen ist. */
    public static boolean scanningAllowed() {
        if (!CONFIG.onlyOnHypixel) return true;
        return isOnHypixel() || Minecraft.getInstance().gui.screen() instanceof HelperScreen;
    }
}
