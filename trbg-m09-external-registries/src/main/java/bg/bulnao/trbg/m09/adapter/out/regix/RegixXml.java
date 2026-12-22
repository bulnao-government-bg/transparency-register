package bg.bulnao.trbg.m09.adapter.out.regix;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Малки помощни методи за четене на DOM от RegiX отговорите. Парсингът е
 * НЕ namespace-aware — RegiX връща елементите с default namespace-и, така че
 * четенето по локално име е достатъчно и по-просто от навигация по namespace.
 * XXE защита: DTD и външни entity-та изключени.
 */
final class RegixXml {

    private RegixXml() {
    }

    static Document parse(byte[] xml) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(false);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            return b.parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new IllegalArgumentException("Неразбираем XML от RegiX", e);
        }
    }

    /** Първи наследник (на произволна дълбочина) с това локално име. */
    static Optional<Element> descendant(Node from, String localName) {
        if (from instanceof Element el && localName.equals(local(el))) {
            return Optional.of(el);
        }
        NodeList kids = from.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Optional<Element> hit = descendant(kids.item(i), localName);
            if (hit.isPresent()) {
                return hit;
            }
        }
        return Optional.empty();
    }

    /** Всички наследници (произволна дълбочина) с това локално име, в document order. */
    static List<Element> descendants(Node from, String localName) {
        List<Element> out = new ArrayList<>();
        collect(from, localName, out);
        return out;
    }

    private static void collect(Node from, String localName, List<Element> out) {
        if (from instanceof Element el && localName.equals(local(el))) {
            out.add(el);
        }
        NodeList kids = from.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            collect(kids.item(i), localName, out);
        }
    }

    /** Преки дъщерни елементи с това локално име. */
    static List<Element> children(Element parent, String localName) {
        List<Element> out = new ArrayList<>();
        NodeList kids = parent.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            if (kids.item(i) instanceof Element el && localName.equals(local(el))) {
                out.add(el);
            }
        }
        return out;
    }

    static Optional<Element> child(Element parent, String localName) {
        List<Element> c = children(parent, localName);
        return c.isEmpty() ? Optional.empty() : Optional.of(c.get(0));
    }

    static Optional<Element> firstChildElement(Element parent) {
        NodeList kids = parent.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            if (kids.item(i) instanceof Element el) {
                return Optional.of(el);
            }
        }
        return Optional.empty();
    }

    /** Стойност на атрибута, или {@code null} ако липсва/е празен. */
    static String attr(Element el, String name) {
        String v = el.getAttribute(name);
        return v == null || v.isBlank() ? null : v.trim();
    }

    /** Текст на прекия дъщерен елемент {@code localName}, или {@code null}. */
    static String text(Element parent, String localName) {
        return child(parent, localName).map(e -> {
            String t = e.getTextContent();
            return t == null || t.isBlank() ? null : t.trim();
        }).orElse(null);
    }

    static String text(Element el) {
        if (el == null) {
            return null;
        }
        String t = el.getTextContent();
        return t == null || t.isBlank() ? null : t.trim();
    }

    private static String local(Element el) {
        String n = el.getLocalName();
        if (n != null) {
            return n;
        }
        String tag = el.getTagName();
        int c = tag.indexOf(':');
        return c >= 0 ? tag.substring(c + 1) : tag;
    }

    /** Последните 4 символа на идентификатор — за лог, никога пълния ЕГН/ЕИК. */
    static String maskTail(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return null;
        }
        String t = identifier.trim();
        return t.length() <= 4 ? t : "…" + t.substring(t.length() - 4);
    }

    static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
