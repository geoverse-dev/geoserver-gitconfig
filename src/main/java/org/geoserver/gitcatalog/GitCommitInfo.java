package org.geoserver.gitcatalog;

import java.util.List;

public class GitCommitInfo {
    private final String hash;
    private final String author;
    private final String date;
    private final String message;
    private final List<String> changedFiles;

    public GitCommitInfo(String hash, String author, String date, String message, List<String> changedFiles) {
        this.hash = hash;
        this.author = author;
        this.date = date;
        this.message = message;
        this.changedFiles = changedFiles;
    }

    public String getHash() { return hash; }
    public String getAuthor() { return author; }
    public String getDate() { return date; }
    public String getMessage() { return message; }
    public List<String> getChangedFiles() { return changedFiles; }
}
