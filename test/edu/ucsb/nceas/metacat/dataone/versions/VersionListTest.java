package edu.ucsb.nceas.metacat.dataone.versions;

/**
 * @author Tao
 */
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VersionListTest {

    private Version v1;
    private Version v2;
    private Version v3;

    @BeforeEach
    void setUp() {
        v1 = new Version("a", "g", 1, null, "b");
        v2 = new Version("b", "g", 2, "a", "c");
        v3 = new Version("c", "g", 3, "b", null);
    }

    @Test
    void newListIsEmpty() {
        VersionList list = new VersionList();

        assertTrue(list.isEmpty());
        assertEquals(0, list.size());
        assertTrue(list.asList().isEmpty());
        assertFalse(list.iterator().hasNext());
    }

    @Test
    void appendAddsToEnd() {
        VersionList list = new VersionList();
        list.append(v1);

        assertFalse(list.isEmpty());
        assertEquals(1, list.size());
        assertSame(v1, list.get(0));
    }

    @Test
    void preservesInsertionOrder() {
        VersionList list = new VersionList().append(v3).append(v1).append(v2);

        assertEquals(List.of(v3, v1, v2), list.asList());
        assertSame(v3, list.get(0));
        assertSame(v1, list.get(1));
        assertSame(v2, list.get(2));
    }

    @Test
    void iterationFollowsInsertionOrder() {
        VersionList list = new VersionList().append(v1).append(v2).append(v3);

        List<Version> seen = new ArrayList<>();
        for (Version v : list) {
            seen.add(v);
        }
        assertEquals(List.of(v1, v2, v3), seen);
    }

    @Test
    void streamFollowsInsertionOrder() {
        VersionList list = new VersionList().append(v1).append(v2).append(v3);

        assertEquals(List.of("a", "b", "c"), list.stream().map(Version::guid).toList());
    }

    @Test
    void appendReturnsSameInstanceForChaining() {
        VersionList list = new VersionList();
        assertSame(list, list.append(v1));
    }

    @Test
    void appendRejectsNull() {
        VersionList list = new VersionList();

        assertThrows(NullPointerException.class, () -> list.append(null));
        assertTrue(list.isEmpty());
    }

    @Test
    void allowsDuplicates() {
        VersionList list = new VersionList().append(v1).append(v1);

        assertEquals(2, list.size());
        assertSame(v1, list.get(0));
        assertSame(v1, list.get(1));
    }

    @Test
    void getOutOfRangeThrows() {
        VersionList list = new VersionList().append(v1);

        assertThrows(IndexOutOfBoundsException.class, () -> list.get(1));
        assertThrows(IndexOutOfBoundsException.class, () -> list.get(-1));
    }

    @Test
    void asListIsReadOnly() {
        VersionList list = new VersionList().append(v1);
        List<Version> view = list.asList();

        assertThrows(UnsupportedOperationException.class, () -> view.add(v2));
        assertThrows(UnsupportedOperationException.class, () -> view.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> view.set(0, v2));
        assertEquals(List.of(v1), list.asList());
    }

    @Test
    void asListReflectsLaterAppends() {
        VersionList list = new VersionList().append(v1);
        List<Version> view = list.asList();

        list.append(v2);

        assertEquals(List.of(v1, v2), view);
    }

    @Test
    void iteratorRemoveIsNotSupported() {
        VersionList list = new VersionList().append(v1);
        Iterator<Version> it = list.iterator();
        it.next();

        assertThrows(UnsupportedOperationException.class, it::remove);
        assertEquals(1, list.size());
    }

    @Test
    void equalsAndHashCodeDependOnContentsAndOrder() {
        VersionList a = new VersionList().append(v1).append(v2);
        VersionList b = new VersionList().append(v1).append(v2);
        VersionList reversed = new VersionList().append(v2).append(v1);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, reversed);
        assertEquals(new VersionList(), new VersionList());
    }
}
