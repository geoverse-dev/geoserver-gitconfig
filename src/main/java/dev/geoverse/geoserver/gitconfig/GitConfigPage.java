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
        boolean pending=host.activationPending();
        CatalogState state = pending?new CatalogState(true,false,0,"","pending","Activation pending",true):loadState(host);
        Label activationStatus=new Label("activationStatus",org.apache.wicket.model.Model.of(host.activationSummary()));
        activationStatus.setOutputMarkupId(true);add(activationStatus);
        if(pending)add(new org.apache.wicket.ajax.AbstractAjaxTimerBehavior(java.time.Duration.ofSeconds(1)){
            @Override protected void onTimer(org.apache.wicket.ajax.AjaxRequestTarget target){
                new GeoServerHost().authorize(ConfigHost.Access.READ);
                if(!new GeoServerHost().activationPending()){stop(target);setResponsePage(GitConfigPage.class);}
            }
        });

        WebMarkupContainer source = new WebMarkupContainer("statusSource");
        source.setMarkupId("gitconfig-status-source");
        source.add(
                AttributeModifier.replace("data-repository", Boolean.toString(state.repository())),
                AttributeModifier.replace("data-clean", Boolean.toString(state.clean())),
                AttributeModifier.replace("data-changes", Integer.toString(state.changes())),
                AttributeModifier.replace("data-branch", state.branch()),
                AttributeModifier.replace("data-hash", state.shortHash()),
                AttributeModifier.replace("data-backup", state.backup()),
                AttributeModifier.replace("data-activation",host.activationSummary()),
                AttributeModifier.replace("data-attention",Boolean.toString(state.attention())));
        add(source);

        WebMarkupContainer statusNotice = new WebMarkupContainer("catalogStatusNotice");
        statusNotice.add(AttributeModifier.replace("class", "catalog-history-status "
                + (state.clean() ? "catalog-history-status-clean" : "catalog-history-status-pending")));
        statusNotice.add(new Label("statusTitle", pending?"Catalog activation in progress":state.clean()
                ? state.attention()?"Catalog history requires attention":"Catalog configuration is fully saved"
                : "Catalog changes are waiting to be saved"));
        statusNotice.add(new Label("statusDetail", pending?"Reload and verification are pending. Keep maintenance isolation in place.":state.clean()
                ? state.branch() + " · version " + state.shortHash()+" · "+state.backup()
                : state.changes() + " pending changes · " + state.branch()
                        + " · saved version " + state.shortHash()));
        statusNotice.setVisible(state.repository());
        add(statusNotice);

        add(new Label("notice", Boolean.getBoolean("geoserver.gitconfig.maintenance")
                ? "Maintenance mode is enabled for catalog history operations."
                : "Catalog history is currently read-only."));
        if(pending){
            for(String id:java.util.List.of("history","advancedHistory","manager","initialize","synchronization"))add(new WebMarkupContainer(id).setVisible(false));
        } else if (state.repository()) {
            add(new SynchronizationPanel("synchronization",host,()->{
                getSession().success(host.activationPending()?"Remote update queued; reload and verification are pending.":"Remote update applied and verified.");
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
                return new CatalogState(false, true, 0, "", "not initialized","Local history not initialized",false);
            }
            try (var config = host.open()) {
                var status = config.status();
                boolean attention;
                try{
                    var activation=config.activationState();
                    attention=activation.requiresRecovery() || activation.phase()==dev.geoverse.jgitconfig.ActivationState.Phase.RECOVERED
                            || activation.phase()==dev.geoverse.jgitconfig.ActivationState.Phase.FAILED;
                }catch(Exception invalidJournal){attention=true;}
                String backup="Saved locally; remote backup is not configured";
                String remote=host.configuredRemote();
                if(remote!=null){
                    backup="Remote state unconfirmed; check remote";
                    try{
                        var observed=host.remoteState(config,remote);
                        if(observed.remoteCommit()!=null){
                            if(observed.ahead()>0 && observed.behind()>0){backup="Local and remote versions diverged";attention=true;}
                            else if(observed.behind()>0)backup="Remote updates available";
                            else if(observed.ahead()>0)backup="Saved locally; not yet published";
                            else backup="Matches last observed remote version";
                        }
                    }catch(Exception unavailable){backup="Remote status unavailable";attention=true;}
                }
                return new CatalogState(true, status.clean(), status.changes().size(),
                        status.repository().branch(), shortHash(status.repository().commit()),backup,attention);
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

    private record CatalogState(boolean repository, boolean clean, int changes, String branch, String shortHash,String backup,boolean attention) {}
}
