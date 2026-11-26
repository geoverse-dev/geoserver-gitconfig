package org.geoserver.gitconfig;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.model.Model;
import org.apache.wicket.request.mapper.parameter.PageParameters;

public class ComparisonPage extends WebPage {
    public ComparisonPage(PageParameters params) {
        String localBranch = params.get("localBranch").toOptionalString();
        String remoteBranch = params.get("remoteBranch").toOptionalString();

        try {
            GitService gitService = GitService.getInstance();
            String diff = gitService.getBranchDiff(localBranch, remoteBranch);

            add(new Label("diffOutput", Model.of(diff)));

        } catch (Exception e) {
            add(new Label("diffOutput", "Error comparing branches: " + e.getMessage()));
        }
    }
}
