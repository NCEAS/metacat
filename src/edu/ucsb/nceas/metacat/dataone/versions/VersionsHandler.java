package edu.ucsb.nceas.metacat.dataone.versions;

import edu.ucsb.nceas.metacat.database.DBConnection;
import edu.ucsb.nceas.metacat.database.DBConnectionPool;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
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

    private static final String ID_CONDITION =
        "sm.guid LIKE ? ESCAPE '\\' OR sm.series_id LIKE ? ESCAPE '\\'";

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

        String sql = buildQuery(identifiers.length, dir, ord);
        logMetacat.debug("Versions query: " + sql);
        DBConnection dbConn = null;
        int serialNumber = -1;
        try {
            // Get a database connection from the pool
            dbConn = DBConnectionPool.getDBConnection("IdentifierManager.getReplicas");
            serialNumber = dbConn.getCheckOutSerialNumber();
            try (PreparedStatement ps = dbConn.prepareStatement(sql)) {
                int p = 1;
                for (String id : identifiers) {
                    String pattern = likeContains(id);
                    ps.setString(p++, pattern);   // guid
                    ps.setString(p++, pattern);   // series_id
                }
                ps.setInt(p++, size);             // LIMIT
                ps.setInt(p, first - 1);          // OFFSET (start is 1-based)

                try (ResultSet rs = ps.executeQuery()) {
                    VersionList result = new VersionList();
                    while (rs.next()) {
                        // map rs.getString("guid"), rs.getString("versionGroup"),
                        // rs.getInt("version"), ... into result
                    }
                    return result;
                }
            }
        } finally {
            // Return database connection to the pool
            DBConnectionPool.returnDBConnection(dbConn, serialNumber);
        }

    }

    /** Builds the SQL with ? placeholders only. No caller-supplied text goes into it. */
    protected String buildQuery(int idCount, Direction direction, Order order) {
        return ANCHOR_PART
            + buildPidsFilterQuery(idCount)
            + (direction == Direction.PRIOR ? PRIOR_PART : NEXT_PART)
            + SELECT_PART
            + order.getValue()          // "ASC"/"DESC" from the enum, safe to concatenate
            + PAGING_PART;
    }

    private String buildPidsFilterQuery(int idCount) {
        StringJoiner filter = new StringJoiner(" OR ", "      (", ")\n");
        for (int i = 0; i < idCount; i++) {
            filter.add(ID_CONDITION);
        }
        return filter.toString();
    }

    /** Turns an identifier into a "contains" LIKE pattern, escaping \, % and _. */
    private static String likeContains(String id) {
        String escaped = id.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
