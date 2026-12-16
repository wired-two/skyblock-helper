package dev.skyblockhelper.data;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecipeRepoTest {
    @Test
    void parsesCraftingAndForge() {
        String json = """
                {"internalname":"ENCHANTED_DIAMOND_BLOCK",
                 "recipe":{"A1":"ENCHANTED_DIAMOND:32","A2":"ENCHANTED_DIAMOND:32","A3":"ENCHANTED_DIAMOND:32",
                           "B1":"ENCHANTED_DIAMOND:32","B2":"ENCHANTED_DIAMOND:32","B3":"","C1":"","C2":"","C3":""},
                 "recipes":[{"type":"forge","inputs":["REFINED_DIAMOND:2","ULTIMATE_WISE;1:1.0"],"count":1,"duration":3600}]}
                """;
        List<RecipeRepo.Recipe> out = new ArrayList<>();
        RecipeRepo.parseItem(JsonParser.parseString(json).getAsJsonObject(), out);
        assertEquals(2, out.size());
        assertEquals(160, out.get(0).inputs().get("ENCHANTED_DIAMOND"));
        assertEquals(RecipeRepo.Type.FORGE, out.get(1).type());
        assertEquals(1, out.get(1).inputs().get("ENCHANTMENT_ULTIMATE_WISE_1"));
        assertEquals(3600, out.get(1).durationSeconds());
    }
}
