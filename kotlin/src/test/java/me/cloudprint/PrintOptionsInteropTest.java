package me.cloudprint;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import kotlin.Unit;
import org.junit.jupiter.api.Test;

class PrintOptionsInteropTest {
    @Test
    void kotlinBuilderSnapshotsTheSettingsUsedByTheJavaClient() {
        var saved = new AtomicReference<PrintOptions.Builder>();
        var settings = CloudPrintCoroutines.printOptions(builder -> {
            saved.set(builder);
            builder.copies(2).intent(PrintIntent.SHIPPING_LABEL);
            return Unit.INSTANCE;
        });

        saved.get().copies(3);
        var fields = new HashMap<String, Object>();
        settings.apply(fields);
        assertEquals(Map.of("copies", 2, "intent", PrintIntent.SHIPPING_LABEL), fields);
    }
}
