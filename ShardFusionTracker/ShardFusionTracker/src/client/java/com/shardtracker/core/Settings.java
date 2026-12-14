package com.shardtracker.core;

/** User-adjustable pricing / filtering options. Plain mutable bag; the service copies it before use. */
public final class Settings {
    public enum BuyMode {
        ORDER("Buy: Order"), INSTANT("Buy: Instant");
        public final String label;
        BuyMode(String label) { this.label = label; }
    }

    public enum SellMode {
        OFFER("Sell: Offer"), INSTANT("Sell: Instant");
        public final String label;
        SellMode(String label) { this.label = label; }
    }

    public enum Grouping {
        PER_OUTPUT("Best per shard"), PER_PAIR("Best per input pair"), ALL("All recipes");
        public final String label;
        Grouping(String label) { this.label = label; }
    }

    public enum Sort {
        PROFIT("Sort: Profit"), ROI("Sort: ROI"), VOLUME("Sort: Volume");
        public final String label;
        Sort(String label) { this.label = label; }
    }

    public static final double[] TAX_PERCENTS = {1.25, 1.125, 1.0, 5.0};
    public static final String[] TAX_LABELS = {"1.25%", "1.125%", "1%", "5% (Derpy)"};
    /** Minimum fusions per week the market can support (see Opportunity.weeklyCap). */
    public static final double[] MIN_CAPS = {0, 25, 100, 500};

    public BuyMode buyMode = BuyMode.ORDER;
    public SellMode sellMode = SellMode.OFFER;
    public Grouping grouping = Grouping.PER_OUTPUT;
    public Sort sort = Sort.PROFIT;
    public int taxIndex = 0;
    public int minCapIndex = 1;
    public boolean profitOnly = true;

    public Settings copy() {
        Settings s = new Settings();
        s.buyMode = buyMode;
        s.sellMode = sellMode;
        s.grouping = grouping;
        s.sort = sort;
        s.taxIndex = taxIndex;
        s.minCapIndex = minCapIndex;
        s.profitOnly = profitOnly;
        return s;
    }

    public double taxFraction() { return TAX_PERCENTS[taxIndex] / 100.0; }
    public double minCap() { return MIN_CAPS[minCapIndex]; }
}
