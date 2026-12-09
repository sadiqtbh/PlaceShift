package com.sadiqtbh.anywhere;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Favorites and history, stored on the device only. */
public final class Store {
    private Store() {}

    public static final String FAVORITES = "favorites";
    public static final String HISTORY = "history";
    private static final int MAX_HISTORY = 40;

    public static class Item {
        public String name;
        public String type; // "spot" or "route"
        public List<double[]> pts = new ArrayList<>();
        public long time;

        public boolean isRoute() { return "route".equals(type); }
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("anywhere_store", Context.MODE_PRIVATE);
    }

    public static List<Item> load(Context c, String key) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString(key, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Item it = new Item();
                it.name = o.optString("name");
                it.type = o.optString("type", "spot");
                it.time = o.optLong("time");
                JSONArray p = o.getJSONArray("pts");
                for (int j = 0; j < p.length(); j++) {
                    JSONArray ll = p.getJSONArray(j);
                    it.pts.add(new double[]{ll.getDouble(0), ll.getDouble(1)});
                }
                out.add(it);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public static void save(Context c, String key, List<Item> items) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : items) {
                JSONObject o = new JSONObject();
                o.put("name", it.name);
                o.put("type", it.type);
                o.put("time", it.time);
                JSONArray p = new JSONArray();
                for (double[] ll : it.pts) {
                    JSONArray a = new JSONArray();
                    a.put(ll[0]);
                    a.put(ll[1]);
                    p.put(a);
                }
                o.put("pts", p);
                arr.put(o);
            }
            sp(c).edit().putString(key, arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    public static Item make(String name, List<double[]> pts) {
        Item it = new Item();
        it.name = name;
        it.type = pts.size() > 1 ? "route" : "spot";
        it.pts = new ArrayList<>(pts);
        it.time = System.currentTimeMillis();
        return it;
    }

    public static void add(Context c, String key, Item item) {
        List<Item> list = load(c, key);
        if (HISTORY.equals(key)) {
            for (int i = list.size() - 1; i >= 0; i--) {
                if (same(list.get(i), item)) list.remove(i);
            }
        }
        list.add(0, item);
        while (HISTORY.equals(key) && list.size() > MAX_HISTORY) list.remove(list.size() - 1);
        save(c, key, list);
    }

    public static void remove(Context c, String key, int index) {
        List<Item> list = load(c, key);
        if (index >= 0 && index < list.size()) list.remove(index);
        save(c, key, list);
    }

    private static boolean same(Item a, Item b) {
        if (a.pts.size() != b.pts.size()) return false;
        for (int i = 0; i < a.pts.size(); i++) {
            if (Math.abs(a.pts.get(i)[0] - b.pts.get(i)[0]) > 1e-6
                    || Math.abs(a.pts.get(i)[1] - b.pts.get(i)[1]) > 1e-6) return false;
        }
        return true;
    }
}
