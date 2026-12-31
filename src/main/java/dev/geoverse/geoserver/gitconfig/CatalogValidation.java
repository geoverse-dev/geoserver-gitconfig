package dev.geoverse.geoserver.gitconfig;

import dev.geoverse.jgitconfig.ConfigurationSnapshot;
import dev.geoverse.jgitconfig.ValidationReport;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.w3c.dom.Element;

/** Structural catalog validation only: never opens stores or logs configuration content. */
public final class CatalogValidation {
    private CatalogValidation() {}
    private static final java.util.Map<String,java.util.Set<String>> REFERENCE_TYPES=java.util.Map.ofEntries(
            java.util.Map.entry("workspace",java.util.Set.of("workspace")),java.util.Map.entry("namespace",java.util.Set.of("namespace")),
            java.util.Map.entry("store",java.util.Set.of("dataStore","coverageStore")),java.util.Map.entry("resource",java.util.Set.of("featureType","coverage")),
            java.util.Map.entry("defaultStyle",java.util.Set.of("style")),java.util.Map.entry("style",java.util.Set.of("style")),
            java.util.Map.entry("layer",java.util.Set.of("layer")),java.util.Map.entry("layerGroup",java.util.Set.of("layerGroup")),
            java.util.Map.entry("published",java.util.Set.of("layer","layerGroup")));
    public static ValidationReport validateActive(ConfigurationSnapshot snapshot,org.geoserver.catalog.Catalog catalog) {
        var report=validate(snapshot);
        if(!report.accepted())return report;
        try {CatalogSnapshot.read(snapshot).verify(catalog);return report;}
        catch(Exception unavailable){return new ValidationReport(report.warnings(),List.of("The active catalog does not match its saved resource identities or layer bindings. Wait for catalog writers to finish and review the configuration."));}
    }
    public static ValidationReport validate(ConfigurationSnapshot snapshot) {
        var documents = new ArrayList<Element>();
        var identities = new HashMap<String,String>();
        var blockers = new ArrayList<String>();
        try {
            for (String path : snapshot.paths()) {
                if (!path.endsWith(".xml")) continue;
                Element root = CatalogSnapshot.xml(snapshot.read(path)).getDocumentElement();
                if (!List.of("workspace", "namespace", "dataStore", "coverageStore", "featureType", "coverage", "layer", "layerGroup", "style").contains(root.getTagName())) continue;
                String id = CatalogSnapshot.child(root, "id");
                // GeoServer serializes its default workspace a second time as an alias.
                // It must refer to a real workspace, not define another catalog identity.
                if (id.isBlank() || (!path.equals("workspaces/default.xml") && identities.putIfAbsent(id,root.getTagName())!=null))
                    blockers.add("A catalog resource has a missing or duplicate identity.");
                documents.add(root);
            }
            for (var root : documents) {
                var references = root.getElementsByTagName("id");
                for (int i = 0; i < references.getLength(); i++) {
                    String kind=identities.get(references.item(i).getTextContent().trim());
                    var expected=REFERENCE_TYPES.get(references.item(i).getParentNode().getNodeName());
                    if (kind==null || (expected!=null && !expected.contains(kind)))
                        blockers.add("A catalog resource refers to a missing workspace, store, resource, layer or style.");
                }
                if (root.getTagName().equals("layer") && (root.getElementsByTagName("resource").getLength() == 0
                        || root.getElementsByTagName("defaultStyle").getLength() == 0))
                    blockers.add("A layer has no resource or default style binding.");
            }
        } catch (Exception invalid) { blockers.add("Catalog XML could not be parsed safely."); }
        return new ValidationReport(List.of("Validation checks saved references only; external data connections and all service semantics are not tested."),
                blockers.stream().distinct().toList());
    }
}
