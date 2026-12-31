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
  if(access==Access.REMOTE || access==Access.FETCH || access==Access.PUBLISH || access==Access.UPDATE){
   RemoteSettings settings=RemoteSettings.load();
   if(settings==null)throw new SecurityException("Remote synchronization is not configured");
   if(access==Access.PUBLISH&&!settings.publish())throw new SecurityException("Remote publication is disabled");
   if(access==Access.UPDATE&&!settings.update())throw new SecurityException("Remote activation is disabled");
  }
  if((access==Access.WRITE||access==Access.UPDATE)&&!Boolean.getBoolean("geoserver.gitconfig.maintenance"))throw new SecurityException("Maintenance required");
 }
 static ConfigurationLifecycle lifecycle(){
  Object configured;
  try{configured=GeoServerExtensions.bean("gitConfigLifecycle");}
  catch(org.springframework.beans.factory.NoSuchBeanDefinitionException absent){configured=null;}
  if(configured instanceof ConfigurationLifecycle lifecycle)return lifecycle;
  return new ConfigurationLifecycle(){
  public void beforeActivation(Context c){new GeoServerHost().authorize(Access.WRITE);}
  public void afterActivation(Context c) throws Exception {GeoServerExtensions.bean(GeoServer.class).reload();}
  public void onRollback(Context c) throws Exception {GeoServerExtensions.bean(GeoServer.class).reload();}
 };}
 public GitConfig open() throws Exception {
  authorize(Access.READ);return GitConfig.open(root(),GeoServerPolicy.create(),lifecycle());
 }
 public GitConfig.RemoteState remoteState(GitConfig config,String remote) throws Exception {
  authorize(Access.READ);RemoteSettings settings=RemoteSettings.load();
  if(settings==null || !settings.name().equals(remote))throw new SecurityException("Remote is not configured");
  config.configureRemoteAccess(settings.policy());return config.remoteState(remote);
 }
 public String configuredRemote(){authorize(Access.READ);RemoteSettings settings=RemoteSettings.load();return settings==null?null:settings.name();}
 public void prepareRemote(GitConfig config,String remote) throws Exception {
  authorize(Access.FETCH);RemoteSettings settings=RemoteSettings.load();
  if(!settings.name().equals(remote))throw new SecurityException("Remote is not configured");
  config.configureRemoteAccess(settings.policy());
  var existing=config.remotes().stream().filter(r->r.name().equals(remote)).toList();
  if(existing.isEmpty())config.addRemote(remote,settings.url());
  else if(existing.size()!=1 || !existing.get(0).url().equals(settings.url()))throw new SecurityException("Configured remote differs from repository remote");
 }
 public void addRemote(GitConfig config,String remote,String url) throws Exception {
  authorize(Access.REMOTE);RemoteSettings settings=RemoteSettings.load();
  if(!settings.name().equals(remote)||!settings.url().equals(url))throw new SecurityException("Remote is not configured");
  config.configureRemoteAccess(settings.policy());config.addRemote(remote,url);
 }
 public GitConfig.Credentials credentials(String remote){authorize(Access.FETCH);return EnvironmentCredentials.read(remote);}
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
