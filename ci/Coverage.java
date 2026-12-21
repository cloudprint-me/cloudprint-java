import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.w3c.dom.Element;

/** Sum only the report-level LINE counters. Maven checks the minimum for each module. */
final class Coverage {
    public static void main(String[] args) throws Exception {
        var factory = DocumentBuilderFactory.newDefaultInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        var parser = factory.newDocumentBuilder();
        var lines = XPathFactory.newDefaultInstance().newXPath().compile("/report/counter[@type='LINE']");
        long covered = 0;
        long total = 0;
        for (String module : List.of("core", "kotlin")) {
            var file = Path.of(module, "target/site/jacoco/jacoco.xml");
            var counter = (Element) lines.evaluate(parser.parse(file.toFile()), XPathConstants.NODE);
            if (counter == null) {
                throw new IllegalStateException("Missing line coverage in " + file);
            }
            long hits = Long.parseLong(counter.getAttribute("covered"));
            long missed = Long.parseLong(counter.getAttribute("missed"));
            if (hits < 0 || missed < 0 || hits + missed == 0) {
                throw new IllegalStateException("Invalid line counts in " + file);
            }
            covered += hits;
            total += hits + missed;
        }
        System.out.printf(Locale.ROOT, "Line coverage %.2f%% (%d/%d)%n", 100.0 * covered / total, covered, total);
    }
}
