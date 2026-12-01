package dev.geoverse.geoserver.gitconfig;
import org.junit.Test;
import static org.junit.Assert.*;
public class GeoServerPolicyTest {
 @Test public void protectedPaths(){var p=GeoServerPolicy.create();for(String s:new String[]{"data/a.xml","security/users.xml","gwc/a.xml","workspaces/a/data.gpkg","logs/a.log","unknown.bin"})assertTrue(s,p.protectedPath(s));assertFalse(p.protectedPath("workspaces/a/layer.xml"));assertFalse(p.protectedPath("gwc-layers/a.xml"));}
 @Test(expected=IllegalArgumentException.class) public void rejectsCredentials() throws Exception {GeoServerPolicy.create().validator().validate("workspaces/a/store.xml","<password>abc</password>".getBytes());}
}
