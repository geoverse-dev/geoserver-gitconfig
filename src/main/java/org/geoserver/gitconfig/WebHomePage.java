package org.geoserver.gitconfig;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.BookmarkablePageLink;
import org.apache.wicket.model.Model;
import org.apache.wicket.request.mapper.parameter.PageParameters;

public class WebHomePage extends WebPage {
    public WebHomePage() {
        updatePageInfo();
    }

    private void updatePageInfo() {
        try {
            GitService gitService = GitService.getInstance();
            RepoInfo repoInfo = gitService.getRepoInfo();

            String staticBranch = repoInfo.getBranch();
            String currentLocation = gitService.getCurrentBranchOrCommit();

            add(new Label("url", Model.of(repoInfo.getUrl())));
            add(new Label("user", Model.of(repoInfo.getUser())));
            add(new Label("path", Model.of(repoInfo.getLocalPath())));
            add(new Label("staticBranch", Model.of(staticBranch)));
            add(new Label("currentLocation", Model.of(currentLocation)));
            add(new BookmarkablePageLink<>("toBranches", BranchesPage.class));

            PageParameters params = new PageParameters(); 
            params.add("localBranch", currentLocation);
            params.add("remoteBranch", staticBranch);
            add(new BookmarkablePageLink<>("compareBranches", ComparisonPage.class, params));

        } catch (Exception e) {
            e.printStackTrace();
            add(new Label("url", "Error loading repo info"));
            add(new Label("user", "-"));
            add(new Label("path", e.getMessage()));
            add(new Label("staticBranch", "-"));
            add(new Label("currentLocation", "-"));
            add(new Label("toBranches", "-"));
            add(new Label("compareBranches", "-"));
        }
    }
}