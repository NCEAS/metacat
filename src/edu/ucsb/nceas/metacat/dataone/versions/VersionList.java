package edu.ucsb.nceas.metacat.dataone.versions;

/**
 * A list holds the ordered Version objects
 */
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public final class VersionList implements Iterable<Version> {

    private final List<Version> versions = new ArrayList<>();

    /** Creates an empty list. */
    public VersionList() {
    }

    /** Appends a version to the end of the list. Returns this list so calls can be chained. */
    public VersionList append(Version version) {
        versions.add(Objects.requireNonNull(version, "version"));
        return this;
    }

    /** Returns the version at the given position (0-based, in insertion order). */
    public Version get(int index) {
        return versions.get(index);
    }

    public int size() {
        return versions.size();
    }

    public boolean isEmpty() {
        return versions.isEmpty();
    }

    /** Read-only view of the versions, in insertion order. */
    public List<Version> asList() {
        return Collections.unmodifiableList(versions);
    }

    public Stream<Version> stream() {
        return versions.stream();
    }

    @Override
    public Iterator<Version> iterator() {
        return asList().iterator(); // read-only, so remove() can't break the order
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof VersionList other && versions.equals(other.versions);
    }

    @Override
    public int hashCode() {
        return versions.hashCode();
    }

    @Override
    public String toString() {
        return "VersionList" + versions;
    }
}
