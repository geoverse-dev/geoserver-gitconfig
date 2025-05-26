package org.geoserver.gitcatalog;

import org.apache.wicket.protocol.http.WicketFilter;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.servlet.DefaultServlet;
import org.eclipse.jetty.servlet.ServletContextHandler;
import org.eclipse.jetty.servlet.FilterHolder;

import javax.servlet.DispatcherType;
import java.util.EnumSet;

public class Main {
    public static void main(String[] args) throws Exception {
        Server server = new Server(8080);

        ServletContextHandler context = new ServletContextHandler(ServletContextHandler.SESSIONS);
        context.setContextPath("/");

        FilterHolder filterHolder = context.addFilter(WicketFilter.class, "/*", EnumSet.of(DispatcherType.REQUEST, DispatcherType.ERROR));
        filterHolder.setInitParameter("applicationClassName", WebApp.class.getName());
        filterHolder.setInitParameter("filterMappingUrlPattern", "/*");
        filterHolder.setInitParameter("configuration", "deployment");

        context.addServlet(DefaultServlet.class, "/");

        server.setHandler(context);
        server.start();
        server.join();
    }
}
