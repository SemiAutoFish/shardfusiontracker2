package com.shardtracker.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shard metadata plus every fusion recipe, parsed from the community SkyShards
 * {@code fusion-data.json} (https://github.com/Campionnn/SkyShards, MIT).
 *
 * File layout: {@code {"recipes": {OUT: {"1": [[A,B],...], "2": [[A,B],...]}}, "shards": {ID: {...}}}}
 * where the "1"/"2" key is how many shards a fusion yields.
 */
public final class FusionData {
    public final Map<String, Shard> shards;
    public final List<Recipe> recipes;

    private FusionData(Map<String, Shard> shards, List<Recipe> recipes) {
        this.shards = shards;
        this.recipes = recipes;
    }

    /** @param root a plain tree of Map / List / Number / String (what Gson produces for Object.class). */
    @SuppressWarnings("unchecked")
    public static FusionData fromTree(Object root) {
        Map<String, Object> top = (Map<String, Object>) root;
        Map<String, Object> rawShards = (Map<String, Object>) top.get("shards");
        Map<String, Shard> shards = new HashMap<>();
        for (Map.Entry<String, Object> e : rawShards.entrySet()) {
            Map<String, Object> s = (Map<String, Object>) e.getValue();
            Object internal = s.get("internal_id");
            if (internal == null) continue; // can't be priced without a Bazaar product id
            Object amount = s.get("fuse_amount");
            shards.put(e.getKey(), new Shard(
                    e.getKey(),
                    String.valueOf(s.get("name")),
                    String.valueOf(s.get("rarity")),
                    String.valueOf(s.get("family")),
                    String.valueOf(internal),
                    amount instanceof Number n ? n.intValue() : 1));
        }

        List<Recipe> recipes = new ArrayList<>(140_000);
        Map<String, Object> rawRecipes = (Map<String, Object>) top.get("recipes");
        for (Map.Entry<String, Object> byOutput : rawRecipes.entrySet()) {
            Shard out = shards.get(byOutput.getKey());
            if (out == null) continue;
            Map<String, Object> byQty = (Map<String, Object>) byOutput.getValue();
            for (Map.Entry<String, Object> q : byQty.entrySet()) {
                int qty = Integer.parseInt(q.getKey());
                for (Object pairObj : (List<Object>) q.getValue()) {
                    List<Object> pair = (List<Object>) pairObj;
                    Shard a = shards.get(String.valueOf(pair.get(0)));
                    Shard b = shards.get(String.valueOf(pair.get(1)));
                    if (a != null && b != null) recipes.add(new Recipe(out, a, b, qty));
                }
            }
        }
        return new FusionData(shards, recipes);
    }
}
