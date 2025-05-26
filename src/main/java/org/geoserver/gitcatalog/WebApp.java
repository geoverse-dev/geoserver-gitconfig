package org.geoserver.gitcatalog;

import org.apache.wicket.Page;
import org.apache.wicket.protocol.http.WebApplication;

public class WebApp extends WebApplication {

    @Override
    public Class<? extends Page> getHomePage() {
        return WebHomePage.class;
    }

    @Override
    public void init() {
        super.init();
    }
}