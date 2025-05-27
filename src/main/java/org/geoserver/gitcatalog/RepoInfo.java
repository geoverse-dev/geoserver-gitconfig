package org.geoserver.gitcatalog;

public class RepoInfo {
    private final String url;
    private final String user;
    private final String token;
    private final String localPath;
    private final String branch;

    public RepoInfo(String url, String user, String token, String localPath, String branch) {
        this.url = url;
        this.user = user;
        this.token = token;
        this.localPath = localPath;
        this.branch = branch;
    }

    public String getUrl() { return url; }
    public String getUser() { return user; }
    public String getToken() { return token; }
    public String getLocalPath() { return localPath; }
    public String getBranch() { return branch; }
}