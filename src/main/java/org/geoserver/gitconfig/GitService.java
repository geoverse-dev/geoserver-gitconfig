package org.geoserver.gitconfig;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectReader;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.AbstractTreeIterator;
import org.eclipse.jgit.treewalk.CanonicalTreeParser;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.revwalk.RevTree;
import org.eclipse.jgit.util.io.DisabledOutputStream;
import org.eclipse.jgit.lib.Ref;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

public class GitService {

    private static GitService instance;
    private final RepoInfo repoInfo;
    private Git git;

    private GitService() throws IOException, GitAPIException {
        this.repoInfo = loadRepoInfo();
        initRepo();
    }

    public static synchronized GitService getInstance() throws IOException, GitAPIException {
        if (instance == null) {
            instance = new GitService();
        }
        return instance;
    }

    public RepoInfo getRepoInfo() {
        return repoInfo;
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
            props.getProperty("repo.localPath"),
            props.getProperty("repo.branch")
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
            checkoutToDefaultBranch();
        }
    }

    private void checkoutToDefaultBranch() throws GitAPIException {
        String defaultBranch = repoInfo.getBranch();
        git.checkout().setName(defaultBranch).call();
        git.pull().call();
    }

    public String getCurrentBranchOrCommit() throws IOException, GitAPIException {
        Repository repo = git.getRepository();
        try {
            String branch = repo.getBranch();
            Ref branchRef = repo.exactRef("refs/heads/" + branch);
            if (branchRef != null && branchRef.getObjectId().equals(repo.resolve("HEAD"))) {
                return branch;
            }
        } catch (Exception ignored) {
            // detached mode
        }
    
        // detached mode
        try {
            return repo.resolve("HEAD").getName();
        } catch (Exception e) {
            throw new IOException("Error determining current branch or detached HEAD", e);
        }
    }

    public List<String> listBranches() throws GitAPIException {
        return git.branchList().call().stream()
                .map(ref -> ref.getName().replace("refs/heads/", ""))
                .collect(Collectors.toList());
    }

    public String getCurrentBranch() throws IOException {
        return git.getRepository().getBranch();
    }

    public String getCurrentCommit(String branch) throws IOException, GitAPIException {
        ObjectId branchId = git.getRepository().resolve("refs/heads/" + branch);
        if (branchId != null) {
            return branchId.name();
        }
        return "Unknown";
    }

    public String getCurrentCommitHash() throws IOException {
        ObjectId headId = git.getRepository().resolve("HEAD");
        if (headId != null) {
            return headId.getName();
        }
        return "Unknown";
    }

    @SuppressWarnings("resource")
    public List<GitFileInfo> listFilesInBranch(String branch, String path) throws IOException {
        Repository repo = git.getRepository();
        ObjectId branchId = repo.resolve("refs/heads/" + branch);
        RevCommit commit = new RevWalk(repo).parseCommit(branchId);
        RevTree tree = commit.getTree();

        TreeWalk treeWalk;

        if (path != null && !path.isEmpty()) {
            treeWalk = TreeWalk.forPath(repo, path, tree);
            if (treeWalk == null || !treeWalk.isSubtree()) {
                return List.of();
            }
            treeWalk.enterSubtree();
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

        ObjectId branchId = (repo.resolve("refs/heads/" + branch) != null) ? 
            repo.resolve("refs/heads/" + branch) : repo.resolve(branch);

        if (branchId == null) {
            throw new Exception("Cannot resolve branch or commit: " + branch);
        }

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

   public void checkoutCommit(String commitHash) throws GitAPIException, IOException {
        String defaultBranch = repoInfo.getBranch();
        String latestCommitHash = getCurrentCommit(defaultBranch);
        if (commitHash.equals(latestCommitHash)) {
            git.checkout().setName(defaultBranch).call();
        } else {
            git.checkout().setName(commitHash).call();
        }
    }

    public String getBranchDiff(String localBranch, String remoteBranch) {
        try {
            Repository repo = git.getRepository();
            ObjectId localBranchId = repo.resolve(localBranch);
            ObjectId remoteBranchId = repo.resolve("refs/remotes/origin/" + remoteBranch);

            if (remoteBranchId == null) {
                throw new Exception("Remote branch not found: " + remoteBranch);
            }
            if (localBranchId == null) {
                throw new Exception("Local branch not found: " + localBranch);
            }
            
            Iterable<DiffEntry> diffs = git.diff()
                .setOldTree(getTreeIterator(remoteBranchId))
                .setNewTree(getTreeIterator(localBranchId))
                .call();

            StringBuilder diffText = new StringBuilder();
            for (DiffEntry entry : diffs) {
                diffText.append(entry.toString()).append("\n");
            }
            return diffText.toString();

        } catch (Exception e) {
            return "Error getting branch diff: " + e.getMessage();
        }
    }

    private AbstractTreeIterator getTreeIterator(ObjectId id) throws IOException {
        try (RevWalk walk = new RevWalk(git.getRepository())) {
            RevTree tree = walk.parseCommit(id).getTree();
            CanonicalTreeParser treeParser = new CanonicalTreeParser();
            try (ObjectReader reader = git.getRepository().newObjectReader()) {
                treeParser.reset(reader, tree);
            }
            return treeParser;
        }
    }

}
