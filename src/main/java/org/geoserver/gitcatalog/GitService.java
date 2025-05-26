package org.geoserver.gitcatalog;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import java.io.File;
import java.io.IOException;
import java.util.Properties;
import java.io.InputStream;
import java.util.List;
import java.util.stream.Collectors;

public class GitService {

    private final RepoInfo repoInfo;
    private Git git;

    public GitService() throws IOException, GitAPIException {
        this.repoInfo = loadRepoInfo();
        initRepo();
    }

    private RepoInfo loadRepoInfo() throws IOException {
        Properties props = new Properties();
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("gitconfig.properties")) {
            if (is == null) throw new IOException("gitconfig.properties not found");
            System.out.println("gitconfig.properties loaded !");
            props.load(is);
        }

        return new RepoInfo(
            props.getProperty("repo.url"),
            props.getProperty("repo.user"),
            props.getProperty("repo.token"),
            props.getProperty("repo.localPath")
        );
    }

    private void initRepo() throws IOException, GitAPIException {
        File localPath = new File(repoInfo.getLocalPath());

        if (new File(localPath, ".git").exists()) {
            git = Git.open(localPath);
        } else {
            String urlWithAuth = repoInfo.getUrl().replace("https://", "https://" + repoInfo.getUser() + ":" + repoInfo.getToken() + "@");
            git = Git.cloneRepository()
                    .setURI(urlWithAuth)
                    .setDirectory(localPath)
                    .call();
        }
    }

    public RepoInfo getRepoInfo() {
        return repoInfo;
    }

    public List<String> listBranches() throws GitAPIException {
        return git.branchList().call().stream()
                .map(ref -> ref.getName().replace("refs/heads/", ""))
                .collect(Collectors.toList());
    }
}