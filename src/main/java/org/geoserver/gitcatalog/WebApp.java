package org.geoserver.gitcatalog;

import org.apache.wicket.Page;
import org.apache.wicket.protocol.http.WebApplication;
import org.apache.wicket.settings.ExceptionSettings;

public class WebApp extends WebApplication {

    @Override
    public Class<? extends Page> getHomePage() {
        return WebHomePage.class;
    }

    @Override
    public void init() {
        super.init();
        getExceptionSettings().setUnexpectedExceptionDisplay(ExceptionSettings.SHOW_EXCEPTION_PAGE);
    }

}