package org.geoserver.gitcatalog;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.util.ListModel;
import org.apache.wicket.request.mapper.parameter.PageParameters;

import java.util.List;

public class BranchCommitsPage extends WebPage {
    public BranchCommitsPage(PageParameters params) {
        String branch = params.get("branch").toOptionalString();

        try {
            GitService gitService = new GitService();
            List<GitCommitInfo> commits = gitService.listCommits(branch);

            add(new ListView<GitCommitInfo>("commitList", new ListModel<>(commits)) {
                @Override
                protected void populateItem(ListItem<GitCommitInfo> item) {
                    GitCommitInfo commit = item.getModelObject();
                    item.add(new Label("hash", Model.of(commit.getHash())));
                    item.add(new Label("author", Model.of(commit.getAuthor())));
                    item.add(new Label("date", Model.of(commit.getDate())));
                    item.add(new Label("message", Model.of(commit.getMessage())));

                    StringBuilder files = new StringBuilder();
                    for (String f : commit.getChangedFiles()) {
                        files.append(f).append("<br/>");
                    }
                    Label filesLabel = new Label("files", Model.of(files.toString()));
                    filesLabel.setEscapeModelStrings(false);
                    item.add(filesLabel);
                }
            });

        } catch (Exception e) {
            add(new Label("commitList", "Error loading commits: " + e.getMessage()));
        }
    }
}