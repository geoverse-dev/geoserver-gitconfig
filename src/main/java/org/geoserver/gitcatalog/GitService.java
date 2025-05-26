package org.geoserver.gitcatalog;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.treewalk.filter.PathFilter;
import org.eclipse.jgit.revwalk.RevTree;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.util.io.DisabledOutputStream;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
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

    public List<GitFileInfo> listFilesInBranch(String branch, String path) throws IOException {
        Repository repo = git.getRepository();
        ObjectId branchId = repo.resolve("refs/heads/" + branch);
        RevCommit commit = new RevWalk(repo).parseCommit(branchId);
        RevTree tree = commit.getTree();

        TreeWalk treeWalk;

        if (path != null && !path.isEmpty()) {
            treeWalk = TreeWalk.forPath(repo, path, tree);
            if (treeWalk == null || !treeWalk.isSubtree()) {
                return List.of(); // path no existe o no es un directorio
            }
            treeWalk.enterSubtree(); // nos posicionamos dentro
        } else {
            treeWalk = new TreeWalk(repo);
            treeWalk.addTree(tree);
            treeWalk.setRecursive(false);
        }

        List<GitFileInfo> results = new ArrayList<>();
        if (path != null && !path.isEmpty()) {
            while (treeWalk.next()) {
                String fileName = treeWalk.getNameString();
                boolean isDir = treeWalk.isSubtree();
                results.add(new GitFileInfo(fileName, isDir));
            }
        } else {
            while (treeWalk.next()) {
                String fileName = treeWalk.getNameString();
                boolean isDir = treeWalk.isSubtree();
                results.add(new GitFileInfo(fileName, isDir));
            }
        }

        return results;
    }

    public String getLastCommitMessage(String branch, String filePath) {
        try {
            Iterable<RevCommit> logs = git.log()
                .add(git.getRepository().resolve("refs/heads/" + branch))
                .addPath(filePath)
                .setMaxCount(1)
                .call();

            for (RevCommit commit : logs) {
                return commit.getShortMessage() + " by " + commit.getAuthorIdent().getName();
            }
        } catch (Exception e) {
            return "Error reading commit";
        }
        return "No commits";
    }

    public List<GitCommitInfo> listCommits(String branch) throws Exception {
        List<GitCommitInfo> commits = new ArrayList<>();
        Repository repo = git.getRepository();
        ObjectId branchId = repo.resolve("refs/heads/" + branch);
        Iterable<RevCommit> log = git.log().add(branchId).call();

        try (RevWalk walk = new RevWalk(repo)) {
            for (RevCommit commit : log) {
                String hash = commit.getName();
                String author = commit.getAuthorIdent().getName();
                String date = commit.getAuthorIdent().getWhen().toString();
                String message = commit.getShortMessage();

                List<String> changedFiles = new ArrayList<>();
                if (commit.getParentCount() > 0) {
                    RevCommit parent = walk.parseCommit(commit.getParent(0).getId());
                    try (DiffFormatter df = new DiffFormatter(DisabledOutputStream.INSTANCE)) {
                        df.setRepository(repo);
                        List<DiffEntry> diffs = df.scan(parent.getTree(), commit.getTree());
                        for (DiffEntry diff : diffs) {
                            changedFiles.add(diff.getNewPath());
                        }
                    }
                }

                commits.add(new GitCommitInfo(hash, author, date, message, changedFiles));
            }
        }

        return commits;
    }
}
