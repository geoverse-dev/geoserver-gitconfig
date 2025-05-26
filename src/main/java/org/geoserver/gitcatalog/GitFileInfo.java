package org.geoserver.gitcatalog;

public class GitFileInfo {
    private final String name;
    private final boolean directory;

    public GitFileInfo(String name, boolean directory) {
        this.name = name;
        this.directory = directory;
    }

    public String getName() {
        return name;
    }

    public boolean isDirectory() {
        return directory;
    }
}