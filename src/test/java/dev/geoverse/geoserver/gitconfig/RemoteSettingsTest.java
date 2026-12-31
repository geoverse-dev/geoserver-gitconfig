package dev.geoverse.geoserver.gitconfig;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import dev.geoverse.jgitconfig.ConfigurationLifecycle;
import dev.geoverse.jgitconfig.GitConfig;
import dev.geoverse.jgitconfig.wicket.ConfigHost.Access;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.geoserver.platform.GeoServerExtensions;
import org.geoserver.platform.GeoServerResourceLoader;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.MockedStatic;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

public class RemoteSettingsTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();

    @Test public void localModeIsDefaultAndHttpsRemotePermissionsAreOptIn(){
        assertNull(RemoteSettings.load(key->null));
        assertNull(RemoteSettings.load(key->" "));
        var values=new HashMap<String,String>();values.put("GEOSERVER_GITCONFIG_REMOTE_URL","https://example.org/repo");
        var settings=RemoteSettings.load(values::get);
        assertEquals("origin",settings.name());assertFalse(settings.publish());assertFalse(settings.update());
        values.put("GEOSERVER_GITCONFIG_REMOTE_NAME","backup");
        values.put("GEOSERVER_GITCONFIG_REMOTE_PUBLISH","true");values.put("GEOSERVER_GITCONFIG_REMOTE_UPDATE","true");
        settings=RemoteSettings.load(values::get);assertEquals("backup",settings.name());assertTrue(settings.publish());assertTrue(settings.update());
        assertThrows(SecurityException.class,()->new RemoteSettings("../bad","https://example.org/repo",true,true));
        assertThrows(SecurityException.class,()->new RemoteSettings(null,"https://example.org/repo",true,true));
        assertThrows(SecurityException.class,()->new RemoteSettings("origin","file:///tmp/repo",true,true));
        assertThrows(SecurityException.class,()->new RemoteSettings("origin","https://user:token@example.org/repo",true,true));
    }

    @Test public void hostEnforcesPermissionsAndMaintenanceAndPinsTheDestination() throws Exception {
        String old=System.getProperty("geoserver.gitconfig.maintenance");
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("admin","n/a",List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
        var root=temp.newFolder("data").toPath();var loader=mock(GeoServerResourceLoader.class);when(loader.getBaseDirectory()).thenReturn(root.toFile());
        try(MockedStatic<RemoteSettings> settings=mockStatic(RemoteSettings.class,CALLS_REAL_METHODS);MockedStatic<GeoServerExtensions> extensions=mockStatic(GeoServerExtensions.class)){
            settings.when(RemoteSettings::load).thenReturn(null);
            extensions.when(()->GeoServerExtensions.bean(GeoServerResourceLoader.class)).thenReturn(loader);
            var host=new GeoServerHost();assertNull(host.configuredRemote());
            assertThrows(SecurityException.class,()->host.authorize(Access.FETCH));
            var configured=new RemoteSettings("origin","https://example.org/repo",false,false);
            settings.when(RemoteSettings::load).thenReturn(configured);
            assertEquals("origin",host.configuredRemote());host.authorize(Access.FETCH);
            assertThrows(SecurityException.class,()->host.authorize(Access.PUBLISH));assertThrows(SecurityException.class,()->host.authorize(Access.UPDATE));
            settings.when(RemoteSettings::load).thenReturn(new RemoteSettings("origin","https://example.org/repo",true,true));
            host.authorize(Access.PUBLISH);System.clearProperty("geoserver.gitconfig.maintenance");
            assertThrows(SecurityException.class,()->host.authorize(Access.UPDATE));
            System.setProperty("geoserver.gitconfig.maintenance","true");host.authorize(Access.UPDATE);
            try(var ignored=GitConfig.initialize(root,GeoServerPolicy.create(),new ConfigurationLifecycle(){})){}
            try(var config=host.open()){
                host.prepareRemote(config,"origin");host.prepareRemote(config,"origin");
                assertThrows(Exception.class,()->host.remoteState(config,"origin"));
                assertThrows(SecurityException.class,()->host.remoteState(config,"other"));
                assertEquals("https://example.org/repo",config.remotes().get(0).url());
                assertThrows(SecurityException.class,()->host.prepareRemote(config,"other"));
                assertThrows(SecurityException.class,()->host.addRemote(config,"origin","https://other.example.org/repo"));
                assertThrows(SecurityException.class,()->host.addRemote(config,"other","https://example.org/repo"));
            }
            settings.when(RemoteSettings::load).thenReturn(new RemoteSettings("origin","https://other.example.org/repo",true,true));
            try(var config=host.open()) { assertThrows(SecurityException.class,()->host.prepareRemote(config,"origin")); }
            settings.when(RemoteSettings::load).thenThrow(new SecurityException("Invalid remote configuration"));
            try(var config=host.open()) { assertEquals(root.toRealPath(),config.info().root()); }
        } finally {
            SecurityContextHolder.clearContext();if(old==null)System.clearProperty("geoserver.gitconfig.maintenance");else System.setProperty("geoserver.gitconfig.maintenance",old);
        }
    }
}
