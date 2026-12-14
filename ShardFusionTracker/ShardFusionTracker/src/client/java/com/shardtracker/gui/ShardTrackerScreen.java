package com.shardtracker.gui;

import com.shardtracker.core.Opportunity;
import com.shardtracker.core.Settings;
import com.shardtracker.data.DataService;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Ranked list of shard fusions on the left, details of the selected one on the right. */
public final class ShardTrackerScreen extends Screen {
    private static final int PANEL_W = 820;
    private static final int PANEL_H = 440;
    private static final int LIST_W = 520;
    private static final int HEADER_Y = 96;
    private static final int LIST_Y = 110;
    private static final int ROW_H = 28;
    private static final int ROWS = 10;

    private final DataService service;
    private EditBox search;
    private Button buyBtn, sellBtn, taxBtn, groupBtn, sortBtn, capBtn, profitBtn;

    private String query = "";
    private int page = 0;
    private int px, py;

    private List<Opportunity> source = List.of();
    private List<Opportunity> view = List.of();
    private Opportunity selected;

    public ShardTrackerScreen(DataService service) {
        super(Component.literal("Shard Fusion Profit Tracker"));
        this.service = service;
    }

    @Override
    protected void init() {
        px = Math.max(4, (width - PANEL_W) / 2);
        py = Math.max(4, (height - PANEL_H) / 2);
        Settings s = service.settings();

        // Row A
        search = new EditBox(font, px + 10, py + 36, 170, 20, Component.literal("Search"));
        search.setHint(Component.literal("Search shard..."));
        search.setMaxLength(40);
        search.setResponder(v -> { query = v; page = 0; rebuildView(); });
        addRenderableWidget(search);

        addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> service.refreshBazaar(true))
                .bounds(px + 186, py + 36, 62, 20).build());
        buyBtn = addRenderableWidget(Button.builder(Component.literal(s.buyMode.label), b -> {
            s.buyMode = Settings.BuyMode.values()[(s.buyMode.ordinal() + 1) % Settings.BuyMode.values().length];
            changed();
        }).bounds(px + 254, py + 36, 100, 20).build());
        sellBtn = addRenderableWidget(Button.builder(Component.literal(s.sellMode.label), b -> {
            s.sellMode = Settings.SellMode.values()[(s.sellMode.ordinal() + 1) % Settings.SellMode.values().length];
            changed();
        }).bounds(px + 360, py + 36, 100, 20).build());
        taxBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> {
            s.taxIndex = (s.taxIndex + 1) % Settings.TAX_PERCENTS.length;
            changed();
        }).bounds(px + 466, py + 36, 110, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
                .bounds(px + PANEL_W - 70, py + 36, 60, 20).build());

        // Row B
        groupBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> {
            s.grouping = Settings.Grouping.values()[(s.grouping.ordinal() + 1) % Settings.Grouping.values().length];
            changed();
        }).bounds(px + 10, py + 60, 150, 20).build());
        sortBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> {
            s.sort = Settings.Sort.values()[(s.sort.ordinal() + 1) % Settings.Sort.values().length];
            changed();
        }).bounds(px + 166, py + 60, 100, 20).build());
        capBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> {
            s.minCapIndex = (s.minCapIndex + 1) % Settings.MIN_CAPS.length;
            changed();
        }).bounds(px + 272, py + 60, 130, 20).build());
        profitBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> {
            s.profitOnly = !s.profitOnly;
            changed();
        }).bounds(px + 408, py + 60, 110, 20).build());
        addRenderableWidget(Button.builder(Component.literal("<"), b -> { page = Math.max(0, page - 1); fixSelection(); })
                .bounds(px + 524, py + 60, 24, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> { page = Math.min(maxPage(), page + 1); fixSelection(); })
                .bounds(px + 552, py + 60, 24, 20).build());

        refreshLabels();
        source = List.of(); // force re-sync on first render
    }

    private void changed() {
        page = 0;
        refreshLabels();
        service.settingsChanged();
    }

    private void refreshLabels() {
        Settings s = service.settings();
        buyBtn.setMessage(Component.literal(s.buyMode.label));
        sellBtn.setMessage(Component.literal(s.sellMode.label));
        taxBtn.setMessage(Component.literal("Tax: " + Settings.TAX_LABELS[s.taxIndex]));
        groupBtn.setMessage(Component.literal(s.grouping.label));
        sortBtn.setMessage(Component.literal(s.sort.label));
        capBtn.setMessage(Component.literal(s.minCapIndex == 0 ? "Min volume: any"
                : "Min volume: " + fmt(Settings.MIN_CAPS[s.minCapIndex]) + "/wk"));
        profitBtn.setMessage(Component.literal("Profit only: " + (s.profitOnly ? "ON" : "OFF")));
    }

    /* ------------------------------------------------------------------ view model */

    private void syncResults() {
        List<Opportunity> current = service.results();
        if (current != source) {
            source = current;
            rebuildView();
        }
    }

    private void rebuildView() {
        String q = query.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) {
            view = source;
        } else {
            List<Opportunity> out = new ArrayList<>();
            for (Opportunity o : source) {
                if (o.recipe().output().name().toLowerCase(Locale.ROOT).contains(q)
                        || o.recipe().in1().name().toLowerCase(Locale.ROOT).contains(q)
                        || o.recipe().in2().name().toLowerCase(Locale.ROOT).contains(q)) {
                    out.add(o);
                }
            }
            view = out;
        }
        page = Math.min(page, maxPage());
        if (selected == null || !view.contains(selected)) selected = view.isEmpty() ? null : view.get(page * ROWS);
    }

    private int maxPage() {
        return Math.max(0, (view.size() - 1) / ROWS);
    }

    private void fixSelection() {
        int start = page * ROWS;
        if (view.isEmpty()) { selected = null; return; }
        int idx = selected == null ? -1 : view.indexOf(selected);
        if (idx < start || idx >= start + ROWS) selected = view.get(Math.min(start, view.size() - 1));
    }

    /* ------------------------------------------------------------------ rendering */

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int right = px + PANEL_W, bottom = py + PANEL_H;
        g.fill(px, py, right, bottom, 0xF20C121B);
        g.fill(px, py, right, py + 30, 0xFF172432);
        g.fill(px + LIST_W + 20, py + HEADER_Y, px + LIST_W + 21, bottom - 28, 0xFF354555);

        super.extractRenderState(g, mouseX, mouseY, delta);
        syncResults();

        g.text(font, "SHARD FUSION PROFIT TRACKER", px + 12, py + 11, 0xFFFFFFFF, true);
        g.text(font, "Hypixel SkyBlock  |  live Bazaar prices", px + 220, py + 11, 0xFFB8C7D6, false);

        long age = service.secondsSincePrices();
        String info = service.ready()
                ? view.size() + " result(s)  |  prices " + (age < 0 ? "..." : age + "s old")
                  + "  |  " + service.recipeCount() + " recipes checked"
                : service.status();
        g.text(font, trim(info, 90), px + 10, py + 84 - 0, 0xFF9DB4C8, false);

        drawHeader(g);
        drawRows(g);
        drawDetails(g);

        g.text(font, "Page " + (page + 1) + " / " + (maxPage() + 1), px + 10, bottom - 22, 0xFF9DB4C8, false);
        g.text(font, "Estimates only. Orders can be undercut; confirm outputs in the Fusion Machine.",
                px + 110, bottom - 22, 0xFF8798A8, false);
        if (!service.error().isBlank()) {
            g.text(font, trim(service.error(), 110), px + 10, bottom - 36, 0xFFFFC36B, false);
        }
    }

    private void drawHeader(GuiGraphicsExtractor g) {
        int y = py + HEADER_Y + 2;
        int c = 0xFF7DD9FF;
        g.text(font, "PROFIT", px + 14, y, c, false);
        g.text(font, "SHARD / INPUTS", px + 110, y, c, false);
        g.text(font, "COST", px + 330, y, c, false);
        g.text(font, "ROI", px + 405, y, c, false);
        g.text(font, "FUSIONS/WK", px + 450, y, c, false);
    }

    private void drawRows(GuiGraphicsExtractor g) {
        int start = page * ROWS;
        for (int i = 0; i < ROWS; i++) {
            int idx = start + i;
            if (idx >= view.size()) break;
            Opportunity o = view.get(idx);
            int y = py + LIST_Y + i * ROW_H;
            int bg = o == selected ? 0xFF253C50 : (i % 2 == 0 ? 0xAA17232E : 0xAA111C26);
            g.fill(px + 10, y, px + 10 + LIST_W, y + ROW_H - 2, bg);

            int profitColor = o.profit() >= 0 ? 0xFF70E09A : 0xFFFF8585;
            g.text(font, (o.profit() >= 0 ? "+" : "") + fmt(o.profit()), px + 14, y + 9, profitColor, true);
            g.text(font, trim(o.recipe().output().name() + " x" + o.recipe().outQty(), 28), px + 110, y + 4,
                    rarityColor(o.recipe().output().rarity()), true);
            g.text(font, trim(o.recipe().in1().fuseAmount() + "x " + o.recipe().in1().name() + " + "
                    + o.recipe().in2().fuseAmount() + "x " + o.recipe().in2().name(), 46), px + 110, y + 15, 0xFFB8C7D6, false);
            g.text(font, fmt(o.cost()), px + 330, y + 9, 0xFFFFFFFF, false);
            g.text(font, String.format(Locale.US, "%.0f%%", o.roi() * 100), px + 405, y + 9, 0xFFFFFFFF, false);
            g.text(font, fmt(o.weeklyCap()), px + 450, y + 9, 0xFFFFFFFF, false);
        }
        if (view.isEmpty()) {
            g.text(font, service.ready()
                            ? "Nothing matches. Try turning off 'Profit only', lowering 'Min volume', or clearing search."
                            : "Loading recipes and Bazaar prices...",
                    px + 14, py + LIST_Y + 12, 0xFFD4DDE6, false);
        }
    }

    private void drawDetails(GuiGraphicsExtractor g) {
        int x = px + LIST_W + 34;
        int y = py + HEADER_Y + 2;
        g.text(font, "FUSION DETAILS", x, y, 0xFF7DD9FF, true);
        y += 18;
        Opportunity o = selected;
        if (o == null) {
            g.text(font, "Select a fusion on the left.", x, y, 0xFFB8C7D6, false);
            return;
        }
        g.text(font, o.recipe().outQty() + "x " + o.recipe().output().name() + " (" + o.recipe().output().rarity() + ")",
                x, y, rarityColor(o.recipe().output().rarity()), true);
        y += 11;
        g.text(font, "sells ~" + fmt(o.outputUnit()) + " each", x, y, 0xFFB8C7D6, false);
        y += 20;

        g.text(font, "SLOT 1", x, y, 0xFFB7C5D2, true);
        y += 11;
        g.text(font, o.recipe().in1().fuseAmount() + "x " + o.recipe().in1().name(), x, y, 0xFFFFFFFF, false);
        y += 11;
        g.text(font, fmt(o.unit1()) + " each = " + fmt(o.cost1()), x, y, 0xFFB8C7D6, false);
        y += 18;

        g.text(font, "SLOT 2", x, y, 0xFFB7C5D2, true);
        y += 11;
        g.text(font, o.recipe().in2().fuseAmount() + "x " + o.recipe().in2().name(), x, y, 0xFFFFFFFF, false);
        y += 11;
        g.text(font, fmt(o.unit2()) + " each = " + fmt(o.cost2()), x, y, 0xFFB8C7D6, false);
        y += 20;

        g.text(font, "Total cost:   " + fmt(o.cost()), x, y, 0xFFFFFFFF, false);
        y += 12;
        g.text(font, "Sale value:   " + fmt(o.gross()), x, y, 0xFFFFFFFF, false);
        y += 12;
        g.text(font, "After tax:    " + fmt(o.net()), x, y, 0xFFFFFFFF, false);
        y += 18;
        int pc = o.profit() >= 0 ? 0xFF70E09A : 0xFFFF8585;
        g.text(font, "PROFIT " + (o.profit() >= 0 ? "+" : "") + fmt(o.profit()), x, y, pc, true);
        y += 12;
        g.text(font, String.format(Locale.US, "ROI %.1f%%   |   up to %s fusions/wk", o.roi() * 100, fmt(o.weeklyCap())),
                x, y, 0xFFFFFFFF, false);
        y += 20;
        g.text(font, "Put SLOT 1 in the first input.", x, y, 0xFFFFD27A, true);
    }

    /* ------------------------------------------------------------------ input */

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x(), my = event.y();
            int lx = px + 10, ly = py + LIST_Y;
            if (mx >= lx && mx <= lx + LIST_W && my >= ly && my < ly + ROWS * ROW_H) {
                int idx = page * ROWS + (int) ((my - ly) / ROW_H);
                if (idx >= 0 && idx < view.size()) {
                    selected = view.get(idx);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Mouse wheel pages the list. (No @Override on purpose: if the signature ever changes, this just becomes inert.) */
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            page = Math.max(0, Math.min(maxPage(), page + (scrollY < 0 ? 1 : -1)));
            fixSelection();
            return true;
        }
        return false;
    }

    /* ------------------------------------------------------------------ helpers */

    private static int rarityColor(String rarity) {
        return switch (rarity == null ? "" : rarity.toLowerCase(Locale.ROOT)) {
            case "common" -> 0xFFFFFFFF;
            case "uncommon" -> 0xFF55FF55;
            case "rare" -> 0xFF6C8CFF;
            case "epic" -> 0xFFC77DFF;
            case "legendary" -> 0xFFFFAA00;
            default -> 0xFFFFFFFF;
        };
    }

    /** 1234 -> 1.2k, 1_500_000 -> 1.50M. */
    static String fmt(double v) {
        double a = Math.abs(v);
        String sign = v < 0 ? "-" : "";
        if (a >= 1_000_000_000) return sign + String.format(Locale.US, "%.2fB", a / 1_000_000_000);
        if (a >= 1_000_000) return sign + String.format(Locale.US, "%.2fM", a / 1_000_000);
        if (a >= 10_000) return sign + String.format(Locale.US, "%.1fk", a / 1_000);
        if (a >= 1_000) return sign + String.format(Locale.US, "%.2fk", a / 1_000);
        return sign + String.format(Locale.US, "%.0f", a);
    }

    private static String trim(String text, int max) {
        return text.length() <= max ? text : text.substring(0, Math.max(0, max - 1)) + "…";
    }
}
