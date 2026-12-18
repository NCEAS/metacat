package edu.ucsb.nceas.metacat.dataone.versions;

import edu.ucsb.nceas.metacat.IdentifierManager;
import edu.ucsb.nceas.metacat.database.DBConnection;
import edu.ucsb.nceas.metacat.database.DBConnectionPool;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.dataone.service.types.v1.Identifier;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * A class to build the obsolets/obsoletedBy chains
 */
public class VersionsHandler {
    public static final int START_DEFAULT = 1;
    public static final int LIMIT_DEFAULT = 1000;
    public static final int LIMIT_MAX = 10000;

    // Anchor: the objects whose PID or SID matches. Each one starts its own group at version 0.
    private static final String ANCHOR_PART = """
        WITH RECURSIVE chain(versionGroup, guid, obsoletes, obsoleted_by, version) AS (
          SELECT sm.guid, sm.guid, sm.obsoletes, sm.obsoleted_by, 0
            FROM systemmetadata sm
            WHERE
        """;

    // NEXT: walk forward, following objects that obsolete the current one
    private static final String NEXT_PART = """
          UNION ALL
          SELECT c.versionGroup, sm.guid, sm.obsoletes, sm.obsoleted_by, c.version + 1
            FROM systemmetadata sm
            INNER JOIN chain c ON sm.obsoletes = c.guid
        )
        """;

    // PRIOR: walk backward, following what the current object obsoletes
    private static final String PRIOR_PART = """
          UNION ALL
          SELECT c.versionGroup, sm.guid, sm.obsoletes, sm.obsoleted_by, c.version - 1
            FROM systemmetadata sm
            INNER JOIN chain c ON sm.guid = c.obsoletes
        )
        """;

    private static final String SELECT_PART =
        "SELECT versionGroup, guid, obsoletes, obsoleted_by, version FROM chain\n"
            + "ORDER BY versionGroup, version ";
    private static final String PAGING_PART = ", guid\nLIMIT ? OFFSET ?";

    private static final String ID_CONDITION = "sm.guid LIKE ? ESCAPE '\\'";

    private Log logMetacat = LogFactory.getLog(VersionsHandler.class);

    public enum Direction {
        PRIOR("prior"),
        NEXT("next");
        private final String value;

        Direction(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }

        /**
         * Converts a string to a Direction.
         *
         * @throws IllegalArgumentException if the value is null or not "prior"/"next"
         */
        public static Direction fromValue(String value) {
            for (Direction d : values()) {
                if (d.value.equalsIgnoreCase(value)) {
                    return d;
                }
            }
            throw new IllegalArgumentException(
                "Invalid direction: '" + value + "'. Expected 'prior' or 'next'.");
        }

        @Override
        public String toString() {
            return value;
        }
    }

    public enum Order {
        ASCENDING("ascending", "ASC"),
        DESCENDING("descending", "DESC");

        private final String label;
        private final String value;

        Order(String label, String value) {
            this.label = label;
            this.value = value;
        }

        public String getLabel() {
            return label;
        }

        public String getValue() {
            return value;
        }

        /**
         * Converts a label to an Order, ignoring case.
         *
         * @throws IllegalArgumentException if the label is null or not "ascending"/"descending"
         */
        public static Order fromLabel(String label) {
            for (Order o : values()) {
                if (o.label.equalsIgnoreCase(label)) {
                    return o;
                }
            }
            throw new IllegalArgumentException(
                "Invalid order: '" + label + "'. Expected 'ascending' or 'descending'.");
        }
    }

    /**
     * Build the obsolets/obsoletedBy chains based on given parameters.
     * @param identifiers  a list of pids/sids will be substring-matched against PID and SID
     *                    identifiers in the DataONE system
     * @param direction  an optional filter that restricts results to either all versions
     *                  prior to the target, or the next (default) versions following the target
     * @param order  either ascending (default) version or descending version
     * @param start  the record number of the first tuple to be returned, used for paging,
     *               defaults to 1
     * @param limit  total number of version records to be returned in the resultset in a single
     *               request, used for paging, defaults to 1000
     * @return a list of the identifiers of objects that are in the version chain of any object
     * whose PID or SID matches one of the list identifiers provided in the args with filtering
     */
    public VersionList listVersions(
        String[] identifiers, Direction direction, Order order, int start, int limit)
        throws SQLException {
        if (identifiers == null || identifiers.length == 0) {
            throw new IllegalArgumentException("At least one identifier is required.");
        }
        Direction dir = direction == null ? Direction.NEXT : direction;
        Order ord = order == null ? Order.ASCENDING : order;
        int first = start < 1 ? START_DEFAULT : start;
        int size = limit < 1 ? LIMIT_DEFAULT : Math.min(limit, LIMIT_MAX);
        List<String> exactPids = new ArrayList<>();    // resolved from SIDs
        List<String> partialPids = new ArrayList<>();  // pid text to substring-match
        for (String id : identifiers) {
            Identifier sid = new Identifier();
            sid.setValue(id);
            Identifier headPid = IdentifierManager.getInstance().getHeadPID(sid);
            if (headPid != null) {
                exactPids.add(headPid.getValue()); //sid
            } else {
                partialPids.add(id);
            }
        }
        String sql = buildQuery(exactPids.size(), partialPids.size(), dir, ord);
        logMetacat.debug("Versions query: " + sql);
        DBConnection dbConn = null;
        int serialNumber = -1;
        try {
            // Get a database connection from the pool
            dbConn = DBConnectionPool.getDBConnection("IdentifierManager.getReplicas");
            serialNumber = dbConn.getCheckOutSerialNumber();
            try (PreparedStatement ps = dbConn.prepareStatement(sql)) {
                int p = 1;
                for (String pid : exactPids) {
                    ps.setString(p++, pid);                  // sm.guid = ?
                }
                for (String pid : partialPids) {
                    ps.setString(p++, likeContains(pid));    // sm.guid LIKE ?
                }
                ps.setInt(p++, size);             // LIMIT
                ps.setInt(p, first - 1);          // OFFSET (start is 1-based)
                try (ResultSet rs = ps.executeQuery()) {
                    VersionList result = new VersionList();
                    while (rs.next()) {
                        result.append(toVersion(rs));
                    }
                    return result;
                }
            }
        } finally {
            // Return database connection to the pool
            DBConnectionPool.returnDBConnection(dbConn, serialNumber);
        }

    }

    /** Maps the current row of the versions query to a Version record. */
    protected static Version toVersion(ResultSet rs) throws SQLException {
        return new Version(
            rs.getString("guid"),
            rs.getString("versionGroup"),
            rs.getInt("version"),
            rs.getString("obsoletes"),      // SQL NULL comes back as Java null
            rs.getString("obsoleted_by")
        );
    }

    /**
     * Builds the versions query with ? placeholders only.
     * Parameter order when binding: the exactCount exact pids, then the likeCount
     * LIKE patterns, then LIMIT, then OFFSET.
     *
     * @param exactCount  number of pids to match exactly (resolved from SIDs)
     * @param likeCount   number of pids to substring-match
     * @param direction   NEXT walks forward through obsoleted_by; PRIOR walks back through obsoletes
     * @param order       sort order of the version number within each group
     * @return the SQL string
     */
    protected String buildQuery(int exactCount, int likeCount, Direction direction, Order order) {
        if (exactCount < 0 || likeCount < 0) {
            throw new IllegalArgumentException(
                "Identifier counts must not be negative: exactCount=" + exactCount
                    + ", likeCount=" + likeCount);
        }
        if (exactCount + likeCount == 0) {
            throw new IllegalArgumentException("At least one identifier is required.");
        }
        return ANCHOR_PART
            + buildPidsFilterQuery(exactCount, likeCount)
            + (direction == Direction.PRIOR ? PRIOR_PART : NEXT_PART)
            + SELECT_PART
            + order.getValue()          // "ASC" or "DESC" from the enum, safe to concatenate
            + PAGING_PART;
    }

    private String buildPidsFilterQuery(int exactCount, int likeCount) {
        StringJoiner filter = new StringJoiner(" OR ", "      (", ")\n");
        for (int i = 0; i < exactCount; i++) {
            filter.add("sm.guid = ?");
        }
        for (int i = 0; i < likeCount; i++) {
            filter.add("sm.guid LIKE ? ESCAPE '\\'");
        }
        return filter.toString();
    }

    /** Turns an identifier into a "contains" LIKE pattern, escaping \, % and _. */
    private static String likeContains(String id) {
        String escaped = id.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
