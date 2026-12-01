# Acceptance checklist
- Build both upstream libraries and this extension against the exact vanilla target; inspect dependency tree and plugin ZIP for conflicts.
- Start disposable GeoServer, verify menu, admin-only page and POST operations, non-admin denial and no direct .git exposure.
- Initialize, commit a credential-free catalog, edit a layer, commit, create branch/tag, restore and check WMS/WFS results and catalog reload.
- Inject invalid XML and reload failure; verify recovery and report suppressed errors. Verify external writers are isolated. Test restart during activation and manual recovery.
- Verify excluded files remain unchanged and never enter commits; test custom ignore negation, tracked secrets, historical secrets, symlinks and unknown file types.
- Confirm read-only default and disabled remotes/raw content. Test Wicket serialization and CSRF behavior.
