package com.shardtracker.core;

/** One fusion: {@code in1} (slot 1) + {@code in2} (slot 2) -> {@code outQty} x {@code output}. */
public record Recipe(Shard output, Shard in1, Shard in2, int outQty) {
}
