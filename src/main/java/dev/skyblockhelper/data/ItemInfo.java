package dev.skyblockhelper.data;

/** Stammdaten eines Items aus /v2/resources/skyblock/items. */
public record ItemInfo(String id, String name, double npcSellPrice) {}
