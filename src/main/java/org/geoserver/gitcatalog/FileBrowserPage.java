package org.geoserver.gitcatalog;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.BookmarkablePageLink;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.util.ListModel;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.treewalk.filter.PathFilter;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

public class FileBrowserPage extends WebPage {
    public FileBrowserPage(PageParameters params) {
        try {
            GitService gitService = new GitService();
            String subdir = params.get("path").toOptionalString();
            File root = (subdir != null) ? new File(gitService.getRepoInfo().getLocalPath(), subdir) : new File(gitService.getRepoInfo().getLocalPath());

            List<File> files = Arrays.stream(Optional.ofNullable(root.listFiles()).orElse(new File[0]))
                .sorted(Comparator.comparing(File::getName))
                .collect(Collectors.toList());

            add(new ListView<File>("fileList", new ListModel<>(files)) {
                @Override
                protected void populateItem(ListItem<File> item) {
                    File file = item.getModelObject();
                    String type = file.isDirectory() ? "[DIR]" : "[FILE]";
                    String path = (subdir == null ? "" : subdir + "/") + file.getName();
                    String lastCommit = getLastCommitForPath(gitService, path);

                    item.add(new Label("fileName", Model.of(file.getName())));
                    item.add(new Label("fileType", Model.of(type)));
                    item.add(new Label("commitInfo", Model.of(lastCommit)));

                    if (file.isDirectory()) {
                        PageParameters newParams = new PageParameters();
                        newParams.add("path", path);
                        item.add(new BookmarkablePageLink<Void>("subdirLink", FileBrowserPage.class, newParams));
                    } else {
                        item.add(new Label("subdirLink", ""));
                    }
                }
            });

        } catch (Exception e) {
            add(new Label("fileList", "Error loading files: " + e.getMessage()));
        }
    }

    private String getLastCommitForPath(GitService gitService, String filePath) {
        try {
            Repository repo = new FileRepositoryBuilder()
                .setGitDir(new File(gitService.getRepoInfo().getLocalPath(), ".git"))
                .build();

            Git git = new Git(repo);
            Iterable<RevCommit> logs = git.log().addPath(filePath).setMaxCount(1).call();

            Optional<RevCommit> latest = logs.iterator().hasNext() ? Optional.of(logs.iterator().next()) : Optional.empty();
            return latest.map(commit -> commit.getShortMessage() + " by " + commit.getAuthorIdent().getName()).orElse("No commits");
        } catch (IOException | GitAPIException e) {
            return "Error reading commit";
        }
    }
}
