package edu.ucsb.nceas.metacat.dataone.versions;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class VersionTest {

    private static final String GUID  = "urn:uuid:fbb16c32-baaf-4c3a-ad9d-44f53cd3f04e";
    private static final String NEXT  = "urn:uuid:662a972b-19a6-44c4-bc1e-828c9d051ede";

    @Test
    public void createsFromExampleRow() {
        Version v = new Version(GUID, GUID, 1, "", NEXT);

        assertEquals(GUID, v.guid());
        assertEquals(GUID, v.versionGroup());
        assertEquals(1, v.version());
        assertNull(v.obsoletes());
        assertEquals(NEXT, v.obsoletedBy());
        assertTrue(v.isFirst());
        assertFalse(v.isLatest());
    }

    @Test
    public void blankAndNullLinksAreNormalizedToNull() {
        Version v = new Version("a", "g", 1, "   ", null);

        assertNull(v.obsoletes());
        assertNull(v.obsoletedBy());
        assertTrue(v.obsoletesOpt().isEmpty());
        assertTrue(v.obsoletedByOpt().isEmpty());
        assertTrue(v.isFirst());
        assertTrue(v.isLatest());
    }

    @Test
    public void acceptsArbitraryIdStrings() {
        Version v = new Version("doc-42", "group/7", 3, "doc-41", "doc-43");

        assertEquals("doc-42", v.guid());
        assertEquals("doc-41", v.obsoletesOpt().orElseThrow());
        assertEquals("doc-43", v.obsoletedByOpt().orElseThrow());
        assertFalse(v.isFirst());
        assertFalse(v.isLatest());
    }

    @Test
    public void rejectsNullGuidOrGroup() {
        assertThrows(NullPointerException.class, () -> new Version(null, "g", 0, null, null));
        assertThrows(NullPointerException.class, () -> new Version("a", null, 0, null, null));
    }

    @Test
    public void rejectsNegativeVersion() {
        assertThrows(IllegalArgumentException.class, () -> new Version("a", "g", -1, null, null));
    }

    @Test
    public void rejectsVersion0() {
        assertThrows(IllegalArgumentException.class, () -> new Version("a", "g", 0, null, null));
    }

    @Test
    public void equalityTreatsBlankAndNullTheSame() {
        assertEquals(
            new Version(GUID, GUID, 1, "", NEXT),
            new Version(GUID, GUID, 1, null, NEXT));
    }
}
