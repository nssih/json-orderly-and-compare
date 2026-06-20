package com.json.tool.service;

import com.json.tool.json.*;

import java.util.*;

public class JsonSortService {

    public JsonElement deepSort(JsonElement element) {
        if (element == null || element.isJsonNull() || element.isJsonPrimitive()) {
            return element;
        }
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            TreeMap<String, JsonElement> sorted = new TreeMap<>();
            for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                sorted.put(entry.getKey(), deepSort(entry.getValue()));
            }
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : sorted.entrySet()) {
                result.add(entry.getKey(), entry.getValue());
            }
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray arr = element.getAsJsonArray();
            JsonArray result = new JsonArray();
            for (int i = 0; i < arr.size(); i++) {
                result.add(deepSort(arr.get(i)));
            }
            return result;
        }
        return element;
    }
}
