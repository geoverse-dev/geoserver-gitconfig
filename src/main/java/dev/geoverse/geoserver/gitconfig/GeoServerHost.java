package dev.geoverse.geoserver.gitconfig;
import dev.geoverse.jgitconfig.*;
import dev.geoverse.jgitconfig.wicket.ConfigHost;
import org.geoserver.platform.GeoServerExtensions;
import org.geoserver.platform.GeoServerResourceLoader;
import org.geoserver.config.GeoServer;
import org.springframework.security.core.context.SecurityContextHolder;
import java.nio.file.*;
import java.util.*;
public final class GeoServerHost implements ConfigHost {
 private static final long serialVersionUID=1L;
 static Path root() throws Exception {return GeoServerExtensions.bean(GeoServerResourceLoader.class).getBaseDirectory().toPath().toRealPath();}
 public void authorize(Access access) {
  var a=SecurityContextHolder.getContext().getAuthentication();
  if(a==null||!a.isAuthenticated()||a.getAuthorities().stream().noneMatch(r->"ROLE_ADMINISTRATOR".equals(r.getAuthority())))throw new SecurityException("Administrator required");
  if(access==Access.REMOTE)throw new SecurityException("Remote operations disabled in initial integration");
  if(access==Access.WRITE&&!Boolean.getBoolean("geoserver.gitconfig.maintenance"))throw new SecurityException("Maintenance required");
 }
 static ConfigurationLifecycle lifecycle(){
  Object configured=GeoServerExtensions.bean("gitConfigLifecycle");
  if(configured instanceof ConfigurationLifecycle lifecycle)return lifecycle;
  return new ConfigurationLifecycle(){
  public void beforeActivation(Context c){new GeoServerHost().authorize(Access.WRITE);}
  public void afterActivation(Context c) throws Exception {GeoServerExtensions.bean(GeoServer.class).reload();}
  public void onRollback(Context c) throws Exception {GeoServerExtensions.bean(GeoServer.class).reload();}
 };}
 public GitConfig open() throws Exception {authorize(Access.READ);return GitConfig.open(root(),GeoServerPolicy.create(),lifecycle());}
 public void initialize() throws Exception {authorize(Access.WRITE);try(var g=GitConfig.initialize(root(),GeoServerPolicy.create(),lifecycle())){}}
 public GitConfig.Identity identity(){authorize(Access.WRITE);String name=SecurityContextHolder.getContext().getAuthentication().getName();return new GitConfig.Identity(name,"geoserver-admin@localhost");}
 public List<String> managedIgnoreRules(){authorize(Access.READ);return GeoServerPolicy.create().ignoreRules();}
 public String describePath(String path){
  if(path.startsWith("workspaces/")){if(path.endsWith("layer.xml"))return "Layer · "+path;if(path.endsWith("datastore.xml"))return "Data store · "+path;if(path.endsWith("workspace.xml"))return "Workspace · "+path;return "Workspace configuration · "+path;}
  if(path.startsWith("styles/"))return "Style · "+path;
  if(path.startsWith("layergroups/"))return "Layer group · "+path;
  if(path.startsWith("gwc-layers/"))return "Tile layer · "+path;
  return "General configuration · "+path;
 }
 public void discardChanges(GitConfig config) throws Exception {authorize(Access.WRITE);config.discardChanges();GeoServerExtensions.bean(GeoServer.class).reload();}
 public List<String> customIgnoreRules() throws Exception {authorize(Access.READ);Path p=root().resolve(".gitignore");if(Files.isSymbolicLink(p))throw new SecurityException("Symlink");if(!Files.exists(p))return List.of();var out=new ArrayList<String>();boolean managed=false;for(String s:Files.readAllLines(p)){if(s.equals("# BEGIN JGIT-CONFIG MANAGED")){managed=true;continue;}if(s.equals("# END JGIT-CONFIG MANAGED")){managed=false;continue;}if(!managed)out.add(s);}return out;}
 // Historical content can contain secrets even if current policy rejects them.
 public boolean canReadFile(String path){return false;}
 public boolean canReadDiff(){return false;}
}
