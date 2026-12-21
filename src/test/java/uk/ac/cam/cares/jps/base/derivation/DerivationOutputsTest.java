package uk.ac.cam.cares.jps.base.derivation;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.XSD;
import org.eclipse.rdf4j.sparqlbuilder.graphpattern.TriplePattern;
import org.eclipse.rdf4j.sparqlbuilder.rdf.Rdf;
import org.json.JSONObject;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import uk.ac.cam.cares.jps.base.exception.JPSRuntimeException;

public class DerivationOutputsTest {
    @Test
    public void testConstructor() {
        DerivationOutputs devOutputs = new DerivationOutputs();
        Assertions.assertTrue(devOutputs.getNewDerivedIRI().isEmpty());
        Assertions.assertTrue(devOutputs.getNewOutputsAndRdfTypeMap().isEmpty());
        Assertions.assertTrue(devOutputs.getNewEntitiesJsonMap().isEmpty());
        Assertions.assertTrue(devOutputs.getOutputTriples().isEmpty());
        Assertions.assertEquals("", devOutputs.getThisDerivation());
        Assertions.assertEquals(0, devOutputs.getRetrievedInputsAt());
    }

    @Test
    public void testGetSetThisDerivation() {
        String derivation = "http://" + UUID.randomUUID().toString();
        DerivationOutputs devOutputs = new DerivationOutputs();
        devOutputs.setThisDerivation(derivation);

        Assertions.assertEquals(derivation, devOutputs.getThisDerivation());
    }

    @Test
    public void testGetSetRetrievedInputsAt() {
        long timestamp = Instant.now().getEpochSecond();
        DerivationOutputs devOutputs = new DerivationOutputs();
        devOutputs.setRetrievedInputsAt(timestamp);

        Assertions.assertEquals(timestamp, devOutputs.getRetrievedInputsAt());
    }

    @Test
    public void testSetOldEntitiesMapRejectsNonStringValues() {
        JSONObject oldEntitiesRdfType = new JSONObject();
        oldEntitiesRdfType.put("http://key", new JSONObject().put("http://key2", "http://value"));
        DerivationOutputs devOutputs = new DerivationOutputs();
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devOutputs.setOldEntitiesMap(oldEntitiesRdfType));
        Assertions.assertTrue(e.getMessage()
                .contains(DerivationOutputs.OLD_ENTITIES_MAP_ERROR + oldEntitiesRdfType.toString()));
    }

    @Test
    public void testSetOldEntitiesDownstreamDerivationMapRejectsInvalidValues() {
        JSONObject oldEntitiesDownstreamDerivation = new JSONObject();
        oldEntitiesDownstreamDerivation.put("http://key", new JSONObject().put("http://key2", "http://value"));
        DerivationOutputs devOutputs = new DerivationOutputs();
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devOutputs.setOldEntitiesDownstreamDerivationMap(oldEntitiesDownstreamDerivation));
        Assertions.assertTrue(e.getMessage()
                .contains(DerivationOutputs.OLD_ENTITIES_DOWNSTREAM_DERIVATION_MAP_ERROR
                        + oldEntitiesDownstreamDerivation.toString()));
    }

    @Test
    public void testCreateNewEntity_CreateNewEntityWithBaseUrl_GetNewDerivedIRI_GetNewEntitiesJsonMap() {
        DerivationOutputs devOutputs = new DerivationOutputs();

        String rdfType1 = "http://" + UUID.randomUUID().toString();
        String rdfType2 = "http://" + UUID.randomUUID().toString();
        String rdfType3 = "http://" + UUID.randomUUID().toString();
        String iri1_1 = "http://" + UUID.randomUUID().toString();
        String iri1_2 = "http://" + UUID.randomUUID().toString();
        String iri2_1 = "http://" + UUID.randomUUID().toString();
        String iri2_2 = "http://" + UUID.randomUUID().toString();
        String iri2_3 = "http://" + UUID.randomUUID().toString();
        String iri3_1 = "http://" + UUID.randomUUID().toString();

        devOutputs.createNewEntity("<" + iri1_1, rdfType1);
        devOutputs.createNewEntity(iri1_2, "<" + rdfType1);
        devOutputs.createNewEntity("<" + iri2_1 + ">", rdfType2);
        devOutputs.createNewEntity(iri2_2, rdfType2 + ">");
        devOutputs.createNewEntity(iri2_3 + ">", rdfType2 + ">");
        devOutputs.createNewEntity("<" + iri3_1 + ">", "<" + rdfType3 + ">");
        devOutputs.createNewEntity(iri3_1, rdfType3); // add duplicate entry on purpose

        // also add triples with createNewEntityWithBaseUrl
        String baseUrl = "http://" + UUID.randomUUID().toString();
        String rdfTypeClz = UUID.randomUUID().toString();
        String prefix1 = "http://prefix1/"; // try ends with "/"
        String prefix2 = "http://prefix2#"; // try ends with "#"
        String iri_new_1_1 = devOutputs.createNewEntityWithBaseUrl(baseUrl, prefix1 + rdfTypeClz);
        String iri_new_1_2 = devOutputs.createNewEntityWithBaseUrl(baseUrl, prefix1 + rdfTypeClz);
        String iri_new_2_1 = devOutputs.createNewEntityWithBaseUrl(baseUrl, prefix2 + rdfTypeClz);
        String iri_new_2_2 = devOutputs.createNewEntityWithBaseUrl(baseUrl, prefix2 + rdfTypeClz);
        String iri_new_2_3 = devOutputs.createNewEntityWithBaseUrl(baseUrl, prefix2 + rdfTypeClz);
        // should throw an error if the provided rdf:type ends with "/" and nothing will
        // be added
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devOutputs.createNewEntityWithBaseUrl(baseUrl, prefix1 + rdfTypeClz + "/"));
        Assertions.assertTrue(e.getMessage()
                .contains(DerivationOutputs.INVALID_IRI_FOR_GET_CLASS_NAME_ERROR));
        // same error should be thrown for rdf:type ending with "#"
        e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devOutputs.createNewEntityWithBaseUrl(baseUrl, prefix1 + rdfTypeClz + "#"));
        Assertions.assertTrue(e.getMessage()
                .contains(DerivationOutputs.INVALID_IRI_FOR_GET_CLASS_NAME_ERROR));

        List<TriplePattern> triples = devOutputs.getOutputTriples();

        // there are 11 triples in total
        Assertions.assertEquals(11, triples.size());
        Assertions.assertEquals(formulateTripleString(iri1_1, RDF.TYPE.toString(), rdfType1),
                triples.get(0).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri1_2, RDF.TYPE.toString(), rdfType1),
                triples.get(1).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri2_1, RDF.TYPE.toString(), rdfType2),
                triples.get(2).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri2_2, RDF.TYPE.toString(), rdfType2),
                triples.get(3).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri2_3, RDF.TYPE.toString(), rdfType2),
                triples.get(4).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri3_1, RDF.TYPE.toString(), rdfType3),
                triples.get(5).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri_new_1_1, RDF.TYPE.toString(), prefix1 + rdfTypeClz),
                triples.get(6).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri_new_1_2, RDF.TYPE.toString(), prefix1 + rdfTypeClz),
                triples.get(7).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri_new_2_1, RDF.TYPE.toString(), prefix2 + rdfTypeClz),
                triples.get(8).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri_new_2_2, RDF.TYPE.toString(), prefix2 + rdfTypeClz),
                triples.get(9).getQueryString());
        Assertions.assertEquals(formulateTripleString(iri_new_2_3, RDF.TYPE.toString(), prefix2 + rdfTypeClz),
                triples.get(10).getQueryString());

        // test getNewDerivedIRI
        List<String> allInstances = Arrays.asList(iri1_1, iri1_2, iri2_1, iri2_2, iri2_3, iri3_1, iri_new_1_1,
                iri_new_1_2, iri_new_2_1, iri_new_2_2, iri_new_2_3);
        Assertions.assertTrue(equalLists(allInstances, devOutputs.getNewDerivedIRI()));

        Map<String, String> iriRdfTypeMap = new HashMap<>();
        iriRdfTypeMap.put(iri1_1, rdfType1);
        iriRdfTypeMap.put(iri1_2, rdfType1);
        iriRdfTypeMap.put(iri2_1, rdfType2);
        iriRdfTypeMap.put(iri2_2, rdfType2);
        iriRdfTypeMap.put(iri2_3, rdfType2);
        iriRdfTypeMap.put(iri3_1, rdfType3);
        iriRdfTypeMap.put(iri_new_1_1, prefix1 + rdfTypeClz);
        iriRdfTypeMap.put(iri_new_1_2, prefix1 + rdfTypeClz);
        iriRdfTypeMap.put(iri_new_2_1, prefix2 + rdfTypeClz);
        iriRdfTypeMap.put(iri_new_2_2, prefix2 + rdfTypeClz);
        iriRdfTypeMap.put(iri_new_2_3, prefix2 + rdfTypeClz);
        Assertions.assertEquals(iriRdfTypeMap, devOutputs.getNewOutputsAndRdfTypeMap());

        // test getNewEntitiesJsonMap
        JSONObject newEntitiesJson = devOutputs.getNewEntitiesJsonMap();
        allInstances.stream()
                .forEach(iri -> Assertions.assertEquals(iriRdfTypeMap.get(iri), newEntitiesJson.getString(iri)));
    }

    @Test
    public void testGetAddTripleAndLiteral() {
        DerivationOutputs devOutputs = new DerivationOutputs();

        // prepare the triples
        // IRI referent as object
        String s0 = "http://" + UUID.randomUUID().toString();
        String p0 = "http://" + UUID.randomUUID().toString();
        String o0 = UUID.randomUUID().toString();

        String s1 = "http://" + UUID.randomUUID().toString();
        String p1 = "http://" + UUID.randomUUID().toString();
        String o1 = "http://" + UUID.randomUUID().toString();

        String s2 = "http://" + UUID.randomUUID().toString();
        String p2 = "http://" + UUID.randomUUID().toString();
        String o2 = "ftp://" + UUID.randomUUID().toString();

        String s3 = "http://" + UUID.randomUUID().toString();
        String p3 = "http://" + UUID.randomUUID().toString();
        String o3 = "file://" + UUID.randomUUID().toString();

        // literal value as object
        String s4 = "http://" + UUID.randomUUID().toString();
        String p4 = "http://" + UUID.randomUUID().toString();
        String o4 = UUID.randomUUID().toString();

        String s5 = "http://" + UUID.randomUUID().toString();
        String p5 = "http://" + UUID.randomUUID().toString();
        long o5 = Instant.now().getEpochSecond();

        String s6 = "http://" + UUID.randomUUID().toString();
        String p6 = "http://" + UUID.randomUUID().toString();
        int o6 = 0;

        String s7 = "http://" + UUID.randomUUID().toString();
        String p7 = "http://" + UUID.randomUUID().toString();
        boolean o7 = true;

        String s8 = "http://" + UUID.randomUUID().toString();
        String p8 = "http://" + UUID.randomUUID().toString();
        boolean o8 = false;

        String s9 = "http://" + UUID.randomUUID().toString();
        String p9 = "http://" + UUID.randomUUID().toString();
        String o9 = "48.13188#11.54965#1379714400";
        String dataType = "http://www.bigdata.com/rdf/geospatial/literals/v1#lat-lon-time";

        String s10 = "http://" + UUID.randomUUID().toString();
        String p10 = "http://" + UUID.randomUUID().toString();
        String o10 = "this is a string with space"; // test string with space are correctly handled when adding as
                                                    // literal

        // add literal numbers, including special cases
        String s11 = "http://" + UUID.randomUUID().toString();
        String p11 = "http://" + UUID.randomUUID().toString();
        Double o11 = Double.NaN; // test NaN

        String s12 = "http://" + UUID.randomUUID().toString();
        String p12 = "http://" + UUID.randomUUID().toString();
        Double o12 = Double.POSITIVE_INFINITY; // test positive infinity INF

        String s13 = "http://" + UUID.randomUUID().toString();
        String p13 = "http://" + UUID.randomUUID().toString();
        Double o13 = Double.NEGATIVE_INFINITY; // test negative infinity -INF

        String s14 = "http://" + UUID.randomUUID().toString();
        String p14 = "http://" + UUID.randomUUID().toString();
        Double o14 = 2.3; // test a normal number

        // addTriple(List<TriplePattern>) is tested automatically
        devOutputs.addTriple(Rdf.iri(s0).has(Rdf.iri(p0), Rdf.iri(o0)));
        devOutputs.addTriple("<" + s1, p1 + ">", o1);
        devOutputs.addTriple(s2, "<" + p2, o2 + ">");
        devOutputs.addTriple(s3, "<" + p3, o3 + ">");

        // addLiteral
        devOutputs.addLiteral(s4, "<" + p4 + ">", o4);
        devOutputs.addLiteral(s5 + ">", p5, o5);
        devOutputs.addLiteral("<" + s6 + ">", "<" + p6 + ">", o6);
        devOutputs.addLiteral("<" + s7 + ">", "<" + p7 + ">", o7);
        devOutputs.addLiteral(s8 + ">", "<" + p8 + ">", o8);
        devOutputs.addLiteral(s9, p9, o9, dataType);
        devOutputs.addLiteral(s10, p10, o10);
        devOutputs.addLiteral(s11, p11, o11);
        devOutputs.addLiteral(s12, p12, o12);
        devOutputs.addLiteral(s13, p13, o13);
        devOutputs.addLiteral(s14, p14, o14);

        List<TriplePattern> triples = devOutputs.getOutputTriples();
        // the amount of triples added must be correct, also the content must be correct
        Assertions.assertEquals(15, triples.size());
        Assertions.assertEquals(formulateTripleString(s0, p0, o0), triples.get(0).getQueryString());
        Assertions.assertEquals(formulateTripleString(s1, p1, o1), triples.get(1).getQueryString());
        Assertions.assertEquals(formulateTripleString(s2, p2, o2), triples.get(2).getQueryString());
        Assertions.assertEquals(formulateTripleString(s3, p3, o3), triples.get(3).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s4, p4, o4), triples.get(4).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s5, p5, o5), triples.get(5).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s6, p6, o6), triples.get(6).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s7, p7, o7), triples.get(7).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s8, p8, o8), triples.get(8).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s9, p9, o9, dataType), triples.get(9).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s10, p10, o10), triples.get(10).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s11, p11, o11), triples.get(11).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s12, p12, o12), triples.get(12).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s13, p13, o13), triples.get(13).getQueryString());
        Assertions.assertEquals(formulateLiteralTripleString(s14, p14, o14), triples.get(14).getQueryString());

        // now we add triples/literals that with invalid IRIs
        // should throw an error
        String sInvalidIRI = "http://" + "this string contains space therefore invalid" + UUID.randomUUID().toString();
        String pInvalidIRI = "http://" + "this string contains space therefore invalid" + UUID.randomUUID().toString();
        String oInvalidIRI = "http://" + "this string contains space therefore invalid" + UUID.randomUUID().toString();
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devOutputs.addTriple(sInvalidIRI, pInvalidIRI, oInvalidIRI));
        Assertions.assertTrue(e.getMessage()
                .contains(DerivationOutputs.INVALID_IRI_FOR_ADDING_TRIPLE));
        e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devOutputs.addLiteral(sInvalidIRI, pInvalidIRI, oInvalidIRI));
        Assertions.assertTrue(e.getMessage()
                .contains(DerivationOutputs.INVALID_IRI_FOR_ADDING_LITERAL));

        // if the subject and preficate are valid, then it should be able to be added as
        // literal even the object is not valid IRI
        devOutputs.addLiteral(sInvalidIRI.replace(" ", ""), pInvalidIRI.replace(" ", ""), oInvalidIRI);
    }

    ///////////////////////////////////////////////////////
    // Below are utility functions to reduce code-duplication //
    ///////////////////////////////////////////////////////

    public boolean equalLists(List<String> a, List<String> b) {
        if (a == null && b == null) {
            return true;
        }
        if ((a == null && b != null) || (a != null && b == null) || (a.size() != b.size())) {
            return false;
        }
        Collections.sort(a);
        Collections.sort(b);
        return a.equals(b);
    }

    public String formulateTripleString(String s, String p, String o) {
        return "<" + s + "> <" + p + "> <" + o + "> .";
    }

    public String formulateLiteralTripleString(String s, String p, Object o) {
        if (o instanceof String) {
            return "<" + s + "> <" + p + "> \"" + o + "\" .";
        } else if (o instanceof Number) {
            if (o instanceof Double) {
                if (((Double) o).isInfinite()) {
                    if (((Double) o) > 0) {
                        return "<" + s + "> <" + p + "> \"Infinity\"^^<" + XSD.DOUBLE.toString() + "> .";
                    } else {
                        return "<" + s + "> <" + p + "> \"-Infinity\"^^<" + XSD.DOUBLE.toString() + "> .";
                    }
                } else if (((Double) o).isNaN()) {
                    return "<" + s + "> <" + p + "> \"NaN\"^^<" + XSD.DOUBLE.toString() + "> .";
                } else {
                    return "<" + s + "> <" + p + "> " + o + " .";
                }
            } else {
                return "<" + s + "> <" + p + "> " + o + " .";
            }
        } else if (o instanceof Boolean) {
            return "<" + s + "> <" + p + "> " + String.valueOf(o) + " .";
        } else {
            return null;
        }
    }

    public String formulateLiteralTripleString(String s, String p, String o, String dataType) {
        return "<" + s + "> <" + p + "> \"" + o + "\"^^<" + dataType + "> .";
    }
}
