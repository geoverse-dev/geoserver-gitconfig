package org.geoserver.gitcatalog;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.BookmarkablePageLink;
import org.apache.wicket.model.Model;

public class WebHomePage extends WebPage {
    public WebHomePage() {
        try {
            GitService gitService = new GitService();
            RepoInfo repoInfo = gitService.getRepoInfo();

            add(new Label("url", Model.of(repoInfo.getUrl())));
            add(new Label("user", Model.of(repoInfo.getUser())));
            add(new Label("path", Model.of(repoInfo.getLocalPath())));
            add(new BookmarkablePageLink<>("toBranches", BranchesPage.class));

        } catch (Exception e) {
            add(new Label("url", "Error loading repo info"));
            add(new Label("user", "-"));
            add(new Label("path", e.getMessage()));
            add(new Label("toBranches", "-"));
            System.out.println(e.getMessage());
        }
    }
}