package me.cloudprint;

import static me.cloudprint.Wire.JSON;

import java.util.ArrayList;
import java.util.function.Predicate;
import tools.jackson.databind.JsonNode;

interface Decoder<T> {
    T decode(JsonNode json);

    default Decoder<T> requiring(Predicate<T> matches) {
        return node -> {
            T value = decode(node);
            if (!matches.test(value)) {
                throw new IllegalArgumentException();
            }
            return value;
        };
    }

    static <T> Decoder<T> model(Class<T> type) {
        return node -> JSON.treeToValue(node, type);
    }

    static <T> Decoder<Page<T>> page(String field, Class<T> type) {
        return page(field, model(type));
    }

    static <T> Decoder<Page<T>> page(String field, Decoder<T> item) {
        return root -> {
            JsonNode array = root.required(field);
            JsonNode cursor = root.required("next_cursor");
            if (!array.isArray() || !(cursor.isNull() || cursor.isString() && !cursor.stringValue().isBlank())) {
                throw new IllegalArgumentException();
            }
            var items = new ArrayList<T>();
            for (JsonNode node : array) {
                items.add(item.decode(node));
            }
            return new Page<>(items, cursor.isNull() ? null : cursor.stringValue());
        };
    }
}
