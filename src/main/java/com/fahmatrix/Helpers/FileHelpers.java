package com.fahmatrix.Helpers;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * XML and cell value utilities shared by the importers and exporters.
 */
public class FileHelpers {

    /**
     * Utility method to create secure DocumentBuilderFactory to prevent XXE attacks
     * <br>
     * 
     * @return secure DocumentBuilderFactory
     * @throws ParserConfigurationException for XML document builder configuration
     *                                      issues
     */
    public static DocumentBuilderFactory createSecureDocumentBuilderFactory() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();

        // Prevent XXE attacks
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setExpandEntityReferences(false);
        factory.setFeature("http://javax.xml.XMLConstants/feature/secure-processing", true);

        return factory;
    }

    /**
     * Utility method to create secure TransformerFactory to prevent XXE attacks
     * <br>
     * 
     * @return secure TransformerFactory
     * @throws TransformerException if there is an issue with the transformation
     *                              process.
     */
    public static TransformerFactory createSecureTransformerFactory() throws TransformerException {
        TransformerFactory factory = TransformerFactory.newInstance();

        // Enable secure processing
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);

        // Disable access to external DTDs and stylesheets
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");

        return factory;
    }

    /**
     * Utility method used to parse xml files, used in all parsing proccess as xlsx
     * and ODS files are achives containing data in xml formats
     * <br>
     * 
     * @param stream Input stream for xml file inside archive. Used to get
     *               spreadsheets (excel/ODS)
     *               file configurations and style
     * @return parsed xml document
     * @throws ParserConfigurationException for XML document builder configuration
     *                                      issues
     * @throws SAXException                 for XML parsing errors
     * @throws IOException                  for file and stream operations
     */
    public static Document parseXml(InputStream stream) throws ParserConfigurationException, SAXException, IOException {
        DocumentBuilder builder = FileHelpers.createSecureDocumentBuilderFactory().newDocumentBuilder();
        return builder.parse(stream);
    }

    /**
     * Direct children of an element with one of the given names
     * <br>
     * 
     * @param parent parent element
     * @param names  element names, including the prefix if there is one
     * @return matching child elements in document order
     */
    public static List<Element> childElements(Element parent, String... names) {
        List<Element> children = new ArrayList<>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            for (String name : names) {
                if (name.equals(node.getNodeName())) {
                    children.add((Element) node);
                }
            }
        }
        return children;
    }

    /**
     * NaN and infinity can't be stored in JSON or spreadsheet files
     * <br>
     * 
     * @param value cell value
     * @return true if the value is a NaN or infinite number
     */
    public static boolean isNonFinite(Object value) {
        return (value instanceof Double || value instanceof Float)
                && !Double.isFinite(((Number) value).doubleValue());
    }

    /**
     * Parse an ISO 8601 date
     * <br>
     * 
     * @param value ex: "2024-01-31" or "2024-01-31T10:15:00"
     * @return LocalDate or LocalDateTime, or the same text if it is not a valid date
     */
    public static Object parseIsoDate(String value) {
        try {
            return value.contains("T") ? (Object) LocalDateTime.parse(value) : LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return value;
        }
    }
}
