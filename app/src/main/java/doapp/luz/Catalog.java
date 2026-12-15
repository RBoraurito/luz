package doapp.luz;

import java.util.*;
import org.json.*;

final class Catalog {
    static List<Item> parse(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        JSONArray rows = root.getJSONArray("items");
        if (root.getInt("version") != 1 || rows.length() < 1 || rows.length() > 100)
            throw new JSONException("Versión o tamaño incorrecto");
        List<Item> items = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i=0; i<rows.length(); i++) {
            JSONObject r = rows.getJSONObject(i);
            Item item = new Item(r.getString("group"),r.getString("title"),r.optString("url"),r.optString("text"),"");
            if (item.group.equals("evangelio") || !ids.add(item.id)) throw new JSONException("Ficha no válida o repetida");
            items.add(item);
        }
        return items;
    }
}
