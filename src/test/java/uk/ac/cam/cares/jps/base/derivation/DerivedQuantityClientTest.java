package uk.ac.cam.cares.jps.base.derivation;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.ResIterator;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.eclipse.rdf4j.sparqlbuilder.graphpattern.TriplePattern;
import org.eclipse.rdf4j.sparqlbuilder.rdf.Rdf;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import uk.ac.cam.cares.jps.base.exception.JPSRuntimeException;
import uk.ac.cam.cares.jps.base.query.RemoteStoreClient;

/**
 * integration tests for updateAllSyncDerivations is provided at
 * TheWorldAvater/Agents/DerivationExample
 * 
 * integration tests for updateMixedAsyncDerivation, updatePureSyncDerivations,
 * and unifiedUpdateDerivation is provided at
 * TheWorldAvater/Agents/DerivationAsynExample
 * 
 * unit tests for getAgentUrl, getDerivationsOf, getStatusType,
 * getNewDerivedIRI, getDerivations(String agentIRI),
 * getDerivationsAndStatusType, updateStatusAtJobCompletion,
 * checkImmediateUpstreamDerivation (wrapper function of method
 * getUpstreamDerivationsNeedUpdate in DerivationSparql) are provided in
 * DerivedQuantitySparqlTest.java
 * 
 * @author Kok Foong Lee
 * @author Jiaru Bai
 *
 */
public class DerivedQuantityClientTest {
    private MockDevStoreClient mockClient;
    private DerivationClient devClient;
    private final String derivationInstanceBaseURL = "http://derivationclient/test/";
    private String entity1 = "http://entity1";
    private String entity2 = "http://entity2";
    private List<String> entities = Arrays.asList(entity1, entity2);
    private String input1 = "http://input1";
    private String input2 = "http://input2";
    private List<String> inputs = Arrays.asList(input1, input2);
    private String derivedAgentIRI = "http://derivedagent1";
    private String derivedAgentURL = "http://localhost:8080/derivedagent1";
    private String derivedAgentIRI2 = "http://derivedagent2";
    private String derivedAgentURL2 = "http://localhost:8080/derivedagent2";
    private String derivedAgentIRI3 = "http://derivedagent3";
    private String derivedAgentURL3 = "http://localhost:8080/derivedagent3";
    private String derivedAgentIRI4 = "http://derivedagent4";
    private String derivedAgentURL4 = "http://localhost:8080/derivedagent4";

    private String entity3 = "http://entity3";
    private String entity4 = "http://entity4";
    private String entity5 = "http://entity5";
    private String p_time = "http://www.w3.org/2006/time#";
    private String input1RdfType = createDummyRdfType(input1);
    private String input2RdfType = createDummyRdfType(input2);
    private String input1ParentRdfType = "http://input1/parent_rdftype";
    private String input2ParentRdfType = "http://input2/parent_rdftype";
    private List<String> allInstances = Arrays.asList(input1, input2, entity1, entity2, entity3, entity4, entity5);
    private Map<String, List<String>> allowedExistingInputsMap = new HashMap<String, List<String>>() {
        {
            put(derivedAgentIRI2, Arrays.asList(entity1, entity2));
            put(derivedAgentIRI3, Arrays.asList(entity2, entity3));
            put(derivedAgentIRI4, Arrays.asList(entity4));
        }
    };

    @BeforeEach
    public void initialiseSparqlClient() {
        Model kb = ModelFactory.createDefaultModel();
        mockClient = new MockDevStoreClient(kb);
        devClient = new DerivationClient(mockClient, derivationInstanceBaseURL);
    }

    @AfterEach
    public void closeKnowledgeBase() {
        mockClient.closeKnowledgeBase();
    }

    @Test
    public void testConstructor() throws NoSuchFieldException, IllegalArgumentException, IllegalAccessException {
        RemoteStoreClient kbClient = new RemoteStoreClient();
        DerivationClient client = new DerivationClient(kbClient, derivationInstanceBaseURL);
        // Retrieve the value of the private field 'kbClient' of the client
        Field kbc = client.getClass().getDeclaredField("kbClient");
        kbc.setAccessible(true);
        RemoteStoreClient kbcl = (RemoteStoreClient) kbc.get(client);
        // Test whether kbClients are the same
        Assertions.assertSame(kbcl, kbClient);
    }

    @Test
    public void testCreateDerivedQuantity() {
        String createdDerived = devClient.createDerivation(entities, derivedAgentIRI, inputs);
        Model testKG = mockClient.getKnowledgeBase();
        Resource devIndividual = testKG.getResource(createdDerived);
        Assertions.assertNotNull(devIndividual);
        Assertions.assertEquals(DerivationSparql.derivednamespace + "Derivation",
                devIndividual.getPropertyResourceValue(RDF.type).getURI());

        // check that each entity is connected to the derived instance
        for (String entity : entities) {
            Assertions.assertTrue(testKG.contains(testKG.getResource(entity),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    devIndividual));
        }

        // checks for agent
        Assertions.assertTrue(testKG.contains(devIndividual,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI)));

        // checks for inputs
        for (String input : inputs) {
            Assertions.assertTrue(testKG.contains(devIndividual,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }

        // an instance cannot be part of two derived quantities
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devClient.createDerivation(entities, derivedAgentIRI3, inputs));
        Assertions.assertTrue(e.getMessage().contains("part of another derivation"));
    }

    @Test
    public void testCreateDerivedQuantityWithTimeSeries() {
        String createdDerived = devClient.createDerivationWithTimeSeries(Arrays.asList(entity1), derivedAgentIRI,
                inputs);
        Model testKG = mockClient.getKnowledgeBase();
        Resource devIndividual = testKG.getResource(createdDerived);
        Assertions.assertTrue(testKG.containsResource(devIndividual));
        Assertions.assertEquals(DerivationSparql.derivednamespace + "DerivationWithTimeSeries",
                devIndividual.getPropertyResourceValue(RDF.type).getURI());

        // check that entity is connected to the derived instance
        Assertions.assertTrue(testKG.contains(testKG.getResource(entity1),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                devIndividual));

        // checks for agent
        Assertions.assertTrue(testKG.contains(devIndividual,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI)));

        // checks for inputs
        for (String input : inputs) {
            Assertions.assertTrue(testKG.contains(devIndividual,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }

        // an instance cannot be part of two derived quantities
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient
                .createDerivationWithTimeSeries(Arrays.asList(entity1), derivedAgentIRI3, inputs));
        Assertions.assertTrue(e.getMessage().contains("part of another derivation"));
    }

    @Test
    public void testCreateAsyncDerivationForUpdate() {
        boolean forUpdate = true;
        String createdDerived = devClient.createAsyncDerivation(entities, derivedAgentIRI, inputs, forUpdate);
        Model testKG = mockClient.getKnowledgeBase();
        Resource devIndividual = testKG.getResource(createdDerived);
        Assertions.assertTrue(testKG.containsResource(devIndividual));
        Assertions.assertEquals(DerivationSparql.derivednamespace + "DerivationAsyn",
                devIndividual.getPropertyResourceValue(RDF.type).getURI());

        // check that each entity is connected to the derived instance
        for (String entity : entities) {
            Assertions.assertTrue(testKG.contains(testKG.getResource(entity),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    devIndividual));
        }

        // checks for agent
        Assertions.assertTrue(testKG.contains(devIndividual,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI)));

        // checks for inputs
        for (String input : inputs) {
            Assertions.assertTrue(testKG.contains(devIndividual,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }

        // checks the status
        Assertions.assertEquals(StatusType.REQUESTED, devClient.getStatusType(createdDerived));

        // checks the timestamp should be 0
        Assertions.assertEquals(0, devClient.sparqlClient.getTimestamp(createdDerived));

        // an instance cannot be part of two derived quantities
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devClient.createDerivation(entities, derivedAgentIRI3, inputs));
        Assertions.assertTrue(e.getMessage().contains("part of another derivation"));
    }

    @Test
    public void testCreateAsyncDerivationForNewInfo() {
        String createdDerived = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI, inputs);
        Model testKG = mockClient.getKnowledgeBase();
        Resource devIndividual = testKG.getResource(createdDerived);
        Assertions.assertTrue(testKG.containsResource(devIndividual));
        Assertions.assertEquals(DerivationSparql.ONTODERIVATION_DERIVATIONASYN,
                devIndividual.getPropertyResourceValue(RDF.type).getURI());

        // check that NO entity is connected to the derived instance
        Assertions.assertTrue(devClient.sparqlClient.getDerivedEntities(createdDerived).isEmpty());

        // checks for agent
        Assertions.assertTrue(testKG.contains(devIndividual,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI)));

        // checks for inputs
        for (String input : inputs) {
            Assertions.assertTrue(testKG.contains(devIndividual,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }

        // checks the status
        Assertions.assertEquals(StatusType.REQUESTED, devClient.getStatusType(createdDerived));

        // checks the timestamp should be 0
        Assertions.assertEquals(0, devClient.sparqlClient.getTimestamp(createdDerived));
    }

    @Test
    public void testBulkCreateAsyncDerivationForNewInfo() {
        List<String> agentIRIs = Arrays.asList(derivedAgentIRI, derivedAgentIRI2);
        List<List<String>> agentInputs = Arrays.asList(entities, inputs);
        List<String> createdDerivedList = devClient.bulkCreateAsyncDerivationsForNewInfo(agentIRIs, agentInputs);
        Model testKG = mockClient.getKnowledgeBase();

        for (int i = 0; i < createdDerivedList.size(); i++) {
            String createdDerived = createdDerivedList.get(i);
            Resource devIndividual = testKG.getResource(createdDerived);
            Assertions.assertTrue(testKG.containsResource(devIndividual));
            Assertions.assertEquals(DerivationSparql.ONTODERIVATION_DERIVATIONASYN,
                    devIndividual.getPropertyResourceValue(RDF.type).getURI());

            // check that NO entity is connected to the derived instance
            Assertions.assertTrue(devClient.sparqlClient.getDerivedEntities(createdDerived).isEmpty());

            // checks for agent
            Assertions.assertTrue(testKG.contains(devIndividual,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                    testKG.getResource(agentIRIs.get(i))));

            // checks for inputs
            for (String input : agentInputs.get(i)) {
                Assertions.assertTrue(testKG.contains(devIndividual,
                        ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                        ResourceFactory.createResource(input)));
            }

            // checks the status
            Assertions.assertEquals(StatusType.REQUESTED, devClient.getStatusType(createdDerived));

            // checks the timestamp should be 0
            Assertions.assertEquals(0, devClient.sparqlClient.getTimestamp(createdDerived));
        }
    }

    @Test
    public void testCreateAsyncDerivationForMarkup() {
        boolean forUpdate = false;
        String createdDerived = devClient.createAsyncDerivation(entities, derivedAgentIRI, inputs, forUpdate);
        Model testKG = mockClient.getKnowledgeBase();
        Resource devIndividual = testKG.getResource(createdDerived);
        Assertions.assertTrue(testKG.containsResource(devIndividual));
        Assertions.assertEquals(DerivationSparql.derivednamespace + "DerivationAsyn",
                devIndividual.getPropertyResourceValue(RDF.type).getURI());

        // check that each entity is connected to the derived instance
        for (String entity : entities) {
            Assertions.assertTrue(testKG.contains(testKG.getResource(entity),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    devIndividual));
        }

        // checks for agent
        Assertions.assertTrue(testKG.contains(devIndividual,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI)));

        // checks for inputs
        for (String input : inputs) {
            Assertions.assertTrue(testKG.contains(devIndividual,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }

        // checks the status
        Assertions.assertEquals(StatusType.NOSTATUS, devClient.getStatusType(createdDerived));

        // checks the timestamp should be current timestamp (>0)
        Assertions.assertTrue(devClient.sparqlClient.getTimestamp(createdDerived) > 0);

        // an instance cannot be part of two derived quantities
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devClient.createDerivation(entities, derivedAgentIRI3, inputs));
        Assertions.assertTrue(e.getMessage().contains("part of another derivation"));
    }

    @Test
    public void testCreateAsyncDerivation_FromExistingDerivation_ForUpdate() {
        Model testKG = mockClient.getKnowledgeBase();
        // create first asynchronous derivation1
        boolean forUpdate = true;
        String upstreamDerivationIRI = devClient.createAsyncDerivation(Arrays.asList(entity1, entity2, entity3),
                derivedAgentIRI, inputs, forUpdate);

        // add triples about agent2 that monitors the derivation2 which is one
        // derivation downstream compared to the derivation1
        // agent2 takes some entities from the output of the derivation1 as inputs
        devClient.createOntoAgentInstance(derivedAgentIRI2, derivedAgentURL3,
                Arrays.asList(input1ParentRdfType, input2ParentRdfType), Arrays.asList());

        // add triples about rdf:type and rdfs:subClassOf properties
        testKG.add(ResourceFactory.createResource(entity1), RDF.type, ResourceFactory.createResource(input1RdfType));
        testKG.add(ResourceFactory.createResource(input1RdfType), RDFS.subClassOf,
                ResourceFactory.createResource(input1ParentRdfType));
        testKG.add(ResourceFactory.createResource(entity2), RDF.type, ResourceFactory.createResource(input2RdfType));
        testKG.add(ResourceFactory.createResource(input2RdfType), RDFS.subClassOf,
                ResourceFactory.createResource(input2ParentRdfType));

        // now we create the second derivation given the upstream derivation
        String downstreamDerivationIRI = devClient.createAsyncDerivation(Arrays.asList(entity4, entity5),
                derivedAgentIRI2, upstreamDerivationIRI, forUpdate);

        Resource devIndividual = testKG.getResource(downstreamDerivationIRI);
        Assertions.assertTrue(testKG.containsResource(devIndividual));
        Assertions.assertEquals(DerivationSparql.derivednamespace + "DerivationAsyn",
                devIndividual.getPropertyResourceValue(RDF.type).getURI());

        // check that each entity is connected to the derived instance
        for (String entity : Arrays.asList(entity4, entity5)) {
            Assertions.assertTrue(testKG.contains(testKG.getResource(entity),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    devIndividual));
        }

        // checks for agent
        Assertions.assertTrue(testKG.contains(devIndividual,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI2)));

        // checks for inputs
        for (String input : Arrays.asList(entity1, entity2)) {
            Assertions.assertTrue(testKG.contains(devIndividual,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }

        // checks the status
        Assertions.assertEquals(StatusType.REQUESTED, devClient.getStatusType(downstreamDerivationIRI));

        // checks the timestamp should be 0
        Assertions.assertEquals(0, devClient.sparqlClient.getTimestamp(downstreamDerivationIRI));

        // an instance cannot be part of two derived quantities
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient
                .createDerivation(Arrays.asList(entity4, entity5), derivedAgentIRI3, inputs));
        Assertions.assertTrue(e.getMessage().contains("part of another derivation"));
    }

    @Test
    public void testCreateAsyncDerivation_FromExistingDerivation_ForNewInfo() {
        Model testKG = mockClient.getKnowledgeBase();
        // create first asynchronous derivation1
        String upstreamDerivationIRI = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI, inputs);

        // add triples about agent2 that monitors the derivation2 which is one
        // derivation downstream compared to the derivation1
        // agent2 takes some entities from the output of the derivation1 as inputs
        devClient.createOntoAgentInstance(derivedAgentIRI2, derivedAgentURL2,
                Arrays.asList(input1ParentRdfType, input2ParentRdfType), Arrays.asList());

        // add triples about rdf:type and rdfs:subClassOf properties
        testKG.add(ResourceFactory.createResource(entity1), RDF.type, ResourceFactory.createResource(input1RdfType));
        testKG.add(ResourceFactory.createResource(input1RdfType), RDFS.subClassOf,
                ResourceFactory.createResource(input1ParentRdfType));
        testKG.add(ResourceFactory.createResource(entity2), RDF.type, ResourceFactory.createResource(input2RdfType));
        testKG.add(ResourceFactory.createResource(input2RdfType), RDFS.subClassOf,
                ResourceFactory.createResource(input2ParentRdfType));

        // now we create the second derivation given the upstream derivation
        List<String> inputsOfDownstreamDerivation = Arrays.asList(input1, input2, upstreamDerivationIRI);
        String downstreamDerivationIRI = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2,
                inputsOfDownstreamDerivation);

        Resource devIndividual1 = testKG.getResource(upstreamDerivationIRI);
        Resource devIndividual2 = testKG.getResource(downstreamDerivationIRI);
        Assertions.assertTrue(testKG.containsResource(devIndividual1));
        Assertions.assertTrue(testKG.containsResource(devIndividual2));
        Assertions.assertEquals(DerivationSparql.ONTODERIVATION_DERIVATIONASYN,
                devIndividual1.getPropertyResourceValue(RDF.type).getURI());
        Assertions.assertEquals(DerivationSparql.ONTODERIVATION_DERIVATIONASYN,
                devIndividual2.getPropertyResourceValue(RDF.type).getURI());

        // check that NO entity is connected to both derived instances
        Assertions.assertTrue(devClient.sparqlClient.getDerivedEntities(upstreamDerivationIRI).isEmpty());
        Assertions.assertTrue(devClient.sparqlClient.getDerivedEntities(downstreamDerivationIRI).isEmpty());

        // checks for agent
        Assertions.assertTrue(testKG.contains(devIndividual1,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI)));
        Assertions.assertTrue(testKG.contains(devIndividual2,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI2)));

        // checks for inputs
        for (String input : inputs) {
            Assertions.assertTrue(testKG.contains(devIndividual1,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }
        for (String input : inputsOfDownstreamDerivation) {
            Assertions.assertTrue(testKG.contains(devIndividual2,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }

        // checks the status
        Assertions.assertEquals(StatusType.REQUESTED, devClient.getStatusType(upstreamDerivationIRI));
        Assertions.assertEquals(StatusType.REQUESTED, devClient.getStatusType(downstreamDerivationIRI));

        // checks the timestamp should be 0
        Assertions.assertEquals(0, devClient.sparqlClient.getTimestamp(upstreamDerivationIRI));
        Assertions.assertEquals(0, devClient.sparqlClient.getTimestamp(downstreamDerivationIRI));
    }

    @Test
    public void testCreateAsyncDerivation_FromExistingDerivation_ForMarkup() {
        Model testKG = mockClient.getKnowledgeBase();
        // create first asynchronous derivation1
        boolean forUpdate = false;
        String upstreamDerivationIRI = devClient.createAsyncDerivation(Arrays.asList(entity1, entity2, entity3),
                derivedAgentIRI, inputs, forUpdate);

        // add triples about agent2 that monitors the derivation2 which is one
        // derivation downstream compared to the derivation1
        // agent2 takes some entities from the output of the derivation1 as inputs
        devClient.createOntoAgentInstance(derivedAgentIRI2, derivedAgentURL2,
                Arrays.asList(input1ParentRdfType, input2ParentRdfType), Arrays.asList());

        // add triples about rdf:type and rdfs:subClassOf properties
        testKG.add(ResourceFactory.createResource(entity1), RDF.type, ResourceFactory.createResource(input1RdfType));
        testKG.add(ResourceFactory.createResource(input1RdfType), RDFS.subClassOf,
                ResourceFactory.createResource(input1ParentRdfType));
        testKG.add(ResourceFactory.createResource(entity2), RDF.type, ResourceFactory.createResource(input2RdfType));
        testKG.add(ResourceFactory.createResource(input2RdfType), RDFS.subClassOf,
                ResourceFactory.createResource(input2ParentRdfType));

        // now we create the second derivation given the upstream derivation
        String downstreamDerivationIRI = devClient.createAsyncDerivation(Arrays.asList(entity4, entity5),
                derivedAgentIRI2, upstreamDerivationIRI, forUpdate);

        Resource devIndividual = testKG.getResource(downstreamDerivationIRI);
        Assertions.assertTrue(testKG.containsResource(devIndividual));
        Assertions.assertEquals(DerivationSparql.derivednamespace + "DerivationAsyn",
                devIndividual.getPropertyResourceValue(RDF.type).getURI());

        // check that each entity is connected to the derived instance
        for (String entity : Arrays.asList(entity4, entity5)) {
            Assertions.assertTrue(testKG.contains(testKG.getResource(entity),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    devIndividual));
        }

        // checks for agent
        Assertions.assertTrue(testKG.contains(devIndividual,
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedUsing"),
                testKG.getResource(derivedAgentIRI2)));

        // checks for inputs
        for (String input : Arrays.asList(entity1, entity2)) {
            Assertions.assertTrue(testKG.contains(devIndividual,
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(input)));
        }

        // checks the status
        Assertions.assertEquals(StatusType.NOSTATUS, devClient.getStatusType(downstreamDerivationIRI));

        // checks the timestamp should be current timestamp (>0)
        Assertions.assertTrue(devClient.sparqlClient.getTimestamp(downstreamDerivationIRI) > 0);

        // an instance cannot be part of two derived quantities
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient
                .createDerivation(Arrays.asList(entity4, entity5), derivedAgentIRI3, inputs));
        Assertions.assertTrue(e.getMessage().contains("part of another derivation"));
    }

    @Test
    public void testAddTimeInstance() {
        // both addTimeInstance(String) and addTimeInstance(List<String>) are tested
        // here
        // we test four aspect of the method:
        // (1) do nothing if timestamp exist for instance already
        // (2) do nothing if the instance is derived data
        // (3) add time instance only if the instance is NOT derived data and do NOT
        // have timestamp already
        // (4) only one timestamp added to the duplicated instances in the input
        // argument

        // first test the case where the timestamp is not in the triple store and we add
        // it
        String namespace = "http://www.w3.org/2006/time#";
        devClient.addTimeInstance(input1);
        Model testKG = mockClient.getKnowledgeBase();
        RDFNode timeInstance = testKG.getResource(input1)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getObject();
        Assertions.assertTrue(timeInstance.isResource());
        RDFNode timeposition = testKG.getResource(timeInstance.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getObject();
        Assertions.assertTrue(timeposition.isResource());
        RDFNode timestamp = testKG.getResource(timeposition.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getObject();
        Assertions.assertTrue(timestamp.isLiteral());

        // create a derivation instance to make derived data exist in the triple store
        devClient.createDerivation(Arrays.asList(entity1), derivedAgentIRI, Arrays.asList(input1));
        // the output entity1 should NOT have timestamp
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(entity1),
                ResourceFactory.createProperty(namespace + "hasTime")));
        // if add time instance to entity1 explicitly, still nothing should happen
        devClient.addTimeInstance(entity1);
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(entity1),
                ResourceFactory.createProperty(namespace + "hasTime")));

        // then try to add timestamp to a list of entities, including the first one and
        // the derived data
        // check that nothing happens to the instance if its timestamp already exists
        // also nothing happens to the derived data
        // the other instances should have their timestamp added
        devClient.addTimeInstance(Arrays.asList(input1, input2, entity1));
        // check that the timestamp of the first instance is not changed
        JSONArray resultsForInput1 = mockClient.executeQuery(String.format(
                "SELECT * WHERE { <%s> <%s> ?timeInstance. ?timeInstance <%s> ?timePosition. ?timePosition <%s> ?timestamp. }",
                input1, namespace + "hasTime", namespace + "inTimePosition", namespace + "numericPosition"));
        Assertions.assertEquals(1, resultsForInput1.length());
        Assertions.assertEquals(timeInstance.toString(), resultsForInput1.getJSONObject(0).get("timeInstance"));
        Assertions.assertEquals(timeposition.toString(), resultsForInput1.getJSONObject(0).get("timePosition"));
        Assertions.assertEquals(timestamp.asLiteral().getLong(),
                resultsForInput1.getJSONObject(0).getLong("timestamp"));
        // check that the timestamp of the second instance is added
        RDFNode timeInstance2 = testKG.getResource(input2)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getObject();
        Assertions.assertTrue(timeInstance2.isResource());
        RDFNode timeposition2 = testKG.getResource(timeInstance2.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getObject();
        Assertions.assertTrue(timeposition2.isResource());
        RDFNode timestamp2 = testKG.getResource(timeposition2.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getObject();
        Assertions.assertTrue(timestamp2.isLiteral());
        JSONArray resultsForInput2 = mockClient.executeQuery(String.format(
                "SELECT * WHERE { <%s> <%s> ?timeInstance. ?timeInstance <%s> ?timePosition. ?timePosition <%s> ?timestamp. }",
                input2, namespace + "hasTime", namespace + "inTimePosition", namespace + "numericPosition"));
        Assertions.assertEquals(1, resultsForInput2.length());
        Assertions.assertEquals(timeInstance2.toString(), resultsForInput2.getJSONObject(0).get("timeInstance"));
        Assertions.assertEquals(timeposition2.toString(), resultsForInput2.getJSONObject(0).get("timePosition"));
        Assertions.assertEquals(timestamp2.asLiteral().getLong(),
                resultsForInput2.getJSONObject(0).getLong("timestamp"));
        // check that the derived data doesn't have time instance
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(entity1),
                ResourceFactory.createProperty(namespace + "hasTime")));

        // only one timestamp is added to the duplicated instance in input arguments
        devClient.addTimeInstance(Arrays.asList(entity3, entity3, entity3));
        // check that only one instance of timestamp is added to entity3
        RDFNode timeInstance3 = testKG.getResource(entity3)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getObject();
        Assertions.assertTrue(timeInstance3.isResource());
        RDFNode timeposition3 = testKG.getResource(timeInstance3.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getObject();
        Assertions.assertTrue(timeposition3.isResource());
        RDFNode timestamp3 = testKG.getResource(timeposition3.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getObject();
        Assertions.assertTrue(timestamp3.isLiteral());
        JSONArray resultsForEntity3 = mockClient.executeQuery(String.format(
                "SELECT * WHERE { <%s> <%s> ?timeInstance. ?timeInstance <%s> ?timePosition. ?timePosition <%s> ?timestamp. }",
                entity3, namespace + "hasTime", namespace + "inTimePosition", namespace + "numericPosition"));
        Assertions.assertEquals(1, resultsForEntity3.length());
        Assertions.assertEquals(timeInstance3.toString(), resultsForEntity3.getJSONObject(0).get("timeInstance"));
        Assertions.assertEquals(timeposition3.toString(), resultsForEntity3.getJSONObject(0).get("timePosition"));
        Assertions.assertEquals(timestamp3.asLiteral().getLong(),
                resultsForEntity3.getJSONObject(0).getLong("timestamp"));
    }

    @Test
    public void testAddTimeInstanceCurrentTimestamp() {
        long currentTs = Instant.now().getEpochSecond();
        String namespace = "http://www.w3.org/2006/time#";
        // first add time instance to input1 with 0 as default
        devClient.addTimeInstance(input1);
        // then add timestamp to both input1 and input2
        // nothing should happen to input1, but input2 will be added current timestamp
        devClient.addTimeInstanceCurrentTimestamp(Arrays.asList(input1, input2));
        Model testKG = mockClient.getKnowledgeBase();

        // check timestamp for input1, should be 0
        RDFNode timeInstance = testKG.getResource(input1)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getObject();
        Assertions.assertTrue(timeInstance.isResource());
        RDFNode timeposition = testKG.getResource(timeInstance.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getObject();
        Assertions.assertTrue(timeposition.isResource());
        RDFNode timestamp = testKG.getResource(timeposition.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getObject();
        Assertions.assertTrue(timestamp.isLiteral());
        Assertions.assertEquals(0, timestamp.asLiteral().getLong());

        // check timestamp for input2, should no less than currentTs
        RDFNode timeInstance2 = testKG.getResource(input2)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getObject();
        Assertions.assertTrue(timeInstance2.isResource());
        RDFNode timeposition2 = testKG.getResource(timeInstance2.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getObject();
        Assertions.assertTrue(timeposition2.isResource());
        RDFNode timestamp2 = testKG.getResource(timeposition2.toString())
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getObject();
        Assertions.assertTrue(timestamp2.isLiteral());
        Assertions.assertTrue(timestamp2.asLiteral().getLong() >= currentTs);
    }

    @Test
    public void testUpdateTimestamps() throws InterruptedException {
        String namespace = "http://www.w3.org/2006/time#";
        // create derivation, the timestamp of the pure inputs will be added
        // automatically
        String devInstance = devClient.createDerivationWithTimeSeries(Arrays.asList(entity1), derivedAgentIRI,
                Arrays.asList(input1, input2));
        Model testKG = mockClient.getKnowledgeBase();
        long oldtimeDevInstance = testKG.getResource(devInstance)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getLong();
        long oldtimeInput1 = testKG.getResource(input1)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getLong();
        long oldtimeInput2 = testKG.getResource(input2)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getLong();

        // sleep for one sec, so that ensure the new timestamp to be added by the
        // updateTimestamps is greater
        TimeUnit.SECONDS.sleep(1);

        // update the timestamp, this tests five folds of the function:
        // 1. update the timestamp of the derivation instance given the IRI of the
        // output - newtime > oldtime for devInstance
        devClient.updateTimestamps(Arrays.asList(devInstance, entity1, entity2, derivedAgentIRI, input1, input2));
        long newtimeDevInstance = testKG.getResource(devInstance)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getLong();
        Assertions.assertTrue(newtimeDevInstance > oldtimeDevInstance);
        // 2. no timestamp is added to the output instance
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(entity1),
                ResourceFactory.createProperty(namespace + "hasTime")));
        // 3. update the timestamp of the pure input given its IRI - newtime > oldtime
        // for both inputs
        long newtimeInput1 = testKG.getResource(input1)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getLong();
        Assertions.assertTrue(newtimeInput1 > oldtimeInput1);
        long newtimeInput2 = testKG.getResource(input2)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getLong();
        Assertions.assertTrue(newtimeInput2 > oldtimeInput2);
        // 4. do nothing for the non-exist IRI - entity2 is not in the triple store
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(entity2)));
        // 5. do nothing for the IRI that doesn't have a timestamp accociated with it -
        // no timestamp instances exist for derivedAgentIRI
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivedAgentIRI),
                ResourceFactory.createProperty(namespace + "hasTime")));

        // 6. update again with empty list - the method should do nothing if no IRI is
        // given
        // sleep for one sec, so that ensure the new timestamp to be used by the
        // updateTimestamps is greater if anything happens at all
        TimeUnit.SECONDS.sleep(1);
        devClient.updateTimestamps(new ArrayList<String>());
        long newtime = testKG.getResource(devInstance)
                .getProperty(ResourceFactory.createProperty(namespace + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(namespace + "numericPosition")).getLong();
        Assertions.assertEquals(newtime, newtimeDevInstance);
    }

    @Test
    public void testValidateDerived() {
        // initialise rdf:type of all instances, so that derivations can be cached
        Model testKG = mockClient.getKnowledgeBase();
        initRdfType(testKG, allInstances);
        // also need to initialise ontoagent instance for agents, so that derivations
        // can be cached
        devClient.createOntoAgentInstance(derivedAgentIRI, derivedAgentURL, Arrays.asList("http://i_1"),
                Arrays.asList("http://o_1"));
        devClient.createOntoAgentInstance(derivedAgentIRI2, derivedAgentURL2, Arrays.asList("http://i_2"),
                Arrays.asList("http://o_2"));
        devClient.createOntoAgentInstance(derivedAgentIRI3, derivedAgentURL3, Arrays.asList("http://i_3"),
                Arrays.asList("http://o_3"));

        // 1. if any pure inputs don't have timestamp - in theory this should not be
        // possible, unless someone deleted manually
        devClient.createDerivation(Arrays.asList(entity1), derivedAgentIRI, inputs);
        devClient.createDerivation(Arrays.asList(entity2), derivedAgentIRI2, Arrays.asList(entity1));
        // the first check should pass as the timestamp for pure inputs are added
        // automatically
        Assertions.assertTrue(devClient.validateDerivations());

        // now delete timestamp of one pure input, and the derivations should not be
        // valid anymore
        mockClient.executeUpdate(String.format("delete where {<%s> <%s> ?time.}",
                inputs.get(0), "http://www.w3.org/2006/time#hasTime"));
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devClient.validateDerivations());
        Assertions.assertTrue(e.getMessage().contains("does not have a timestamp"));

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();

        // 2. intentionally create a circular dependency
        // case i: e1 --> i1, i2. i1 --> e1.
        // if we use the DerivationSparql::bulkCreateDerivations to bulk create
        // it will be successful, but will fail at validate
        List<String> derivations = devClient.sparqlClient.bulkCreateDerivations(
                Arrays.asList(Arrays.asList(entity1), Arrays.asList(input1)),
                Arrays.asList(derivedAgentIRI, derivedAgentIRI2),
                Arrays.asList(Arrays.asList(input1, input2), Arrays.asList(entity1)));
        devClient.addTimeInstance(derivations);
        e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient.validateDerivations());
        Assertions.assertTrue(e.getMessage().contains("Circular dependency likely occurred"));

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();

        // case ii: e2 --> e1. e1 --> i1, i2. i1 --> e1.
        // if we use the DerivationSparql::bulkCreateDerivations to bulk create
        // it will be successful, but will fail at validate
        derivations = devClient.sparqlClient.bulkCreateDerivations(
                Arrays.asList(Arrays.asList(entity1), Arrays.asList(entity2), Arrays.asList(input1)),
                Arrays.asList(derivedAgentIRI, derivedAgentIRI2, derivedAgentIRI3),
                Arrays.asList(Arrays.asList(input1, input2), Arrays.asList(entity1), Arrays.asList(entity1)));
        devClient.addTimeInstance(derivations);
        e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient.validateDerivations());
        Assertions.assertTrue(e.getMessage().contains("Edge would induce a cycle"));

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();

        // 3. pure inputs part of a derivation
        // with the latest design, this should not be possible (nothing happens when
        // trying to add timestamp to derived data)
        // but here we just create the situation manually
        String namespace = "http://www.w3.org/2006/time#";
        devClient.createDerivation(Arrays.asList(entity1), derivedAgentIRI, inputs);
        mockClient.executeUpdate(
                String.format(
                        "insert data {" +
                                "<%s> <%s> <http://time_instant>." +
                                "<http://time_instant> a <%s>; <%s> <http://time_position>. " +
                                "<http://time_position> a <%s>; <%s> 123; <%s> <http://dbpedia.org/resource/Unix_time>.}",
                        entity1, namespace + "hasTime", namespace + "Instant", namespace + "inTimePosition",
                        namespace + "TimePosition", namespace + "numericPosition", namespace + "hasTRS"));
        e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient.validateDerivations());
        Assertions.assertTrue(
                e.getMessage().contains("Entities belonging to a derivation should not have timestamps attached"));

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();

        // 4. sync derivation depend on async - should throw exception
        devClient.createAsyncDerivation(Arrays.asList(entity1), derivedAgentIRI, inputs, true);
        devClient.createDerivation(Arrays.asList(entity2), derivedAgentIRI2, Arrays.asList(entity1));
        // triples about agent1 that monitors the async derivation are already added at
        // the start of this test method
        e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient.validateDerivations());
        Assertions.assertTrue(
                e.getMessage().contains("depends on asynchronous derivation"));

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();

        // 5. pure async derivation form a chain for new information
        // create first asynchronous derivation1
        String upstreamDerivationIRI = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI, inputs);
        // triples about agent1 that monitors the async derivation are already added at
        // the start of this test method
        // triples about agent2 that monitors the derivation2 are already added at the
        // start of this test method
        // derivation2 is one derivation downstream compared to the derivation1
        // now we create the second derivation given the upstream derivation
        List<String> inputsOfDownstreamDerivation = Arrays.asList(input1, input2, upstreamDerivationIRI);
        devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2,
                inputsOfDownstreamDerivation);

        // validation should pass as timestamp were automatically added for the pure
        // inputs
        Assertions.assertTrue(devClient.validateDerivations());
        // if now we manually remove the timestamp of one pure input, it should fail
        // this is also to check the validateDerivations actually pulled derivaitons
        // from KG and performed the checks (i.e. entered the recursive loop)
        mockClient.executeUpdate("PREFIX time: <http://www.w3.org/2006/time#>" +
                "DELETE WHERE { <" + inputs.get(0)
                + "> time:hasTime ?timeInstant . ?timeInstant a time:Instant ; time:inTimePosition ?timeUnix ." +
                "?timeUnix a time:TimePosition ; time:numericPosition ?timestamp ; time:hasTRS <http://dbpedia.org/resource/Unix_time> . }");
        e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient.validateDerivations());
        Assertions.assertTrue(e.getMessage().contains("does not have a timestamp"));

        // after added timestamps for pure inputs, validateDerivations should pass again
        // for this type of derivation structure
        for (String input : inputs) {
            devClient.addTimeInstance(input);
        }
        Assertions.assertTrue(devClient.validateDerivations());

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();

        // 6. mixed a-/sync derivations form a DAG
        Assertions.assertNotNull(devClient.createDerivation(Arrays.asList(entity1), derivedAgentIRI, inputs));
        // create the first async derivaiton (new info) depending on sync derivation d0
        String d1 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI, Arrays.asList(entity1));
        // triples about agent1 that monitors the async derivation are already added at
        // the start of this test method
        // triples about agent2 that monitors the derivation2 are already added at the
        // start of this test method
        // derivation2 is one derivation downstream compared to the derivation1
        // now we create the second derivation given the upstream derivation d0
        String d2 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2, Arrays.asList(entity1));

        // and third derivation given the two upstream derivation
        Assertions.assertNotNull(devClient.createAsyncDerivationForNewInfo(derivedAgentIRI3, Arrays.asList(d1, d2)));

        // validation should pass as timestamp were automatically added for the pure
        // inputs
        Assertions.assertTrue(devClient.validateDerivations());

        // if now we manually remove the timestamp of one pure input, it should fail
        // this is also to check the validateDerivations actually pulled derivaitons
        // from KG and performed the checks (i.e. entered the recursive loop)
        mockClient.executeUpdate("PREFIX time: <http://www.w3.org/2006/time#>" +
                "DELETE WHERE { <" + inputs.get(0)
                + "> time:hasTime ?timeInstant . ?timeInstant a time:Instant ; time:inTimePosition ?timeUnix ." +
                "?timeUnix a time:TimePosition ; time:numericPosition ?timestamp ; time:hasTRS <http://dbpedia.org/resource/Unix_time> . }");
        e = Assertions.assertThrows(JPSRuntimeException.class, () -> devClient.validateDerivations());
        Assertions.assertTrue(e.getMessage().contains("does not have a timestamp"));

        // after added timestamps for pure inputs, validateDerivations should pass again
        // for this type of derivation structure
        for (String input : inputs) {
            devClient.addTimeInstance(input);
        }
        Assertions.assertTrue(devClient.validateDerivations());

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();
    }

    @Test
    public void testBulkCreateDerivationsDetectCircularDependency() {
        // this test focuses on those situations where
        // DerivationSparql::bulkCreateDerivations works fine
        // but DerivationClient::bulkCreateDerivations should fail thanks to
        // DerivationClient::validateDerivations
        // this will happen if there's something potentiall create a circular
        // dependencies in the list of derivation
        // markup provided as arguments to the DerivationSparql::bulkCreateDerivations
        // but won't be identified with the current design, a better design might be
        // provided in the future to identify
        // any circular dependency at creation, e.g. create a DAG in local memory for
        // all the provided markup and validate

        // initialise rdf:type of all instances, so that derivations can be cached
        Model testKG = mockClient.getKnowledgeBase();
        initRdfType(testKG, allInstances);
        // also need to initialise ontoagent instance for agents, so that derivations
        // can be cached
        devClient.createOntoAgentInstance(derivedAgentIRI, derivedAgentURL, Arrays.asList("http://i_1"),
                Arrays.asList("http://o_1"));
        devClient.createOntoAgentInstance(derivedAgentIRI2, derivedAgentURL2, Arrays.asList("http://i_2"),
                Arrays.asList("http://o_2"));
        devClient.createOntoAgentInstance(derivedAgentIRI3, derivedAgentURL3, Arrays.asList("http://i_3"),
                Arrays.asList("http://o_3"));

        // below test cases are same to [2. intentionally create a circular dependency]
        // in DerivedQuantityClientTest::testValidateDerived
        // case i: e1 --> i1, i2. i1 --> e1.
        // if we use the DerivationSparql::bulkCreateDerivations to bulk create
        // it will be successful, but will fail at
        // DerivationClient::bulkCreateDerivations
        JPSRuntimeException e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devClient.bulkCreateDerivations(
                        Arrays.asList(Arrays.asList(entity1), Arrays.asList(input1)),
                        Arrays.asList(derivedAgentIRI, derivedAgentIRI2),
                        Arrays.asList(Arrays.asList(input1, input2), Arrays.asList(entity1))));
        Assertions.assertTrue(e.getMessage().contains("Circular dependency likely occurred"));

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();

        // case ii: e2 --> e1. e1 --> i1, i2. i1 --> e1.
        // if we use the DerivationSparql::bulkCreateDerivations to bulk create
        // it will be successful, but will fail at
        // DerivationClient::bulkCreateDerivations
        e = Assertions.assertThrows(JPSRuntimeException.class,
                () -> devClient.bulkCreateDerivations(
                        Arrays.asList(Arrays.asList(entity1), Arrays.asList(entity2), Arrays.asList(input1)),
                        Arrays.asList(derivedAgentIRI, derivedAgentIRI2, derivedAgentIRI3),
                        Arrays.asList(Arrays.asList(input1, input2), Arrays.asList(entity1), Arrays.asList(entity1))));
        Assertions.assertTrue(e.getMessage().contains("Edge would induce a cycle"));

        devClient.dropAllDerivations();
        devClient.dropAllTimestamps();
    }

    @Test
    public void testDropDerivations() {
        // this method doesn't delete triples about OntoAgent instances
        // first add the ontoagent instance
        devClient.createOntoAgentInstance(
                derivedAgentIRI, derivedAgentURL,
                Arrays.asList(input1RdfType, input2RdfType),
                Arrays.asList());
        Model testKG = mockClient.getKnowledgeBase();

        // case 1: standard derivation
        String derivation = devClient.createDerivation(entities, derivedAgentIRI, inputs);
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivation)));
        devClient.dropAllDerivations();
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(derivation)));
        // triples about agentIRI should not be deleted
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivedAgentIRI)));

        // case 2: with time series
        derivation = devClient.createDerivationWithTimeSeries(entities, derivedAgentIRI, inputs);
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivation)));
        devClient.dropAllDerivations();
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(derivation)));
        // triples about agentIRI should not be deleted
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivedAgentIRI)));

        // case 3: async derivation
        derivation = devClient.createAsyncDerivation(entities, derivedAgentIRI,
                inputs, true);
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivation)));
        devClient.dropAllDerivations();
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(derivation)));
        // triples about agentIRI should not be deleted
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivedAgentIRI)));

        // case 3: all three types present
        derivation = devClient.createDerivation(Arrays.asList(entity1), derivedAgentIRI, Arrays.asList(input1));
        String derivation2 = devClient.createDerivationWithTimeSeries(Arrays.asList(entity2), derivedAgentIRI,
                Arrays.asList(input2));
        String derivation3 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI,
                Arrays.asList(entity1, entity2));
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivation)));
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivation2)));
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivation3)));
        devClient.dropAllDerivations();
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(derivation)));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(derivation2)));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(derivation3)));
        // triples about agentIRI should not be deleted
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(derivedAgentIRI)));
    }

    @Test
    public void testDropTimestamps() {
        Model testKG = mockClient.getKnowledgeBase();

        for (String input : inputs) {
            devClient.addTimeInstance(input);
            Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(input)));
        }

        devClient.dropAllTimestamps();

        for (String input : inputs) {
            Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(input)));
        }
    }

    @Test
    public void testDropTimestampsOf() {
        Model testKG = mockClient.getKnowledgeBase();

        // add two timestamps and confirm they are there
        devClient.addTimeInstance(input1);
        devClient.addTimeInstance(input2);
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(input1)));
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(input2)));

        // drop one timestamp and confirm it is gone, but the other is still there
        devClient.dropTimestampsOf(Arrays.asList(input1));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(input1)));
        Assertions.assertTrue(testKG.containsResource(ResourceFactory.createResource(input2)));

        // drop a non-existent timestamp and nothing should happen
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(entity1)));
        devClient.dropTimestampsOf(Arrays.asList(entity1));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(entity1)));

        // drop a list of timestamps and confirm they are gone
        devClient.dropTimestampsOf(Arrays.asList(input1, input2, entity1));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(input1)));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(input2)));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(entity1)));
    }

    @Test
    public void testRetrieveAgentInputIRIs() {
        Assertions.assertNotNull(mockClient.getKnowledgeBase());
        // add triples about agent
        devClient.createOntoAgentInstance(derivedAgentIRI, derivedAgentURL, inputs, Arrays.asList());
        // create async derivation
        String derivationIRI = devClient.createAsyncDerivation(entities, derivedAgentIRI, inputs, false);
        Assertions.assertNotNull(devClient.sparqlClient.markAsRequested(derivationIRI));
        // check if input IRIs are retrieved correctly
        JSONObject agentInputs = devClient.retrieveAgentInputIRIs(derivationIRI, derivedAgentIRI);
        Assertions.assertTrue(agentInputs.has(DerivationClient.AGENT_INPUT_KEY));
        Assertions.assertTrue(equalLists(Arrays.asList(input1),
                agentInputs.getJSONObject(DerivationClient.AGENT_INPUT_KEY).getJSONArray(input1).toList().stream()
                        .map(i -> (String) i).collect(Collectors.toList())));
        Assertions.assertTrue(
                equalLists(Arrays.asList(input2), agentInputs.getJSONObject(DerivationClient.AGENT_INPUT_KEY)
                        .getJSONArray(input2).toList().stream().map(i -> (String) i).collect(Collectors.toList())));
    }

    @Test
    public void testGroupSyncDerivationsToUpdate() {
        List<String> normalD = Arrays.asList("http://d0", "http://d1");
        List<String> dTS = Arrays.asList("http://d2", "http://d3");
        List<String> dSync = Stream.concat(normalD.stream(), dTS.stream()).collect(Collectors.toList());
        List<String> dAsyn = Arrays.asList("http://d4");

        Map<String, List<String>> derivationsToUpdate = new HashMap<>();
        List<String> syncDerivations = devClient.groupSyncDerivationsToUpdate(derivationsToUpdate);
        // syncDerivations is empty as nothing are passed
        Assertions.assertTrue(syncDerivations.isEmpty());

        // put only normal Derivation
        derivationsToUpdate.put(DerivationSparql.ONTODERIVATION_DERIVATION, normalD);
        syncDerivations = devClient.groupSyncDerivationsToUpdate(derivationsToUpdate);
        Assertions.assertTrue(equalLists(normalD, syncDerivations));

        // put only DerivationWithTimeSeries
        derivationsToUpdate = new HashMap<>();
        derivationsToUpdate.put(DerivationSparql.ONTODERIVATION_DERIVATIONWITHTIMESERIES, dTS);
        syncDerivations = devClient.groupSyncDerivationsToUpdate(derivationsToUpdate);
        Assertions.assertTrue(equalLists(dTS, syncDerivations));

        // put both Derivation and DerivationWithTimeSeries
        derivationsToUpdate = new HashMap<>();
        derivationsToUpdate.put(DerivationSparql.ONTODERIVATION_DERIVATION, normalD);
        derivationsToUpdate.put(DerivationSparql.ONTODERIVATION_DERIVATIONWITHTIMESERIES, dTS);
        syncDerivations = devClient.groupSyncDerivationsToUpdate(derivationsToUpdate);
        Assertions.assertTrue(equalLists(dSync, syncDerivations));

        // put only DerivationAsyn, nothing should be added
        derivationsToUpdate = new HashMap<>();
        derivationsToUpdate.put(DerivationSparql.ONTODERIVATION_DERIVATIONASYN, dAsyn);
        syncDerivations = devClient.groupSyncDerivationsToUpdate(derivationsToUpdate);
        Assertions.assertTrue(syncDerivations.isEmpty());

        // put DerivationAsyn with normal Derivation and DerivationWithTimeSeries
        derivationsToUpdate = new HashMap<>();
        derivationsToUpdate.put(DerivationSparql.ONTODERIVATION_DERIVATION, normalD);
        derivationsToUpdate.put(DerivationSparql.ONTODERIVATION_DERIVATIONWITHTIMESERIES, dTS);
        derivationsToUpdate.put(DerivationSparql.ONTODERIVATION_DERIVATIONASYN, dAsyn);
        syncDerivations = devClient.groupSyncDerivationsToUpdate(derivationsToUpdate);
        Assertions.assertTrue(equalLists(dSync, syncDerivations));
    }

    @Test
    public void testCleanUpFinishedDerivationUpdate_Case1() {
        // case 1: no downstream derivation, replace existing outputs

        // initialise triples for test
        Model testKG = mockClient.getKnowledgeBase();
        List<String> existingOutputs = Arrays.asList(entity1, entity2);
        List<String> newOutputsType = Arrays.asList(createDummyRdfType(entity1), createDummyRdfType(entity2));
        List<String> newDerivedIRI = initForCleanUpTests(testKG, existingOutputs, newOutputsType).keySet().stream()
                .collect(Collectors.toList());

        // create derivation and prepare it for clean up
        String derivation = devClient.createAsyncDerivation(existingOutputs, derivedAgentIRI, inputs, true);
        String statusIRI = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")).getObject().toString();
        inputs.stream().forEach(i -> {
            // no need to addTimeInstance as time instances are automatically added when
            // creating derivation markup
            devClient.sparqlClient.updateTimeStamp(i);
        }); // update timestamp for pure inputs, otherwise
            // updateFinishedAsyncDerivation called by cleanUpFinishedDerivationUpdate will
            // not execute
        devClient.sparqlClient.updateStatusBeforeSetupJob(derivation);
        devClient.updateStatusAtJobCompletion(derivation, newDerivedIRI, new ArrayList<>());
        long retrievedInputsAt = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")).getObject()
                .asLiteral().getLong();

        // execute clean up
        devClient.cleanUpFinishedDerivationUpdate(derivation);

        // tests:
        // there should be no status
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(statusIRI)));
        // there should be no retrievedTimestampAt
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")));
        // outputs should be replaced
        for (String iri : newDerivedIRI) {
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(iri),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    ResourceFactory.createResource(derivation)));
        }
        // old outputs should be deleted
        for (String iri : existingOutputs) {
            Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(iri)));
        }
        // timestamp should be the same as the one assigned to retrievedInputsAt
        long newtime = testKG.getResource(derivation)
                .getProperty(ResourceFactory.createProperty(p_time + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "numericPosition")).getLong();
        Assertions.assertEquals(retrievedInputsAt, newtime);
    }

    @Test
    public void testCleanUpFinishedDerivationUpdate_Case2() {
        // case 2: no downstream derivation, generate new info

        // initialise triples for test
        Model testKG = mockClient.getKnowledgeBase();
        List<String> existingOutputs = Arrays.asList();
        List<String> newOutputsType = Arrays.asList(createDummyRdfType(entity1), createDummyRdfType(entity2));
        List<String> newDerivedIRI = initForCleanUpTests(testKG, existingOutputs, newOutputsType).keySet().stream()
                .collect(Collectors.toList());

        // create derivation and prepare it for clean up
        String derivation = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI, inputs);
        String statusIRI = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")).getObject().toString();
        inputs.stream().forEach(i -> {
            // no need to addTimeInstance as time instances are automatically added when
            // creating derivation markup
            devClient.sparqlClient.updateTimeStamp(i);
        }); // update timestamp for pure inputs, otherwise
            // updateFinishedAsyncDerivation called by cleanUpFinishedDerivationUpdate will
            // not execute
        devClient.sparqlClient.updateStatusBeforeSetupJob(derivation);
        devClient.updateStatusAtJobCompletion(derivation, newDerivedIRI, new ArrayList<>());
        long retrievedInputsAt = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")).getObject()
                .asLiteral().getLong();

        // execute clean up
        devClient.cleanUpFinishedDerivationUpdate(derivation);

        // tests:
        // there should be no status
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(statusIRI)));
        // there should be no retrievedTimestampAt
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")));
        // outputs should be generated
        for (String iri : newDerivedIRI) {
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(iri),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    ResourceFactory.createResource(derivation)));
        }
        // no old outputs were appended to derivation, so nothing to check here (we are
        // not instantiating them anymore)
        // timestamp should be the same as the one assigned to retrievedInputsAt
        long newtime = testKG.getResource(derivation)
                .getProperty(ResourceFactory.createProperty(p_time + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "numericPosition")).getLong();
        Assertions.assertEquals(retrievedInputsAt, newtime);
    }

    @Test
    public void testCleanUpFinishedDerivationUpdate_Case3() {
        // case 3: two downstream derivations isDerivedFrom/belongsTo outputs of this
        // derivation

        // initialise triples for test
        Model testKG = mockClient.getKnowledgeBase();
        List<String> existingOutputs = Arrays.asList(entity1, entity2);
        List<String> newOutputsType = Arrays.asList(createDummyRdfType(entity1), createDummyRdfType(entity2));
        List<String> newDerivedIRI = initForCleanUpTests(testKG, existingOutputs, newOutputsType).keySet().stream()
                .collect(Collectors.toList());

        // create derivation and prepare it for clean up
        String derivation = devClient.createAsyncDerivation(existingOutputs, derivedAgentIRI, inputs, true);
        String derivation2 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2, existingOutputs);
        String derivation3 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2, existingOutputs);
        String statusIRI = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")).getObject().toString();
        inputs.stream().forEach(i -> {
            // no need to addTimeInstance as time instances are automatically added when
            // creating derivation markup
            devClient.sparqlClient.updateTimeStamp(i);
        }); // update timestamp for pure inputs, otherwise
            // updateFinishedAsyncDerivation called by cleanUpFinishedDerivationUpdate will
            // not execute
        devClient.sparqlClient.updateStatusBeforeSetupJob(derivation);
        devClient.updateStatusAtJobCompletion(derivation, newDerivedIRI, new ArrayList<>());
        long retrievedInputsAt = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")).getObject()
                .asLiteral().getLong();

        // execute clean up
        devClient.cleanUpFinishedDerivationUpdate(derivation);

        // tests:
        // there should be no status
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(statusIRI)));
        // there should be no retrievedTimestampAt
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")));
        // outputs should be replaced (also connected to the downstream derivations)
        for (String iri : newDerivedIRI) {
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(iri),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    ResourceFactory.createResource(derivation)));
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(derivation2),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(iri)));
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(derivation3),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(iri)));
        }
        // old outputs should be deleted
        for (String iri : existingOutputs) {
            Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(iri)));
        }
        // timestamp should be the same as the one assigned to retrievedInputsAt
        long newtime = testKG.getResource(derivation)
                .getProperty(ResourceFactory.createProperty(p_time + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "numericPosition")).getLong();
        Assertions.assertEquals(retrievedInputsAt, newtime);
    }

    @Test
    public void testCleanUpFinishedDerivationUpdate_Case4() {
        // case 6: directed downstream derivation isDerivedFrom (new info generation)

        // initialise triples for test
        Model testKG = mockClient.getKnowledgeBase();
        List<String> existingOutputs = Arrays.asList();
        List<String> newOutputsType = Arrays.asList(createDummyRdfType(entity1), createDummyRdfType(entity2));
        List<String> newDerivedIRI = initForCleanUpTests(testKG, existingOutputs, newOutputsType).keySet().stream()
                .collect(Collectors.toList());

        // create derivation and prepare it for clean up
        String derivation = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI, inputs);
        String derivation2 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2, Arrays.asList(derivation));
        String derivation3 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2, Arrays.asList(derivation));
        String statusIRI = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")).getObject().toString();
        inputs.stream().forEach(i -> {
            // no need to addTimeInstance as time instances are automatically added when
            // creating derivation markup
            devClient.sparqlClient.updateTimeStamp(i);
        }); // update timestamp for pure inputs, otherwise
            // updateFinishedAsyncDerivation called by cleanUpFinishedDerivationUpdate will
            // not execute
        devClient.sparqlClient.updateStatusBeforeSetupJob(derivation);
        devClient.updateStatusAtJobCompletion(derivation, newDerivedIRI, new ArrayList<>());
        long retrievedInputsAt = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")).getObject()
                .asLiteral().getLong();

        // execute clean up
        devClient.cleanUpFinishedDerivationUpdate(derivation);

        // tests:
        // there should be no status
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(statusIRI)));
        // there should be no retrievedTimestampAt
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")));
        // outputs should be generated
        for (String iri : newDerivedIRI) {
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(iri),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    ResourceFactory.createResource(derivation)));
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(derivation2),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(iri)));
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(derivation3),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(iri)));
        }
        // no old outputs were appended to derivation, so nothing to check here (we are
        // not instantiating them anymore)
        // direct connection between derivation2/derivation3 and derivation should be
        // deleted
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation2),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                ResourceFactory.createResource(derivation)));
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation3),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                ResourceFactory.createResource(derivation)));
        // timestamp should be the same as the one assigned to retrievedInputsAt
        long newtime = testKG.getResource(derivation)
                .getProperty(ResourceFactory.createProperty(p_time + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "numericPosition")).getLong();
        Assertions.assertEquals(retrievedInputsAt, newtime);
    }

    @Test
    public void testCleanUpFinishedDerivationUpdate_Case5() {
        // case 5: normal and directed downstream derivation co-exist when all outputs
        // are presented
        // (which should not exist if the derivations were created correctly by
        // developer, but just in
        // case)

        // initialise triples for test
        Model testKG = mockClient.getKnowledgeBase();
        List<String> existingOutputs = Arrays.asList(entity1, entity2);
        List<String> newOutputsType = Arrays.asList(createDummyRdfType(entity1), createDummyRdfType(entity2));
        List<String> newDerivedIRI = initForCleanUpTests(testKG, existingOutputs, newOutputsType).keySet().stream()
                .collect(Collectors.toList());

        // create derivation and prepare it for clean up
        String derivation = devClient.createAsyncDerivation(existingOutputs, derivedAgentIRI, inputs, true);
        String derivation2 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2, existingOutputs);
        // NOTE here the developer should create derivation3 with entities (only entity1
        // and entity2) as its inputs, but NOT derivation - this is in fact duplicated
        // declaration
        // here we just create it anyway, and see if the framework is able to handle the
        // situation (correctly update after Finished)
        List<String> existingOutputsWithDerivation = new ArrayList<>(existingOutputs);
        existingOutputsWithDerivation.add(derivation);
        String derivation3 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2,
                existingOutputsWithDerivation);
        String statusIRI = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")).getObject().toString();
        inputs.stream().forEach(i -> {
            // no need to addTimeInstance as time instances are automatically added when
            // creating derivation markup
            devClient.sparqlClient.updateTimeStamp(i);
        }); // update timestamp for pure inputs, otherwise
            // updateFinishedAsyncDerivation called by cleanUpFinishedDerivationUpdate will
            // not execute
        devClient.sparqlClient.updateStatusBeforeSetupJob(derivation);
        devClient.updateStatusAtJobCompletion(derivation, newDerivedIRI, new ArrayList<>());
        long retrievedInputsAt = testKG.getProperty(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")).getObject()
                .asLiteral().getLong();

        // execute clean up
        devClient.cleanUpFinishedDerivationUpdate(derivation);

        // tests:
        // there should be no status
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "hasStatus")));
        Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(statusIRI)));
        // there should be no retrievedTimestampAt
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "retrievedInputsAt")));
        // outputs should be replaced
        for (String iri : newDerivedIRI) {
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(iri),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    ResourceFactory.createResource(derivation)));
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(derivation2),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(iri)));
            Assertions.assertTrue(testKG.contains(ResourceFactory.createResource(derivation3),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                    ResourceFactory.createResource(iri)));
        }
        // direct connection between derivation3 and derivation should be deleted
        Assertions.assertTrue(!testKG.contains(ResourceFactory.createResource(derivation3),
                ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                ResourceFactory.createResource(derivation)));
        // old outputs should be deleted
        for (String iri : existingOutputs) {
            Assertions.assertFalse(testKG.containsResource(ResourceFactory.createResource(iri)));
        }
        // timestamp should be the same as the one assigned to retrievedInputsAt
        long newtime = testKG.getResource(derivation)
                .getProperty(ResourceFactory.createProperty(p_time + "hasTime")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "inTimePosition")).getResource()
                .getProperty(ResourceFactory.createProperty(p_time + "numericPosition")).getLong();
        Assertions.assertEquals(retrievedInputsAt, newtime);
    }

    @Test
    public void testCleanUpSyncNewOutputs() {
        Model testKG = mockClient.getKnowledgeBase();
        // from no outputs to below five cases:
        // case 1: no outputs
        prepareAndTestCleanUpSyncNoOutputs(testKG, new ArrayList<>());

        // case 2: entity3
        prepareAndTestCleanUpSyncNoOutputs(testKG, createDummyRdfType(Arrays.asList(entity3)));

        // case 3: entity2, entity4
        prepareAndTestCleanUpSyncNoOutputs(testKG, createDummyRdfType(Arrays.asList(entity2, entity4)));

        // case 4: entity1, entity2, entity3, entity5
        prepareAndTestCleanUpSyncNoOutputs(testKG,
                createDummyRdfType(Arrays.asList(entity1, entity2, entity3, entity5)));

        // case 5: entity2, entity3
        prepareAndTestCleanUpSyncNoOutputs(testKG, createDummyRdfType(Arrays.asList(entity2, entity3)));
    }

    @Test
    public void testCleanUpFinishedDerivationUpdate_NoOutputs() {
        Model testKG = mockClient.getKnowledgeBase();
        // case 1: no outputs <--> entity3
        prepareAndTestCleanUpNoOutputs(testKG, new ArrayList<>(), Arrays.asList(createDummyRdfType(entity3)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity3), new ArrayList<>());

        // case 2: no outputs <--> entity2, entity4
        prepareAndTestCleanUpNoOutputs(testKG, new ArrayList<>(), createDummyRdfType(Arrays.asList(entity2, entity4)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity2, entity4), new ArrayList<>());

        // case 3: no outputs <--> entity1, entity2, entity3, entity5
        prepareAndTestCleanUpNoOutputs(testKG, new ArrayList<>(),
                createDummyRdfType(Arrays.asList(entity1, entity2, entity3, entity5)));
        prepareAndTestCleanUpNoOutputs(testKG,
                Arrays.asList(entity1, entity2, entity3, entity5), new ArrayList<>());

        // case 4: no outputs <--> entity2, entity3
        prepareAndTestCleanUpNoOutputs(testKG, new ArrayList<>(), createDummyRdfType(Arrays.asList(entity2, entity3)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity2, entity3), new ArrayList<>());

        // case 5: entity3 <--> entity2, entity4
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity3),
                createDummyRdfType(Arrays.asList(entity2, entity4)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity2, entity4),
                Arrays.asList(createDummyRdfType(entity3)));

        // case 6: entity3 <--> entity1, entity2, entity3, entity5
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity3),
                createDummyRdfType(Arrays.asList(entity1, entity2, entity3, entity5)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity1, entity2, entity3, entity5),
                Arrays.asList(createDummyRdfType(entity3)));

        // case 7: entity3 <--> entity2, entity3
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity3),
                createDummyRdfType(Arrays.asList(entity2, entity3)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity2, entity3),
                Arrays.asList(createDummyRdfType(entity3)));

        // case 8: entity2, entity4 <--> entity1, entity2, entity3, entity5
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity2, entity4),
                createDummyRdfType(Arrays.asList(entity1, entity2, entity3, entity5)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity1, entity2, entity3, entity5),
                createDummyRdfType(Arrays.asList(entity2, entity4)));

        // case 9: entity2, entity4 <--> entity2, entity3
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity2, entity4),
                createDummyRdfType(Arrays.asList(entity2, entity3)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity2, entity3),
                createDummyRdfType(Arrays.asList(entity2, entity4)));

        // case 10: entity1, entity2, entity3, entity5 <--> entity2, entity3
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity1, entity2, entity3, entity5),
                createDummyRdfType(Arrays.asList(entity2, entity3)));
        prepareAndTestCleanUpNoOutputs(testKG, Arrays.asList(entity2, entity3),
                createDummyRdfType(Arrays.asList(entity1, entity2, entity3, entity5)));
    }

    ///////////////////////////////////////////////////////
    // Below are utility functions to reduce code-duplication //
    ///////////////////////////////////////////////////////

    public void prepareAndTestCleanUpSyncNoOutputs(Model testKG, List<String> newOutputsType) {
        // initialisation
        testKG.removeAll();
        Map<String, String> newOutputsAndRdfType = initForCleanUpTests(testKG, new ArrayList<>(), newOutputsType);

        // construct the list of TriplePattern
        List<TriplePattern> triplePatterns = new ArrayList<>();
        newOutputsAndRdfType.forEach((i, r) -> triplePatterns.add(Rdf.iri(i).isA(Rdf.iri(r))));

        // create derivations
        String i0 = input1;
        String d1 = devClient.createDerivation(new ArrayList<>(), derivedAgentIRI, Arrays.asList(i0));
        String d2 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2, Arrays.asList(d1));
        String d3 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI3, Arrays.asList(d1));
        String d4 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI4, Arrays.asList(d1));

        // retrieve the connection map for new outputs
        // instance: downstream derivations
        // derivation: other downstream derivations that are directly connected
        Map<String, List<String>> connectionMap = devClient.mapSyncNewOutputsToDownstream(d1, newOutputsAndRdfType);

        // test if the connectionMap is linked correctly
        checkConnectionMap(newOutputsAndRdfType, connectionMap, d1, d2, d3, d4);

        // reconnect the derivation
        devClient.reconnectSyncDerivation(d1, connectionMap, triplePatterns, Instant.now().getEpochSecond());

        // check for connectivity after reconnectSyncDerivation
        checkNewOutputsConnectivity(testKG, d2, createDummyRdfType(Arrays.asList(entity1, entity2)), d1,
                newOutputsType);
        checkNewOutputsConnectivity(testKG, d3, createDummyRdfType(Arrays.asList(entity2, entity3)), d1,
                newOutputsType);
        checkNewOutputsConnectivity(testKG, d4, createDummyRdfType(Arrays.asList(entity4)), d1, newOutputsType);
        checkNewOutputsConnectivity(testKG, null, createDummyRdfType(Arrays.asList(entity5)), d1, newOutputsType);
    }

    public void checkConnectionMap(Map<String, String> newOutputsAndRdfType, Map<String, List<String>> connectionMap,
            String d1, String d2, String d3, String d4) {
        List<String> directedDownstream = new ArrayList<>();
        if (connectionMap.containsKey(d1)) {
            directedDownstream = connectionMap.get(d1);
        }
        for (String i : newOutputsAndRdfType.keySet()) {
            String type = newOutputsAndRdfType.get(i);
            if (type.equals(createDummyRdfType(entity1))) {
                Assertions.assertEquals(Arrays.asList(d2), connectionMap.get(i));
                Assertions.assertTrue(!directedDownstream.contains(d2));
            } else if (type.equals(createDummyRdfType(entity2))) {
                Assertions.assertTrue(equalLists(Arrays.asList(d2, d3), connectionMap.get(i)));
                Assertions.assertTrue(!directedDownstream.contains(d2));
                Assertions.assertTrue(!directedDownstream.contains(d3));
            } else if (type.equals(createDummyRdfType(entity3))) {
                Assertions.assertEquals(Arrays.asList(d3), connectionMap.get(i));
                Assertions.assertTrue(!directedDownstream.contains(d3));
            } else if (type.equals(createDummyRdfType(entity4))) {
                Assertions.assertEquals(Arrays.asList(d4), connectionMap.get(i));
                Assertions.assertTrue(!directedDownstream.contains(d4));
            } else if (type.equals(createDummyRdfType(entity5))) {
                Assertions.assertEquals(new ArrayList<>(), connectionMap.get(i));
            } else {
                Assertions.fail("type" + type + "is not recognised");
            }
        }
        if (newOutputsAndRdfType.keySet().isEmpty()) {
            Assertions.assertTrue(equalLists(Arrays.asList(d2, d3, d4), directedDownstream));
        }
    }

    public void prepareAndTestCleanUpNoOutputs(Model testKG, List<String> existingOutputs,
            List<String> newOutputsType) {
        // initialisation
        testKG.removeAll();
        List<String> newDerivedIRI = initForCleanUpTests(testKG, existingOutputs, newOutputsType).keySet().stream()
                .collect(Collectors.toList());

        // create derivations
        String i0 = input1;
        String d1 = devClient.createAsyncDerivation(
                existingOutputs, derivedAgentIRI, Arrays.asList(i0), true);
        String d2 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI2,
                pickInputs(d1, existingOutputs, derivedAgentIRI2));
        String d3 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI3,
                pickInputs(d1, existingOutputs, derivedAgentIRI3));
        String d4 = devClient.createAsyncDerivationForNewInfo(derivedAgentIRI4,
                pickInputs(d1, existingOutputs, derivedAgentIRI4));

        // check for connectivity
        checkExistingOutputsConnectivity(testKG, d2, Arrays.asList(entity1, entity2), d1, existingOutputs);
        checkExistingOutputsConnectivity(testKG, d3, Arrays.asList(entity2, entity3), d1, existingOutputs);
        checkExistingOutputsConnectivity(testKG, d4, Arrays.asList(entity4), d1, existingOutputs);
        checkExistingOutputsConnectivity(testKG, null, Arrays.asList(entity5), d1, existingOutputs);

        // update timestamp for pure inputs, otherwise
        // updateFinishedAsyncDerivation called by cleanUpFinishedDerivationUpdate will
        // not execute
        devClient.sparqlClient.updateTimeStamp(i0);
        devClient.sparqlClient.updateStatusBeforeSetupJob(d1);
        devClient.updateStatusAtJobCompletion(d1, newDerivedIRI, new ArrayList<>());

        // clean up
        devClient.cleanUpFinishedDerivationUpdate(d1);

        // check for connectivity after cleanUpFinishedDerivationUpdate
        checkNewOutputsConnectivity(testKG, d2, createDummyRdfType(Arrays.asList(entity1, entity2)), d1,
                newOutputsType);
        checkNewOutputsConnectivity(testKG, d3, createDummyRdfType(Arrays.asList(entity2, entity3)), d1,
                newOutputsType);
        checkNewOutputsConnectivity(testKG, d4, createDummyRdfType(Arrays.asList(entity4)), d1, newOutputsType);
        checkNewOutputsConnectivity(testKG, null, createDummyRdfType(Arrays.asList(entity5)), d1, newOutputsType);
    }

    void checkExistingOutputsConnectivity(Model testKG, String dd, List<String> possibleInstances, String ud,
            List<String> existingOutputs) {
        boolean existInstance = false;
        for (String i : possibleInstances) {
            if (existingOutputs.contains(i)) {
                checkConnectivity(testKG, dd, i, ud);
                existInstance = true;
            }
        }
        if (!existInstance) {
            checkConnectivity(testKG, dd, null, ud);
        }
    }

    void checkNewOutputsConnectivity(Model testKG,
            String dd, List<String> possibleTypes, String ud, List<String> newOutputsType) {
        boolean existInstance = false;
        for (String t : possibleTypes) {
            if (newOutputsType.contains(t)) {
                ResIterator is = testKG.listSubjectsWithProperty(RDF.type, ResourceFactory.createResource(t));
                while (is.hasNext()) {
                    String i = is.next().getURI();
                    checkConnectivity(testKG, dd, i, ud);
                    existInstance = true;
                }
            }
        }
        if (!existInstance) {
            checkConnectivity(testKG, dd, null, ud);
        }
    }

    void checkConnectivity(Model testKG, String downstreamDerivation, String instance, String upstreamDerivation) {
        if (instance != null) {
            if (downstreamDerivation != null) {
                Assertions.assertTrue(testKG.contains(
                        ResourceFactory.createResource(downstreamDerivation),
                        ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                        ResourceFactory.createResource(instance)));
            }
            Assertions.assertTrue(testKG.contains(
                    ResourceFactory.createResource(instance),
                    ResourceFactory.createProperty(DerivationSparql.derivednamespace + "belongsTo"),
                    ResourceFactory.createResource(upstreamDerivation)));
        } else {
            if (downstreamDerivation != null) {
                Assertions.assertTrue(testKG.contains(
                        ResourceFactory.createResource(downstreamDerivation),
                        ResourceFactory.createProperty(DerivationSparql.derivednamespace + "isDerivedFrom"),
                        ResourceFactory.createResource(upstreamDerivation)));
            }
        }
    }

    public List<String> pickInputs(String upstreamDerivation, List<String> existingOutputs, String downstreamAgentIRI) {
        List<String> inputsToUse = new ArrayList<>();
        inputsToUse.addAll(
                existingOutputs.stream().filter(o -> allowedExistingInputsMap.get(downstreamAgentIRI).contains(o))
                        .collect(Collectors.toList()));
        if (inputsToUse.isEmpty()) {
            inputsToUse.add(upstreamDerivation);
        }
        return inputsToUse;
    }

    /**
     * This method is requried as now the rdf:type of inputs of derivations are made
     * compulsory.
     * 
     * @param testKG
     */
    public void initRdfType(Model testKG, List<String> instances) {
        for (String i : instances) {
            testKG.add(ResourceFactory.createResource(i), RDF.type,
                    ResourceFactory.createResource(createDummyRdfType(i)));
        }
    }

    public Map<String, String> initForCleanUpTests(Model testKG, List<String> existingOutputs,
            List<String> newOutputsType) {
        initRdfType(testKG, existingOutputs);
        Map<String, String> newOutputsAndRdfType = new HashMap<>();
        newOutputsType.stream().forEach(o -> newOutputsAndRdfType.put(createDummyNewInstance(testKG, o, o), o));
        // agent1
        devClient.createOntoAgentInstance(derivedAgentIRI, derivedAgentURL,
                Arrays.asList(createDummyRdfType(input1), createDummyRdfType(input2)),
                Arrays.asList(createDummyRdfType(entity1), createDummyRdfType(entity2), createDummyRdfType(entity3),
                        createDummyRdfType(entity4), createDummyRdfType(entity5)));
        // agent2
        devClient.createOntoAgentInstance(derivedAgentIRI2, derivedAgentURL2,
                Arrays.asList(createDummyRdfType(entity1), createDummyRdfType(entity2)),
                Arrays.asList());
        // agent3
        devClient.createOntoAgentInstance(derivedAgentIRI3, derivedAgentURL3,
                Arrays.asList(createDummyRdfType(entity2), createDummyRdfType(entity3)),
                Arrays.asList());
        // agent4
        devClient.createOntoAgentInstance(derivedAgentIRI4, derivedAgentURL4,
                Arrays.asList(createDummyRdfType(entity4)), Arrays.asList());
        return newOutputsAndRdfType;
    }

    public String createDummyRdfType(String iri) {
        return iri + "/rdftype";
    }

    public List<String> createDummyRdfType(List<String> iriList) {
        return iriList.stream().map(i -> createDummyRdfType(i)).collect(Collectors.toList());
    }

    public String createDummyNewInstance(Model testKG, String iri, String rdfType) {
        String newIri = iri + "_" + UUID.randomUUID().toString();
        testKG.add(ResourceFactory.createResource(newIri), RDF.type, ResourceFactory.createResource(rdfType));
        return newIri;
    }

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
}
