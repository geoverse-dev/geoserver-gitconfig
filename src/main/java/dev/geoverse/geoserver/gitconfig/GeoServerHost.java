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
  ActivationDispatcher dispatcher=dispatcher();
  if(access!=Access.READ && dispatcher!=null && dispatcher.active() && !dispatcher.workerThread())throw new SecurityException("Catalog activation is in progress");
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
  private VerifiedCatalogLifecycle delegate() throws Exception {return new VerifiedCatalogLifecycle(GeoServerExtensions.bean(GeoServer.class),root());}
  public void beforeActivation(Context c) throws Exception {delegate().beforeActivation(c);}
  public ValidationReport validateSnapshot(ConfigurationSnapshot snapshot) {return CatalogValidation.validate(snapshot);}
  public ValidationReport validateCandidate(ConfigurationSnapshot snapshot) {return CatalogValidation.validateActive(snapshot,GeoServerExtensions.bean(GeoServer.class).getCatalog());}
  public void audit(AuditEvent event) throws Exception {CatalogAudit.append(root(),event);}
  public void afterActivation(Context c) throws Exception {delegate().afterActivation(c);}
  public void verifyActivation(Context c) throws Exception {delegate().verifyActivation(c);}
  public void onRollback(Context c) throws Exception {delegate().onRollback(c);}
  public void verifyRollback(Context c) throws Exception {delegate().verifyRollback(c);}
 };}
 static ActivationDispatcher dispatcher(){
  try{Object bean=GeoServerExtensions.bean("gitConfigActivationDispatcher");return bean instanceof ActivationDispatcher value?value:null;}
  catch(org.springframework.beans.factory.NoSuchBeanDefinitionException absent){return null;}
 }
 public boolean activationPending(){authorize(Access.READ);var dispatcher=dispatcher();return dispatcher!=null && dispatcher.active();}
 public String activationSummary(){
  authorize(Access.READ);var dispatcher=dispatcher();
  if(dispatcher!=null && !dispatcher.summary().isBlank())return dispatcher.summary();
  try{
   if(!Files.exists(root().resolve(".git")))return "";
   try(var config=GitConfig.open(root(),GeoServerPolicy.create(),new ConfigurationLifecycle(){})){
   return switch(config.activationState().phase()){
    case NONE -> "";
    case VERIFIED -> "The last catalog activation was verified.";
    case RECOVERED -> "Activation failed; the previous catalog was recovered and verified. Review pending changes before ending maintenance.";
    case FAILED -> "Activation was rejected before the catalog changed.";
    default -> "Recovery requires administrator attention. Keep maintenance isolation in place.";
   };
   }
  }catch(Exception unavailable){return "Activation verification status is unavailable; administrator review is required.";}
 }
 public GitConfig open() throws Exception {
  var dispatcher=dispatcher();
  if(dispatcher!=null && dispatcher.active() && !dispatcher.workerThread())throw new IllegalStateException("Catalog activation is in progress");
  authorize(Access.READ);return GitConfig.open(root(),GeoServerPolicy.create(),lifecycle());
 }
 private void submit(GitConfig config,ActivationDispatcher.Kind kind,String target,String branch,String message) throws Exception {
  var dispatcher=dispatcher();
  if(dispatcher==null)throw new IllegalStateException("No activation dispatcher");
  if(!config.status().clean())throw new IllegalStateException("Save or discard pending catalog changes first");
  dispatcher.submit(root(),new ActivationDispatcher.Request(kind,target,branch,config.info().commit(),config.info().branch(),message,identity()));
 }
 public void restore(GitConfig config,String revision,String message) throws Exception {
  authorize(Access.WRITE);String target=config.history(revision,1).get(0).id();
  if(dispatcher()==null)config.restore(target,message,identity());else submit(config,ActivationDispatcher.Kind.RESTORE,target,"",message);
 }
 public void checkout(GitConfig config,String revision) throws Exception {
  authorize(Access.WRITE);String target=config.history(revision,1).get(0).id();
  if(dispatcher()==null)config.checkout(target);else submit(config,ActivationDispatcher.Kind.CHECKOUT,target,"","");
 }
 public void activateBranch(GitConfig config,String branch) throws Exception {
  authorize(Access.WRITE);String target=config.history("refs/heads/"+branch,1).get(0).id();
  if(dispatcher()==null)config.activateBranch(branch);else submit(config,ActivationDispatcher.Kind.BRANCH,target,branch,"");
 }
 public void updateFromRemote(GitConfig config,String remote,String branch) throws Exception {
  authorize(Access.UPDATE);prepareRemote(config,remote);
  try(var credentials=credentials(remote)){config.fetch(remote,credentials);}
  String target=config.history("refs/remotes/"+remote+"/"+branch,1).get(0).id();
  if(dispatcher()==null)config.fastForward(target,identity());else submit(config,ActivationDispatcher.Kind.FAST_FORWARD,target,"","");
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
 public boolean canPreviewFile(String path){return path.matches("(?i).*\\.(xml|sld|css|ysld|yaml|yml|json)$")&&!GeoServerPolicy.create().protectedPath(path);}
 public boolean canReadDiff(){return false;}
}
