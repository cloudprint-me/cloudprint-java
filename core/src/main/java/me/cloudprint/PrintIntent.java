package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint print intent. */
public enum PrintIntent {
    @JsonProperty("document") DOCUMENT,
    @JsonProperty("shipping_label") SHIPPING_LABEL,
    @JsonProperty("product_label") PRODUCT_LABEL,
    @JsonProperty("invoice") INVOICE,
    @JsonProperty("packing_slip") PACKING_SLIP,
    @JsonProperty("a4_document") A4_DOCUMENT,
    @JsonProperty("receipt") RECEIPT
}
