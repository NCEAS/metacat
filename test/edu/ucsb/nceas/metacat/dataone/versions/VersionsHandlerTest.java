package edu.ucsb.nceas.metacat.dataone.versions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.sql.SQLException;

import org.junit.Before;
import org.junit.Test;

import edu.ucsb.nceas.metacat.dataone.versions.VersionsHandler.Direction;
import edu.ucsb.nceas.metacat.dataone.versions.VersionsHandler.Order;

/**
 * Tests for VersionsHandler: building the versions SQL and mapping its results.
 * SQL is compared with runs of whitespace collapsed to one space, so changes to
 * indentation in the text blocks don't break the tests.
 */
public class VersionsHandlerTest {

    private static final String EXACT = "sm.guid = ?";
    private static final String LIKE = "sm.guid LIKE ? ESCAPE '\\'";

    private VersionsHandler handler;

    @Before
    public void setUp() {
        handler = new VersionsHandler();
    }

    // =====================================================================
    // buildQuery: input validation
    // =====================================================================

    @Test(expected = IllegalArgumentException.class)
    public void testNoIdentifiersThrows() {
        handler.buildQuery(0, 0, Direction.NEXT, Order.ASCENDING);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testNegativeExactCountThrows() {
        handler.buildQuery(-1, 2, Direction.NEXT, Order.ASCENDING);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testNegativeLikeCountThrows() {
        handler.buildQuery(2, -1, Direction.NEXT, Order.ASCENDING);
    }

    // =====================================================================
    // buildQuery: identifier filter
    // =====================================================================

    @Test
    public void testExactOnly() {
        String sql = build(3, 0, Direction.NEXT, Order.ASCENDING);
        assertEquals(3, count(sql, EXACT));
        assertEquals(0, count(sql, LIKE));
        assertTrue(sql.contains("WHERE (" + EXACT + " OR " + EXACT + " OR " + EXACT + ")"));
    }

    @Test
    public void testLikeOnly() {
        String sql = build(0, 2, Direction.NEXT, Order.ASCENDING);
        assertEquals(0, count(sql, EXACT));
        assertEquals(2, count(sql, LIKE));
        assertTrue(sql.contains("WHERE (" + LIKE + " OR " + LIKE + ")"));
    }

    @Test
    public void testSingleIdentifier() {
        String sql = build(1, 0, Direction.NEXT, Order.ASCENDING);
        assertTrue(sql.contains("WHERE (" + EXACT + ")"));
        assertFalse("A single condition must not be joined with OR",
                    sql.contains("WHERE (" + EXACT + " OR"));
    }

    @Test
    public void testExactConditionsComeBeforeLikeConditions() {
        // The binding loop sets exact pids first, so the SQL must list them first too.
        String sql = build(2, 2, Direction.NEXT, Order.ASCENDING);
        assertTrue(sql.contains(
            "WHERE (" + EXACT + " OR " + EXACT + " OR " + LIKE + " OR " + LIKE + ")"));
        assertTrue(sql.lastIndexOf(EXACT) < sql.indexOf(LIKE));
    }

    @Test
    public void testPlaceholderCountMatchesBinding() {
        // exactCount + likeCount identifiers, plus LIMIT and OFFSET
        int[][] cases = { {1, 0}, {0, 1}, {2, 3}, {5, 5} };
        for (int[] c : cases) {
            String sql = build(c[0], c[1], Direction.NEXT, Order.ASCENDING);
            assertEquals("exact=" + c[0] + ", like=" + c[1],
                         c[0] + c[1] + 2, count(sql, "?"));
        }
    }

    // =====================================================================
    // buildQuery: direction
    // =====================================================================

    @Test
    public void testNextWalksForward() {
        String sql = build(1, 0, Direction.NEXT, Order.ASCENDING);
        assertTrue(sql.contains("INNER JOIN chain c ON sm.obsoletes = c.guid"));
        assertTrue(sql.contains("c.version + 1"));
        assertFalse(sql.contains("ON sm.guid = c.obsoletes"));
        assertFalse(sql.contains("c.version - 1"));
    }

    @Test
    public void testPriorWalksBackward() {
        String sql = build(1, 0, Direction.PRIOR, Order.ASCENDING);
        assertTrue(sql.contains("INNER JOIN chain c ON sm.guid = c.obsoletes"));
        assertTrue(sql.contains("c.version - 1"));
        assertFalse(sql.contains("ON sm.obsoletes = c.guid"));
        assertFalse(sql.contains("c.version + 1"));
    }

    @Test
    public void testNullDirectionDefaultsToNext() {
        String sql = build(1, 0, null, Order.ASCENDING);
        assertTrue(sql.contains("ON sm.obsoletes = c.guid"));
    }

    // =====================================================================
    // buildQuery: order and paging
    // =====================================================================

    @Test
    public void testAscendingOrder() {
        String sql = build(1, 0, Direction.NEXT, Order.ASCENDING);
        assertTrue(sql.contains("ORDER BY versionGroup, version ASC, guid"));
    }

    @Test
    public void testDescendingOrder() {
        String sql = build(1, 0, Direction.NEXT, Order.DESCENDING);
        assertTrue(sql.contains("ORDER BY versionGroup, version DESC, guid"));
    }

    @Test
    public void testEndsWithPaging() {
        String sql = build(1, 1, Direction.PRIOR, Order.DESCENDING);
        assertTrue(sql.endsWith("LIMIT ? OFFSET ?"));
    }

    // =====================================================================
    // buildQuery: overall structure
    // =====================================================================

    @Test
    public void testOverallStructure() {
        String sql = build(1, 1, Direction.NEXT, Order.ASCENDING);
        String expected =
            "WITH RECURSIVE chain(versionGroup, guid, obsoletes, obsoleted_by, version) AS ( "
                + "SELECT sm.guid, sm.guid, sm.obsoletes, sm.obsoleted_by, 0 "
                + "FROM systemmetadata sm "
                + "WHERE (" + EXACT + " OR " + LIKE + ") "
                + "UNION ALL "
                + "SELECT c.versionGroup, sm.guid, sm.obsoletes, sm.obsoleted_by, c.version + 1 "
                + "FROM systemmetadata sm "
                + "INNER JOIN chain c ON sm.obsoletes = c.guid "
                + ") "
                + "SELECT versionGroup, guid, obsoletes, obsoleted_by, version FROM chain "
                + "ORDER BY versionGroup, version ASC, guid "
                + "LIMIT ? OFFSET ?";
        assertEquals(expected, sql);
    }

    @Test
    public void testNoLiteralValuesOrTerminator() {
        // Values must be bound with ?, never inlined, and nothing may follow LIMIT/OFFSET.
        for (Direction d : Direction.values()) {
            for (Order o : Order.values()) {
                String sql = build(2, 2, d, o);
                assertFalse("No % wildcards inlined: " + sql, sql.contains("%"));
                assertFalse("No statement terminator: " + sql, sql.contains(";"));
            }
        }
    }

    // =====================================================================
    // toVersion: mapping one row
    // =====================================================================

    @Test
    public void testToVersionMapsAllColumns() throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        stubRow(rs, "pid.2", "pid.1", 1, "pid.1", "pid.3");

        Version v = VersionsHandler.toVersion(rs);

        assertEquals(new Version("pid.2", "pid.1", 1, "pid.1", "pid.3"), v);
    }

    @Test
    public void testToVersionKeepsNullsForChainEnds() throws SQLException {
        // Only version in its chain: nothing before it and nothing after it.
        ResultSet rs = mock(ResultSet.class);
        stubRow(rs, "pid.1", "pid.1", 0, null, null);

        Version v = VersionsHandler.toVersion(rs);

        assertNull(v.obsoletes());
        assertNull(v.obsoletedBy());
    }

    // =====================================================================
    // helpers
    // =====================================================================

    /** Builds the query and collapses all whitespace runs to single spaces. */
    private String build(int exact, int like, Direction direction, Order order) {
        return handler.buildQuery(exact, like, direction, order).replaceAll("\\s+", " ").trim();
    }

    private static int count(String text, String token) {
        int n = 0;
        for (int i = text.indexOf(token); i >= 0; i = text.indexOf(token, i + token.length())) {
            n++;
        }
        return n;
    }

    private static void stubRow(ResultSet rs, String guid, String group, int version,
                                String obsoletes, String obsoletedBy) throws SQLException {
        when(rs.getString("guid")).thenReturn(guid);
        when(rs.getString("versionGroup")).thenReturn(group);
        when(rs.getInt("version")).thenReturn(version);
        when(rs.getString("obsoletes")).thenReturn(obsoletes);
        when(rs.getString("obsoleted_by")).thenReturn(obsoletedBy);
    }
}