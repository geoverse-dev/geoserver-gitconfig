# v0.3.0 release preparation and operations

The branch is a release candidate until all recorded gates pass. Creating a tag
is a separate publication decision; preparation must never create tags/releases.

## Compatibility and dependency responsibility

| Component | Candidate baseline |
| --- | --- |
| Java | 17; core CI also verifies 21 |
| Companion libraries and extension | aligned 0.3.0-SNAPSHOT before tagging |
| GeoServer API compilation | 3.0.2 (provided APIs; no host JARs shipped) |
| Vanilla acceptance runtime | official GeoServer 3.0.3, Wicket 10.13.0 |
| Cloud acceptance runtime | 3.1.0-SNAPSHOT shared datadir, Wicket 10.12.0 |
| Reusable Wicket API/test baseline | 10.12.0, provided by the host |
| Git transport | JGit 6.10.1.202505221210-r |
| Dependency manifests | CycloneDX Maven plugin 2.9.3, schema 1.6 |

The earlier vanilla 3.0.2 image contains Wicket 10.11.0 with known advisories.
It is no longer the release acceptance runtime. Do not fix a vulnerable host by
adding another Wicket JAR to the plugin ZIP: upgrade the host distribution.
Snapshot Cloud tags are mutable: record actual image digests for each acceptance.
The host remains responsible for its Spring, Wicket, SLF4J and commons-codec
versions. Plugin dependency SBOMs exclude provided/test scopes; transitive runtime
requirements may be supplied by the host. Bundle inventories identify actual
shipped JARs separately. A point-in-time advisory review is not proof of absence
of vulnerabilities.

## Candidate gates

1. Build from clean coordinated checkouts in dependency order: core, Wicket,
   extension, then Cloud. Use `-Prelease` for core/Wicket to also check sources and
   Javadocs. Keep independent tests and 85% line/branch gates enabled.
2. Verify SBOMs (`target/bom.json` and `bom.xml`) and ZIP contents: no duplicate
   host frameworks, credentials, config, private keys or repository metadata.
3. Run the workspace HTTPS core fixture and both browser commands. The release
   scenario changes configuration through Web UI and REST, reviews/saves it,
   compares versions, downloads a revalidated export, checks audit metadata,
   publishes/fetches/applies, restores, verifies WMS and rejects divergence.
   Cloud additionally injects a stale consumer and verifies compensation.
4. Recheck denied direct callbacks/downloads, page serialization, escaped output,
   protected/binary content, malformed XML, failed reload/recovery and backend
   guards through the unit/integration gates.
5. Query current advisories for the generated dependency coordinates and inspect
   host requirements separately. Review release notes, compatibility and rollback.
6. Stage checksums and a source/bundle manifest with the workspace release tools.
   Generated reports and bundles remain ignored, never committed to the brain.

CI checks companion source SHAs explicitly. Update pins in dependency order when
new compatible source commits are adopted. Never replace them with default
branches or old release versions that hide a local Maven-cache dependency.

## Publication (operator step, not executed by preparation)

After reviewing the clean-checkout acceptance report, tag/publish `jgit-config`
v0.3.0 first, then `jgit-config-wicket` v0.3.0, then `geoserver-gitconfig` v0.3.0.
Do not tag all repositories at once: downstream release workflows check out the
matching upstream tag. Each release workflow verifies the source snapshot
version, stages release versions in CI only, runs tests and attaches SBOMs and
checksums. Library workflows also publish to GitHub Packages. GeoServer attaches
both the vanilla and Cloud distributions. No artifact is a production-readiness
claim for untested host stacks or non-isolated operation.

## Installation, backup and rollback

Before installation: stop or isolate catalog writers and user traffic, designate
one Web UI writer, back up the whole Data Directory (including protected/security
files outside Git), `.git` and the currently installed plugin bundle. Record
image/plugin hashes and the active revision. Verify downloaded SHA256SUMS.
Keep `.env`/deployment secrets outside the Data Directory; setup preserves an
existing file and secrets must be injected by the launcher.

Vanilla: stop GeoServer, replace the prior plugin JARs as a set (remove old
versions; never keep both), restart in maintenance, verify catalog/WMS before
reopening traffic. Cloud: stage only the Cloud ZIP on the designated Web UI;
all services retain the same shared datadir. Configure verification endpoints,
keep the event bus available, and observe all relevant consumers before ending
maintenance. pgconfig and independent per-node Git clones remain unsupported.

For an ordinary catalog rollback, use a clean working tree and restore a known
saved version; verify the operation's final status and actual map services.
RECOVERED means activation failed and compensation was verified, not that the
requested change succeeded. If recovery is interrupted/unverified, retain
maintenance isolation, back up current evidence, inspect journal/audit and restore
the external backup under a controlled outage. Never clear a pending journal
just to bypass its guard. Restart/reload all consumers and verify them before
manually clearing recovery metadata. The journal is not automatic crash recovery.

If the plugin itself must be rolled back, stop the host, reinstall the saved
previous plugin JAR set and restore the corresponding complete external backup
when necessary. Do not assume an older plugin understands newer recovery state.

## Audit retention

`.git/gitconfig-audit.jsonl` records executed GitConfig operations with the
authenticated actor and immutable target revision. It does not identify who
made arbitrary filesystem/UI/REST changes. STARTED without a terminal record
requires review after interruption. Git mutation and audit append are not one
atomic transaction; an audit error can be reported after an underlying mutation
succeeded. Inspect the journal, history and runtime before retrying.

Archive the log during an isolated maintenance window before 8 MiB. Keep an
external protected copy with the deployment's retention policy; then create a
fresh regular audit file with appropriate ownership. Symlink audit destinations
are rejected. Audit metadata is never part of Git publication or snapshot export.
