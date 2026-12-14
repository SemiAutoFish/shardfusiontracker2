package com.shardtracker.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Parsed response of {@code https://api.hypixel.net/v2/skyblock/bazaar}. */
public final class BazaarSnapshot {
    public record Level(double price, double amount) {
    }

    /**
     * @param sellOffers   offers you can instant-buy from, cheapest first (API field {@code buy_summary})
     * @param buyOrders    orders you can instant-sell into, highest first (API field {@code sell_summary})
     * @param instantBuysPerWeek  items instant-bought in the last 7 days (fills sell offers)
     * @param instantSellsPerWeek items instant-sold in the last 7 days (fills buy orders)
     */
    public record Product(List<Level> sellOffers, List<Level> buyOrders,
                          double instantBuysPerWeek, double instantSellsPerWeek) {
    }

    public final Map<String, Product> products;
    public final long lastUpdated;

    private BazaarSnapshot(Map<String, Product> products, long lastUpdated) {
        this.products = products;
        this.lastUpdated = lastUpdated;
    }

    @SuppressWarnings("unchecked")
    public static BazaarSnapshot fromTree(Object root) {
        Map<String, Object> top = (Map<String, Object>) root;
        if (!Boolean.TRUE.equals(top.get("success"))) throw new IllegalStateException("Bazaar API returned success=false");
        Map<String, Object> raw = (Map<String, Object>) top.get("products");
        Map<String, Product> out = new HashMap<>(raw.size() * 2);
        for (Map.Entry<String, Object> e : raw.entrySet()) {
            Map<String, Object> p = (Map<String, Object>) e.getValue();
            List<Level> offers = levels(p.get("buy_summary"));
            List<Level> orders = levels(p.get("sell_summary"));
            offers.sort(Comparator.comparingDouble(Level::price));
            orders.sort(Comparator.comparingDouble(Level::price).reversed());
            Map<String, Object> q = (Map<String, Object>) p.get("quick_status");
            out.put(e.getKey(), new Product(offers, orders,
                    q == null ? 0 : num(q.get("buyMovingWeek")),
                    q == null ? 0 : num(q.get("sellMovingWeek"))));
        }
        return new BazaarSnapshot(out, top.get("lastUpdated") instanceof Number n ? n.longValue() : 0L);
    }

    @SuppressWarnings("unchecked")
    private static List<Level> levels(Object o) {
        List<Level> list = new ArrayList<>();
        if (o instanceof List<?> l) {
            for (Object item : l) {
                Map<String, Object> m = (Map<String, Object>) item;
                list.add(new Level(num(m.get("pricePerUnit")), num(m.get("amount"))));
            }
        }
        return list;
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0.0;
    }
}
