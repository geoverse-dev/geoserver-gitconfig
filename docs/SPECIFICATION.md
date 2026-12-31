# Specification
The v0.3.0 candidate adds complete candidate validation, including active catalog
identities/bindings through GeoServer APIs, and structural saved-reference checks
before publication/export. Default-workspace aliases are references, not duplicate
resource definitions. Warnings are separate from blockers. Previews/comparison
use validated bounded snapshots, escaped output and a distinct preview permission;
unrestricted raw history access remains disabled. Downloads reauthorize/revalidate.
Executed operations record authenticated, bounded audit metadata under .git,
outside Git/export; audit errors are surfaced and are not transactional with Git.
The global indicator includes observed backup and activation/recovery state.
See RELEASE.md for the runtime matrix, dependency/SBOM scope, gates and rollback.

The active filesystem data directory is the Git working tree. The extension discovers it through GeoServerResourceLoader and uses ConfigHost to supply authorization, identity, policies and lifecycle hooks. ConfigurationManagerPanel provides repository status, changes, history, branches, tags, restore and ignore management. Initialization is explicit; existing repositories are opened, never automatically cloned or reset. Branch activation, checkout and restore invoke GeoServer.reload; rollback reloads the previous configuration. Reload is not proof of semantic validity or atomicity. Full validation, request quiescence and crash recovery are release blockers. Raw content operations remain disabled. No data, logs, temporary files, tile caches or security material are versioned. GWC layer XML may be versioned. Custom ignore rules are editable through the upstream panel; mandatory policy is enforced independently.

Local operation is the default. The host may configure one exact HTTPS remote
through the process environment. Reusable core code owns destination policy,
bounded transports, reachable-history validation, non-forced publication,
fast-forward update and ahead/behind state. Reusable Wicket code owns the
optional synchronization panel. GeoServer supplies authorization, credentials
and maintenance/reload lifecycle. Fetch and publish never activate a catalog;
remote activation requires a clean working tree and explicit maintenance.
Activation verifies that tracked catalog resources can be found by ID after
reload, including names and layer resource/default-style bindings. Failure
restores the previous tree, reloads it and verifies recovery. The UI distinguishes
pending, verified, recovered and recovery-required states. This is not complete
semantic validation of every setting or external data source. The core journal
detects interrupted activation and blocks further mutations; manual recovery is
still required after an interruption.

The root artifact remains the vanilla integration. GeoServer Cloud support is
implemented only by the separate `geoserver-gitconfig-cloud` adapter and only
for a shared data-directory backend. The adapter is opt-in on the Web UI service
and fails startup when pgconfig, both backends, or no supported backend is
selected. It does not turn database-backed catalog state into a filesystem Git
repository. Cloud restore invokes the standard GeoServer reload lifecycle,
which publishes a `ReloadEvent` over Spring Cloud Bus so remote services reload
their local catalog; explicitly disabled event buses fail startup. Cloud writes
retain the same maintenance-isolation requirement as
vanilla and do not claim distributed atomicity or online restore safety.

Cloud dispatches the entire activation transaction outside the Wicket request,
then verifies the local catalog and configured WMS/REST consumers within a
bounded observation window. Missing probe configuration rejects activation.
Only the configured endpoints and enabled layer bindings are observed; this is
not a distributed transaction or proof that every service has converged.
