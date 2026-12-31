package dev.geoverse.geoserver.gitconfig;

import dev.geoverse.jgitconfig.wicket.ConfigHost;
import dev.geoverse.jgitconfig.wicket.ConfigurationHistoryPanel;
import dev.geoverse.jgitconfig.wicket.ConfigurationManagerPanel;
import dev.geoverse.jgitconfig.wicket.SynchronizationPanel;
import java.nio.file.Files;
import org.apache.wicket.AttributeModifier;
import org.apache.wicket.markup.head.CssHeaderItem;
import org.apache.wicket.markup.head.IHeaderResponse;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.CheckBox;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.model.Model;
import org.apache.wicket.request.resource.PackageResourceReference;
import org.geoserver.web.GeoServerBasePage;

public class GitConfigPage extends GeoServerBasePage {
    public GitConfigPage() {
        GeoServerHost host = new GeoServerHost();
        host.authorize(ConfigHost.Access.READ);
        CatalogState state = loadState(host);

        WebMarkupContainer source = new WebMarkupContainer("statusSource");
        source.setMarkupId("gitconfig-status-source");
        source.add(
                AttributeModifier.replace("data-repository", Boolean.toString(state.repository())),
                AttributeModifier.replace("data-clean", Boolean.toString(state.clean())),
                AttributeModifier.replace("data-changes", Integer.toString(state.changes())),
                AttributeModifier.replace("data-branch", state.branch()),
                AttributeModifier.replace("data-hash", state.shortHash()));
        add(source);

        WebMarkupContainer statusNotice = new WebMarkupContainer("catalogStatusNotice");
        statusNotice.add(AttributeModifier.replace("class", "catalog-history-status "
                + (state.clean() ? "catalog-history-status-clean" : "catalog-history-status-pending")));
        statusNotice.add(new Label("statusTitle", state.clean()
                ? "Catalog configuration is fully saved"
                : "Catalog changes are waiting to be saved"));
        statusNotice.add(new Label("statusDetail", state.clean()
                ? state.branch() + " · version " + state.shortHash()
                : state.changes() + " pending changes · " + state.branch()
                        + " · saved version " + state.shortHash()));
        statusNotice.setVisible(state.repository());
        add(statusNotice);

        add(new Label("notice", Boolean.getBoolean("geoserver.gitconfig.maintenance")
                ? "Maintenance mode is enabled for catalog history operations."
                : "Catalog history is currently read-only."));
        if (state.repository()) {
            add(new SynchronizationPanel("synchronization",host,()->{
                getSession().success("Remote update applied. Verify the catalog and map services before ending maintenance.");
                setResponsePage(GitConfigPage.class);
            }));
            add(new ConfigurationHistoryPanel("history", host, ConfigurationHistoryPanel.Mode.BASIC));
            add(new ConfigurationHistoryPanel("advancedHistory", host, ConfigurationHistoryPanel.Mode.ADVANCED));
            add(new ConfigurationManagerPanel("manager", host));
            add(new WebMarkupContainer("initialize").setVisible(false));
        } else {
            add(new WebMarkupContainer("synchronization").setVisible(false));
            add(new WebMarkupContainer("history").setVisible(false));
            add(new WebMarkupContainer("advancedHistory").setVisible(false));
            add(new WebMarkupContainer("manager").setVisible(false));
            Model<Boolean> confirm = Model.of(false);
            Form<Void> form = new Form<>("initialize") {
                @Override protected void onSubmit() {
                    try {
                        if (!Boolean.TRUE.equals(confirm.getObject())) {
                            error("Confirmation required");
                            return;
                        }
                        new GeoServerHost().initialize();
                        setResponsePage(GitConfigPage.class);
                    } catch (Exception e) {
                        error("Initialization failed or denied. Check maintenance settings and repository state.");
                    }
                }
            };
            form.add(new CheckBox("confirm", confirm));
            add(form);
        }
    }

    private static CatalogState loadState(GeoServerHost host) {
        try {
            if (!Files.exists(GeoServerHost.root().resolve(".git"))) {
                return new CatalogState(false, true, 0, "", "not initialized");
            }
            try (var config = host.open()) {
                var status = config.status();
                return new CatalogState(true, status.clean(), status.changes().size(),
                        status.repository().branch(), shortHash(status.repository().commit()));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Catalog history state unavailable", e);
        }
    }

    private static String shortHash(String hash) {
        if (hash == null || hash.isBlank()) return "no version";
        return hash.length() <= 8 ? hash : hash.substring(0, 8);
    }

    @Override public void renderHead(IHeaderResponse response) {
        super.renderHead(response);
        response.render(CssHeaderItem.forReference(
                new PackageResourceReference(GitConfigPage.class, "GitConfigPage.css")));
    }

    private record CatalogState(boolean repository, boolean clean, int changes, String branch, String shortHash) {}
}
