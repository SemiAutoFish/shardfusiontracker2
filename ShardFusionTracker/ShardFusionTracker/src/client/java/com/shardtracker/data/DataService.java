package com.shardtracker.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.shardtracker.core.BazaarSnapshot;
import com.shardtracker.core.FusionData;
import com.shardtracker.core.Opportunity;
import com.shardtracker.core.ProfitEngine;
import com.shardtracker.core.Settings;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Owns all network + background work so the render thread never blocks.
 *
 * <ul>
 *   <li>Fusion recipes: downloaded from the community SkyShards project, cached for 24h.</li>
 *   <li>Bazaar prices: Hypixel's public (no API key) endpoint, refreshed while the screen is open.</li>
 * </ul>
 */
public final class DataService {
    private static final String RECIPES_URL =
            "https://raw.githubusercontent.com/Campionnn/SkyShards/master/public/fusion-data.json";
    private static final String BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar";
    private static final long RECIPE_CACHE_MS = TimeUnit.HOURS.toMillis(24);
    private static final long BAZAAR_REFRESH_MS = TimeUnit.SECONDS.toMillis(60);
    private static final long MANUAL_COOLDOWN_MS = TimeUnit.SECONDS.toMillis(10);

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ShardFusionTracker-worker");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final Path dir = FabricLoader.getInstance().getConfigDir().resolve("shardtracker");
    private final Path recipesFile = dir.resolve("fusion-data.json");
    private final Path settingsFile = dir.resolve("settings.json");

    private final AtomicBoolean bazaarBusy = new AtomicBoolean(false);

    private final Settings settings = new Settings();
    private volatile FusionData data;
    private volatile BazaarSnapshot bazaar;
    private volatile List<Opportunity> results = List.of();
    private volatile long lastBazaarFetch = 0;   // last attempt (throttle)
    private volatile long lastBazaarOk = 0;      // last successful fetch (display)
    private volatile String status = "Starting...";
    private volatile String error = "";

    /* ------------------------------------------------------------------ lifecycle */

    public void start() {
        loadSettings();
        worker.submit(this::loadRecipes);
    }

    /** Called every client tick. Fetches fresh prices while the screen is open. */
    public void tick(boolean screenOpen) {
        if (!screenOpen || data == null) return;
        if (bazaar == null || System.currentTimeMillis() - lastBazaarFetch > BAZAAR_REFRESH_MS) {
            refreshBazaar(false);
        }
    }

    /** @param manual true when the user pressed Refresh (rate-limited more gently than auto refresh). */
    public void refreshBazaar(boolean manual) {
        long age = System.currentTimeMillis() - lastBazaarFetch;
        if (manual && age < MANUAL_COOLDOWN_MS) return;
        if (!bazaarBusy.compareAndSet(false, true)) return;
        lastBazaarFetch = System.currentTimeMillis(); // also throttles retries after a failure
        worker.submit(() -> {
            try {
                status = "Fetching Bazaar prices...";
                Object tree = gson.fromJson(get(BAZAAR_URL), Object.class);
                bazaar = BazaarSnapshot.fromTree(tree);
                lastBazaarOk = System.currentTimeMillis();
                error = "";
                recomputeNow();
            } catch (Exception e) {
                error = "Bazaar refresh failed: " + e.getMessage();
                status = bazaar == null ? "No price data yet" : "Showing last known prices";
            } finally {
                bazaarBusy.set(false);
            }
        });
    }

    /* ------------------------------------------------------------------ settings */

    public Settings settings() {
        return settings;
    }

    /** Call after mutating {@link #settings()}: persists and re-ranks in the background. */
    public void settingsChanged() {
        final Settings snapshot = settings.copy();
        worker.submit(() -> {
            saveSettings(snapshot);
            recomputeNow();
        });
    }

    private void loadSettings() {
        try {
            if (!Files.exists(settingsFile)) return;
            try (Reader r = Files.newBufferedReader(settingsFile)) {
                Settings s = gson.fromJson(r, Settings.class);
                if (s == null) return;
                if (s.buyMode != null) settings.buyMode = s.buyMode;
                if (s.sellMode != null) settings.sellMode = s.sellMode;
                if (s.grouping != null) settings.grouping = s.grouping;
                if (s.sort != null) settings.sort = s.sort;
                if (s.taxIndex >= 0 && s.taxIndex < Settings.TAX_PERCENTS.length) settings.taxIndex = s.taxIndex;
                if (s.minCapIndex >= 0 && s.minCapIndex < Settings.MIN_CAPS.length) settings.minCapIndex = s.minCapIndex;
                settings.profitOnly = s.profitOnly;
            }
        } catch (Exception ignored) {
            // corrupt settings file: fall back to defaults
        }
    }

    private void saveSettings(Settings snapshot) {
        try {
            Files.createDirectories(dir);
            Files.writeString(settingsFile, gson.toJson(snapshot), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // non-fatal
        }
    }

    /* ------------------------------------------------------------------ data loading */

    private void loadRecipes() {
        try {
            Files.createDirectories(dir);
            boolean fresh = Files.exists(recipesFile)
                    && System.currentTimeMillis() - Files.getLastModifiedTime(recipesFile).toMillis() < RECIPE_CACHE_MS;
            if (!fresh) {
                status = "Downloading fusion recipes...";
                try {
                    String body = get(RECIPES_URL);
                    Path tmp = recipesFile.resolveSibling("fusion-data.json.tmp");
                    Files.writeString(tmp, body, StandardCharsets.UTF_8);
                    Files.move(tmp, recipesFile, StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception e) {
                    if (!Files.exists(recipesFile)) throw e; // nothing cached to fall back on
                    error = "Recipe download failed, using cached copy: " + e.getMessage();
                }
            }
            status = "Parsing fusion recipes...";
            try (Reader r = Files.newBufferedReader(recipesFile)) {
                data = FusionData.fromTree(gson.fromJson(r, Object.class));
            }
            status = "Recipes loaded (" + data.recipes.size() + "). Open the screen to fetch prices.";
            recomputeNow();
        } catch (Exception e) {
            error = "Could not load fusion recipes: " + e.getMessage();
            status = "Recipe data unavailable";
        }
    }

    /** Runs on the worker thread. */
    private void recomputeNow() {
        FusionData d = data;
        BazaarSnapshot b = bazaar;
        if (d == null || b == null) return;
        try {
            results = ProfitEngine.compute(d, b, settings.copy());
            status = "OK";
        } catch (Exception e) {
            error = "Pricing failed: " + e.getMessage();
        }
    }

    private String get(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "ShardFusionTracker/1.0 (Minecraft client mod)")
                .GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() / 100 != 2) throw new IOException("HTTP " + res.statusCode());
        return res.body();
    }

    /* ------------------------------------------------------------------ read side (render thread) */

    public List<Opportunity> results() { return results; }
    public String status() { return status; }
    public String error() { return error; }
    public boolean ready() { return data != null && bazaar != null; }
    public int recipeCount() { return data == null ? 0 : data.recipes.size(); }
    public long secondsSincePrices() { return lastBazaarOk == 0 ? -1 : (System.currentTimeMillis() - lastBazaarOk) / 1000; }
}
