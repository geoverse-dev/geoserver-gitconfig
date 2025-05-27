package org.geoserver.gitcatalog;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.basic.MultiLineLabel;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.util.ListModel;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.apache.wicket.markup.html.form.Button;
import org.apache.wicket.markup.html.form.Form;

import java.util.List;

public class BranchCommitsPage extends WebPage {
    public BranchCommitsPage(PageParameters params) {
        String branch = params.get("branch").toOptionalString();

        try {
            GitService gitService = GitService.getInstance();
            List<GitCommitInfo> commits = gitService.listCommits(branch);

            String currentCommitHash = gitService.getCurrentCommitHash();

            add(new ListView<GitCommitInfo>("commitList", new ListModel<>(commits)) {
                @Override
                protected void populateItem(ListItem<GitCommitInfo> item) {
                    GitCommitInfo commit = item.getModelObject();
                    item.add(new Label("hash", Model.of(commit.getHash())));
                    item.add(new Label("author", Model.of(commit.getAuthor())));
                    item.add(new Label("date", Model.of(commit.getDate())));
                    item.add(new Label("message", Model.of(commit.getMessage())));

                    String currentCommitIndicator = commit.getHash().equals(currentCommitHash) ? "✓ Current" : "";
                    item.add(new Label("currentCommit", Model.of(currentCommitIndicator)));

                    StringBuilder files = new StringBuilder();
                    for (String f : commit.getChangedFiles()) {
                        files.append(f).append("<br/>");
                    }
                    MultiLineLabel filesLabel = new MultiLineLabel("files", Model.of(files.toString()));
                    filesLabel.setEscapeModelStrings(false);
                    item.add(filesLabel);

                    Form<?> form = new Form<Void>("applyCommitForm");
                    Button applyButton = new Button("applyCommit") {
                        @Override
                        public void onSubmit() {
                            try {
                                gitService.checkoutCommit(commit.getHash());
                                info("Switched to commit: " + commit.getHash());
                                setResponsePage(new BranchCommitsPage(params));
                            } catch (Exception e) {
                                error("Error switching to commit: " + commit.getHash() + " - " + e.getMessage());
                            }
                        }
                    };
                    form.add(applyButton);
                    item.add(form);
                }
            });

        } catch (Exception e) {
            add(new Label("commitList", "Error loading commits: " + e.getMessage()));
        }
    }
}