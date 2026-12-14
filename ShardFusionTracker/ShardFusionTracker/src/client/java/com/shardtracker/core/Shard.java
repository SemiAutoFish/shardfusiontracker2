package com.shardtracker.core;

/** One attribute shard. {@code fuseAmount} is how many of it a single fusion consumes. */
public record Shard(String id, String name, String rarity, String family, String bazaarId, int fuseAmount) {
}
