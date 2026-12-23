package ma.talenthub.offers.web;

import java.io.StringWriter;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/**
 * Flux XML des offres, au format attendu par la plupart des agrégateurs d'emploi ({@code <source>}
 * puis un {@code <job>} par offre).
 */
final class FeedXml {

    private static final DateTimeFormatter DATE = DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC);

    private FeedXml() {
    }

    static String write(FeedController.Feed feed) {
        StringWriter out = new StringWriter();
        try {
            XMLStreamWriter xml = XMLOutputFactory.newFactory().createXMLStreamWriter(out);
            xml.writeStartDocument("UTF-8", "1.0");
            xml.writeStartElement("source");
            element(xml, "publisher", feed.company().name());
            element(xml, "publisherurl", feed.company().url());
            element(xml, "lastBuildDate", DATE.format(feed.generatedAt()));
            for (FeedController.FeedOffer offer : feed.offers()) {
                job(xml, feed.company().name(), offer);
            }
            xml.writeEndElement();
            xml.writeEndDocument();
            xml.close();
        } catch (XMLStreamException e) {
            throw new IllegalStateException("Flux XML impossible à écrire", e);
        }
        return out.toString();
    }

    private static void job(XMLStreamWriter xml, String company, FeedController.FeedOffer offer)
            throws XMLStreamException {
        PublicOffers.Detail detail = offer.details();
        xml.writeStartElement("job");
        element(xml, "title", detail.title());
        element(xml, "date", detail.publishedAt() == null ? null : DATE.format(detail.publishedAt()));
        element(xml, "referencenumber", offer.reference());
        element(xml, "url", offer.url());
        element(xml, "company", company);
        element(xml, "city", detail.city());
        element(xml, "country", detail.country());
        element(xml, "category", detail.department());
        element(xml, "jobtype", detail.contractType().name());
        element(xml, "remotetype", detail.workMode().name());
        element(xml, "experience", Integer.toString(detail.minExperienceYears()));
        element(xml, "education", detail.educationLevel().name());
        element(xml, "skills", String.join(", ", detail.skills()));
        element(xml, "languages", detail.requiredLanguages().stream()
                .map(language -> language.code() + " " + language.level().name())
                .collect(Collectors.joining(", ")));
        PublicOffers.Salary salary = detail.salary();
        if (salary != null) {
            String range = salary.min() != null && salary.max() != null ? salary.min() + " - " + salary.max()
                    : String.valueOf(salary.min() != null ? salary.min() : salary.max());
            element(xml, "salary", range + " " + salary.currency() + " / " + salary.period().name());
        }
        element(xml, "expirationdate", detail.closesOn() == null ? null : detail.closesOn().toString());
        element(xml, "description", detail.description());
        xml.writeEndElement();
    }

    private static void element(XMLStreamWriter xml, String name, String value) throws XMLStreamException {
        if (value == null || value.isEmpty()) {
            return;
        }
        xml.writeStartElement(name);
        xml.writeCharacters(clean(value));
        xml.writeEndElement();
    }

    /** XML 1.0 interdit la plupart des caractères de contrôle : un texte collé peut en contenir. */
    static String clean(String value) {
        StringBuilder out = new StringBuilder(value.length());
        value.codePoints()
                .filter(c -> c == '\t' || c == '\n' || c == '\r' || (c >= 0x20 && c <= 0xD7FF)
                        || (c >= 0xE000 && c <= 0xFFFD) || c >= 0x10000)
                .forEach(out::appendCodePoint);
        return out.toString();
    }
}
