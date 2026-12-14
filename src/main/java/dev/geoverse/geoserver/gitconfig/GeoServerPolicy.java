package dev.geoverse.geoserver.gitconfig;
import dev.geoverse.jgitconfig.ConfigurationPolicy;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
public final class GeoServerPolicy {
 private GeoServerPolicy() {}
 public static ConfigurationPolicy create() {
  var base=ConfigurationPolicy.defaults(); var patterns=new ArrayList<>(base.mandatoryPatterns()); var rules=new ArrayList<>(base.ignoreRules());
  for(String dir:List.of("data","logs","temp","tmp","gwc","security","cache","tiles","work")){patterns.add("(?i)"+dir+"(?:/.*)?");rules.add("/"+dir+"/");}
  String extensions="shp|shx|dbf|prj|cpg|qix|tif|tiff|gpkg|sqlite|parquet|geojson|csv|nc|zip|jar|class|log|tmp|lock|pfx|p12|jks|pem|key";
  patterns.add("(?i).*\\.(?:"+extensions+")"); for(String ext:extensions.split("\\|"))rules.add("*."+ext);
  patterns.add("(?i)(?:.*/)?(?:credentials|secrets|passwords)(?:[./_-].*)?"); rules.addAll(List.of("credentials*","secrets*","passwords*"));
  // Fail closed on unfamiliar file types; application data belongs outside this tree.
  patterns.add("(?i)(?!\\.gitignore$|updateSequence\\.properties$|(?:workspaces|styles|layergroups|gwc-layers)/.*\\.(?:xml|sld|css|ysld|yaml|yml|json|png|svg|jpg|jpeg|gif)$|[^/]+\\.xml$).+");
  rules.addAll(List.of("/*","!/.gitignore","!/*.xml","!/workspaces/","!/styles/","!/layergroups/","!/gwc-layers/"));
  // Managed exclusions must follow allow rules; ConfigurationPolicy forbids negations, so keep only positive rules.
  rules.removeIf(r->r.startsWith("!")||r.equals("/*"));
  return new ConfigurationPolicy(patterns,rules,(path,bytes)->{
   if(path.equals(".gitignore"))return;
   String text=new String(bytes,StandardCharsets.UTF_8);
   if(Pattern.compile("(?is)(password|passwd|secret|token|api[_-]?key|private[_-]?key|credential)").matcher(text).find()) throw new IllegalArgumentException("Potential credential in configuration: "+path);
  });
 }
}
