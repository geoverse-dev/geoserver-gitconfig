package org.geoserver.gitcatalog;

public class RepoInfo {
    private final String url;
    private final String user;
    private final String token;
    private final String localPath;

    public RepoInfo(String url, String user, String token, String localPath) {
        this.url = url;
        this.user = user;
        this.token = token;
        this.localPath = localPath;
    }

    public String getUrl() { return url; }
    public String getUser() { return user; }
    public String getToken() { return token; }
    public String getLocalPath() { return localPath; }
}