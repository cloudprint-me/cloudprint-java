package me.cloudprint;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable print settings. Omitted values use the server defaults. All dimensions are in millimetres. */
public final class PrintOptions {
    private final Map<String, Object> values;

    private PrintOptions(Builder builder) {
        values = new LinkedHashMap<>(builder.values);
    }

    /** Starts with server defaults. */
    public static Builder builder() {
        return new Builder();
    }

    void apply(Map<String, Object> target) {
        target.putAll(values);
    }

    /** Mutable options for a single print configuration. */
    public static final class Builder {
        private final Map<String, Object> values = new LinkedHashMap<>();

        private Builder() {}

        /** Number of copies, from 1 to 99. */
        public Builder copies(int count) {
            if (count < 1 || count > 99) {
                throw new IllegalArgumentException("Expected 1–99 copies");
            }
            values.put("copies", count);
            return this;
        }

        /** Intended use, such as a shipping label. */
        public Builder intent(PrintIntent value) {
            values.put("intent", Objects.requireNonNull(value));
            return this;
        }

        /** Color preference. */
        public Builder colorMode(ColorMode value) {
            values.put("color_mode", Objects.requireNonNull(value));
            return this;
        }

        /** One-sided or two-sided printing. */
        public Builder duplexMode(DuplexMode value) {
            values.put("duplex_mode", Objects.requireNonNull(value));
            return this;
        }

        /** Media width and height in millimetres, each from 1 to 2000. */
        public Builder mediaMm(double width, double height) {
            BigDecimal w = mm(width, 1);
            BigDecimal h = mm(height, 1);
            values.put("media_width_mm", w);
            values.put("media_height_mm", h);
            return this;
        }

        /** Resolution from 72 to 2400 dots per inch. */
        public Builder dpi(int value) {
            if (value < 72 || value > 2400) {
                throw new IllegalArgumentException("Expected 72–2400 dpi");
            }
            values.put("dpi", value);
            return this;
        }

        /** Scaling policy. */
        public Builder scaleMode(ScaleMode value) {
            values.put("scale_mode", Objects.requireNonNull(value));
            return this;
        }

        /** Page orientation. */
        public Builder orientation(Orientation value) {
            values.put("orientation", Objects.requireNonNull(value));
            return this;
        }

        /** Signed horizontal and vertical offsets in millimetres. */
        public Builder offsetsMm(double x, double y) {
            BigDecimal horizontal = mm(x, -2000);
            BigDecimal vertical = mm(y, -2000);
            values.put("offset_x_mm", horizontal);
            values.put("offset_y_mm", vertical);
            return this;
        }

        /** Nonnegative margins in clockwise order, starting at the top. */
        public Builder marginsMm(double top, double right, double bottom, double left) {
            var margins = new BigDecimal[]{mm(top, 0), mm(right, 0), mm(bottom, 0), mm(left, 0)};
            values.put("margin_top_mm", margins[0]);
            values.put("margin_right_mm", margins[1]);
            values.put("margin_bottom_mm", margins[2]);
            values.put("margin_left_mm", margins[3]);
            return this;
        }

        private static BigDecimal mm(double value, int minimum) {
            if (!Double.isFinite(value) || value < minimum || value > 2000) {
                throw new IllegalArgumentException("Expected " + minimum + " to 2000 mm");
            }
            return BigDecimal.valueOf(value);
        }

        /** Captures the current settings. */
        public PrintOptions build() {
            return new PrintOptions(this);
        }
    }
}
