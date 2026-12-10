package edu.ucsb.nceas.metacat.dataone.versions;

/**
 * A class represents one element in the obsoletes/obsoleted_by chain
 */
import java.util.Objects;
import java.util.Optional;

public record Version(
    String guid,
    String versionGroup,
    int version,
    String obsoletes,    // null if this is the first version
    String obsoletedBy   // null if this is the latest version
) {
    public Version {
        Objects.requireNonNull(guid, "guid");
        Objects.requireNonNull(versionGroup, "versionGroup");
        if (version < 1) {
            throw new IllegalArgumentException("version must be >= 1: " + version);
        }
        obsoletes = blankToNull(obsoletes);
        obsoletedBy = blankToNull(obsoletedBy);
    }

    public Optional<String> obsoletesOpt() {
        return Optional.ofNullable(obsoletes);
    }

    public Optional<String> obsoletedByOpt() {
        return Optional.ofNullable(obsoletedBy);
    }

    public boolean isFirst() {
        return obsoletes == null;
    }

    public boolean isLatest() {
        return obsoletedBy == null;
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
