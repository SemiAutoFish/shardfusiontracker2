package com.shardtracker.core;

import com.shardtracker.core.BazaarSnapshot.Level;
import com.shardtracker.core.BazaarSnapshot.Product;
import com.shardtracker.core.Settings.BuyMode;
import com.shardtracker.core.Settings.SellMode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Prices every fusion against a Bazaar snapshot and ranks the results. Pure logic, no Minecraft imports. */
public final class ProfitEngine {
    /** Bazaar orders must beat the top order by this much to go first. */
    private static final double UNDERCUT = 0.1;

    private ProfitEngine() {
    }

    public static List<Opportunity> compute(FusionData data, BazaarSnapshot bazaar, Settings s) {
        final double keep = 1.0 - s.taxFraction();
        final double minCap = s.minCap();
        List<Opportunity> out = new ArrayList<>();

        for (Recipe r : data.recipes) {
            Product p1 = bazaar.products.get(r.in1().bazaarId());
            Product p2 = bazaar.products.get(r.in2().bazaarId());
            Product po = bazaar.products.get(r.output().bazaarId());
            if (p1 == null || p2 == null || po == null) continue;

            int a1 = r.in1().fuseAmount();
            int a2 = r.in2().fuseAmount();
            double c1, c2;
            if (r.in1() == r.in2()) { // both slots the same shard: price the combined quantity once
                double total = buyCost(p1, a1 + a2, s.buyMode);
                c1 = total * a1 / (a1 + a2);
                c2 = total - c1;
            } else {
                c1 = buyCost(p1, a1, s.buyMode);
                c2 = buyCost(p2, a2, s.buyMode);
            }
            double gross = sellValue(po, r.outQty(), s.sellMode);
            if (Double.isNaN(c1) || Double.isNaN(c2) || Double.isNaN(gross)) continue;

            double cost = c1 + c2;
            double net = gross * keep;
            double profit = net - cost;

            double cap = weeklyCap(r, p1, p2, po, s);
            if (cap < minCap) continue;
            if (s.profitOnly && profit <= 0) continue;
            out.add(new Opportunity(r, c1, c2, gross, net, profit, cost > 0 ? profit / cost : 0, cap));
        }

        Comparator<Opportunity> cmp = switch (s.sort) {
            case PROFIT -> Comparator.comparingDouble(Opportunity::profit);
            case ROI -> Comparator.comparingDouble(Opportunity::roi);
            case VOLUME -> Comparator.comparingDouble(Opportunity::weeklyCap);
        };
        cmp = cmp.reversed();
        out.sort(cmp);
        return group(out, s.grouping);
    }

    /** List must already be sorted best-first; keeps the first (best) of each group. */
    private static List<Opportunity> group(List<Opportunity> sorted, Settings.Grouping g) {
        if (g == Settings.Grouping.ALL) return sorted;
        Map<String, Boolean> seen = new HashMap<>();
        List<Opportunity> result = new ArrayList<>();
        for (Opportunity o : sorted) {
            String key = g == Settings.Grouping.PER_OUTPUT
                    ? o.recipe().output().id()
                    : o.recipe().in1().id() + "|" + o.recipe().in2().id();
            if (seen.putIfAbsent(key, Boolean.TRUE) == null) result.add(o);
        }
        return result;
    }

    /** Total coins to acquire {@code n} shards, or NaN if impossible / no price. */
    static double buyCost(Product p, int n, BuyMode mode) {
        if (mode == BuyMode.ORDER) {
            if (p.buyOrders().isEmpty()) return Double.NaN;
            return n * (p.buyOrders().get(0).price() + UNDERCUT);
        }
        return walk(p.sellOffers(), n);
    }

    /** Total coins (before tax) from selling {@code n} shards, or NaN if impossible / no price. */
    static double sellValue(Product p, int n, SellMode mode) {
        if (mode == SellMode.OFFER) {
            if (p.sellOffers().isEmpty()) return Double.NaN;
            return n * Math.max(0.1, p.sellOffers().get(0).price() - UNDERCUT);
        }
        return walk(p.buyOrders(), n);
    }

    /** Walks an order book (best level first) for exactly {@code n} items; NaN if the visible depth is too thin. */
    public static double walk(List<Level> levels, int n) {
        double left = n;
        double coins = 0;
        for (Level l : levels) {
            if (left <= 0) break;
            double take = Math.min(left, l.amount());
            coins += take * l.price();
            left -= take;
        }
        return left > 1e-9 || coins <= 0 ? Double.NaN : coins;
    }

    /**
     * Fusions per week the slowest leg of the trade could support.
     * Buying with an order fills from other players' instant sells; buying instantly drains sell offers refilled
     * at roughly the instant-buy rate. Selling via offer fills from instant buys; selling instantly hits buy orders.
     */
    private static double weeklyCap(Recipe r, Product p1, Product p2, Product po, Settings s) {
        double in1 = s.buyMode == BuyMode.ORDER ? p1.instantSellsPerWeek() : p1.instantBuysPerWeek();
        double in2 = s.buyMode == BuyMode.ORDER ? p2.instantSellsPerWeek() : p2.instantBuysPerWeek();
        double outV = s.sellMode == SellMode.OFFER ? po.instantBuysPerWeek() : po.instantSellsPerWeek();
        int a1 = r.in1().fuseAmount();
        int a2 = r.in2().fuseAmount();
        double cap;
        if (r.in1() == r.in2()) {
            cap = in1 / (a1 + a2);
        } else {
            cap = Math.min(in1 / a1, in2 / a2);
        }
        return Math.min(cap, outV / r.outQty());
    }

    public static String describe(Opportunity o) {
        return String.format(Locale.US, "%s x%d <- %dx %s + %dx %s  profit %.0f",
                o.recipe().output().name(), o.recipe().outQty(),
                o.recipe().in1().fuseAmount(), o.recipe().in1().name(),
                o.recipe().in2().fuseAmount(), o.recipe().in2().name(), o.profit());
    }
}
