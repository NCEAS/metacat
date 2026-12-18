package edu.ucsb.nceas.metacat.dataone.versions;

import edu.ucsb.nceas.LeanTestUtils;
import edu.ucsb.nceas.metacat.IdentifierManager;
import edu.ucsb.nceas.metacat.dataone.D1NodeServiceTest;
import edu.ucsb.nceas.metacat.systemmetadata.SystemMetadataManager;
import org.dataone.service.types.v1.Identifier;
import org.dataone.service.types.v1.Session;
import org.dataone.service.types.v2.SystemMetadata;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Date;

import static org.junit.Assert.assertEquals;

/**
 * The IT tests for the VersionsHandler class.
 */
public class VersionsHandlerIT {
    private D1NodeServiceTest d1NodeTester;
    private VersionsHandler handler;
    /**
     * Set up
     * @throws Exception
     */
    @Before
    public void setUp() throws Exception {
        LeanTestUtils.initializePropertyService(LeanTestUtils.PropertiesMode.LIVE_TEST);
        d1NodeTester = new D1NodeServiceTest("initialize");
        handler = new VersionsHandler();
    }

    /**
     * Test the poll method with given pids.
     * @throws Exception
     */
    @Test
    public void testListVersionsWithPids() throws Exception {
        String prefix = Double.toString(Math.random());
        String guidStr = prefix + ".1";
        Identifier guid = new Identifier();
        guid.setValue(guidStr);
        String guidStr1 = prefix + ".2";
        Identifier guid1 = new Identifier();
        guid1.setValue(guidStr1);
        String guidStr2 = prefix + ".3";
        Identifier guid2 = new Identifier();
        guid2.setValue(guidStr2);
        String docid = "test." + new Date().getTime() + ".1";
        IdentifierManager.getInstance().createMapping(guidStr, docid);
        Session session = d1NodeTester.getTestSession();
        InputStream object = new ByteArrayInputStream("test".getBytes("UTF-8"));
        SystemMetadata sysmeta =
            D1NodeServiceTest.createSystemMetadata(guid, session.getSubject(), object);
        sysmeta.setObsoletedBy(guid1);
        SystemMetadataManager.lock(guid);
        SystemMetadataManager.getInstance().store(sysmeta);
        SystemMetadataManager.unLock(guid);
        String docid1 = "test." + new Date().getTime() + ".1";
        IdentifierManager.getInstance().createMapping(guidStr1, docid1);
        object = new ByteArrayInputStream("test".getBytes("UTF-8"));
        SystemMetadata sysmeta1 =
            D1NodeServiceTest.createSystemMetadata(guid1, session.getSubject(), object);
        sysmeta1.setObsoletedBy(guid2);
        sysmeta1.setObsoletes(guid);
        SystemMetadataManager.lock(guid1);
        SystemMetadataManager.getInstance().store(sysmeta1);
        SystemMetadataManager.unLock(guid1);
        String docid2 = "test." + new Date().getTime() + ".1";
        IdentifierManager.getInstance().createMapping(guidStr2, docid2);
        object = new ByteArrayInputStream("test".getBytes("UTF-8"));
        SystemMetadata sysmeta2 =
            D1NodeServiceTest.createSystemMetadata(guid2, session.getSubject(), object);
        sysmeta2.setObsoletes(guid1);
        SystemMetadataManager.lock(guid2);
        SystemMetadataManager.getInstance().store(sysmeta2);
        SystemMetadataManager.unLock(guid2);
        // exact match for ids
        String[] ids = {guidStr};
        int start = 1;
        int limit = 500;
        VersionList list = handler.listVersions(ids, VersionsHandler.Direction.NEXT,
                             VersionsHandler.Order.DESCENDING, start, limit);
        assertEquals(3, list.size());
    }

}
