package org.geoserver.gitcatalog;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.markup.html.panel.FeedbackPanel;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.util.ListModel;
import org.apache.wicket.markup.html.basic.Label;

import java.util.List;

public class BranchesPage extends WebPage {
    public BranchesPage() {
        add(new FeedbackPanel("feedback"));

        try {
            GitService gitService = new GitService();
            List<String> branches = gitService.listBranches();

            add(new ListView<String>("branchList", new ListModel<>(branches)) {
                @Override
                protected void populateItem(ListItem<String> item) {
                    item.add(new Label("branchName", Model.of(item.getModelObject())));
                }
            });

        } catch (Exception e) {
            error("Error loading branches: " + e.getMessage());
        }
    }
}