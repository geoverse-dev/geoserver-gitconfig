package org.geoserver.gitcatalog;

import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.BookmarkablePageLink;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.util.ListModel;

import java.util.List;

public class FileBrowserPage extends WebPage {
    public FileBrowserPage(PageParameters params) {
        String branch = params.get("branch").toOptionalString();
        String path = params.get("path").toOptionalString();

        try {
            GitService gitService = GitService.getInstance();
            List<GitFileInfo> files = gitService.listFilesInBranch(branch, path);

            add(new ListView<GitFileInfo>("fileList", new ListModel<>(files)) {
                @Override
                protected void populateItem(ListItem<GitFileInfo> item) {
                    GitFileInfo file = item.getModelObject();
                    String currentPath = path != null ? path : "";
                    String filePath = currentPath.isEmpty() ? file.getName() : currentPath + "/" + file.getName();

                    item.add(new Label("fileType", Model.of(file.isDirectory() ? "[DIR]" : "[FILE]")));
                    item.add(new Label("commitInfo", Model.of(gitService.getLastCommitMessage(branch, filePath))));

                    if (file.isDirectory()) {
                        PageParameters newParams = new PageParameters();
                        newParams.add("branch", branch);
                        newParams.add("path", filePath);

                        BookmarkablePageLink<Void> subdirLink = new BookmarkablePageLink<>("subdirLink", FileBrowserPage.class, newParams);
                        subdirLink.setBody(Model.of(file.getName()));
                        item.add(subdirLink);
                    } else {
                        item.add(new Label("subdirLink", file.getName()));
                    }
                }
            });

        } catch (Exception e) {
            add(new Label("fileList", "Error loading files: " + e.getMessage()));
        }
    }
}