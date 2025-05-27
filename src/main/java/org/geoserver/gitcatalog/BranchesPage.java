package org.geoserver.gitcatalog;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.BookmarkablePageLink;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.util.ListModel;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.apache.wicket.markup.html.panel.FeedbackPanel;

import java.util.List;

public class BranchesPage extends WebPage {
    public BranchesPage() {
        add(new FeedbackPanel("feedback"));

        try {
            GitService gitService = GitService.getInstance();
            List<String> branches = gitService.listBranches();

            add(new ListView<String>("branchList", new ListModel<>(branches)) {
                @Override
                protected void populateItem(ListItem<String> item) {
                    String branchName = item.getModelObject();

                    item.add(new Label("branchName", Model.of(branchName)));

                    PageParameters navParams = new PageParameters().add("branch", branchName);
                    item.add(new BookmarkablePageLink<Void>("navigateLink", FileBrowserPage.class, navParams));
                    item.add(new BookmarkablePageLink<Void>("historyLink", BranchCommitsPage.class, navParams));
                }
            });

        } catch (Exception e) {
            error("Error loading branches: " + e.getMessage());
        }
    }
}

