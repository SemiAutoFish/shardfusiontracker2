package com.shardtracker.core;

/**
 * One priced fusion.
 *
 * @param cost1/cost2   total coins for the whole slot-1 / slot-2 stack
 * @param gross         sale value of the output before Bazaar tax
 * @param weeklyCap     how many of these fusions the market can feed per week (limiting side)
 */
public record Opportunity(Recipe recipe, double cost1, double cost2, double gross, double net,
                          double profit, double roi, double weeklyCap) {
    public double cost() { return cost1 + cost2; }
    public double unit1() { return cost1 / recipe.in1().fuseAmount(); }
    public double unit2() { return cost2 / recipe.in2().fuseAmount(); }
    public double outputUnit() { return gross / recipe.outQty(); }
}
