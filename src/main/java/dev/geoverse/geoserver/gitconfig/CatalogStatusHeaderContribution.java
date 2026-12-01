package dev.geoverse.geoserver.gitconfig;

import org.geoserver.web.HeaderContribution;

/** Adds the authenticated catalog status indicator resources to GeoServer pages. */
public final class CatalogStatusHeaderContribution extends HeaderContribution {
    public CatalogStatusHeaderContribution() {
        setScope(GitConfigPage.class);
        setCSSFilename("CatalogStatusHeader.css");
        setJavaScriptFilename("CatalogStatusHeader.js");
    }
}
