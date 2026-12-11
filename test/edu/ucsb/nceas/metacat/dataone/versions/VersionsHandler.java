package edu.ucsb.nceas.metacat.dataone.versions;

/**
 * A class to build the obsolets/obsoletedBy chains
 */
public class VersionsHandler {
    public static final int START_DEFAULT = 1;
    public static final int LIMIT_DIEFAUT = 1000;
    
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
        String[] identifiers, Direction direction, Order order, int start, int limit) {
        return null;
    }
}
